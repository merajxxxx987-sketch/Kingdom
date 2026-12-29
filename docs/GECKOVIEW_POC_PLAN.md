# Legacy browser migration and compatibility plan

Date: 2026-12-29
Project: Kingdom Browser
Reference: user-provided `base.apk`
Working branch: `feature/legacy-browser-rebrand`
Production baseline: `feature/browser-foundation`

## Current scope

The user has authorized a broad transfer of useful functionality from the legacy APK, with Kingdom branding, while preserving the legacy creator's work where rights and technical compatibility permit. This remains a migration inside the existing Kingdom app: no second browser, standalone Activity, duplicate download manager, or replacement UI. Preserve Kingdom's screens, navigation, existing capabilities, and low-end-device performance.

## Verified legacy APK architecture

- The reference is a GeckoView/Firefox-engine browser package. Its DEX contains `GeckoRuntime`, `GeckoSession`, and `GeckoView`; its native `libxul.so` is approximately 160 MB.
- Packaged capabilities include uBlock Origin, DuckDuckGo autoconsent-based cookie consent, a Gecko web-request downloader/parser bundle, YouTube PiP compatibility, search-engine definitions, site shortcuts, and a WebRTC DataChannel peer-to-peer share engine.
- The parser bundle contains modules for services including YouTube, Dailymotion, Vimeo, Twitch, TikTok, Instagram, Facebook, Rumble, Kick, Spotify, and others. Packaged modules do not prove that every provider works in all situations.
- The APK contains compiled DEX and native libraries, not the original Android project. Decompiled code would be approximate, not recovered original source.
- The inspected parser modules use Gecko extension APIs such as `browser.webRequest`, `browser.webNavigation`, cookies, tabs, and native messaging. The inspected parser entry/module files do not show a clear per-file license header; their redistribution terms must be verified before copying.
- The packaged uBlock Origin XPI includes a GNU GPL version 3 license. It is a WebExtension package, not a drop-in Android WebView library.
- The packaged DuckDuckGo autoconsent component includes an MPL-2.0 license and a content/background message bridge. It cannot be enabled by copying only its content script into a WebView.

## Migration status

| Legacy capability | Kingdom integration/status |
|---|---|
| Search engines | [x] Nine legacy search engines integrated into the existing address/search flow and picker. |
| Home-site shortcuts | [x] Eight legacy site shortcuts added to the existing home screen. |
| Direct page media discovery | [x] DOM-visible direct video/audio URLs are detected in the current page. |
| Direct media downloads | [x] Uses Kingdom's existing DownloadManager, organizer, and download library. No separate download manager. |
| HLS/DASH manifest handling | [x] Direct downloader explicitly rejects playlist/manifest URLs, including mislabeled video MIME responses. Segment/playlist downloading is not implemented. |
| YouTube mobile PiP compatibility | [x] MPL-2.0 compatibility adaptation is integrated into the existing WebView page-load path; original notice is retained. |
| Android fullscreen PiP | [x] Existing MainActivity enters native Android PiP for fullscreen media. Device verification remains pending. |
| Ad blocking | Existing Kingdom `BasicBlocker` and `FilterListRepository` remain active. They are not equivalent to the complete uBlock Origin extension. |
| Full uBlock Origin | Not ported: the packaged XPI is GPL-3.0 WebExtension code and depends on extension APIs absent from Android WebView. Requires a deliberate licensing and runtime decision. |
| Cookie-consent auto-reject | Not ported yet: the MPL-2.0 autoconsent code relies on an initialization/evaluation message bridge and extension background behavior. A WebView-safe bridge must be designed and tested. |
| Site-specific media parsers | Not ported yet: legacy modules depend on Gecko request interception, cookies, navigation and native messaging. Each provider needs a compatible, rights-cleared adapter or a justified engine migration. |
| P2P share | Not ported yet: inspect its signaling, native bridge, dependencies, and license before deciding how to integrate it into Kingdom's existing UI. |
| GeckoView engine | Not migrated: the reference engine carries a very large native payload and a different session/lifecycle model. A wholesale engine replacement could increase APK size and memory pressure on low-end devices; it needs measured proof before adoption. |

## Implementation guardrails

1. Modify the existing Kingdom browser flow and existing source files; do not create a second browser shell or Activity.
2. Preserve the current download manager, tab system, UI, and privacy boundaries.
3. Never treat a Gecko-only extension as a drop-in WebView script.
4. Preserve license and attribution notices. User authorization to use the APK does not automatically establish redistribution rights for every third-party component.
5. Do not bypass DRM or attempt to extract protected streams.
6. Keep the app usable on low-memory Android devices; do not add a large engine or native dependency without size/memory measurements.
7. Run Android CI build, unit tests, and lint after code batches. Real video, PiP, memory, and crash/lifecycle checks still require the user's Redmi 13C.
8. A final release APK requires a complete audit/test report and the user's explicit approval. An interim test APK must be labelled as a test build.

## Current verification

- An earlier CI run completed successfully for the prior code snapshot.
- The latest media-manifest and PiP regex/test updates have new CI runs queued; do not treat them as passed until the matching run completes.
- No final release APK has been authorized or built.

## Next batch

Finish CI verification for the latest commit, then continue a compatibility-focused batch covering the existing blocker, cookie-consent bridge feasibility, and the highest-value site parser adapters. Keep each provider behind safe URL/response checks and use the existing download path.
