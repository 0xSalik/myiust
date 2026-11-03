# Portico Status

Last updated: **2026-11-03**
Target: IUST student portal, `https://studentservice.iust.ac.in/`
Deployment target: iOS 17.0
Toolchain used for validation: Xcode 27.2, Swift 6

## Phase summary

| Phase | State | What is in place |
|---|---|---|
| 0 — Discovery | Complete | Stack, UA gate, login/captcha mechanics, cookies, authenticated service map, module selectors, sanitized fixtures |
| 1 — PortalKit | Complete | Models, serialized cookie session, Keychain vault, WebForms postbacks, parsers, live/mock/demo clients, unit tests |
| 2 — Native app | Complete | SwiftUI iPhone tabs, iPad sidebar + multi-window models, login, web fallback, Home, Attendance, Results, Services, Awards, Courses for Exam, Fees, Registration, Profile, Settings, captcha sheet, cache, demo mode |
| 3 — Validation & docs | Complete | Simulator validation, dark mode/Dynamic Type/iPad checks, UI tests, README/Makefile, docs |
| 4 — Portico release | Complete | Results credit/CGPA fix, ASCII captcha keypad, reCAPTCHA fallback classification, debug-only demo, unsigned Release IPA |

Phase 1 was committed as `b6c7db9` (“Phase 1: portal discovery, models, parsers, and
tests”). Phase 2 was committed as `b0ce61c` (“Phase 2: native SwiftUI app shell, session,
demo, and portal flows”). Phase 3 (validation, README/Makefile, and documentation) was
committed as `103f02a`. The post-validation fixes and Portico release packaging are in the
latest commits.

## Verified evidence

### Builds

- `xcodegen generate` succeeds from `project.yml`.
- `xcodebuild` succeeds for the iPhone 17 Pro / iOS 26.5 simulator.
- The app installs and launches on the iPhone 17 Pro simulator.
- The app installs and launches on the iPad Pro 11-inch (M5) simulator with the adaptive
  sidebar.
- A dark-mode iPhone launch and an accessibility-extra-large Dynamic Type launch were
  inspected; content scrolls and system colors/fonts adapt.

### Automated tests

| Suite | Result |
|---|---|---|
| PortalKit `swift test` | 14 tests, 0 failures |
| Portico UI tests | 6 tests, 0 failures: demo results captcha, attendance + profile, services/Awards, Cancel Bus warning, web-form confirmation + sheet, live portal web fallback |
| Debug builds | iPhone 17 Pro / iOS 26.5 and iPad Pro 11-inch (M5) / iOS 26.5 succeed |
| Release build | `generic/platform=iOS` Release build succeeds with code signing disabled; packaged as `dist/Portico-1.0.0.ipa` |
| Demo exclusion | Release binary contains no demo entry-point text, demo student data, `DemoData`, or `MockPortalClient` symbols |

The PortalKit tests cover login parsing and failure classification, profile/registration,
attendance (including the zero-class-course row and projections), results/CGPA with live-
shaped seven-column course rows, fees/receipts, cookie expiration, postbacks, AJAX deltas,
response classification, and demo data (Debug only).

The UI test suite uses `-demo` for deterministic screens except for the final web-fallback
smoke test, which uses `-reset` to clear the Keychain and `WKWebsiteDataStore`, then loads
the real official login page.

### Live probe results

Read-only live probes were performed against the portal with a human-provided authenticated
session. No write action was submitted. Verified:

- Login page GET, login form fields, and a live image captcha.
- Captcha endpoint `/capcha.aspx` → `/capcha?t=...` returning JPEG bytes.
- Anonymous session cookies (`ASP.NET_SessionId`, `__AntiXsrfToken`,
  `__RequestVerificationToken`).
- Auth cookies observed after a human sign-in: `.ASPXAUTH` and
  `.AspNet.ApplicationCookie` (plus infrastructure cookies). Cookie values are not recorded
  here or in the repository.
- Session restore via `/Services/AccountDetails`.
- Profile/account details, registration details, monthly attendance, fee balance,
  fee receipts, receipt print postback, and the Results captcha challenge.
- Attendance course switching and per-course summary parsing, including courses with no
  recorded classes.
