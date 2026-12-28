# Product Specification — Kingdom Browser

## 1. Product goal

A mobile-first Android browser for people who regularly use media and streaming websites. The experience should reduce intrusive advertising and pop-ups, make saved sites one tap away, and keep browser controls reachable with one hand.

## 2. Primary user journeys

### Open a website
1. User taps the address field.
2. User pastes or types a complete URL.
3. App validates and normalizes the URL.
4. A valid HTTP/HTTPS URL opens in the current or a new tab.
5. Plain text is not silently sent to a search provider. Show a clear “Enter a website address” validation hint.

### Save and revisit a website
1. User opens a website.
2. User taps Save.
3. App stores URL, page title, favicon (when available), and optional folder.
4. Home screen displays a site tile.
5. Tapping the tile opens the saved URL.

### Download
1. User taps a real download link or download action.
2. App shows filename, source host, and destination/permission information.
3. User confirms where required.
4. Download runs through Android DownloadManager where compatible.
5. Ordinary files are stored separately from series episodes.
6. Episode-like filenames are classified into a series folder and optional season folder.
7. Episode lists sort by season/episode number, regardless of download completion order.
8. Download history shows progress, completion, failure, and open/share actions.
9. Ambiguous series names can be corrected manually before or after download.

### Control privacy
1. User opens the shield panel.
2. User sees tracker/ad request counts and current site protection state.
3. User can pause protection for the current site or manage filter lists.
4. Site exceptions are explicit and reversible.

## 3. Main screens

- Home: URL bar, saved website tiles, recent tabs, quick actions.
- Browser: page content, compact top address/security row, bottom navigation/actions.
- Tabs: card grid/list, close, switch, private-tab indicator.
- Downloads: active/completed/failed items and file actions.
- Bookmarks/Website Library: saved sites, folders, edit/reorder.
- Privacy dashboard: protection status, blocked request count, filter subscriptions, site exceptions.
- Reader: simplified article view when extraction is supported; font size, width, theme, progress.
- Settings: appearance, startup, downloads, privacy, permissions, data, backup/restore, about.

## 4. Navigation

Bottom navigation should prioritize one-handed access: Home, Tabs, Downloads, Library, Settings. While browsing, show Back, Forward, Home, Tabs, and Shield in a compact bottom control surface. Avoid placing every action permanently on screen; use overflow menus.

## 5. Visual direction

- Dark-first interface with optional light theme.
- Neutral charcoal surfaces, high-contrast text, restrained amber accent.
- Spacious cards, clear typography, consistent 8dp spacing scale.
- Large touch targets (prefer 48dp minimum).
- Bottom sheets for tab actions, site permissions, and blocker controls.
- Avoid intrusive feed/news content by default; user can opt into a start-page widget later.

## 6. Ad/content blocking policy

- Provide built-in blocking; do not market it as guaranteed 100%.
- Use maintained, license-compatible filter sources (review each list's license and attribution requirements).
- Parse/compile filters off the UI thread and cache compiled rules.
- Apply blocking before requests where the WebView API exposes the request.
- Include domain allowlists, per-site pause, filter update status, and false-positive reporting.
- Never block first-party media or essential requests indiscriminately.
- Explain limitations for same-origin/server-inserted ads, DRM players, and content that cannot be inspected by WebView request callbacks.

## 7. Privacy and data

- Local-first storage.
- No account required for the first release.
- No analytics by default.
- Incognito data is isolated from regular history/bookmarks and cleared when all private tabs close.
- Do not persist passwords, cookies, or authentication tokens in app-managed backups.
- Clear browsing data controls: history, cache, cookies/site data, downloads metadata, and permissions (with clear descriptions).

## 8. Accessibility and performance

- Support TalkBack labels, scalable text, and system contrast.
- Keep scrolling and tab switching smooth on entry-level devices.
- Avoid loading remote home content automatically.
- Use lazy lists and lifecycle-aware WebView cleanup.
- Bound tab memory; allow discarding inactive tabs and restoring their URL later.

## 9. Non-goals for the first release

- Desktop Chrome extension installation.
- Full Chromium fork or custom browser engine.
- Cloud sync/accounts.
- VPN or system-wide network filtering.
- Circumventing DRM, paywalls, geo-restrictions, or login controls.
- Guaranteed removal of every video or server-inserted advertisement.

## 10. Release acceptance

A release candidate must pass navigation, URL validation, tab lifecycle, downloads, blocker exceptions, private mode cleanup, permissions, backup/restore, accessibility smoke tests, and APK installation tests on a low-memory Android device.


## 11. Additional quality-of-life features
- QR scanner that validates and previews a URL before opening it.
- Translate page, read aloud, find in page, desktop site, share, and print/save PDF.
- Site permission center for camera, microphone, location, notifications, and file chooser.
- HTTPS/security indicator and Safe Browsing warnings.
- Import/export bookmarks and settings backup.
- Android Autofill Framework integration only; the browser must not harvest or expose passwords.
- Optional split-view where device/window support allows it.
- Download queue with clear source, progress, and file actions.
- Compatibility mode and per-site blocker diagnostics.
- No forced news feed, AI feature, VPN, or background telemetry; optional additions must be opt-in and have a clear privacy explanation.


## 12. Smart Download Library
- Ordinary files (PDF, images, archives, APKs, standalone videos, documents) go to `Downloads/Kingdom/Files`.
- Recognized series episodes go to `Downloads/Kingdom/Anime & Series/<Series>/Season NN`; unknown season goes directly inside the series folder.
- Parse common filename patterns: `S01E02`, `1x02`, `Episode 02`, `Ep 02`. Detection is a suggestion; user can correct the series/season/episode metadata.
- Library ordering uses numeric season and episode values, not file creation time, download start time, or completion time. Missing episode numbers are shown in an Unsorted/Needs review group rather than guessed.
- Preserve original filenames by default; offer safe rename to `S01E002 - Original Title.ext` only after user confirmation.
- Each series can have optional artwork/logo and favicon metadata. Use website-provided favicon or user-selected image; do not fabricate or scrape copyrighted poster art from unrelated sources.
- Download queue supports pause/resume where Android DownloadManager/provider permits, retry, cancel, open, share, move, and integrity/size details.
- Locked files live in a separate encrypted private vault, not merely a hidden folder. Encrypt file contents with a random per-file key wrapped by Android Keystore; unlock with device credential/biometric prompt; never log vault names, paths, keys, or contents. Export/decrypt only after explicit user confirmation.
- Public downloads remain ordinary user-accessible files. Locking is opt-in and must explain that uninstall/device reset recovery depends on the user's recovery choice.


## Persistent Download Library (initial)
- Store download metadata in app-private SQLite, keyed by Android DownloadManager ID.
- Show filename, series/season/episode, and destination folder in the in-app library.
- This first screen is metadata-only; progress, retry/cancel, open/delete, manual corrections and artwork are later work.
- A metadata flag is not file encryption. Locked Vault requires authenticated encryption and Android Keystore-protected keys before release.
