# Kingdom Browser

A Chromium-based Android browser focused on clean media browsing, privacy, downloads, and one-handed usability.

> Working product name: Kingdom Browser. Branding can be changed later without changing the package architecture.

## Product direction

- Chromium-based browsing through Android System WebView (the initial engine).
- Built-in, configurable content blocker using network request filtering and maintained filter lists.
- URL-only address entry by default: typed search phrases are not submitted to a search engine.
- Website Library with saved site icons, titles, URLs, and quick launch.
- Multi-tab browsing, private tabs, download manager, video fullscreen, reader mode, dark/light themes, and site permissions.
- Privacy dashboard showing blocked requests and per-site controls.
- Backup and restore for bookmarks/settings (never export passwords or session cookies).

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
- Room for bookmarks, site metadata, download records, and preferences.
- A native request-filtering layer with user-configurable filter subscriptions.
- DownloadManager integration with explicit storage and notification handling.

Android System WebView is Chromium-based but is not the full desktop Chrome browser and does not support installing desktop Chrome extensions. The first release will provide native blocker features rather than promise extension compatibility.

## Repository map

- `docs/PRODUCT_SPEC.md` — product requirements and UX.
- `docs/ARCHITECTURE.md` — app modules, security boundaries, and engine decisions.
- `docs/ROADMAP.md` — staged implementation and acceptance criteria.
- `app/` — Android application (to be scaffolded in the implementation phase).

## Status

- Product specification, architecture, and roadmap are documented.
- Android Compose project scaffold and an initial WebView browser shell have been committed to `feature/browser-foundation`.
- Initial DownloadManager, fullscreen video callback, web file chooser, blocker enable/disable and in-memory per-site allowlist are implemented as early features.
- JVM tests cover URL validation, starter blocker matching/allowlist, and tab metadata state.
- URL-only entry, local website shortcuts, a starter domain blocker, and a basic DownloadManager hook are present as early implementation work.
- GitHub Actions workflow is defined, but no run is currently visible; build success is not verified.
- True multi-tab management, robust filter lists, persistent per-site settings, full permissions UX, private browsing, and several advanced features remain incomplete. Fullscreen and file chooser code still need device validation.

This is an early development build, not a release-ready browser or APK.
