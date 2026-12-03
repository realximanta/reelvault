# ReelVault

An Android app for opening Instagram links and saving copies of MP4s you already have permission to keep. Android 7 or later.

[Download APK](https://github.com/realximanta/reelvault/releases/latest) · [Privacy Policy](docs/legal/privacy.html) · [Terms & Conditions](docs/legal/terms.html)

## Use it

1. Read the policies and confirm you are at least 18.
2. Paste or share an Instagram link, then tap **Open in Instagram**. ReelVault checks the link before opening it. Use **Share → Download** in Instagram when available; ReelVault does not download directly from Instagram.
3. To save a separate copy of an existing MP4, tap **Choose MP4**. Android 10+ saves to `Movies/ReelVault`; Android 7–9 lets you choose the destination.

## Build it

On GitHub: **Actions → Android checks → Run workflow**. If it passes, download **ReelVault-debug**. A debug APK does not replace a release APK signed with a different key.

Locally: use JDK 17, Android SDK 36, build tools 35.0.0, and Gradle 8.11.1. Run `gradle :app:assembleDebug :app:lintDebug`.

After committing this source, let **Android checks** pass on `main` before tagging the same commit `v1.1.1`. The tag triggers the signed release build. Keep the same signing key for app updates. Use the four Actions secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`; never commit or upload the keystore as an artifact. If an older workflow exported your key, verify who could access it before shipping.

If copying files over the old project, remove the obsolete `scripts/with-gradle.sh` and `docs/verification.md` plus the now-unused `tests/` folder. Neither workflow uses them.

Update the version in both policy pages and increment `Acceptance.REVISION` in `Legal.kt` when the policies materially change.

MIT licensed.
