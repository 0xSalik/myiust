# Campus

**Campus** is a native SwiftUI iPhone and iPad client for the IUST student portal at
`https://studentservice.iust.ac.in/`. It is an independent, unofficial client. It is not
affiliated with, endorsed by, or operated by the Islamic University of Science and
Technology. The official portal remains the source of truth for every record, fee,
notice, and submission.

The app uses the portal only as a backend. Native screens cover the read-only parts of
the portal; a `WKWebView` fallback opens the real portal page for sign-in and for forms
that Campus does not model natively.

## Highlights

- **Native, not a wrapped website.** SwiftUI throughout, with `@Observable`, structured
  concurrency, SwiftData, Keychain, and one small dependency (`SwiftSoup`).
- **iPhone and iPad.** Five tabs on iPhone; an adaptive sidebar on iPad and support for
  multiple windows, each with its own app model.
- **Real portal data.** Native sign-in challenge, monthly attendance, results, fees,
  receipts, registration details, and service discovery.
- **Captcha stays human.** Campus displays the portal image untouched. It never reads,
  solves, bypasses, replays, or outsources a captcha. Results, Awards, and Courses for Exam
  require a fresh portal code.
- **Calm session handling.** Cookies are restored from the Keychain at launch. An expired
  session returns to sign-in without retrying a submission or showing a scary failure.
- **Read-only cache.** Profile, attendance, results, fees, and registration snapshots are
  cached in SwiftData for quick relaunches. Passwords, cookies, captcha images, and raw
  HTML are never written to that cache.
- **Demo mode.** Fictional data for exploring the interface without touching the portal.
  The demo captcha is clearly labelled as a placeholder and is not a real challenge.
- **Accessibility-minded.** System fonts and semantic colors, Dynamic Type, dark mode,
  VoiceOver labels/hints, and native controls throughout.
- **Safety rails for forms.** Every write-form link opens only after a native confirmation
  alert. Destructive services get an extra warning. Campus never fills or submits a form
  in the web view.

## Screens

| Area | What it does |
|---|---|
| Home | Greeting, profile summary, attendance/CGPA/dues at a glance, quick actions |
| Attendance | Session switcher, per-course monthly attendance, overall attendance, and a “can miss / must attend” projection |
| Results | Captcha-gated semester results, course breakdown, published SGPA, and a clearly labelled calculated CGPA |
| Services | Grouped catalog of portal services with native destinations where available and confirmed web fallback elsewhere |
| Fees | Balance, receipt list, and receipt detail via the portal print postback |
| Registration | Registered courses for the selected session |
| Awards / Courses for Exam | Captcha-gated generic portal tables, with the official page as fallback |
| Profile | Student details, contact links, settings, demo mode, and sign-out |
| Settings | Privacy, cache, safety notes, captcha policy, and version |

## Requirements

