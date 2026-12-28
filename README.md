# Kingdom Browser

A Chromium-based Android browser focused on clean media browsing, privacy, downloads, and one-handed usability.

> Working product name: Kingdom Browser. Branding can be changed later without changing the package architecture.

## Product direction

- Browsing through Android System WebView, which is Chromium-based; the app does not bundle an independent Chromium engine.
- Built-in, configurable content blocker using network request filtering and maintained filter lists.
- URL-only address entry by default: typed search phrases are not submitted to a search engine.
- Website Library with saved site icons, titles, URLs, and quick launch.
- Multi-tab browsing, download manager, video fullscreen, reader mode, and default-deny site permissions. A user-selectable light/dark theme is available from Privacy Shield settings. Private-tab UI is also not yet exposed.
- Privacy dashboard showing blocked requests and per-site controls.
- Planned: backup and restore for bookmarks/settings (never export passwords or session cookies).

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
- `docs/ROADMAP.md` — staged implementation and acceptance criteria.
- `app/` — Android application source, resources, and JVM tests.

## Status (2026-12-28)

- Active implementation branch: `feature/browser-foundation`; work is kept separate from `main`.
- The browser shell includes URL-only navigation, saved-site shortcuts, up to eight UI tabs, private-tab session exclusion in persistence, selectable light/dark UI, a basic reader view, request filtering, DownloadManager integration, media metadata suggestions, and fullscreen video handling.
- Navigation and download URLs use a shared strict HTTP(S) policy. Restored sessions now apply the same validation before reloading saved URLs.
- Filter subscriptions are cached privately and refreshed as a staged update with rollback protection. The blocker is intentionally a lightweight subset, not a complete EasyList-compatible engine.
- Download retry validates the stored URL and reuses the current user-agent and available cookies; expiring or POST-only URLs may still fail.
- An adaptive Kingdom Browser launcher icon is included.
- Android CI run 52272531477 completed successfully for app-code commit f53d24d546d0ff69fb9e2d37e8a5d7c33cec7ec3 (debug APK assembly and JVM unit tests). Later commits in this branch update documentation and CI workflow behavior; a fresh run for the final branch head has not yet completed.
- The app currently uses the Android System WebView provider (Chromium-based), not a separately bundled Chromium engine. The current engine decision is to keep Android System WebView for the low-memory-first release; it is Chromium-based, while a separately bundled Chromium fork is intentionally out of scope unless a future size/memory/security review justifies it.
- A full accessibility review and physical-device validation on low-memory phones (rapid tab switching, background memory trimming, download edge cases, fullscreen/orientation, and UI responsiveness) remain required.

This repository is still an engineering build, not a release-ready APK. Do not treat CI success as a substitute for testing on the target phone.
