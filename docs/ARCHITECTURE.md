# Architecture — Kingdom Browser

## Engine
Use Android System WebView, a Chromium-based engine updated by the Android WebView provider. This is not a full Chromium fork and does not support desktop Chrome extensions.

## Application layers
- Presentation: Jetpack Compose, navigation, theme and accessibility.
- Browser core: WebView host, navigation policy, tabs, permissions and fullscreen.
- Privacy: request filtering, filter lists and per-site exceptions.
- Downloads: Android DownloadManager adapter, local SQLite metadata store, progress/status mapper and file actions.
- Metadata: provider-neutral title search, candidate ranking, user confirmation and local cache.
- Platform: Android storage, biometric/device credential, file picker, share intents and lifecycle.

## WebView security baseline
- Enable JavaScript only for browsing compatibility.
- Enable Safe Browsing when available; prefer HTTPS.
- Never bypass SSL errors with proceed().
- Restrict file/content access and avoid arbitrary JavaScript bridges.
- Validate external schemes/hosts and never expose private app files to websites.
- Use explicit permission prompts and keep release WebView debugging disabled.

## Download architecture
Use Android DownloadManager for supported HTTP(S) downloads. Persist the returned manager ID and metadata in app-private SQLite. Query DownloadManager on a background dispatcher; expose normalized pending/running/paused/success/failed states and byte progress to Compose. Do not poll on the main thread. File open/share/delete/cancel/retry actions must validate the record and destination, and must report unavailable or stale files clearly.

## Metadata-assisted Series Organizer
The filename parser is the first source of evidence, not the final authority. Extract probable series title, season, episode, release tags and extension. A provider interface keeps the app independent from any one API:
- Anime provider: AniList primary; Jikan and/or Kitsu fallback.
- TV/drama provider: TVmaze for show/episode metadata; TMDb optional for broader show/season artwork, requiring user-supplied API configuration and terms review.
- Each provider returns canonical title, alternate titles, provider ID, poster/banner references, episode count where available, source and attribution/usage metadata.
- Normalize punctuation, language suffixes and common release-group tokens before lookup.
- Rank results using title similarity plus parsed season/episode context. Never silently choose a weak or ambiguous result.
- Show a compact confirmation picker when confidence is low or multiple candidates are close. User correction becomes a local alias mapping.
- Persist selected provider/type/ID and canonical metadata in SQLite. Cache successful and negative lookups with expiry; use throttling, timeout, retry-after and offline fallback.
- Store artwork in app cache and keep its source/provider attribution. Do not download unrelated logos/posters or assume every title has a logo. Prefer provider poster/banner, then website favicon, then user-selected artwork.
- Organize files using canonical series name and season, but preserve original filenames unless the user confirms a rename.
- Unknown specials and uncertain episode numbers go to Needs review; never invent episode numbers.

API keys must not be hard-coded or committed. AniList/Jikan/Kitsu are candidate anime metadata sources; API terms and rate limits must be respected. TVmaze/TMDb usage and attribution/licensing must be reviewed before release.

## Locked Vault
A metadata flag or hidden folder is not protection. Use authenticated encryption with random per-file keys wrapped by Android Keystore; unlock through Android biometric/device credential. Define recovery and uninstall behavior before shipping.

## Data and testing
Keep browsing and the download library useful offline. Unit-test filename parsing, title normalization, candidate ranking, season/episode sorting, migration and path sanitization. Instrument-test DownloadManager lifecycle, file actions, artwork cache and biometric vault. Avoid network calls on the UI thread.

## CI and release
GitHub Actions builds debug APK and runs JVM tests. Never commit signing keys, API keys or local.properties.


## Download Library status and actions checkpoint
The Compose Download Library polls Android DownloadManager only while its dialog is visible. Queries run on Dispatchers.IO and map platform states to Waiting/Downloading/Paused/Completed/Failed/Unknown with a percentage when total bytes are known. Active downloads can be cancelled with DownloadManager.remove; completed downloads open through getUriForDownloadedFile and an ACTION_VIEW intent with read permission. The UI does not assume every MIME type has a handler. Completed files can be shared; failed records can retry when a stored source URL is still valid. Manual series/season/episode correction and local search are implemented. Retry remains best-effort for expiring URLs or requests that require POST/custom headers.


## Live metadata provider adapters
`MediaMetadataRepository` performs title-only HTTP lookups on Dispatchers.IO. Anime search uses AniList GraphQL first and queries Jikan then Kitsu only when the preceding provider has no candidates. TV-series search uses TVmaze. Requests use finite connect/read timeouts, JSON headers and a descriptive User-Agent; cancellation is rethrown rather than converted into a provider warning. No downloaded media bytes are uploaded.
Provider results are converted into the provider-neutral candidate model, ranked locally, and displayed for explicit user selection. The app persists provider ID, canonical title, year and artwork URL reference only after the user selects a candidate and saves the editor. Schema v2 migration adds nullable columns without dropping existing downloads. Artwork fetching, bounded HTTPS caching and thumbnail display are implemented. TMDb integration and provider-attribution presentation remain future work.


## Artwork cache and tab host
Provider artwork references are fetched only on demand by `ArtworkCache`. The cache is bounded, stored under app cache (not persistent user media), accepts HTTPS raster images only, rejects insecure redirects and caps each image size. Download Library thumbnails decode downsampled bitmaps to limit memory pressure. Losing the cache does not affect stored media metadata.
The Compose browser host now keeps a WebView map keyed by stable BrowserTab IDs. Switching tabs detaches the inactive AndroidView from the UI while retaining its WebView object in memory; closing a tab stops and destroys its WebView. Tab metadata now persists across process death through the versioned session codec described below. Full WebView history/form restoration and private browsing semantics with isolated cookies/storage are not implemented.


