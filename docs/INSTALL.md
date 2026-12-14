# Install Portico

Portico 1.1.0 is available for iPhone, iPad, and Android. Download both builds from
[GitHub Releases](https://github.com/0xSalik/portico/releases/latest).

| Platform | File | Build |
| --- | --- | --- |
| iPhone or iPad | `Portico-1.1.0.ipa` | Unsigned Release build |
| Android | `Portico-1.1.0-android.apk` | Signed Release build |

Each release includes a `.sha256` file. Check the download before installing.

On macOS or Linux:

```sh
shasum -a 256 -c Portico-1.1.0-android.apk.sha256
```

On Linux, use `sha256sum -c` if `shasum` is unavailable.

Never send your Apple ID password, portal password, cookies, or captcha text to anyone.
Signing happens locally on your computer.

## iPhone and iPad

### Before you start

1. Use a Mac or Windows computer and a USB cable.
2. Install [Sideloadly](https://sideloadly.io/) or [AltStore](https://altstore.io/). A free
   Apple ID works.
3. On the iPhone or iPad, open **Settings > Privacy & Security > Developer Mode**, turn it
   on, and restart when asked. If the option is missing, connect the device to a computer
   with development tools once, then check again.
4. Unlock the device and accept **Trust This Computer** when prompted.

### Install with Sideloadly

1. Download `Portico-1.1.0.ipa` from the latest GitHub release.
2. Open Sideloadly and connect the iPhone or iPad by USB.
3. Drag the IPA into Sideloadly. Confirm the device and the bundle identifier
   `com.salikkhan.portico`.
4. Enter your Apple ID when prompted. Finish two factor authentication on the device if
   Sideloadly asks for it.
5. Start the install and wait for Sideloadly to report success.
6. On the device, open **Settings > General > VPN & Device Management**, select your
   certificate, and tap **Trust**.
7. Open Portico from the Home Screen.

### Install with AltStore or SideStore

Install AltStore or SideStore with your Apple ID, add the Portico IPA, and install it from
the tool. AltStore can refresh the app over the same network as AltServer. SideStore
refreshes on the device with a pairing file.

### Install from Xcode

If you prefer to build from source:

```sh
git clone https://github.com/0xSalik/portico.git
cd iustapp
make generate
open Portico.xcodeproj
```

Select the **Portico** target, open **Signing & Capabilities**, choose your Personal Team,
then select your connected device and press Run. Xcode creates a development provisioning
profile for you.

### After seven days

A free Apple ID signature lasts seven days. The app stops opening after that. Re-sideload
the IPA or refresh it with AltStore or SideStore. A paid Apple Developer account extends
the signing period. Portal sign-in may be needed again after a reinstall.

### iPhone troubleshooting

**Untrusted developer.** Open **Settings > General > VPN & Device Management**, choose your
certificate, and tap **Trust**.

**Bundle identifier conflict.** `com.salikkhan.portico` must be unique for your Apple ID.
Change `PRODUCT_BUNDLE_IDENTIFIER` in `project.yml`, run `make generate`, then rebuild or
re-sideload. Sideloadly can also change the bundle identifier during install.

**Native sign-in fails.** The portal includes an invisible Google reCAPTCHA v3 check. If the
native request is rejected, tap **Use the portal sign-in page** and sign in on the official
portal page. The image captcha must still be entered by a human.

## Android

### Before you start

1. Use an Android device running Android 8.0 or later.
2. Allow installs from your browser or file manager when Android asks.
3. Download `Portico-1.1.0-android.apk` from the latest GitHub release.
4. Verify it with the matching `.sha256` file.

### Install

1. Open the downloaded APK on the device.
2. Allow installation from this source if Android asks.
3. Tap **Install**. If Play Protect shows a warning, check that the file came from this
   repository, then choose the option to install anyway.
4. Open Portico from the app drawer.

Portico is not a Play Store build. From version 1.1.1, the Android app checks GitHub
releases itself. When a newer full release is available, opening the app can show an
update prompt with **Update now**, **Don't show for this version again**, and
**Never show**. You can also open **Settings > App updates** at any time to read the
changelog, download the APK, and continue in Android's installer. The first install
needs Android's permission to install from Portico. Builds before 1.1.1 update manually
from GitHub.

The certificate SHA-256 for the signed APK is:

```text
9cf092e6689d260126170f6b57d60f8f06add36101b5eef69f9f75cff0f7cf9e
```

### Updating from the old beta

The old `beta-0.0.2-android` APK used the same signing key. If Android refuses an in place
update, uninstall the old Portico build first. This removes its local app data.

### Android sign in

Portal sign in uses the native form when the portal accepts it. If the portal asks for a
browser verification, use the official sign in page inside Portico. Captchas are always
typed by a human. Portico does not read, save, replay, or solve them.

### Build from source

See [android/README.md](../android/README.md) for SDK setup, build commands, and tests.

## Privacy on both platforms

- Portal cookies are stored in the device keystore.
- Saved credentials are stored only if you enable "remember me", and only in the keystore.
- Cached data is limited to read-only portal snapshots.
- Passwords, cookies, captcha images, captcha text, and raw HTML are never written to logs
  or the repository.
- Signing out clears the session, cached snapshots, saved credentials, and the fallback
  browser's portal data.

## Need help

Read [README.md](../README.md) for an overview and screenshots. See
[docs/STATUS.md](STATUS.md) for tested flows and current limits.
