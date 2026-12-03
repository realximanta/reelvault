# Verification and release notes

| Finding | Change |
| --- | --- |
| Scraper only looked for specific HTML/JSON fields and collapsed every error into an indistinct failure. | Local link validation and explicit native handoff to Instagram; official downloads where the service offers them. No scraping proxy or hidden API. |
| Shared text could trigger a request automatically, and untrusted URLs/redirects went to the app HTTP client. | No HTTP client or network permission. Pasted/shared text is bounded. Exact Instagram hosts and paths are allowed; outgoing URLs are normalized to HTTPS without query or fragment. The app does not auto-open them. |
| Download could write an error page as an MP4, leave partial files, or fail on old Android storage permission. | Copy user-selected content only. Check an MP4 container header, enforce a byte limit, stream off the main thread, and attempt clean-up on failure/cancellation. The header check is not a full codec or content validator. MediaStore keeps Android 10+ entries pending until success; legacy copies use the system file picker. |
| No acceptance/trust information or retention controls. | Offline policy screens, explicit age and terms acknowledgements, revisioned local acceptance, and a reset control. No account, analytics SDK, remote preview, or recorded birth date. |
| A workflow bundled the release key and credentials in one artifact. The release workflow also used broad write access and mutable action tags. | Remove cloud key generation; temporarily materialize the existing signing key only for the trusted build and remove it on exit. Pin actions and the Gradle distribution; only the publish job can write release contents. |

## Manual Android smoke test

1. Clean-install on a current Android phone. Verify the main screen is gated; check each box separately and confirm that both are required. Open both policies offline. Decline, reopen, agree, and relaunch. Confirm agreement persists; reset it from the main screen and verify the gate returns.
2. Share or paste a real Instagram reel you created. Confirm nothing opens automatically. Fetch should enable Open on Instagram and remove query parameters. Tap it and check Instagram or the browser opens to the expected reel. Repeat with a known unsupported link, an empty input, and an eligible reel with downloads disabled. A valid format does not imply that Instagram will serve or let you download the reel.
3. On Android 10+, pick a known-good short MP4 and check Movies/ReelVault. On Android 7–9, choose a destination in the picker. Confirm the copies play and originals are unchanged. Cancel the picker; try an invalid or inaccessible file, an over-limit file, and unavailable storage. Verify no partial gallery item is published and no app-wide storage permission is requested.
4. Test with large font size, gesture and three-button navigation, keyboard visible, and a rotated screen. Test rotation or leaving the app during a save; an interrupted copy can be restarted. Verify the GitHub build passes and try a signed upgrade from the last APK before announcing a release.
