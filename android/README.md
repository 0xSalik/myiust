# Portico for Android

Native Kotlin/Jetpack Compose client for the IUST student portal. It mirrors the
iOS app feature for feature: every portal service is rendered natively, the
portal's own forms are filled and submitted in the app, and only the destructive
services stay on the official portal page. The interface uses the stageshow
design language — one neutral family, one accent, quiet cards, a single dominant
figure per screen — so both clients read as the same product.

## Build and run

Requirements:

- JDK 17 or newer (the checked-in wrapper was validated with Android Studio's
  JBR 25 and Temurin 21)
- Android SDK platform 37 and build-tools 36
- An emulator or device running Android 8.0 (API 26) or newer

```sh
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.salikkhan.portico/.MainActivity
```

For the Compose UI suite, start an emulator (or connect a device) first:

```sh
cd android
./gradlew connectedDebugAndroidTest
```

If Gradle cannot find a JDK, point `JAVA_HOME` at an installed JDK before
running the commands. `local.properties` is intentionally ignored; Android
Studio creates it with `sdk.dir` on first open.

The project uses the Gradle wrapper (9.8.2), AGP 9.3.3 with built-in Kotlin,
and the Compose BOM pinned in `app/build.gradle.kts`. The application id,
`com.salikkhan.portico`, matches the iOS bundle identifier.

## Install the signed beta

