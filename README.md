# Portico

**Portico** is a native client for the IUST student portal at
`https://studentservice.iust.ac.in/`. The iPhone and iPad app is built with SwiftUI; the
Android app in [`android/`](android/README.md) is built with Kotlin and Jetpack Compose.
Both are independent, unofficial clients. They are not affiliated with, endorsed by, or
operated by the Islamic University of Science and Technology. The official portal remains
the source of truth for every record, fee, notice, and submission.

The apps use the portal only as a backend. Every student service is rendered natively:
read-only pages become SwiftUI or Compose screens, and the portal's own forms are filled
and submitted inside the app. A `WKWebView` or Android `WebView` fallback stays available
for sign-in and for the two destructive services Portico never submits.

## Highlights

- **Native, not a wrapped website.** SwiftUI throughout, with `@Observable`, structured
  concurrency, SwiftData, Keychain, and one small dependency (`SwiftSoup`).
- **iPhone and iPad.** Five tabs on iPhone; an adaptive sidebar on iPad and support for
  multiple windows, each with its own app model.
- **Android too.** A Kotlin/Jetpack Compose client in `android/` is feature-for-feature
  with iOS: every service native, day-by-day attendance, confirmed form submission,
  the same captcha rules, and the same stageshow design language.
- **Real portal data.** Native sign-in challenge, monthly and day-by-day attendance,
  results, fees, receipts, registration details, and service discovery.
- **Every service is native.** The app reads the portal's own navigation menu, so it shows
  the real services the university offers, each rendered natively: values, grids, options,
  and forms.
- **Captcha stays human.** Portico displays the portal image untouched. It never reads,
  solves, bypasses, replays, or outsources a captcha. Results, Awards, and Courses for Exam
  require a fresh portal code.
- **Calm session handling.** Cookies are restored from the Keychain at launch. An expired
  session returns to sign-in without retrying a submission or showing a scary failure.
- **Gentle on the portal.** Requests are paced at least 1.2 s apart and capped at 24 a
  minute. The portal blocks clients that read too fast; Portico recognises that block,
  waits it out, and keeps what it already read instead of hammering or failing the screen.
- **Read-only cache.** Profile, attendance, results, fees, and registration snapshots are
  cached in SwiftData for quick relaunches. Passwords, cookies, captcha images, and raw
  HTML are never written to that cache.
- **Demo mode in Debug only (iOS).** Fictional data for exploring the interface without
  touching the portal. Demo code and demo entry points are compiled out of the Release IPA;
  the shipped app can only use a real portal session. Android has no demo mode; its Compose
  UI tests use fictional fixtures in `androidTest` only, never in the app APK.
- **Accessibility-minded.** System fonts and semantic colors, Dynamic Type, dark mode,
  VoiceOver labels/hints, and native controls throughout.
- **Safety rails for forms.** Every submission asks for confirmation first and shows the
  values that will be sent. Passwords are never echoed back. Cancel Bus and Cancel Hostel
  keep the official page and their extra warning; Portico never submits them.

## Screens

Both clients cover the same areas. The table describes the iOS app; Android mirrors it with
Material 3 components.

| Area | What it does |
|---|---|
| Home | Greeting, profile summary, attendance/CGPA/dues at a glance, quick actions |
| Attendance | Session switcher, per-course monthly attendance, the portal's day-by-day grid for one course and month, overall attendance, and a “can miss / must attend” projection |
| Results | Captcha-gated semester results, course breakdown, published SGPA, and a clearly labelled calculated CGPA |
| Services | Every portal service, grouped and native: instructions, documents, filters, grids, and the portal's own forms — including forms that ask for an image code — submitted only after a confirmation |
| Fees | Balance, receipt list, and receipt detail via the portal print postback |
| Registration | Registered courses for the selected session |
| Awards / Courses for Exam | Captcha-gated generic portal tables, with the official page as fallback |
| Profile | Student details, contact links, settings, Debug-only demo mode, and sign-out |
| Settings | Privacy, cache, safety notes, captcha policy, and version |

## iOS requirements

