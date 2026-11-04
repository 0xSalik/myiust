# Portico for Android

Native Kotlin/Jetpack Compose client for the IUST student portal. It mirrors the
behavior of the existing SwiftUI app: portal pages are read natively where
Portico has a parser, and the official portal page opens in a WebView for
sign-in and unmodelled or write-heavy forms.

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
- Version: 0.0.2 (versionCode 2)

## What is native

- Login page parsing, captcha image display, and a self-contained ASCII keypad
  (the image itself is untouched)
- Dashboard/profile
- Monthly attendance and the eligibility projection
- Results with the human-solved captcha, credit-weighted calculated CGPA, and
  course component marks
- Fees, balance, receipts, and receipt details
- Registered courses
- Awards and Courses for Exam read-only tables behind the portal's captcha
- Settings, cache clearing, and sign-out

## Fallback WebView

`PortalWebScreen` opens the portal's own HTTPS page. It imports portal cookies
from the native session before loading, and imports the cookies the portal sets
after a human signs in. It does not inject JavaScript, fill fields, click
buttons, or submit forms. "Cancel Bus" and other destructive pages show an
explicit warning; the app never clicks or submits them.

Captchas remain human-solved. The app never reads, OCRs, solves, replays, or
outsources a captcha, and never writes captcha images or text to storage or
logs.

## Storage and privacy

- Cookies and the optional "remember me" credentials are AES/GCM-encrypted with
  Android Keystore before being written to private preferences.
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

Validated on **2026-11-04** with Android Studio's JBR 25 on the
`Medium_Phone_API_37.0` emulator (API 37).

| Check | Result |
|---|---|
| Debug and release builds | `:app:assembleDebug` and `:app:assembleRelease` succeed |
| Parser/session unit tests | `:app:testDebugUnitTest` — 11 tests, 0 failures |
| Compose UI tests | `:app:connectedDebugAndroidTest` — 4 tests, 0 failures |
| Lint | `:app:lintDebug` — 0 errors, 5 warnings (4 dependency-update notices, 1 adaptive-icon folder notice) |
| Runtime | Debug APK installs and launches; live login captcha renders; WebView fallback renders the official login page |
| Signed beta APK | `apksigner verify` passes; downloaded release asset installs and launches on API 37 (versionCode 2, versionName 0.0.2) |
| Release fixture scan | No `Preview Student`, `PREVIEW-`, `preview-screens`, `PorticoUiTest`, or `PreviewFixtures` strings in the release APK |

The unit tests use sanitized HTML fixtures copied from `synthetic test HTML/` and
cover login parsing/classification, profile, registration, attendance and monthly
counts, projections, results (including component marks and CGPA), fees and
receipts, captcha form prefill, cookie matching, and WebForms encoding.

The Compose tests cover signed-in navigation and screenshots, confirmation
dialogs for write services, the destructive Cancel Bus warning, and ASCII
captcha keypad input/backspace. Their fictional state lives only in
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
  AppModel.kt                 session lifecycle, cache, captcha orchestration
  data/                       models, parsers, session, encrypted storage
  ui/                         navigation, screens, captcha dialog, WebView
  ui/theme/                   Material 3 brand theme
android/app/src/test/         parser and session unit tests
android/app/src/androidTest/  Compose UI tests and fictional fixtures (not packaged)
```
