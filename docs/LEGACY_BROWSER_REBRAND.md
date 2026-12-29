# Legacy browser rebrand and compatibility integration

Date: 2026-12-29
Target app: Kingdom Browser
Working branch: `feature/legacy-browser-rebrand`
Baseline: existing Kingdom application from `feature/browser-foundation`
Reference: user-supplied `base.apk`

## User's confirmed scope

The user has authorized bringing over as much of the old browser's original work and behavior as possible, rebranding it under Kingdom, and adapting it to fit the existing Kingdom app. Preserve the old browser's useful behavior and the user's existing Kingdom work. Do not create a separate browser app, parallel Activity, or unrelated replacement UI. Broad changes are allowed only when they preserve the original browser's useful functionality and are necessary for a faithful Kingdom rebrand.

## Reference APK inventory

The inspected APK includes:

- GeckoView / Firefox engine classes and native runtime libraries.
- uBlock Origin 1.75.0 extension package (GPL-3.0; upstream authors Raymond Hill and contributors).
- Cookie consent helper based on DuckDuckGo autoconsent.
- Web-request/download parser extension with parsers for many web and media services.
- YouTube compatibility and picture-in-picture scripts.
- Search provider catalog with 9 providers and suggestion endpoints.
- 8 built-in home shortcuts.
- A WebRTC DataChannel peer-to-peer share engine.
- Error-page resources and public-suffix data.

The APK is compiled output, not the original source project. Its DEX and native libraries cannot be treated as the original editable Kotlin/Java source tree.

## Work already integrated into the existing Kingdom flow

- Preserved the original 9-provider search catalog and its search/suggestion templates in `app/src/main/assets/legacy/search/list.json`.
- Kingdom's search picker and address/search resolution now read the provider definitions from that original catalog.
- Preserved the original 8 home shortcuts in `app/src/main/assets/legacy/db/shortcuts.json`.
- Added a safe, read-only loader and restored those shortcuts inside Kingdom's existing HomeScreen.
- No new Activity, app shell, or standalone browser UI was introduced.
- Existing Kingdom bookmarks, tabs, downloads, privacy controls, and lifecycle code remain in place.

## Compatibility and licensing constraints

- The reference APK's GeckoView engine is not a drop-in replacement for Android System WebView. It packages a large native engine and requires matching GeckoView runtime/session lifecycle and ABI packaging. Do not copy opaque native libraries into the app.
- uBlock Origin is GPL-3.0. Its extension expects browser extension APIs (WebExtensions); Android System WebView does not provide that API surface. Its full extension cannot simply be dropped into Kingdom's current WebView implementation. Any port must preserve its license and source obligations and must not pretend the existing partial filter parser is a full uBlock implementation.
- The web-request parser bundle, consent scripts, YouTube scripts, and P2P share engine require individual source, license, API, security, and compatibility review before porting. Do not blindly execute APK-extracted JavaScript in every page.
- Some bundled third-party filter lists have distinct licenses or usage restrictions. Each list must be checked separately before redistribution.
- Preserve applicable third-party notices and clearly mark Kingdom modifications; do not erase original authorship or misrepresent upstream work as newly authored by Kingdom.

## Remaining integration work, in priority order

1. Confirm the search/shortcut catalog loads correctly and run Android CI.
2. Audit the existing Kingdom download listener and metadata pipeline against the old web-request parser behavior. Port only compatible, license-cleared parser logic into the existing download path.
3. Audit the existing WebView media/fullscreen path against the old YouTube compatibility/PiP behavior; adapt only APIs supported by Android WebView and preserve safe permissions.
4. Evaluate the consent helper for safe integration without injecting unreviewed scripts or weakening privacy.
5. Evaluate filter-list compatibility with Kingdom's actual blocker parser; never label it uBlock parity unless cosmetic filters, scriptlets, exceptions, and network rules are genuinely supported.
6. Evaluate the P2P share engine only after native-messaging and local-loopback security requirements can be implemented safely inside the existing app.
7. Evaluate GeckoView as an engine replacement only after a verified official dependency and low-end device benchmarks; any change must remain inside Kingdom's existing browser flow and retain a safe fallback.

## Validation gate

- Android CI build, unit tests, and lint must pass.
- Review tab/session restoration, crash recovery, downloads, media fullscreen, permissions, and memory usage.
- Test on Redmi 13C for page load, video playback, scroll smoothness, memory, repeated background/reopen, and process death.
- Do not claim device-level success from CI alone.
- Do not create a final release APK until the user explicitly approves after the full code audit and test report.

## Status

- [x] Inventory legacy APK assets and embedded engines.
- [x] Import original search-provider definitions.
- [x] Restore original home shortcuts in the existing Kingdom home screen.
- [ ] Verify latest branch CI and fix any build/test/lint failures.
- [ ] Integrate compatible legacy downloader/parser behavior.
- [ ] Integrate compatible legacy media/PiP behavior.
- [ ] Review consent/filter/P2P components individually.
- [ ] Complete audit and device testing.
