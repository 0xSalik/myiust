# Portico Status

Last updated: **2026-11-23**
Target: IUST student portal, `https://studentservice.iust.ac.in/`
Deployment targets: iOS 17.0; Android minSdk 26, targetSdk 37
Toolchains used for validation: Xcode 27.2 / Swift 6; Android Gradle Plugin 9.3.3,
Gradle 9.8.2, Kotlin 2.2.10, JDK 25, Compose BOM 2026.09.00

## Phase summary

| Phase | State | What is in place |
|---|---|---|
| 0 — Discovery | Complete | Stack, UA gate, login/captcha mechanics, cookies, authenticated service map, module selectors, sanitized fixtures |
| 1 — PortalKit | Complete | Models, serialized cookie session, Keychain vault, WebForms postbacks, parsers, live/mock/demo clients, unit tests |
| 2 — Native app | Complete | SwiftUI iPhone tabs, iPad sidebar + multi-window models, login, web fallback, Home, Attendance (monthly + daily), Results, Services (every service native), Awards, Courses for Exam, Fees, Registration, Profile, Settings, captcha sheet, cache, demo mode |
| 3 — Validation & docs | Complete | Simulator validation, dark mode/Dynamic Type/iPad checks, UI tests, README/Makefile, docs |
| 4 — Portico release | Complete | Results credit/CGPA fix, ASCII captcha keypad, reCAPTCHA fallback classification, debug-only demo, unsigned Release IPA |
| 5 — Android client | Implemented; live-gated | Kotlin/Jetpack Compose port of models, parsers, session, encrypted storage, native screens, WebView fallback, adaptive icon, unit and Compose UI tests |
| 6 — Full native coverage (both platforms) | Implemented; live-gated | Generic native page engine, portal menu discovery, confirmed in-app form submission, day-by-day attendance, stageshow design system on Android |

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
- Android `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, and
  `:app:assembleRelease` succeed.
- Android Compose UI tests run through `:app:connectedDebugAndroidTest` on the
  `Medium_Phone_API_37.0` emulator.
- The Android debug APK installs and launches on that emulator; the live login screen loads
  a portal captcha. The official login page also renders in the WebView fallback.
- Android UI-test screenshots were captured with fictional `androidTest` fixtures and
  inspected for Home, Attendance, Results, Services, Awards, Courses for Exam, Registration,
  Profile, Settings, and Fees.
- The Android release APK was scanned for preview/test markers. It contains no
  `Preview Student`, `PREVIEW-`, `preview-screens`, `PorticoUiTest`, or `PreviewFixtures`
  strings.
- The unsigned release APK was signed with a dedicated release key, verified with
  `apksigner`, downloaded back from the GitHub release asset, and installed and launched
  on the API 37 emulator as version 0.0.2 (versionCode 2).
- The iOS app now renders every portal service natively. `PortalPageParser` reads a page's
  values, grids, and controls; `PortalMenuParser` reads the portal's own navigation menu
  so the app uses the portal's real service links.
- Day-by-day attendance was implemented against the portal's real markup: the monthly
  page is re-posted with exactly one month filter checked, and the daily link from that
  response is followed and parsed (`table#cphMain_grdList`, with `SNo`, `RollNo`, one
  column per date, and `Total`).
- The new attendance and service screens were inspected on the iPhone 17 Pro simulator
  through the UI test attachments.
- Every one of the 35 portal service pages was read live and run through the app's own
  parser. That found and fixed: hidden WebForms state shown as editable fields, validator
  markers and the opaque `#payload` span shown as values, layout panels shown as values,
  captions shown as values, the month-filter table shown as a data grid, the receipts grid
  dropped because its rows carry Print buttons, unlabelled grid controls, prose and
  document links dropped, and the grievance form's captcha image never shown.
- The app's own client was run live end to end: dashboard, profile, registration
  (10 courses, 21 credits), fees (16 receipts) and a printed receipt, attendance
  (10 courses), and the daily grid for eight courses across four different months.
- **The portal rate-limits.** Reading ~50 pages in a minute produced
  `302 → /Blocked.aspx?until=…` for every route, browser included. The app now paces
  requests (≥1.2 s apart, ≤24/minute), recognises the block, waits it out, and keeps
  partial results instead of failing the screen.

### Automated tests

| Suite | Result |
|---|---|---|
| PortalKit `swift test` | 45 tests, 0 failures |
| Portico UI tests | 10 tests, 0 failures: demo results captcha, attendance + profile, services/Awards, Cancel Bus warning, Cancel Hostel warning, native service form + submission confirmation, day-by-day attendance, native instructions + documents, native form captcha image, live portal web fallback |
| Debug builds | iPhone 17 Pro / iOS 26.5 and iPad Pro 11-inch (M5) / iOS 26.5 succeed |
| Release build | `generic/platform=iOS` Release build succeeds with code signing disabled; packaged as `dist/Portico-1.0.0.ipa` |
| Demo exclusion | Release binary contains no demo entry-point text, demo student data, `DemoData`, or `MockPortalClient` symbols |
| Android parser/session tests | `:app:testDebugUnitTest` — 11 tests, 0 failures |
| Android Compose UI tests | `:app:connectedDebugAndroidTest` — 4 tests, 0 failures on API 37 |
| Android lint | `:app:lintDebug` — 0 errors, 5 warnings (4 dependency-update notices, 1 versioned adaptive-icon folder notice) |
| Android release fixture exclusion | No preview/test fixture strings in the release APK |

