<div align="center">
<img src="docs/banner.svg" alt="ReelVault" width="100%" />

# ReelVault

Preview public Instagram videos and keep local copies of videos you’re allowed to save.

[Android 7.0+](https://developer.android.com/about/versions/nougat) · [Releases](https://github.com/realximanta/reelvault/releases) · [Privacy Policy](docs/legal/privacy.html) · [Terms &amp; Conditions](docs/legal/terms.html)
</div>

## Use the app

1. Read the policies and confirm that you’re at least 18. You can revisit both documents or reset the agreement from the main screen.
2. Paste or share a public Instagram reel or video post and tap **Fetch**. A direct HTTPS MP4 link on an Instagram or Facebook media CDN also works. Sharing alone never starts a transfer.
3. Fetch stages the full video (up to 512 MiB) in private cache. Check the decoded frame, duration and size. Tap **Save video** to copy it to Movies/ReelVault on Android 10+ or choose a destination on Android 7–9. Allow room for both copies. Use **Share saved video** to send the result.
4. Cancel an active operation or tap Fetch to retry. Rotation or activity destruction can interrupt work and discard the preview.

The resolver depends on public Instagram embed metadata. It requires a matching single video with an explicit unrestricted flag and a supported HTTPS CDN URL. Private, blocked, login-only, carousel and expired links may fail. Instagram can change this format. **Open in Instagram** remains a separate fallback. No account, proxy service or broad storage access is required.

## Build and test

Prerequisites: JDK 17, Android SDK Platform 36, Build Tools 35.0.0. The Bash scripts below work in a Unix shell with JDK tools, curl, and unzip. You can also open this project in a current Android Studio and use an installed Gradle 8.11.1 distribution. The ZIP does not contain a Gradle wrapper JAR.

```sh
bash tests/run-core-tests.sh
bash scripts/with-gradle.sh :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The debug APK goes to `app/build/outputs/apk/debug/app-debug.apk`. On GitHub, the **Android checks** workflow builds and lints without release credentials. After pushing the project files, go to **Actions → Android checks → Run workflow** and download the **ReelVault-debug** artifact on success. It uses a debug key and normally cannot install over the signed public release. Public release APKs use a separate tag workflow.

## Before publishing

- Review the real support contact and the two HTML policy pages in `docs/legal/` for your distribution and jurisdiction; the app shows the same bundled documents. Provide a monitored private contact route for privacy requests. If distributing on Google Play, host the privacy page at a public HTTPS URL, add it in Play Console, and complete the Data safety and audience declarations using actual behavior. An in-app agreement and self-declared age do not certify compliance.
- For updates, use the **same signing key and application ID** as the installed version and confirm the new `versionCode` is higher than that release. A fresh key should only be generated locally for an app that has never shipped with a signing key. Use an encrypted offline backup. For GitHub signing, store the existing key as `KEYSTORE_BASE64` and its credentials as `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in Actions secrets. Restrict who can push release tags and change workflows. Pushing a tag such as `v1.1.0` runs the release workflow; it uses the release workflow run number as the version code.
- **Delete the old `.github/workflows/generate-keystore.yml` from your repository if you upload these files over the existing project.** A ZIP overlay does not delete it. If you previously ran “Generate Keystore (one-time),” check GitHub Actions for the old signing-secret artifact. This update does not delete past artifacts or revoke exposed keys. Remove any copy still stored on GitHub or shared elsewhere, check access history, and assume exposure if access cannot be established. If a release key may have been compromised, follow your distribution channel’s key recovery or rotation process before releasing; generating a random new key does not update an already-installed sideloaded app.
- Increment `Acceptance.REVISION` in `Legal.kt` for material changes to either policy. Change the version and date on both policy pages when doing so.

See [verification notes](docs/verification.md) for the changes and the Android smoke test. Code is MIT licensed.