- macOS with Xcode 16 or later. This checkout was last validated with **Xcode 27.2**.
- Swift 6 toolchain (bundled with current Xcode).
- iOS 17.0 or later deployment target.
- [XcodeGen](https://github.com/yonaskolb/XcodeGen), e.g. `brew install xcodegen`.
- A simulator runtime (validated on iPhone 17 Pro / iOS 26.5 and iPad Pro 11-inch M5).
- Network access to the official portal for live sign-in and the web fallback.

## iOS quick start

```sh
git clone https://github.com/0xSalik/portico.git
cd iustapp
make generate
make build
make run
```

To explore without a portal account in a **Debug build**:

```sh
make run-demo
```

Or launch the Debug app with the `-demo` argument. Demo mode is also available from the
sign-in screen; it uses fictional student data only. Release builds ignore the demo launch
argument and do not contain the demo UI or demo data.

The generated `Portico.xcodeproj` is intentionally gitignored. `project.yml` is the source
of truth for targets and build settings.

## Install the release IPA

A prebuilt unsigned IPA is available from
[GitHub Releases](https://github.com/0xSalik/portico/releases/latest). It must be signed
with your own Apple ID by Sideloadly, AltStore, or Xcode before iOS will install it. See
[`docs/INSTALL.md`](docs/INSTALL.md) for step-by-step iPhone/iPad instructions, Developer
Mode, certificate trust, and the 7-day free-account refresh cycle.

To build the same unsigned artifact yourself:

```sh
make release-ipa
# → dist/Portico-1.0.0.ipa
```

The command builds `Release` for `generic/platform=iOS` with code signing disabled and
packages `Payload/Portico.app` without committing the binary. The IPA is deliberately
unsigned; signing happens on your Mac/PC with your Apple ID through the installation tool.

## Android

The Android client lives in [`android/`](android/README.md). It requires JDK 17 or newer
and Android SDK platform 37 with build-tools 36; `minSdk` is 26. This checkout was built
and tested on an API 37 emulator.

### Install the Android beta

A signed, installable beta APK is available from the
[`beta-0.0.2-android` prerelease](https://github.com/0xSalik/portico/releases/tag/beta-0.0.2-android)
and is also attached to the [1.0.0 release](https://github.com/0xSalik/portico/releases/tag/v1.0.0).

1. Download `Portico-0.0.2-beta-android.apk` from the release assets.
2. If an older Portico build is already installed, uninstall it first. The beta uses a
   new signing key, so Android will reject an in-place update.
3. Allow installs from the browser or file manager if Android asks, open the APK, and tap
   **Install**. If Play Protect warns about an app from outside the Play Store, choose
   **Install anyway** only after verifying the download came from this repository.
4. Verify the SHA-256 and signing certificate against the values on the release page.

If the repository is private, sign in to GitHub with an account that has access before
downloading. Android 8.0 (API 26) or newer is required. For `adb` instructions, the
checksum, and architecture/privacy notes, see [`android/README.md`](android/README.md).

```sh
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.salikkhan.portico/.MainActivity
```

Compose UI tests use fictional data from `androidTest` only, never from the app APK:

```sh
cd android
./gradlew connectedDebugAndroidTest
```

`assembleRelease` produces an unsigned APK under `app/build/outputs/apk/release/`. The
published beta APK is signed with a dedicated release key for sideloading; it is not Play
Store-signed. Android has no demo mode, and the release APK contains no preview or test
fixtures. See [`android/README.md`](android/README.md) for architecture, privacy, and
verification details.

## iOS make targets

| Command | Purpose |
|---|---|
| `make generate` | Regenerate `Portico.xcodeproj` from `project.yml` |
| `make build` | Build for the simulator (`SIMULATOR`, `SIMULATOR_OS` overridable) |
| `make test` | Run PortalKit tests and the UI test suite |
| `make test-portalkit` | Run only the parser/session tests; no portal network needed |
| `make run` | Build, boot the simulator, install, and launch |
| `make run-demo` | Same as `run`, but launches a Debug build with `-demo` |
| `make release-ipa` | Build the Release app and package `dist/Portico-1.0.0.ipa` |
| `make clean` | Remove Xcode and SwiftPM build products |
| `make distclean` | Also remove the generated Xcode project and SwiftPM build |

Examples:

```sh
make run SIMULATOR="iPad Pro 11-inch (M5)" SIMULATOR_OS="26.5"
make test SIMULATOR="iPhone 17 Pro" SIMULATOR_OS="26.5"
```

`make test` includes a live web-fallback smoke test, so it needs network access. Use
`make test-portalkit` for an offline check. Test results and current limitations are in
[`docs/STATUS.md`](docs/STATUS.md).

## iOS signing and storage

The following details describe the iOS client. Android implements the same portal flows with
Android Keystore, private preferences, and a WebView cookie bridge; see
[`android/README.md`](android/README.md).

### Native sign-in

The native form forwards the registration number, password, and the human-entered portal
code to the official `Account/Login` form. The portal’s image captcha is displayed
unmodified. Captchas are single-use; a failed attempt deliberately requests a fresh image.
The POST includes browser-like `Origin` and `Referer` headers, and the image request uses
the login page as its referrer, matching a normal browser flow.

The portal also embeds an invisible Google reCAPTCHA v3 script and a `g-recaptcha-response`
field. Portico detects the field and exposes `hasBrowserVerification`, but it cannot
generate a valid browser token for a native URLSession request. Whether the server enforces
that token is still unconfirmed; a rejection with no other message is reported as a browser
verification problem rather than blaming the image code. If native sign-in is rejected,
use the web fallback. This is why Portico ships both.

Captcha entry uses a custom ASCII keypad (`CaptchaCodeField`). It avoids device keyboard
language switching, autocorrection, repeated input, backspace surprises, and simulator
hardware-keyboard shortcuts such as `4`. Paste and a physical keyboard still work, and the
entered code is never stored.

### Web fallback

“Use the portal sign-in page” opens the official login page in `WKWebView`. The human
signs in there; Portico only imports the resulting portal cookies after the portal sets an
authentication cookie. Password entry stays inside the real portal page. The fallback uses
a desktop-class user agent because the portal’s front end rejects unknown/mobile agents
with a 403.

### Session and password storage

- Portal cookies are stored in the Keychain and restored once on launch.
- “Remember me on this device” stores the registration number and password in the
  Keychain, not in files, logs, or fixtures. Leaving it off removes any previously saved
  credentials.
- Signing out wipes the portal session, saved credentials, cached snapshots, and the
  fallback browser’s `WKWebsiteDataStore` cookies. The portal’s real logout postback is
  attempted first when available.
- Debug demo mode never contacts the portal and never writes demo data to the cache. It is
  not present in Release builds.

## Safety and privacy

Portico is deliberately conservative about actions that can change a student’s account or
services:

- Every submission asks for confirmation first. The alert lists the values that will be
  sent, and a password is never echoed back.
- Destructive services (routes containing “cancel”) use a destructive button and an extra
  warning. **The app never clicks or submits “Cancel Bus” or “Cancel Hostel”.** Those
  portal pages have no portal-side confirmation dialog, so opening them is treated as
  especially sensitive.
- A form that needs a file upload is not submitted by the app; it points at the official
  page instead.
- No JavaScript is injected to fill or submit forms. The iOS and Android fallback browsers
  only import cookies.
- Captchas are always typed by a human. Do not automate, OCR, share, or replay them.
- The portal is the source of truth. If a reading in Portico looks wrong, verify it on the
  portal before acting.

Do not commit real cookies, credentials, captcha images, authenticated HTML, or personal
data. `synthetic test HTML` contains sanitized fake markup only; the raw authenticated pages used
during discovery live outside the repository and must never be committed.

## Project layout

```
App/                         SwiftUI app
  AppModel.swift             Main-actor state, session lifecycle, module flows
  Views/                     Login, tabs/sidebar, dashboard, modules, captcha, native
                             service pages, web fallback
  Support/                   WKWebView bridge, SwiftData cache, safe collection helpers
  Assets.xcassets/           Accent color and app icon
android/                     Kotlin/Jetpack Compose app
  app/src/main/              Native screens, parsers, session, encrypted storage, WebView
  app/src/test/              Parser and session unit tests
  app/src/androidTest/       Compose UI tests with fictional fixtures (not packaged)
PortalKit/                   Local Swift package
  Sources/PortalKit/
    Models/                  Codable/Sendable domain models
    Session/                 Cookie jar, keychain vault, serialized PortalSession
    Parsing/                 SwiftSoup parsers for portal HTML
    WebForms/                PageState, postback encoding, AJAX deltas, captcha forms
    Services/                Live client, Debug-only mock/demo clients, service catalog
  Tests/PortalKitTests/      Parser, calculator, cookie, and demo tests
UITests/                     XCUITest flows against demo + live fallback
synthetic test HTML/               Sanitized HTML fixtures
docs/                        Portal map, architecture, status, install guide, open questions
project.yml                  XcodeGen source of truth
Makefile                     generate / build / test / run / release-ipa
```

## Architecture in one minute

`AppModel` is the main-actor coordinator. It owns the current phase (`starting`,
`signedOut`, `signedIn`), the active `PortalClient`, module snapshots, and all user-visible
error state. Views read it through the SwiftUI environment and call async methods.

`PortalKit` owns the portal boundary:

- `PortalSession` is an actor with a serialized request gate, an in-memory `CookieJar`,
  Keychain persistence, redirect handling, retries, and session classification.
- `PageState` captures hidden fields, form values, action, and method; `PostBack` encodes
  WebForms postbacks; parsers extract profile, registration, attendance, results, fees,
  receipts, captcha forms, the portal's navigation menu, and any page's controls.
- `PortalPageParser` turns a portal page into a native model: labelled values, grids,
  selects, checkboxes, text fields, and the page's own buttons. `LivePortalClient` can
  post that page back exactly as a browser would, so a form can be filled and submitted
  inside the app.
- `PortalMenuParser` reads the portal's own navigation menu, so the app shows the real
  services the university offers, with the real links (including their query strings).
- `LivePortalClient` implements the portal flows. `MockPortalClient` and `DemoData` power
  offline demo mode in Debug builds only; both are excluded from Release compilation, as
  is the demo entry point in `AppModel`.

The fallback browser is never the primary interface. It is a deliberate escape hatch for
sign-in and for the destructive services Portico never submits, and it shares cookies with
the native session only through the Keychain-backed bridge. The Android client mirrors
this design with `AppModel`, `LivePortalClient`, `PortalSession`, the same parser
boundaries, an Android Keystore vault, and a WebView cookie bridge.

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the fuller version and
[`docs/portal-map.md`](docs/portal-map.md) for endpoints and selectors.

## Portal notes

- The portal is ASP.NET WebForms behind MVC-style routes. Most state changes are
  `__doPostBack` postbacks with `__VIEWSTATE`, `__EVENTVALIDATION`, and event validation.
- A desktop Chrome user agent is required by the IIS front end.
- The image captcha endpoint is `/capcha.aspx` → `/capcha?t=...`. Captcha images are
  fetched fresh and never cached in the app.
- The portal publishes SGPA, not CGPA. Portico calculates a credit-weighted CGPA from the
  published course grades and labels it “Calculated CGPA”. Treat it as a convenience, not
  an official record.
- Live Results tables place Course Id in its own column. The parser maps columns by header
  name and falls back to the older six-cell layout, so credits, marks, and the calculated
  CGPA stay correct. The authenticated Results page has been parsed as 4 semesters,
  35 courses, and 81 total credits without exposing the page outside the local machine.
- Sign-out and the UI-test reset clear the fallback browser’s persistent website data; a
  signed-in `WKWebView` session cannot survive after the app session is wiped.
- “Daily Attendance” currently returns the portal’s `Server Busy` error page. Monthly
  attendance works and remains the supported view.

## Known limitations

- Native password sign-in has not been verified against a real account because the
  reCAPTCHA v3 enforcement question is unresolved. The web fallback is the guaranteed
  path. Do not enter your password or captcha into a chat, issue, or log when testing.
- Live Awards and Courses for Exam captcha flows are implemented but not fully verified;
  one live challenge request returned an HTTP 301. Both screens can open the official page.
- Day-by-day attendance is unavailable while the portal returns `Server Busy`.
- There is no push notification integration, offline write queue, payment initiation, or
  native write-form submission by design.
- The release IPA is **unsigned**. iOS requires it to be signed with your Apple ID by
  Sideloadly, AltStore, or Xcode. A free Apple ID installation expires after 7 days and
  must be refreshed. The bundle identifier is `com.salikkhan.portico`; change it in
  `project.yml` if it conflicts with another app on your account.
- The Release IPA contains no demo mode: demo UI, demo data, and the `-demo` launch path
  are compiled out. Use a Debug build if you want the offline demo.
- **Android native sign-in and live captcha modules are unverified.** The Android app has
  the same reCAPTCHA and human-captcha constraints as iOS. Live native login, Awards, and
  Courses for Exam still need a fresh human-entered portal code.
- The Gradle Android release output is **unsigned**. The GitHub beta APK is signed with a
  dedicated release key for sideloading, but it is not Play Store-signed or distributed as
  a store build. The signing key is kept outside the repository.
- Android has no demo mode. Compose UI tests use fictional `androidTest` fixtures only; the
  release APK contains no preview data, test harness, or test screens.

## Documentation

- [`android/README.md`](android/README.md) — Android architecture, build, privacy, and tests
- [`docs/STATUS.md`](docs/STATUS.md) — validation evidence, live probe results, blockers
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — layers, flows, security, concurrency
- [`docs/portal-map.md`](docs/portal-map.md) — observed routes, selectors, and behaviors
- [`docs/OPEN_QUESTIONS.md`](docs/OPEN_QUESTIONS.md) — unresolved portal questions

## Disclaimer

Portico is an unofficial student project. It is not affiliated with or endorsed by the
Islamic University of Science and Technology. Use it at your own risk. Always verify
attendance, results, fees, registrations, and service changes on the official portal.