## Browser session persistence
The browser serializes a versioned snapshot of non-private tab metadata (stable ID, HTTP(S) URL, title and selected tab) into app-private SharedPreferences. Restore rejects non-HTTP(S), hostless and user-info-bearing URLs. Malformed/unknown-version snapshots are ignored and a blank tab is created. This does not serialize WebView navigation history, page form state or authenticated sessions; Android WebView owns cookies and page state. Private tabs are excluded from persistence. The session codec is pure Kotlin and covered by JVM tests.


## Network filter engine and subscriptions
`BasicBlocker` supports a bounded subset of Adblock Plus network syntax: domain anchors (`||domain^`), wildcards, separator tokens, exception rules, hosts-file entries, common resource types, and third-party/same-site constraints. The WebView request hook supplies the top-level page URL, main-frame flag and Accept header. Main-frame navigation is never blocked. EasyList and EasyPrivacy are downloaded only over HTTPS, with bounded timeouts, redirects and 5 MiB per-list size limits; downloaded text is cached under app-private files and reused offline. Custom rules are persisted in app-private preferences.

This is intentionally a lightweight subset, not a full EasyList engine. Cosmetic rules/scriptlets and unsupported options (including domain-scoped rules) are ignored. The parser must not claim compatibility beyond the covered syntax. Filter lists are external data and should be treated as untrusted input; matching uses bounded line length and compiled regular expressions.

Rule memory is capped at 30,000 compiled rules; individual rule lines over 2,000 characters are rejected. Updates build an immutable rule snapshot so WebView interception reads remain low-contention.


## Privacy controls
Per-site ad-block exceptions are stored in app-private preferences and reloaded into the request filter on startup. The current-site Privacy Shield action toggles the exception and persists the updated set. Clear Browsing Data is destructive and requires confirmation; it clears WebView cache/history/form data for retained tabs, cookies and Web Storage. It may sign users out of websites. This does not clear DownloadManager files or the Download Library database.


## Website shortcut icons
WebChromeClient page icons are cached as PNG files under app-private `files/favicons`, keyed by SHA-256 of the page URL. The cache is bounded to 64 most recently modified files. The shortcut grid loads icons only for saved URLs and falls back to a generic globe when no icon is available. Icons are optional website-provided assets; the browser does not assume every site exposes one.


## WebView memory pressure
A process-wide in-app registry tracks retained tab WebViews and the active tab ID. On Android `TRIM_MEMORY_RUNNING_LOW` and `onLowMemory`, all inactive WebViews are stopped, detached and destroyed; their URL/title records remain in the browser session store so they can be recreated on demand. This bounds retained page memory on low-RAM devices, at the cost of losing background WebView history, form state and in-page state. The selected WebView is not destroyed by this policy.


## Reader mode
Reader mode asks the active WebView for the document title and `document.body.innerText`, caps extracted text at 30,000 characters, and displays it in a scrollable native dialog. It is a basic text-only extraction rather than a full readability algorithm; page clutter may remain and layout/images are not preserved. The source webpage is not rewritten.


## WebView navigation and origin isolation
Top-level navigation remains restricted to valid HTTP(S) URLs. Only explicit `tel:`, `mailto:` and `sms:` targets are delegated to Android's chooser; unknown/custom schemes and embedded URL credentials are blocked. WebView local file access, content URI access, file-to-file access and universal file URL access are disabled. Mixed content is blocked. Third-party cookies are disabled while first-party cookies remain enabled for ordinary website compatibility. Camera/microphone permission requests and geolocation prompts are denied by default; no runtime device permission is silently granted.


## Architecture decision record — browser engine
- Decision: retain Android System WebView as the rendering engine for the current Kingdom Browser release; do not embed an independent Chromium fork in this low-memory-first app.
- Rationale: Android System WebView is already Chromium-based, receives engine/security updates from the Android WebView provider, avoids shipping a second large browser engine, and reduces APK size, RAM pressure, build complexity and ongoing Chromium security maintenance. This aligns with the primary Redmi 13C responsiveness goal.
- Trade-offs: no desktop Chrome extension support and less control over engine version/features than a bundled Chromium fork. A separately bundled engine would require a new product decision and dedicated size, memory, update and security budgets; it is not a remaining blocker for the chosen WebView architecture.

## Implementation status correction — 2026-12-28
- Download Library live status/progress, cancel/open/share/retry and manual media metadata editing are implemented in the app; retry remains best-effort for expiring or authenticated URLs.
- AniList/Jikan/Kitsu anime lookup and TVmaze series lookup are implemented with explicit user confirmation. TMDb integration remains unimplemented.
- Artwork HTTPS cache and thumbnail display are implemented; cache is disposable and provider attribution/review remains part of release hardening.
- Tab metadata persistence and strict URL restore validation are implemented. Full WebView history/form/session restoration is not. Private-tab persistence exclusion exists, but a user-facing private mode with isolated cookies/storage is not implemented and must not be advertised as incognito.
- Light/dark theme selection is implemented and persisted. Accessibility/contrast testing and physical-device checks remain open.
- The filter engine remains a tested syntax subset, not full EasyList compatibility. Transactional update rollback now preserves the backup file if restoration itself fails.
- Encrypted vault, file relocation/secure storage, backup/restore, full accessibility and target-device release testing remain outstanding.
