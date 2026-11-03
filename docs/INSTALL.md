# Install Portico on iPhone or iPad

Portico is distributed as an **unsigned** IPA. iOS will not install an unsigned app;
Sideloadly, AltStore, SideStore, or Xcode must sign it with your own Apple ID first.
The IPA is not an App Store build and is not signed with a distribution certificate.

- **Artifact:** `Portico-1.0.0.ipa`
- **Download:** [GitHub Releases](https://github.com/0xSalik/portico/releases/latest)
- **Bundle identifier:** `com.salikkhan.portico`
- **Minimum iOS version:** iOS 17.0
- **Devices:** iPhone and iPad (arm64)

Do not send your Apple ID password, portal password, portal cookies, or captcha text to
anyone. Signing happens locally in the installation tool.

## Before you start

1. Use a Mac or Windows PC with a USB cable.
2. Install [Sideloadly](https://sideloadly.io/) (simplest) or
   [AltStore](https://altstore.io/). A free Apple ID works.
3. On the iPhone/iPad, enable **Settings → Privacy & Security → Developer Mode**, then
   restart the device when prompted. This option appears after the device has been used
   with development tools; if it is missing, connect it to the tool once and check again.
4. Make sure the device is unlocked and “Trust This Computer” is accepted.

## Recommended: Sideloadly

1. Download `Portico-1.0.0.ipa` from the GitHub release.
2. Open Sideloadly and connect the iPhone/iPad by USB.
3. Drag the IPA into Sideloadly. Confirm the device and the bundle identifier
   `com.salikkhan.portico`.
4. Enter your Apple ID when prompted. Complete two-factor authentication on the device if
   Sideloadly asks for it.
5. Start the install and wait for Sideloadly to report success.
6. On the device, open **Settings → General → VPN & Device Management**, select your
   developer certificate, and tap **Trust**.
7. Open Portico from the Home Screen.

A free Apple ID signs apps for **7 days**. After that the app stops opening until you
re-sideload it or refresh it with AltStore/SideStore. A paid Apple Developer account
extends the signing period.

## Alternative: AltStore or SideStore

The flow is the same: install AltStore/SideStore, sign in with your Apple ID, add the
Portico IPA as a source/app, and install it. AltStore can refresh the app before the
7-day expiry when the device is on the same network as AltServer. SideStore refreshes
on-device with a pairing file.

## Alternative: build and run from Xcode

If you prefer to build from source:

```sh
git clone https://github.com/0xSalik/portico.git
cd iustapp
make generate
open Portico.xcodeproj
```

Select the **Portico** target → **Signing & Capabilities** → choose your Personal Team,
then select your connected device and press Run. Xcode creates a development provisioning
profile automatically. This is a Debug build, so the offline demo mode is available.

## Troubleshooting

### “Unable to install” or a bundle-ID conflict

`com.salikkhan.portico` must be unique for your Apple ID. If another app already uses it,
change `PRODUCT_BUNDLE_IDENTIFIER` in `project.yml` (or use the bundle-ID override in
Sideloadly), then rebuild or re-sideload. Regenerate the project with `make generate` after
editing `project.yml`.

### “Untrusted Developer”

Open **Settings → General → VPN & Device Management**, choose your Apple ID/developer
certificate, and tap **Trust**. Then launch the app again.

### Developer Mode is missing

Update the device to a current iOS 17+ release, connect it to Xcode or Sideloadly once,
and check **Settings → Privacy & Security → Developer Mode**. A restart is required after
enabling it.

### The app expired after a week

A free Apple ID provisioning profile lasts 7 days. Re-sideload the IPA, or use
AltStore/SideStore to refresh it before expiry. Your portal login may need to be repeated
after reinstalling.

### Native sign-in fails

The portal embeds an invisible Google reCAPTCHA v3 check. Portico cannot generate a valid
browser token for its native request, so the native flow can be rejected even when the
image code is correct. Tap **Use the portal sign-in page** and sign in on the official
portal page. That page is the guaranteed path. Never send a captcha image or code to
someone else to solve.

The captcha keyboard inside Portico is a custom ASCII keypad. It avoids device keyboard
language switches, autocorrection, repeated input, backspace problems, and simulator
hardware shortcuts. A human must still read and enter the code.

### The portal is unavailable or a page will not load

The official portal occasionally returns “Server Busy” or a redirect. Verify the same page
in Safari or on a computer. Portico is a read-only client and never substitutes a cached
value for a live result without saying so.

## Data and privacy

- Portal cookies are kept in the iOS Keychain.
- “Remember me” stores credentials in the Keychain only when you explicitly enable it.
- Cached snapshots are read-only profile/attendance/results/fees/registration data.
- Signing out clears the Keychain session, cached snapshots, and the fallback browser’s
  persistent cookie store.
- Passwords, cookies, captcha images, and raw authenticated HTML are never logged or
  written to the repository.
