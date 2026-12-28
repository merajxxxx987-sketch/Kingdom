# Architecture — Kingdom Browser

## 1. Engine decision

Initial engine: Android System WebView, which is Chromium-based and updated through the Android System WebView provider on supported devices.

This is intentionally not a full Chromium fork. A fork requires ongoing security patch integration, a much larger build pipeline, and substantial storage/CI capacity. Android WebView gives a practical first release while keeping the rendering engine Chromium-based.

Important limitation: Android WebView does not provide desktop Chrome extension installation. Browser-native features such as content blocking, downloads, tabs, and reader mode must be implemented by this app.

## 2. Proposed application layers

- Presentation: Jetpack Compose screens, navigation, theme, accessibility.
- Browser core: WebView host, tab lifecycle, navigation policy, permissions, fullscreen/custom views.
- Privacy: request filter engine, filter-list repository, per-site exceptions, counters.
- Downloads: DownloadManager adapter, notifications, download database.
- Data: Room database for bookmarks, folders, history metadata, downloads metadata, settings.
- Platform: Android permissions, file picker, share intents, lifecycle, connectivity.

## 3. Suggested module boundaries

Initial single-application Gradle project, with packages separated by responsibility:
- app/ui/
- app/browser/
- app/tabs/
- app/bookmarks/
- app/downloads/
- app/privacy/
- app/data/
- app/settings/
- app/platform/

Split into Gradle modules only when build complexity or ownership justifies it.

## 4. WebView security baseline

- JavaScript enabled only for normal browsing compatibility; explain that websites execute untrusted scripts.
- Safe Browsing enabled when available.
- HTTPS preferred; show clear warnings for certificate errors and never silently proceed.
- Never override SSL errors with proceed().
- Restrict file/content access and universal file URL access.
- Avoid addJavascriptInterface for arbitrary websites.
- Handle external intents with scheme and host validation.
- Do not expose local app files to web content.
- Use WebChromeClient permission callbacks with explicit user decisions.
- Handle downloads with validated URLs and Android system facilities.
- Keep WebView debugging disabled in release builds.
- Use a separate private-browsing data strategy; do not assume a normal WebView can be made incognito simply by hiding history.

## 5. Content blocker design

- Native filter-list repository with version, source URL, license/attribution metadata, update timestamp, and enabled state.
- Compile filters away from the main thread.
- Evaluate request URL, top-level site, resource type, and exception rules when the WebView callback provides sufficient context.
- Use WebViewClient.shouldInterceptRequest as a best-effort enforcement point; document that it does not expose every browser request or every network layer.
- Return no synthetic empty response for blocked resources unless the behavior is well-defined; use the supported blocking response pattern and test media compatibility.
- Add cosmetic filtering only as an optional, site-compatible enhancement; it cannot be assumed to work uniformly.
- Provide per-site allowlist and emergency disable control.

## 6. Download architecture

Use Android DownloadManager for standard HTTP(S) downloads where suitable. Validate scheme, filename, MIME type, and source; use system notifications and user-visible destination handling. For unsupported cases, show a clear error instead of silently scraping or bypassing access controls.

## 7. Data model (initial)

- Bookmark(id, url, title, faviconRef, folderId, createdAt, sortOrder)
- BookmarkFolder(id, name, sortOrder)
- BrowserHistory(id, url, title, visitedAt)
- DownloadRecord(id, url, fileName, mimeType, status, bytesDownloaded, totalBytes, createdAt)
- SiteRule(id, host, protectionEnabled, createdAt)
- FilterSubscription(id, name, sourceUrl, license, enabled, version, updatedAt)
- BrowserSettings(key, value)

Private sessions should not be written to regular BrowserHistory. Avoid storing cookies or passwords in these entities.

## 8. Testing strategy

- Unit tests: URL parser, domain matching, filter exceptions, bookmark sorting, settings.
- Instrumented tests: WebView navigation, tab lifecycle, permission prompts, downloads, fullscreen.
- Compatibility tests: common media sites, redirects, pop-up attempts, login pages, video playback.
- Security tests: invalid schemes, mixed content policy, SSL errors, malicious redirects, file URL access.
- Performance tests: memory usage with multiple tabs, cold start, scroll smoothness.

## 9. Build and release

- GitHub Actions builds debug APK on pull requests.
- Release builds require signing secrets stored only in GitHub Actions secrets.
- Never commit keystore files, passwords, API keys, or local.properties.
- Produce checksums and release notes for signed APK artifacts.


## Implementation checkpoint — 2026-12-28
The initial Android app now wires WebView's file chooser callback to Android's activity result picker and attaches HTML video custom views to the Activity decor view for fullscreen playback. These are MVP hooks and still require device testing, including rotation/back behavior and websites with multiple upload fields.

The initial blocker supports enable/disable and an in-memory host allowlist. It is a small starter domain list only; do not market it as equivalent to Brave Shields, uBlock Origin, or full EasyList support. The next blocker milestone is a tested filter-list parser with explicit source/license attribution, update policy, first-party/third-party request context, and false-positive controls.


## Smart Download Library
The first implementation adds a pure Kotlin classifier and folder planner. Ordinary files are routed to `Kingdom/Files`; common episode filename patterns are grouped under a sanitized series/season path. A stable numeric episode comparator prevents completion time from changing episode order.

This initial integration uses Android DownloadManager and preserves the suggested original filename. It does not yet provide a persistent Room-backed download catalog, editable metadata, artwork/logo display, or a locked vault. Those are separate milestones. The future locked vault must use authenticated encryption with per-file keys protected by Android Keystore and Android biometric/device-credential authentication; a boolean lock flag or hidden directory is not secure file locking.


## Persistent Download Library implementation
A local SQLite helper stores DownloadManager ID, filename, MIME type, source URL, series/season/episode metadata, destination folder and creation timestamp. The browser inserts a row only after Android DownloadManager returns an accepted ID. The in-app library currently renders these persisted metadata rows.

The current library does not yet query live DownloadManager progress/state, open or delete files, cancel downloads, edit series metadata, or show artwork. The `locked` column is reserved metadata only; it does not encrypt or protect the file. Do not expose it as a security feature until the encrypted vault is implemented.
