# Portico Architecture

Status: implemented for Phase 2, with validation documented in
[`STATUS.md`](STATUS.md). This document explains the current design, not a future wishlist.

## 1. Goals and constraints

Portico is a native SwiftUI client for a legacy ASP.NET WebForms portal. The portal has no
public API, no stable JSON contract, and an image-captcha gate on several modules. The
architecture therefore separates three concerns:

1. **Portal semantics** — cookies, WebForms state, postbacks, captcha forms, and parsers.
2. **Product state** — session lifecycle, snapshots, errors, Debug-only demo mode, and cache.
3. **Presentation** — SwiftUI screens that never parse HTML and never own credentials.

Hard constraints:

- SwiftUI/UIKit only; no embedded website as the primary interface.
- Human-in-the-loop captchas; no OCR, automation, replay, or outsourcing.
- Read-only native flows; write forms are only opened on the official portal after
  explicit confirmation.
- No password, cookie, captcha, or raw authenticated HTML in logs or the repository.
- iOS 17+, Swift 6, `@Observable`, structured concurrency, SwiftData, Keychain.
- One third-party dependency: SwiftSoup.

## 2. Layer diagram

```text
┌─────────────────────────────────────────────────────────────────────┐
│ App (SwiftUI)                                                       │
│  RootView → LoginView / MainView                                    │
│  MainView → iPhone TabView or iPad NavigationSplitView              │
│  Home, Attendance, Results, Services, Fees, Registration, Profile   │
│  CaptchaEntryView, PortalServiceSheet, WebSignInView                │
└──────────────────────────────┬──────────────────────────────────────┘
                               │ @Environment(AppModel.self)
┌──────────────────────────────▼──────────────────────────────────────┐
│ AppModel (@MainActor @Observable)                                   │
│  phase, selected tab, active client, snapshots, errors, captcha     │
│  cache (SwiftData), demo mode, sign-in / sign-out / module flows     │
└──────────────────────────────┬──────────────────────────────────────┘
                               │ PortalClient protocol
┌──────────────────────────────▼──────────────────────────────────────┐
│ PortalKit (local Swift package)                                     │
│  LivePortalClient / MockPortalClient                                │
│  PortalSession actor: request gate, cookie jar, Keychain, redirects │
│  Parsers: login, profile, registration, attendance, results, fees   │
│  WebForms: PageState, PostBack, AjaxDelta, CaptchaForm              │
└──────────────────────────────┬──────────────────────────────────────┘
                               │ HTTPS + desktop UA
┌──────────────────────────────▼──────────────────────────────────────┐
│ studentservice.iust.ac.in (ASP.NET WebForms behind IIS)             │
└─────────────────────────────────────────────────────────────────────┘

Fallback path (separate, explicit):
App → PortalWebView (WKWebView) → official portal page
     ↕ cookie import only; no JS form filling/submission
```

## 3. PortalKit

### 3.1 `PortalClient`

`PortalClient` is the boundary between app state and portal mechanics. It is
`Sendable`, and its methods are read-only except:

- `signIn` (forwards credentials and a human captcha to the portal),
- `signOut` (attempts the official logoff postback),
- `adoptCookies` (imports cookies after the web fallback).

`LivePortalClient` implements the real portal. `MockPortalClient` returns deterministic
fictional data and never touches the network. Both conform to the same protocol, so views
and most of `AppModel` are identical in live and demo mode. The mock, `DemoData`, and the
demo UI are compiled only under `#if DEBUG`; Release builds contain only the live client
and cannot enter demo mode.

### 3.2 `PortalSession`

`PortalSession` is an actor that owns:

- an in-memory `CookieJar`,
- Keychain persistence through `SessionVault`,
- a `RequestGate` that serializes requests (actors are reentrant; the gate is not),
- a `URLSessionConfiguration.ephemeral` session with cookie storage disabled,
- redirect recording and host restriction,
- request spacing and a small retry policy for idempotent GETs,
- `ResponseClassifier` checks after every request.

