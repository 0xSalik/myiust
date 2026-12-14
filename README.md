# Portico

Portico is a native app for the IUST student portal at `https://studentservice.iust.ac.in/`.
It runs on iPhone, iPad, and Android. Students can read attendance, results, fees,
receipts, registered courses, and other portal services in native screens.

Portico is an independent project. The Islamic University of Science and Technology does
not endorse it. The official portal remains the source of truth for every record and
submission.

Current release: [Portico 1.1.0](https://github.com/0xSalik/portico/releases/latest).
The codebase is at version 1.1.1, build 3, for the next update on both platforms.

## Screenshots

These screenshots come from the test builds with fictional demo data. No real student
records are shown.

| iPhone | Android |
| --- | --- |
| ![Portico on iPhone](docs/screenshots/ios-home.jpg) | ![Portico on Android](docs/screenshots/android-home.jpg) |
| ![Daily attendance on iPhone](docs/screenshots/ios-attendance-daily.jpg) | ![Daily attendance on Android](docs/screenshots/android-attendance-daily.jpg) |
| ![Services on iPhone](docs/screenshots/ios-services.jpg) | ![Services on Android](docs/screenshots/android-services.jpg) |

## Install

See [the installation guide](docs/INSTALL.md) for both platforms. It covers downloads,
iOS signing and sideloading, Android installation, certificate trust, and first run.

The [latest release](https://github.com/0xSalik/portico/releases/latest) contains:

| Platform | File | Install method |
| --- | --- | --- |
| iPhone or iPad | `Portico-1.1.0.ipa` | Sign with your Apple ID using Sideloadly, AltStore, SideStore, or Xcode |
| Android | `Portico-1.1.0-android.apk` | Open the signed APK on the device and allow unknown app installs |

Each release includes a `.sha256` file. Use it to verify the download.

## What you can do

| Area | What Portico shows |
| --- | --- |
| Home | Attendance, calculated CGPA, dues, and quick links |
| Attendance | Monthly totals for every course, plus the portal's day-by-day grid when you tap a month |
| Results | Semester results, course marks, published SGPA, and a clearly labelled calculated CGPA |
| Fees | Balance, receipt list, and receipt details |
| Services | All portal services, grouped as the portal groups them |
| Forms | The portal's own fields, submitted only after you confirm the values |
| Awards and exam courses | Read-only tables behind the portal's human image code |
| Registration | Courses registered for the selected session |
| Profile and settings | Student details, cache controls, safety notes, and sign out |

Every captcha stays with you. Portico shows the portal's image unchanged. You type the
code with the built-in ASCII keypad. Portico does not read, solve, store, replay, or
outsource captchas.

Cancel Bus and Cancel Hostel always open the official page after a warning. Portico never
clicks or submits them.

## Safety and privacy

- Every form submission asks for confirmation and lists the values that will be sent.
- Passwords are never echoed back on screen.
- Portal cookies and saved credentials are encrypted with the platform keystore.
- Cached snapshots hold read-only profile, attendance, results, fees, registration, and
  service data. They never hold cookies, passwords, captcha images, captcha text, or raw HTML.
- Signing out clears the session, cached snapshots, saved credentials, and the fallback
  browser's portal data.
- Requests are paced to stay within the portal's request limit. If the portal blocks a
  client, Portico waits and keeps what it has already read.
- The fallback browser is available for portal sign-in and destructive services. It imports
  cookies only. It does not fill or submit forms.

Never share your portal password, cookies, captcha image, or captcha text. If a portal
reading looks wrong, check the official portal.

## Build from source

- [Install guide](docs/INSTALL.md), including build from source for both platforms
- [Android project guide](android/README.md), with SDK setup, layout, and tests
- [Portal map](docs/portal-map.md), with routes, selectors, and observed behavior
- [Architecture](docs/ARCHITECTURE.md), with layers, flows, and storage
- [Status](docs/STATUS.md), with test evidence and current limits

## Current limits

Native sign-in and captcha-gated modules still need a human test with a live account. The
portal sometimes rejects native requests with an invisible reCAPTCHA check. The official
sign in page is the reliable path when that happens.

The iOS IPA is unsigned because iOS signing needs your Apple ID. A free Apple ID signature
expires after seven days and needs a refresh. The Android APK is signed with the Portico
release key for sideloading. It is not a Play Store build.

Debug builds include a demo mode on iOS. Release builds do not. Android release builds
contain no preview data or test harness.

## Disclaimer

Portico is an unofficial student project. The Islamic University of Science and
Technology does not endorse it. Use it at your own risk and verify important records on
the official student portal.
