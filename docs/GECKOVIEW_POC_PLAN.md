# Legacy browser compatibility and upgrade plan

Date: 2026-12-29
Project: Kingdom Browser
Reference: user-provided `base.apk`
Working branch: `feature/geckoview-poc`
Production baseline: `feature/browser-foundation`

## User's scope instruction

- Do not create a new browser app, replacement app, standalone test Activity, or unrelated feature set.
- Keep Kingdom's existing app identity, screens, navigation, and user-facing behavior.
- Adapt the useful existing features and implementation patterns found in the reference APK to Kingdom's current source and device constraints.
- Changes should be limited to compatibility, reliability, performance, and upgrades of the existing browser. Do not redesign or add unrelated functionality.
- If an engine-level change is ever justified, integrate it into the existing browser flow rather than creating a second user-facing browser/activity. Keep the current implementation safe until the replacement path is verified.

## Verified reference APK facts

- The reference is a GeckoView/Firefox-engine browser package. Its DEX contains `GeckoRuntime`, `GeckoSession`, and `GeckoView` symbols; it includes a Gecko native engine (`libxul.so`, approximately 160 MB).
- Its packaged assets include uBlock Origin, a cookie-consent handler based on DuckDuckGo autoconsent, a web-request downloader/parser bundle, YouTube compatibility/PiP scripts, search-engine definitions, site shortcuts, and a WebRTC DataChannel peer-to-peer share engine.
- The downloader/parser bundle contains site-specific parser modules for services including YouTube, Dailymotion, Vimeo, Twitch, TikTok, Instagram, Facebook, Rumble, Kick, Spotify, and others. These are evidence of packaged parser support, not proof that every parser works in every build.
- The reference APK contains compiled DEX and native libraries, not the original Kotlin/Java project. Source code, build scripts, and complete licensing provenance cannot be recovered as original source from the APK alone.

## Kingdom compatibility mapping

| Reference capability | Existing Kingdom area | Upgrade approach |
|---|---|---|
| GeckoView engine and media compatibility | Existing WebView host in `MainActivity` | Do not add a second Activity. First verify the required engine/API compatibility and device memory/ABI impact; only then consider integrating into the existing browser flow. |
| Network request filtering / uBlock-style blocking | `BasicBlocker`, `FilterListRepository`, WebView request interception | Improve the existing blocker only where the reference demonstrates a compatible behavior; preserve current allow/block rules and security boundaries. |
| Web-request and media download parsing | Existing `DownloadManager` listener and `downloads` package | Upgrade the current download path using compatible, license-checked parser behavior; do not create a separate download manager or duplicate UI. |
| YouTube compatibility and fullscreen/PiP behavior | Existing `WebChromeClient` fullscreen handling | Improve the existing media path only where supported by evidence and safe APIs; preserve the current browser controls. |
| Search engines and site shortcuts | Existing address/search and saved-sites UI | Reuse only where it fits the existing screens; no redesign or unrelated shortcuts. |
| Cookie consent handling | Existing page-load/request path | Consider only as a direct legacy-browser compatibility port after source/license review; do not inject unreviewed third-party scripts. |
| P2P share engine | No equivalent confirmed in current Kingdom | Not part of the current upgrade scope; do not add it unless explicitly requested later. |

## Implementation rules

1. Work in the existing Kingdom application and its current source files. No standalone GeckoView demo Activity or second browser shell.
2. Keep the production baseline buildable. Do not replace the engine or alter broad UI structure without a verified compatibility reason.
3. Prefer small, isolated changes to existing download, media, blocker, lifecycle, and rendering paths.
4. Do not blindly copy opaque APK native libraries, compiled DEX, or third-party extension assets. Check the exact component license and required notices first.
5. Preserve existing Kingdom branding and behavior. Do not add unrelated features.
6. Run Android CI build, unit tests, and lint after code changes. Device-only video, memory, and lifecycle checks still require Redmi 13C testing.

## Current next priority

Continue with the existing Kingdom browser's media/download and WebView lifecycle paths, using the reference APK as a compatibility guide. The next code change must improve an existing path rather than introduce a new Activity or user-facing feature.

## Mozilla engine reference

Mozilla's official consumer guide describes the required Maven artifact, Java 17 compatibility, process-scoped `GeckoRuntime`, and `GeckoSession` lifecycle. This is reference material only; it does not authorize a separate Activity or automatic engine migration:
https://source.firefox.dev/docs/mobile/android/geckoview/consumer/geckoview-quick-start.html

## Current status

- [x] Inspect the reference APK's engine, native payload, and packaged feature assets.
- [x] Inspect Kingdom's existing WebView, blocker, media, and download paths.
- [x] Record a compatibility map and the user's no-new-app/no-unrelated-features scope.
- [ ] Identify the first specific legacy media/download behavior that can be safely integrated into the existing implementation.
- [ ] Implement only that focused compatibility upgrade.
- [ ] Run Android CI, unit tests, and lint.
- [ ] Provide a test APK only after a successful build and report device-only checks honestly.