Why disable URLSession cookies? The portal sets overlapping cookies and a mix of
`__AntiXsrfToken`, `ASP.NET_SessionId`, and auth cookies. Portico needs explicit control over
what is sent, what is persisted, and what is imported from the web view. The own
`CookieJar` also gives deterministic expiration handling and testability.

`ResponseClassifier` turns a login page served with HTTP 200, a redirect to login, a
`pageRedirect` AJAX response, HTTP 401/403, or HTTP 5xx into a typed `PortalError`. A
session expiry is therefore a normal state transition, not a parse failure.

### 3.3 WebForms state and postbacks

`PageState.extract(from:)` captures the current form’s:

- hidden fields (`__VIEWSTATE`, `__EVENTVALIDATION`, antiforgery tokens, etc.),
- current input values and selected options,
- form action and method,
- page URL.

`PostBack.body(pageState:values:submit:eventTarget:)` merges current values, applies the
requested changes, adds `__EVENTTARGET` / `__EVENTARGUMENT` when needed, and form-url-encodes
the result. This supports the portal’s `.aspx` pages without hard-coding viewstate.

`AjaxDelta` parses the portal’s UpdatePanel pipe-delimited responses when present. It is
used by the parsers/tests where a page returns incremental updates.

### 3.4 Parsers

All parsers use `SwiftSoup` through the forgiving `DOM` wrappers. Portal pages are legacy
HTML; missing optional nodes return empty values or `nil` instead of crashing.

| Parser | Responsibility |
|---|---|
| `LoginParser` | Form fields, submit names, captcha image URL, validation messages |
| `ProfileParser` | Profile fields, balance, registration details and course table |
| `AttendanceParser` | Session/course controls, required percentage, course summary table |
| `ResultsParser` | Header-mapped semester/course columns (real credits and marks, legacy six-cell fallback), grade components, calculated CGPA |
| `FeesParser` | Receipt table, print field, receipt detail labels |
| `CaptchaFormParser` | Captcha page state, image URL, input/submit names, extra values |
| `PortalTableParser` | Meaningful generic tables for Awards / Courses for Exam |

Models are `Codable`, `Sendable`, and value-typed where possible. This keeps SwiftData
caching and test fixtures straightforward.

### 3.5 Captcha model

`CaptchaChallenge` contains only what is needed to display and submit one human challenge:

- the image bytes and MIME type,
- the page state and form action,
- the captcha field name and submit control,
- any module-specific extra values,
- a human-readable context label.

The challenge is never persisted. After a failed code, `AppModel.refreshCaptcha()` obtains
a fresh image and page state. The app never reuses a failed challenge.

## 4. App

### 4.1 `AppModel`

`AppModel` is a `@MainActor @Observable` class. It is intentionally the only place that
mutates session and module state. Responsibilities:

- choose `LivePortalClient`, or `MockPortalClient` in a Debug build,
- restore cookies / session at launch,
- drive native sign-in, web-cookie sign-in, and Debug demo mode,
- load dashboard, attendance, results, fees, registration,
- own the single global captcha sheet and its module context,
- normalize errors and detect session expiry,
- persist/load read-only snapshots.

Views receive it via `.environment(model)`. Each window gets its own `AppModel` (see
`RootView`), which gives independent tab/navigation state. Session cookies and the cache are
shared device state, but each window's in-memory snapshots and errors are independent.

### 4.2 Navigation and windows

- `PorticoApp` exposes a `WindowGroup`; `Info.plist` declares
  `UIApplicationSupportsMultipleScenes`.
- `RootView` owns an `AppModel` per scene and switches between:
  - `LaunchView` while restoring,
  - `LoginView` when signed out,
  - `MainView` when signed in.
- `MainView` uses `TabView` on compact horizontal size classes (iPhone) and
  `NavigationSplitView` on regular classes (iPad).
- The iPad sidebar selection is an optional binding; the detail column is a
  `NavigationStack` for the selected module.
- Multiple windows can be opened from the system; each has its own `AppModel` and navigation
  state. Cookie changes are persisted through the shared Keychain, so a session signed in
  in one window can be restored by another.