- Web fallback: official login page loads in `WKWebView` after using the required desktop
  Chrome user agent. The same page previously returned HTTP 403 with the default WKWebView
  user agent. A live captcha is visible in the fallback screenshot.
- Authenticated Results parsing: 4 semesters, 35 courses, and 81 total credits. Live course
  rows use seven cells (including a separate Course Id); header-based mapping now yields
  non-zero credits, marks, and a calculated CGPA. The legacy six-cell shape remains tested.
- The login page embeds `g-recaptcha-response` and Google reCAPTCHA v3. The native POST
  now sends browser-like `Origin`/`Referer` headers and detects the field; a rejection
  without an explicit portal message is classified as browser verification, not an image
  code failure.
- Captcha entry was moved to a custom ASCII keypad/shift/backspace field. It does not rely
  on the active device keyboard language, autocorrection, repeated text entry, or simulator
  hardware shortcuts; paste and physical input remain supported.

## Known limitations and open risks

1. **Native password sign-in is unverified.** The portal embeds invisible Google reCAPTCHA
   v3 on the login page. It is unknown whether the server enforces `g-recaptcha-response`
   in addition to the image captcha. The app implements native sign-in and always offers
   the official web fallback.
2. **Awards / Courses for Exam live captcha flow is unverified.** The native challenge flow
   is implemented; one live Awards challenge request returned `http(301)`. Both screens
   offer the official page as fallback.
3. **Daily Attendance is unavailable.** The portal’s “Daily Attendance” link returns
   `/ErrorPage?type=error` with “Server Busy”. Monthly attendance is the supported view.
4. **No screenshot of the native simulator window.** The simulator was launched through
   `simctl` and `DeviceHub`; screenshots were captured with `simctl`, which is sufficient for
   visual validation but does not prove a user-visible window on this machine.
5. **The Release IPA is unsigned.** It must be signed with the user’s Apple ID through
   Sideloadly, AltStore, SideStore, or Xcode. A free account expires after 7 days. The
   bundle identifier is `com.salikkhan.portico`; see [`INSTALL.md`](INSTALL.md).
6. **Portal changes can break parsers.** The app surfaces a calm parse error and suggests
   the official page rather than silently guessing.
7. **Native login still needs one live human test.** The user should install the IPA and
   try a fresh captcha on their own account. If the browser-verification message appears,
   use the official portal sign-in page; never share the captcha or credentials.

## Safety status

- No write form has been submitted by the app or during validation.
- “Cancel Bus” was never clicked or submitted. A UI test verifies the extra warning and the
  cancel path only.
- Captchas were only displayed and, in Debug demo mode, replaced by a clearly labelled
  fictional placeholder. No OCR, bypass, replay, or outsourcing exists.
- Release compilation excludes `DemoData`, `MockPortalClient`, the demo entry point, and
  debug-only demo UI. The shipped IPA cannot enter demo mode; `-demo` is ignored.
- No real credentials, cookies, captcha images, authenticated HTML, or personal data are
  committed. Raw authenticated pages remain outside the repository.

## Useful commands

```sh
make generate       # regenerate Portico.xcodeproj
make build          # build for the selected simulator
make test           # PortalKit + UI tests (UI fallback test needs network)
make test-portalkit # offline parser/session tests
make run            # install and launch the app
make run-demo       # launch a Debug build with fictional demo data
make release-ipa    # build and package dist/Portico-1.0.0.ipa (unsigned)
```

Overrides:

```sh
make test SIMULATOR="iPhone 17 Pro" SIMULATOR_OS="26.5"
make run SIMULATOR="iPad Pro 11-inch (M5)" SIMULATOR_OS="26.5"
```

## Next steps (optional)

1. Have the user perform one live native sign-in with their own account and captcha to
   determine reCAPTCHA enforcement. If it fails, keep the web fallback primary and record
   the exact failure message.
2. Re-test Awards and Courses for Exam with a fresh live session; resolve the 301 before
   the challenge page.
3. Consider a more detailed portal-form review screen if native write flows are ever added.
   The current app deliberately has none.
4. Add screenshots to the README if a stable screenshot hosting location is chosen.
