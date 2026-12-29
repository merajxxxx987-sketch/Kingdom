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
- `app/` — Android application source, resources, and JVM tests.

## Status (2026-12-29)

- Active implementation branch: `feature/browser-foundation`; all work remains separate from `main`.
- Browser shell includes URL-only navigation, saved-site shortcuts, up to eight tabs, light/dark theme, basic Reader Mode, request filtering, DownloadManager integration, media metadata suggestions and fullscreen video.
- Incognito uses a dedicated Android process and WebView data-directory suffix on Android 9+; profile cleanup, isolation and lifecycle still need Redmi 13C verification.
- Navigation and download URLs use a shared strict HTTP(S) policy. Session restore applies the same validation before reloading saved URLs.
- Filter subscriptions use staged updates with rollback protection. The blocker is a supported subset, not a full EasyList-compatible engine.
- Download retry validates the stored URL and reuses the current user-agent and available cookies; expiring or POST-only URLs may still fail.
- Settings/bookmark backup and restore v1 is implemented. It does not include passwords, cookies, history, tabs, downloads or downloaded file contents.
- The most recent completed PR CI run passed build, JVM tests and Lint for the prior PR merge commit; the push run for the current branch head was cancelled. A fresh branch-head CI run is required. See [docs/CURRENT_STATUS.md](docs/CURRENT_STATUS.md).

## Release status

This remains an engineering build, not a release-ready APK. Physical-device acceptance on Redmi 13C, final code audit and accessibility/performance checks remain required. The debug APK uploaded by CI is not a signed release APK. Do not merge PR #1, modify `main`, publish a release or create a Final APK without explicit user approval.