### 4.3 Screen ownership

| View | Owns | Delegates to |
|---|---|---|
| `HomeView` | quick-action sheet state | `AppModel.refreshHome`, cached snapshots |
| `AttendanceView` | session picker, detail navigation | `loadAttendance`, parser models |
| `ResultsView` | captcha entry launch | `beginResults`, `submitCaptcha` |
| `ServicesView` | search, web confirmation, destinations | `ServiceCatalog`, `PortalServiceSheet` |
| `FeesView` | receipt detail sheet | `loadFees`, `receiptDetail` |
| `RegistrationDetailView` | session display | `loadRegistration` |
| `AwardsView` / `CoursesForExamView` | semester/session selection | captcha module flow |
| `ProfileView` / `SettingsView` | confirmations, sign out, Debug demo choice | `AppModel` |
| `PortalServiceSheet` | WKWebView + cookie import | `PortalServiceSheet` + bridge |
| `WebSignInView` | official login web view | cookie import → `signInWithWebCookies` |

### 4.4 Captcha sheet flow

```text
Results / Awards / Courses screen
        │ beginCaptcha(module)
        ▼
AppModel requests page + captcha image
        │
        ▼
captchaSheetPresented = true
        │
        ▼
CaptchaEntryView (human reads image, types code)
        │ submitCaptcha(code)
        ▼
LivePortalClient POSTs WebForms + code
        │
        ├── success → parse snapshot → dismiss sheet
        └── captchaIncorrect → keep sheet, fetch fresh image
```

The image is displayed with `.interpolation(.none)` and no image processing. Debug demo
mode replaces it with an explicitly fictional “DEMO” placeholder; any non-empty code is
accepted without network access. Release builds always show the portal image and never
contain the demo placeholder.

### 4.5 Web fallback

`PortalWebView` is a `UIViewRepresentable` around `WKWebView`, configured with:

- the portal’s desktop Chrome user agent,
- desktop content mode,
- default website data store,
- cookie synchronization from `StoredCookie` before the first load,
- cookie readback on `didFinish` and navigation callbacks.

It does **not** inject JavaScript, call `evaluateJavaScript`, fill fields, or submit forms.
The only bridge writes are cookies.

`WebSignInView` uses this web view for the guaranteed login path. It watches navigation and
cookies, and only when the current URL is not a login/register/forgot page and an auth
cookie exists does it import the cookies and ask `AppModel` to validate the session.

`PortalServiceSheet` uses the same web view for an unmodelled official page. It imports
cookies if the web view obtains a valid auth session, and shows a banner if the portal asks
for sign-in again. Entry is gated by a native alert; destructive services get an additional
warning.

### 4.6 Cache

`SnapshotCache` is a small SwiftData store with a unique key, encoded payload, and
timestamp. It caches only:

- `StudentProfile`,
- `AttendanceOverview`,
- `ResultsSnapshot`,
- `FeeStatement`,
- `RegistrationSnapshot`.

It never stores cookies, credentials, captcha images, raw HTML, or write-form data. A
successful native or web sign-in clears the cache before the new dashboard loads, so a
shared device cannot show one student’s cached record to another. Sign-out also clears it.
The cache is best-effort: save/load failures are ignored and the live portal remains the
source of truth.

### 4.7 Demo mode (Debug only)

Demo mode is compiled only into Debug builds and is selected by:

- the “Explore with fictional demo data” button (Debug UI only),
- the persistent `portico.demoMode` user default,
- or the `-demo` launch argument (useful for screenshots and UI tests).

`DemoData` provides a fictional student, attendance, fees, registration, results, and
captcha placeholders. `MockPortalClient` and `DemoData` are wrapped in `#if DEBUG`; Release
compilation excludes them, the demo entry point becomes a no-op, and the release UI has no
demo button or banner. `-demo` is therefore ignored by the shipped app. The demo client is
entirely in-memory; no portal request is made. The UI labels demo content clearly. Leaving
demo restores the live session from the Keychain if one is still valid.

### 4.8 Concurrency

