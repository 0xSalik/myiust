# MyIUST Status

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
| 4 — MyIUST release | Complete | Results credit/CGPA fix, ASCII captcha keypad, reCAPTCHA fallback classification, debug-only demo, unsigned Release IPA |
| 5 — Android client | Implemented; live-gated | Kotlin/Jetpack Compose port of models, parsers, session, encrypted storage, native screens, WebView fallback, adaptive icon, unit and Compose UI tests |
| 6 — Full native coverage (both platforms) | Implemented; live-gated | Generic native page engine, portal menu discovery, confirmed in-app form submission, day-by-day attendance, stageshow design system on Android |

Phase 1 was committed as `b6c7db9` (“Phase 1: portal discovery, models, parsers, and
tests”). Phase 2 was committed as `b0ce61c` (“Phase 2: native SwiftUI app shell, session,
demo, and portal flows”). Phase 3 (validation, README/Makefile, and documentation) was
committed as `103f02a`. The post-validation fixes and MyIUST release packaging are in the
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
  on the API 37 emulator as version 1.1.0 (versionCode 2).
- The iOS app now renders every portal service natively. `PortalPageParser` reads a page's
  values, grids, and controls; `PortalMenuParser` reads the portal's own navigation menu
  so the app uses the portal's real service links.
- Day-by-day attendance was implemented against the portal's real markup: the monthly
  page is re-posted with exactly one month filter checked, and the daily link from that
  response is followed and parsed (`table#cphMain_grdList`, with `SNo`, `RollNo`, one
  column per date, and `Total`).
- The new attendance and service screens were inspected on the iPhone 17 Pro simulator
  through the UI test attachments.
- Every portal service page is covered by the native parser. Regression tests check the
  cases that previously failed: hidden WebForms state shown as editable fields, validator
  markers shown as values, layout tables shown as data, unlabelled grid controls, prose and
  document links dropped, and captcha images omitted.
- **The portal rate-limits.** Reading ~50 pages in a minute produced
  `302 → /Blocked.aspx?until=…` for every route, browser included. The app now paces
  requests (≥1.2 s apart, ≤24/minute), recognises the block, waits it out, and keeps
  partial results instead of failing the screen.

- Android session retention was hardened: the portal RememberMe choice is now submitted,
  secret writes commit synchronously, session cookies are kept until the portal rejects
  them, startup survives transient network and rate-limit failures with cached data, and
  the followed block page is classified as rate-limited.
- Android in-app updates check the latest full GitHub release, show the changelog, verify
  the APK checksum and package, and hand off to the system installer. Prompt choices are
  stored per version or forever.

- Native sign-in now completes the portal's invisible Google check before posting: a
  bundled web view seeded with the native session cookies runs the portal page's own
  script and supplies the generated token to the native post. Android harvests while the
  challenge loads and reuses the token while fresh; iOS harvests at sign-in in a
  full-window visible web view. Captcha image loads are blocked inside the harvest web
  view on both platforms so the shown code stays valid, the token is used once and
  never stored, and a failed check stops before posting so the entered code is not
  consumed. Correct-code sign-ins with fake details reach the credentials stage on the
  Android emulator and the iPhone 17 Pro simulator, and a real-credential sign-in
  succeeded on the Android emulator.
- Captcha fields on both platforms use the regular system keyboard locked to ASCII with
  capitalization and autocorrection off and printable-ASCII filtering. The in-app custom
  keypads are gone.

### Automated tests

| Suite | Result |
|---|---|---|
| PortalKit `swift test` | 46 tests, 0 failures |
| MyIUST UI tests | 10 tests, 0 failures: demo results captcha, attendance + profile, services/Awards, Cancel Bus warning, Cancel Hostel warning, native service form + submission confirmation, day-by-day attendance, native instructions + documents, native form captcha image, live portal web fallback |
| Debug builds | iPhone 17 Pro / iOS 26.5 and iPad Pro 11-inch (M5) / iOS 26.5 succeed |
| Release build | `generic/platform=iOS` Release build succeeds with code signing disabled; packaged as `dist/MyIUST-1.0.0.ipa` |
| Demo exclusion | Release binary contains no demo entry-point text, demo student data, `DemoData`, or `MockPortalClient` symbols |
| Android parser/session tests | `:app:testDebugUnitTest` — 44 tests, 0 failures |
| Android Compose UI tests | `:app:connectedDebugAndroidTest` — 10 tests, 0 failures on API 37 |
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
destructive Cancel Bus warning, and the ASCII-locked system captcha field. Test fixtures are
not packaged into the app or release APK.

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
make generate       # regenerate MyIUST.xcodeproj
make build          # build for the selected simulator
make test           # PortalKit + UI tests (UI fallback test needs network)
make test-portalkit # offline parser/session tests
make run            # install and launch the app
make run-demo       # launch a Debug build with fictional demo data
make release-ipa    # build and package dist/MyIUST-1.0.0.ipa (unsigned)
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

1. Have the user perform one live native sign-in with their own account and captcha. The
   app now runs the portal's invisible Google check in a hidden bundled web view before
   posting. If it fails, record the exact failure message and keep the web fallback
   primary.
2. Re-test Awards and Courses for Exam with a fresh live session; resolve the 301 before
   the challenge page.
3. Perform the same live human test on Android: fresh captcha native sign-in, then Awards
   and Courses for Exam. If the browser check blocks native login, keep the WebView
   fallback primary.
4. Consider a more detailed portal-form review screen if native write flows are ever added.
   The current apps deliberately have none.
5. Add screenshots to the README if a stable screenshot hosting location is chosen. Do not
   publish live captcha images or authenticated portal pages.