A signed, installable beta APK is published with the
[`beta-0.0.2-android` release](https://github.com/0xSalik/portico/releases/tag/beta-0.0.2-android)
and is also attached to the [1.0.0 release](https://github.com/0xSalik/portico/releases/tag/v1.0.0).
If the repository is private, sign in to GitHub with an account that has access before
downloading.

1. Download `Portico-0.0.2-beta-android.apk` from the release assets.
2. Uninstall any older Portico build first. This beta uses a new signing key, so Android
   rejects an in-place update with a different signature.
3. Open the APK. Allow the browser or file manager to install unknown apps if prompted.
4. Tap **Install**. If Play Protect warns about an app from outside the Play Store, choose
   **Install anyway** only after verifying the download and its SHA-256.
5. Open Portico. The first cold launch may take a few seconds.

Android 8.0 (API 26) or newer is required.

```sh
# Developer install; use the downloaded filename.
adb install Portico-0.0.2-beta-android.apk

# If the signature differs from an older install, remove the old build first.
# This deletes its app data.
adb uninstall com.salikkhan.portico
adb install Portico-0.0.2-beta-android.apk
```

Release asset verification:

- APK SHA-256: `c6ed2bd7e0952645b288b5c5bc461ecca7f1e3f895d81fef6ae3f75ea59fbd9b`
- Signing certificate SHA-256: `9cf092e6689d260126170f6b57d60f8f06add36101b5eef69f9f75cff0f7cf9e`
- Package: `com.salikkhan.portico`
- Version: 1.1.0 (versionCode 2)

## What is native

- Login page parsing, captcha image display, and a self-contained ASCII keypad
  (the image itself is untouched)
- Dashboard/profile
- Attendance by course and month, with the portal's day-by-day grid — the weekday
  and full date are worked out from the session and shown beside each class count
- Results with the human-solved captcha, credit-weighted calculated CGPA, and
  course component marks
- Fees, balance, receipts, and receipt details
- Registered courses
- Awards and Courses for Exam read-only tables behind the portal's captcha
- **Every other student service**: `PortalPageParser` reads the portal's values,
  instructions, links, grids and controls into a native screen. `PortalMenuParser`
  reads the portal's own navigation so the app uses the real service links.
- Native forms send the portal's own fields after an explicit confirmation that
  lists the values being sent. Passwords are never echoed back. A form that needs
  a file upload points at the official page instead.
- Forms that ask for an image code show the portal's captcha untouched and use
  the same ASCII keypad.
- Settings, cache clearing, and sign-out

## Fallback WebView

`PortalWebScreen` opens the portal's own HTTPS page. It imports portal cookies
from the native session before loading, and imports the cookies the portal sets
after a human signs in. It does not inject JavaScript, fill fields, click
buttons, or submit forms. **Cancel Bus and Cancel Hostel** always show a
destructive confirmation and open the official page; the app never submits
them, and `submitServicePage` refuses any `cancel` route even by mistake.

The portal limits fast readers. The session paces requests at least 1.2 s apart
and caps them at 24 a minute, recognises `/Blocked.aspx`, reads its `until`
timestamp, and waits instead of retrying into a longer block. A monthly sweep
keeps the courses it has already read, and a day-by-day grid is cached per course
and month so re-opening a month costs no request.

Captchas remain human-solved. The app never reads, OCRs, solves, replays, or
outsources a captcha, and never writes captcha images or text to storage or
logs.

## App updates

From version 1.1.1, Portico checks the latest full GitHub release at launch. It compares
the release tag with the installed version and shows at most one prompt per launch.

- **Update now** opens the Downloads page flow: the release APK is downloaded in the app,
  checked against the release `.sha256` asset, verified as a Portico package, and handed
  to Android's installer.
- **Don't show for this version again** stores that release tag and stays quiet for it.
  Newer releases still prompt.
- **Never show** turns update prompts off for good. Manual checks still work.
- **Settings > App updates** always shows the installed version, the newest release, the
  changelog, download progress, and an install button. The first install needs Android's
  permission to install updates from Portico.

Checks are throttled to once every 12 hours, except manual checks. Drafts and prereleases
never prompt. The iOS build keeps the manual install guide flow because an unsigned IPA
cannot install itself.

## Storage and privacy

- Cookies and the optional "remember me" credentials are AES/GCM-encrypted with
  Android Keystore and written synchronously, so a saved session survives the
  process being killed right after sign-in. When remember-me is on, the portal's
  own RememberMe field is submitted as well. Session cookies are kept until the
  portal rejects them; the server owns real expiry.
- The WebView fallback receives cookies only while it is open. Its unencrypted
  cookie/storage store is cleared when the fallback closes and again on app
  start; the encrypted native jar is the source of truth.
- The snapshot cache stores only read-only profile, attendance, results, fees,
  and registration payloads. It never stores cookies, credentials, captcha
  images/text, raw HTML, or write-form data.
- Signing out wipes native cookies, WebView cookies/storage, cached snapshots,
  and saved credentials.
- `android:allowBackup="false"` and HTTPS-only traffic are configured.
- No analytics or Portico server is involved.

## Verification

Validated on **2026-11-23** with Android Studio's JBR 25 on the
`Medium_Phone_API_37.0` emulator (API 37).

| Check | Result |
|---|---|
| Debug and release builds | `:app:assembleDebug` and `:app:assembleRelease` succeed |
| Parser/session unit tests | `:app:testDebugUnitTest` — 43 tests, 0 failures |
| Compose UI tests | `:app:connectedDebugAndroidTest` — 10 tests, 0 failures |
| Lint | `:app:lintDebug` — 0 errors, 5 warnings (4 dependency-update notices, 1 adaptive-icon folder notice) |
| Runtime | Debug APK installs and launches; live login captcha renders; WebView fallback renders the official login page |
| Signed beta APK | `apksigner verify` passes; downloaded release asset installs and launches on API 37 (versionCode 2, versionName 1.1.0) |
| Release fixture scan | No `Preview Student`, `PREVIEW-`, `preview-screens`, `PorticoUiTest`, or `PreviewFixtures` strings in the release APK |

The unit tests use fully synthetic HTML defined in the test source and
cover login parsing/classification, profile, registration, attendance and monthly
counts, daily attendance and weekdays, projections, results (including component
marks and CGPA), fees and receipts, captcha form prefill, cookie matching,
WebForms encoding, rate-limit detection, menu discovery, and every page-parsing
regression found on the live portal (hidden fields, validators, grids with row
buttons, captcha forms, instructions and documents).

The Compose tests cover the login screen, signed-in navigation and screenshots
for every major screen, tapping a month into its day-by-day grid, native form
rendering and submission confirmation, destructive Cancel Bus and Cancel Hostel
warnings, the read-only portal page, and ASCII captcha keypad input/backspace. Their fictional state lives only in
`app/src/androidTest`; it is never packaged into the app or release APK. Screenshot
files are written to the app-specific external directory and are not committed.

```sh
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

### Release APK

```sh
cd android
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release-unsigned.apk
```

Gradle's `assembleRelease` output is unsigned. The published beta APK is signed with a
dedicated release key outside this repository; the key and its password are never
committed. To sign a local build, use the same key so future updates keep the same
signing identity:

```sh
apksigner sign \
  --ks /path/to/portico-release.jks \
  --ks-key-alias portico \
  --out Portico-0.0.2-beta-android.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --print-certs Portico-0.0.2-beta-android.apk
```

The beta APK is not a Play Store package and does not auto-update. Android has no demo
mode; the release build contains no preview state, test harness, or test screens. Build
outputs are ignored by git.

Live native sign-in still requires a human to enter a fresh portal captcha. The
emulator has no real account data. reCAPTCHA enforcement, live Awards / Courses
for Exam captchas, and destructive write flows must be verified by a human with
their own account.

## Layout

```
android/app/src/main/java/com/salikkhan/portico/
  AppModel.kt                 session lifecycle, cache, native pages, daily attendance
  ServicePageState.kt         in-memory state for native forms
  data/                       models, parsers, session, encrypted storage
  ui/theme/                   stageshow tokens: Stage colours, shape, space, type
  ui/components/Stage.kt      card, row, figure, meter, pill, button, table parts
  ui/                         navigation, screens, captcha dialog, WebView
android/app/src/test/         parser and session unit tests
android/app/src/androidTest/  Compose UI tests and fictional fixtures (not packaged)
```