- `AppModel` is main-actor isolated. Async methods update observable state only on the main
  actor.
- `PortalSession` is an actor. `RequestGate` ensures only one portal request is in flight,
  even across reentrant awaits.
- Portal models are `Sendable`; parsers operate on local values.
- `PortalWebView.Coordinator` is main-actor isolated; cookie store callbacks are bridged
  with checked continuations.
- UI test classes are main-actor isolated.

### 4.9 Accessibility and design

- Only system fonts, system colors, and SF Symbols. Semantic `.secondary`,
  `.systemGroupedBackground`, `.tint`, etc. support dark mode and increased contrast.
- Dynamic Type is exercised with accessibility sizes; content scrolls rather than clipping.
- Icon-only controls carry labels; important images and warnings have accessibility
  labels/hints.
- Destructive actions use red roles and explicit confirmation. The app never hides a cancel
  path.
- The unofficial disclaimer appears on the login screen, settings, and profile footer.

## 5. Security and privacy decisions

1. **Never log secret material.** Errors expose only typed messages or safe diagnostic
   codes. No cookies, passwords, tokens, captcha text, or response bodies.
2. **Keychain only for secrets.** `SessionVault` stores cookies and optional remembered
   credentials. It uses `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly` for cookies and
   `kSecAttrAccessibleWhenUnlockedThisDeviceOnly` for credentials.
3. **No secret cache.** SwiftData holds read-only snapshots only. Raw authenticated HTML is
   kept outside the repository during discovery and is never committed.
4. **Human captcha.** There is no OCR or solving component. Demo placeholders are clearly
   not real.
5. **No silent writes.** Native flows do not submit write forms. Web forms require explicit
   confirmation. “Cancel Bus” is never clicked by the app; opening it has a specific extra
   warning because the portal provides no confirmation dialog.
6. **Host restriction.** Redirects are restricted to the portal host; portal errors are
   classified rather than followed into arbitrary locations.
7. **Safe demo separation.** Debug demo mode uses a separate client, never reads live
   cookies or cache into its screens, and is compiled out of Release entirely.

## 6. Failure handling

| Failure | User-visible behavior |
|---|---|
| No session at launch | Calm transition to `LoginView`; no error banner for a normal signed-out start |
| Expired session during a request | Clear in-memory session data, show “Session ended” once, return to sign-in |
| Wrong captcha | Keep captcha sheet open, explain, fetch a fresh image |
| Wrong credentials | Explain; fetch a fresh login captcha |
| Invisible reCAPTCHA rejection | Explain that the native request cannot complete browser verification; point to the official portal sign-in page |
| Portal busy / 5xx | Non-destructive message with a retry path |
| Parse change | “Could not read the … page. The portal may have changed.” with retry |
| Network failure | “Could not reach the portal. Check your connection.” |
| Web fallback login failure | Alert and keep the official page available; no silent retry |
| Cache failure | Ignore and continue with live data |

## 7. Testing strategy

- **PortalKit unit tests** use sanitized fixtures and cover login, profile, registration,
  attendance (including zero-class courses and projections), results/CGPA, fees, receipts,
  cookie expiration, postbacks, AJAX deltas, response classification, and demo data.
- **UI tests** launch the app with `-demo` to verify:
  - captcha sheet → results,
  - attendance list → course detail → profile,
  - services search → Awards,
  - Cancel Bus extra warning and cancel path,
  - web-form confirmation → portal sheet.
- A live fallback smoke test resets the Keychain and `WKWebsiteDataStore`, opens the
  official login page in `WKWebView`, and verifies the web view and cancel path. It
  requires network access.
- Screenshots are taken for iPhone light/dark, iPad sidebar, and accessibility Dynamic Type
  during validation.

## 8. Deliberate non-goals

- No native write-form submission, payments, or fee payment initiation.
- No background refresh, push notifications, or offline write queue.
- No analytics, tracking, advertising, or third-party crash SDK.
- No attempt to reverse-engineer or bypass reCAPTCHA v3.
- No claim that Portico is an official record.
