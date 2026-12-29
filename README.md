# Kingdom Browser

A Chromium-based Android browser focused on clean media browsing, privacy, downloads, and one-handed usability.

> Working product name: Kingdom Browser. Branding can be changed later without changing the package architecture.

## Product direction

- Browsing through Android System WebView, which is Chromium-based; the app does not bundle an independent Chromium engine.
- Built-in, configurable content blocker using network request filtering and maintained filter lists.
- URL-only address entry by default: typed search phrases are not submitted to a search engine.
- Website Library with saved site icons, titles, URLs, and quick launch.
- Multi-tab browsing, a process-isolated Incognito window (Android 9+), download manager, video fullscreen, reader mode, and default-deny site permissions. A user-selectable light/dark theme is available from Privacy Shield settings.
- Privacy dashboard showing blocked requests and per-site controls.
- Settings/bookmark backup and restore (never export passwords or session cookies).

## Engineering principles

1. Keep the browser usable on low-memory Android devices.
2. Never claim 100% ad removal; site compatibility and user controls come first.
3. Do not bypass DRM, paywalls, authentication, or website access controls.
4. Keep browsing data local by default. No analytics or remote sync without explicit opt-in.
5. Do not embed API keys, signing keys, or secrets in source code.
6. Build and test APKs through GitHub Actions; release signing secrets stay in GitHub Actions secrets.

## Initial technical direction

- Kotlin + AndroidX + Jetpack Compose for the application UI.
- Android System WebView / Chromium for rendering.
- SQLite-backed Download Library metadata; SharedPreferences for saved sites, browser settings and session metadata.
- A native request-filtering layer with user-configurable filter subscriptions.
- DownloadManager integration with explicit storage and notification handling.

Android System WebView is Chromium-based but is not the full desktop Chrome browser and does not support installing desktop Chrome extensions. The first release will provide native blocker features rather than promise extension compatibility.

## Repository map

- `docs/PRODUCT_SPEC.md` — product requirements and UX.
- `docs/ARCHITECTURE.md` — app modules, security boundaries, and engine decisions.
- `docs/ROADMAP.md` — staged implementation and historical engineering notes.
- `docs/CURRENT_STATUS.md` — latest verified commit, CI result, implemented features, limitations and physical-device checklist.
- `docs/LEGACY_APK_ASSESSMENT.md` — inspection findings, license/provenance cautions and the plan for using the supplied legacy APK as a reference.
- `app/` — Android application source, resources, and JVM tests.

## Status (2026-12-29)

- Active implementation branch: `feature/browser-foundation`; work remains separate from `main`.
- The browser shell includes URL-only navigation, saved-site shortcuts, up to eight UI tabs, selectable light/dark theme, a basic reader view, request filtering, DownloadManager integration, media metadata suggestions and fullscreen video handling.
- Navigation and download URLs use a shared strict HTTP(S) policy. Restored sessions apply the same validation before reloading saved URLs.
- Filter subscriptions are cached privately and refreshed as a staged update with rollback protection. The blocker is a lightweight supported subset, not a complete EasyList-compatible engine.
- Download retry validates the stored URL and reuses the current user-agent and available cookies; expiring or POST-only URLs may still fail.
- An adaptive Kingdom Browser launcher icon is included.
- Latest CI/workflow change: `f2947afd44b057d43da8f7bdf6cf718fd8d46651` fixes Push/PR concurrency grouping. Its Android CI run is pending; the previous verified app-source baseline `3101354042371b416995477f48692714a86ef8d6` passed Debug APK assembly, JVM unit tests and Android Lint. Physical-device acceptance on Redmi 13C remains outstanding.
- The app uses the Android System WebView provider (Chromium-based), not a separately bundled Chromium engine. This is the deliberate low-memory-first architecture.
- A full accessibility review and physical-device validation on low-memory phones remain required.

## Release status

This repository is still an engineering build, not a release-ready APK. Full EasyList compatibility, physical download relocation and complete accessibility validation remain unfinished. Settings/bookmark backup/restore is implemented. Incognito isolation passed CI and awaits physical-device validation; private-window downloads are intentionally disabled. Download Library metadata does not encrypt or protect files.

Do not treat CI success as a substitute for testing on the target phone. See [docs/CURRENT_STATUS.md](docs/CURRENT_STATUS.md) for the exact acceptance checklist and remaining risks.
