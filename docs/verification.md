# ReelVault 1.2 verification

Run `bash tests/run-core-tests.sh` for link parsing and bounded MP4 copying. Run
`bash scripts/with-gradle.sh :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`
for Android compilation, offline resolver tests and lint. The resolver tests use synthetic embed metadata and an intercepted HTTP transfer. They do not rely on Instagram availability.

## Manual Android checks

1. Verify the revision 2 gate on upgrade and fresh install, both checkboxes, decline, offline policies and reset.
2. Share a permitted public single-video post. Confirm there is no automatic fetch. Tap Fetch and verify byte progress, a decoded frame, size and duration. Change the link to invalidate the previous preview.
3. Check blocked, unavailable, image-only, malformed, expired and oversized links. Disconnect during transfer, cancel and retry. Confirm no partial gallery entry is published.
4. Save on Android 10+ to Movies/ReelVault and on Android 7–9 via the document picker. Check playback, sharing, low storage, picker cancellation and failed writes.
5. Rotate during preview and transfer. Confirm cancellation and retry are possible. Check large text, dark theme, keyboard and system bars.
6. Verify the signed upgrade over the last public APK before broad distribution. Release signing is separate from debug CI.