- macOS with Xcode 16 or later. This checkout was last validated with **Xcode 27.2**.
- Swift 6 toolchain (bundled with current Xcode).
- iOS 17.0 or later deployment target.
- [XcodeGen](https://github.com/yonaskolb/XcodeGen), e.g. `brew install xcodegen`.
- A simulator runtime (validated on iPhone 17 Pro / iOS 26.5 and iPad Pro 11-inch M5).
- Network access to the official portal for live sign-in and the web fallback.

## Quick start

```sh
git clone https://github.com/0xSalik/portico.git
cd iustapp
make generate
make build
make run
```

To explore without a portal account:

```sh
make run-demo
```

Or launch the installed app with the `-demo` argument. Demo mode is also available from
the sign-in screen; it uses fictional student data only.

The generated `Campus.xcodeproj` is intentionally gitignored. `project.yml` is the source
of truth for targets and build settings.

## Make targets

| Command | Purpose |
|---|---|
| `make generate` | Regenerate `Campus.xcodeproj` from `project.yml` |
| `make build` | Build for the simulator (`SIMULATOR`, `SIMULATOR_OS` overridable) |
| `make test` | Run PortalKit tests and the UI test suite |
| `make test-portalkit` | Run only the parser/session tests; no portal network needed |
| `make run` | Build, boot the simulator, install, and launch |
| `make run-demo` | Same as `run`, but launches with `-demo` |
| `make clean` | Remove Xcode and SwiftPM build products |
| `make distclean` | Also remove the generated Xcode project and SwiftPM build |

Examples:

```sh
make run SIMULATOR="iPad Pro 11-inch (M5)" SIMULATOR_OS="latest"
make test SIMULATOR="iPhone 17 Pro" SIMULATOR_OS="26.5"
```

`make test` includes a live web-fallback smoke test, so it needs network access. Use
`make test-portalkit` for an offline check. Test results and current limitations are in
[`docs/STATUS.md`](docs/STATUS.md).

## Signing in

### Native sign-in

The native form forwards the registration number, password, and the human-entered portal
code to the official `Account/Login` form. The portal’s image captcha is displayed
unmodified. Captchas are single-use; a failed attempt deliberately requests a fresh image.

The portal also embeds an invisible Google reCAPTCHA v3 script. It is unknown whether the
server enforces its token. If native sign-in is rejected because of that extra challenge,
use the web fallback. This is why Campus ships both.

### Web fallback

“Use the portal sign-in page” opens the official login page in `WKWebView`. The human
signs in there; Campus only imports the resulting portal cookies after the portal sets an
authentication cookie. Password entry stays inside the real portal page. The fallback uses
a desktop-class user agent because the portal’s front end rejects unknown/mobile agents
with a 403.

### Session and password storage

- Portal cookies are stored in the Keychain and restored once on launch.
- “Remember me on this device” stores the registration number and password in the
  Keychain, not in files, logs, or fixtures. Leaving it off removes any previously saved
  credentials.
- Signing out wipes the portal session, saved credentials, and cached snapshots. The
  portal’s real logout postback is attempted first when available.
- Demo mode never contacts the portal and never writes demo data to the cache.

## Safety and privacy

Campus is deliberately conservative about actions that can change a student’s account or
services:

- Native screens are read-only. The app does not submit write forms.
- Every web-form entry point first shows a native confirmation alert. The alert states
  that Campus will not fill or submit the official page.
- Destructive services (routes containing “cancel”) use a destructive button and an extra
  warning. **The app never clicks or submits “Cancel Bus”.** That portal page has no
  portal-side confirmation dialog, so opening it is treated as especially sensitive.
- No JavaScript is injected to fill or submit forms. `PortalWebView` only imports cookies.
- Captchas are always typed by a human. Do not automate, OCR, share, or replay them.
- The portal is the source of truth. If a reading in Campus looks wrong, verify it on the
  portal before acting.

Do not commit real cookies, credentials, captcha images, authenticated HTML, or personal
data. `synthetic test HTML` contains sanitized fake markup only; the raw authenticated pages used
during discovery live outside the repository and must never be committed.

## Project layout

```
App/                         SwiftUI app
  AppModel.swift             Main-actor state, session lifecycle, module flows
  Views/                     Login, tabs/sidebar, dashboard, modules, captcha, web fallback
  Support/                   WKWebView bridge, SwiftData cache, safe collection helpers
  Assets.xcassets/           Accent color and app icon
PortalKit/                   Local Swift package
  Sources/PortalKit/
    Models/                  Codable/Sendable domain models
    Session/                 Cookie jar, keychain vault, serialized PortalSession
    Parsing/                 SwiftSoup parsers for portal HTML
    WebForms/                PageState, postback encoding, AJAX deltas, captcha forms
    Services/                Live, mock, and demo clients + service catalog
  Tests/PortalKitTests/      Parser, calculator, cookie, and demo tests
UITests/                     XCUITest flows against demo + live fallback
synthetic test HTML/               Sanitized HTML fixtures
docs/                        Portal map, architecture, status, open questions
project.yml                  XcodeGen source of truth
Makefile                     generate / build / test / run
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
  receipts, and captcha forms.
- `LivePortalClient` implements the portal flows. `MockPortalClient` and `DemoData` power
  offline demo mode without duplicating view code.

The fallback browser is never the primary interface. It is a deliberate escape hatch for
sign-in and unmodelled forms, and it shares cookies with the native session only through
the Keychain-backed bridge.

See [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) for the fuller version and
[`docs/portal-map.md`](docs/portal-map.md) for endpoints and selectors.

## Portal notes

- The portal is ASP.NET WebForms behind MVC-style routes. Most state changes are
  `__doPostBack` postbacks with `__VIEWSTATE`, `__EVENTVALIDATION`, and event validation.
- A desktop Chrome user agent is required by the IIS front end.
- The image captcha endpoint is `/capcha.aspx` → `/capcha?t=...`. Captcha images are
  fetched fresh and never cached in the app.
- The portal publishes SGPA, not CGPA. Campus calculates a credit-weighted CGPA from the
  published course grades and labels it “Calculated CGPA”. Treat it as a convenience, not
  an official record.
- “Daily Attendance” currently returns the portal’s `Server Busy` error page. Monthly
  attendance works and remains the supported view.

## Known limitations

- Native password sign-in has not been verified against a real account because the
  reCAPTCHA v3 enforcement question is unresolved. The web fallback is the guaranteed
  path.
- Live Awards and Courses for Exam captcha flows are implemented but not fully verified;
  one live challenge request returned an HTTP 301. Both screens can open the official page.
- Day-by-day attendance is unavailable while the portal returns `Server Busy`.
- There is no push notification integration, offline write queue, payment initiation, or
  native write-form submission by design.
- The project uses the placeholder bundle identifier `com.example.campus`. Change
  `PRODUCT_BUNDLE_IDENTIFIER` in `project.yml` before shipping.

## Documentation

- [`docs/STATUS.md`](docs/STATUS.md) — validation evidence, live probe results, blockers
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — layers, flows, security, concurrency
- [`docs/portal-map.md`](docs/portal-map.md) — observed routes, selectors, and behaviors
- [`docs/OPEN_QUESTIONS.md`](docs/OPEN_QUESTIONS.md) — unresolved portal questions

## Disclaimer

Campus is an unofficial student project. It is not affiliated with or endorsed by the
Islamic University of Science and Technology. Use it at your own risk. Always verify
attendance, results, fees, registrations, and service changes on the official portal.