The PortalKit tests cover login parsing and failure classification, profile/registration,
attendance (including the zero-class-course row and projections), results/CGPA with live-
shaped seven-column course rows, fees/receipts, cookie expiration, postbacks, AJAX deltas,
response classification, and demo data (Debug only).

The iOS UI test suite uses `-demo` for deterministic screens except for the final
web-fallback smoke test, which uses `-reset` to clear the Keychain and
`WKWebsiteDataStore`, then loads the real official login page.

The Android Compose UI suite uses fictional state built in `androidTest` only. It covers
signed-in navigation and screenshots, confirmation dialogs for write services, the
destructive Cancel Bus warning, and ASCII captcha keypad input/backspace. Test fixtures are
not packaged into the app or release APK.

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
- Android login screen loads a live portal image captcha. No credentials or captcha text
  were entered or submitted, and no captcha screenshot was retained.
- Android WebView fallback opened and rendered the official portal login page. It was closed
  without signing in; no cookies or page contents were recorded.

## Known limitations and open risks

1. **Native password sign-in is unverified.** The portal embeds invisible Google reCAPTCHA
   v3 on the login page. It is unknown whether the server enforces `g-recaptcha-response`
   in addition to the image captcha. The app implements native sign-in and always offers
   the official web fallback.
2. **Awards / Courses for Exam live captcha flow is unverified.** The native challenge flow
   is implemented; one live Awards challenge request returned `http(301)`. Both screens
   offer the official page as fallback.
3. **Daily attendance is now available.** The portal’s standalone “Daily Attendance” menu
   link still returns `/ErrorPage?type=error` with “Server Busy”, but the per-course daily
   grid the portal offers when a single month is selected works and is implemented
   natively. The grid reports one value per date and a monthly total; the app shows the
   portal’s own numbers without interpreting them.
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
8. **Android native sign-in and captcha-gated modules are unverified.** Android has the same
   reCAPTCHA and human-captcha constraints as iOS. A live account test is still required for
   native login, Awards, and Courses for Exam.
9. **Gradle's Android release output is unsigned.** The published GitHub beta APK is signed
   with a dedicated release key for sideloading, but it is not Play Store-signed or
   distributed as a store build. The signing key is kept outside the repository.
10. **Android UI tests do not represent live portal state.** They intentionally use fictional
    `androidTest` data; signed-in live modules have not been exercised on Android.
11. **The portal blocks fast readers.** A burst of reads blocks the whole portal for a
    few minutes. The app is paced and block-aware, but a live sweep should still be done
    slowly, by hand, rather than by scripting many pages at once.
12. **Research is not enabled for every student.** The portal sends
    `/Services/RS_ResearchDefault` back to its home page; the app says so instead of
    showing the home page under that name.
13. **The new native service screens need one live human pass.** The generic page engine
    and the day-by-day attendance grid are built against real portal markup for the
    attendance pages, and the parser is exercised against those fixtures in the test suite.
    The remaining services are rendered by the same parser but have not been opened with a
    real account yet, and no form has been submitted to the live portal during validation.
14. **The Android client now mirrors iOS.** Generic native service pages, portal menu
    discovery, in-app form submission, human captcha on native forms, day-by-day
    attendance, and the stageshow design language are all implemented. The 33 unit and
    7 UI tests run on the API 37 emulator; live human verification is still needed for
    the same signed-in flows as iOS.

## Safety status

- No write form has been submitted by the app or during validation on either platform.
  The iOS app can now submit a portal form, but only after the user confirms it in the
  app, and nothing was sent during validation.
- “Cancel Bus” was never clicked or submitted. iOS and Android UI tests verify the extra
  warning and the cancel path only.
- Captchas were only displayed and, in the iOS Debug demo mode, replaced by a clearly
  labelled fictional placeholder. No OCR, bypass, replay, or outsourcing exists on either
  platform.
- iOS Release compilation excludes `DemoData`, `MockPortalClient`, the demo entry point, and
  debug-only demo UI. The shipped IPA cannot enter demo mode; `-demo` is ignored.
- Android release scanning found no preview/test fixtures, test harness, or demo entry
  point. Android has no demo mode.
- Android's unencrypted WebView cookie/storage store is cleared when the fallback closes
  and at app start. The native portal cookie jar remains AES/GCM-encrypted.
- No real credentials, cookies, captcha images, authenticated HTML, or personal data are
  committed. Raw authenticated pages remain outside the repository.

## Useful commands

iOS:

```sh
make generate       # regenerate Portico.xcodeproj
make build          # build for the selected simulator
make test           # PortalKit + UI tests (UI fallback test needs network)
make test-portalkit # offline parser/session tests
make run            # install and launch the app
make run-demo       # launch a Debug build with fictional demo data
make release-ipa    # build and package dist/Portico-1.0.0.ipa (unsigned)
```

Android:

```sh
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.salikkhan.portico/.MainActivity
```

iOS overrides:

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
3. Perform the same live human test on Android: fresh captcha native sign-in, then Awards
   and Courses for Exam. If reCAPTCHA blocks native login, keep the WebView fallback primary.
4. Consider a more detailed portal-form review screen if native write flows are ever added.
   The current apps deliberately have none.
5. Add screenshots to the README if a stable screenshot hosting location is chosen. Do not
   publish live captcha images or authenticated portal pages.
