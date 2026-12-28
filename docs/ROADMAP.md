# Development Roadmap — Kingdom Browser

## Phase 0 — Repository foundation
- [x] Create project README and product/architecture/roadmap documentation.
- [x] Add Android Gradle project scaffold (Compose + Chromium-based Android WebView).
- [x] Add browser shell, URL-only validation, starter blocker and download listener.
- [x] Add Android CI workflow.
- [x] Verify CI for the current implementation checkpoint (Android CI run 52254389074: success for commit 98af81a55432f8e7748f8126e8051a1d516b1992).

## Phase 1 — Usable browser shell
- [ ] Finish Compose app shell and dark/light theme.
- [ ] Website Library with favicon/title capture.
- [x] Add UI-independent tab metadata store.
- [ ] Connect retained WebView instances and tab switcher UI.

## Phase 2 — Downloads and media experience
- [x] Android DownloadManager integration and separate ordinary/episode folders.
- [x] Common episode filename parsing and deterministic numeric sorting helpers.
- [x] SQLite-backed Download Library metadata and basic list.
- [ ] Query DownloadManager for live progress/state; add open/share/cancel/retry actions.
- [ ] Add manual series/title/season/episode confirmation and correction.
- [ ] Add metadata lookup provider layer for anime, TV series and dramas.
- [ ] Add artwork matching, user confirmation, and local image cache.
- [ ] Add encrypted private vault using Android Keystore and biometric/device credential authentication.
- [ ] Real-device test fullscreen video, file chooser and downloads.
- [ ] External intent safety and reader mode.

## Phase 3 — Metadata-assisted Series Organizer
- [ ] Filename parser extracts probable title, season, episode, release tags and extension.
- [ ] Search anime metadata using AniList first, with Jikan/Kitsu fallback; use TVmaze for TV series and TMDb only when its API key/configuration and usage terms are accepted.
- [ ] Normalize alternate titles and rank candidates; never silently auto-assign a low-confidence match.
- [ ] Ask user to confirm ambiguous matches; persist provider ID, canonical title, aliases, poster/banner URL and attribution/source.
- [ ] Cache metadata and artwork locally; browsing/download organization must remain usable offline.
- [ ] Group by canonical series and season, then sort by numeric episode; keep specials/unknown episodes in Needs review.
- [ ] Artwork must be provider-sourced, user-selected, or website favicon; never scrape arbitrary copyrighted images or treat a logo as guaranteed.

## Phase 4 — Privacy and blocker
- [ ] Review filter-list licenses, implement/test parser and persistent per-site settings.
- [x] Starter domain request blocking and in-memory allowlist.
- [ ] Privacy dashboard, update controls and false-positive diagnostics.

## Phase 5 — Browser quality and release
- [ ] Private tabs, permissions, clear browsing data, backup/restore, tab memory safeguards and accessibility.
- [ ] Security review, device compatibility, APK install tests, signing and release notes.

## Current checkpoint — 2026-12-28
- Repository: merajxxxx987-sketch/Kingdom (Public; do not change visibility).
- Working branch: feature/browser-foundation. PR #1 remains Open and Draft; do not merge without explicit approval.
- Latest known code commit: 98af81a55432f8e7748f8126e8051a1d516b1992.
- Android CI run 52254389074 for that commit: completed successfully. This verifies the current code at that commit only; future commits require their own CI result.
- Implemented: Chromium-based Android WebView shell, URL-only validation, saved shortcuts, starter blocker, tab metadata, DownloadManager integration, episode filename classifier/folder planner, SQLite download metadata and basic library dialog.
- Limitations: single active WebView tab; blocker is not a full filter engine; Download Library does not yet show live progress or file actions; metadata matching/artwork and encrypted vault are not implemented. SQLite locked flag is not security.
- Next coding task: inspect current Activity and download components, then add lifecycle-safe DownloadManager state/progress refresh and file actions. Next organizer milestone: build provider-neutral metadata search/confirmation/cache layer.

## Resume protocol
Before pausing, update this file with branch, latest commit SHA, CI status, known limitations and the exact next task. Never mark a feature complete without build/test evidence.


## Download Library progress checkpoint — 2026-12-28
- Added live status lookup against Android DownloadManager for records currently shown in the Download Library.
- Status refresh runs on Dispatchers.IO while the library dialog is visible and refreshes approximately every 1.5 seconds; the polling effect is cancelled when the dialog closes or the item list changes.
- Library now displays Waiting, Downloading, Paused, Completed, Failed or Unknown, with percentage when Android reports a known total size.
- Added Cancel for active/pending downloads and Open for completed downloads through Android's content URI.
- Share, retry, metadata editing, provider matching and artwork remain pending. The implementation has been committed but must pass its own CI before being considered verified.
- Latest code commit: bde539e3ab84fd671b4e0ccba59dafc1995f9a46.
- Next: inspect CI for this exact commit; fix any build/test errors. Then add safe share/retry and manual series metadata correction.


## Download Library action checkpoint — 2026-12-28
- Completed-download rows now expose Android share-sheet handoff using the DownloadManager content URI with temporary read permission; file bytes are not copied into app memory.
- Failed downloads with a stored source URL now expose Retry. A new Android DownloadManager request is created in the existing relative destination and the existing library row is updated to point at the new DownloadManager ID.
- Retry remains unavailable when the source URL is absent. A remote URL can expire or require refreshed cookies/authorization; the app cannot guarantee every retry will succeed.
- Android CI for commit 2a52270f4df97ebb05cd9b7253a0a958f211d710 completed successfully (run 52255787420). This validates the code at that commit, not later edits.
- Share/retry implementation commit: 858f91670b80ba16c38fe21193c17698ed906eae. Its CI run 52256296421 was queued at checkpoint time; do not mark this code verified until it completes.
- Current Download Library supports live status/progress, cancel, open, share and retry. Manual metadata correction, physical file relocation, provider matching/artwork and encrypted vault remain incomplete.
- No encrypted vault is implemented. The legacy locked field remains metadata only and must not be treated as protection.
- Next: confirm CI for 858f916; add safe manual metadata review and tests before implementing online metadata providers.


## Media filename analysis checkpoint — 2026-12-28
- Added a pure Kotlin filename analyzer that derives probable title, season/episode, year and trailing release-group hints from common video filenames.
- Analyzer strips common resolution/codec/source/audio tags to produce a cleaner metadata search phrase.
- Every result includes explicit confidence: HIGH for season+episode markers, MEDIUM for episode-only markers, LOW when the filename does not contain a recognized episode marker. This is only a parsing heuristic, not a verified anime/show identity.
- Added JVM tests for SxxExx, Episode N, ambiguous year-only names, Windows paths and release-group suffixes.
- New implementation commits: eaa8349032fb5193b144c48961dc4ae797175dcd (analyzer) and 52e5c69857c59729a9b0e3c66509332ce2585096 (tests).
- CI run 52256420203 for the test commit was queued at checkpoint time; analyzer/tests are not verified until it passes.
- Do not auto-rename or move files from this heuristic. Metadata provider matches must still be presented as candidates for confirmation.


## Download Library manual organizer tools — 2026-12-28
- Added manual metadata editor for series/anime title, season and episode. User changes update SQLite organizer metadata and recompute the planned relative folder.
- Added local search across original filename, series title and relative folder in Download Library.
- Manual metadata editing explicitly does not rename or move the physical downloaded file. This avoids pretending that a database path update changes Android DownloadManager's stored file location.
- Existing filenames remain untouched; blank series title returns the entry to the ordinary Files category. Season/episode are optional fields and numeric-only input is accepted in the UI.
- Commits: 5429f2b07cdd473bf53f7966bc403ca5d4a17839 (store metadata update), 59e4a8e4f7862e9f281e3bff5cfadb80c3cc776f (editor UI), a3b6472f21b9c88c1c7de005d6a1571b31676139 (library search).
- CI for these latest changes is running (runs 52257789010, 52257829687 and 52257835549); verify before marking them stable.
- Next engineering work: validate season/episode combinations, add metadata tests, then provider candidate search. Actual physical file relocation requires Android document/MediaStore handling and explicit confirmation.


## Provider-neutral metadata matching foundation — 2026-12-28
- Added provider-neutral candidate data models for AniList, Jikan, Kitsu, TVmaze and TMDb, including provider ID, canonical title, aliases, year, media type and optional artwork URL.
- Added a deterministic local matcher that ranks candidate names using normalized title similarity and optional year hints. It does not make network calls and does not auto-confirm a result.
- Candidate confidence is explicitly labeled HIGH/MEDIUM/LOW. The UI/provider adapters must present candidates and require user confirmation before saving a canonical provider ID or artwork.
- Added JVM tests for alias/title ranking, year mismatch penalty and empty candidate handling.
- Commits: 0ae33dade56422f15537515197d38daf1e90fcff (matcher) and 8db71819d8de0d348fab582ef17ababd2960d430 (tests).
- CI for recent Download Library editor/search and metadata matcher changes is still running/queued. Verify newest branch-head run before considering the batch stable.
- This is the matching foundation only; provider HTTP adapters, rate limiting, offline cache, poster loading and user-facing candidate picker are not yet implemented.


## Metadata provider integration checkpoint — 2026-12-28
- Added live public-catalogue HTTP adapters: AniList GraphQL is the primary anime search; Jikan and Kitsu are sequential fallbacks when AniList returns no candidates; TVmaze is used for TV-series searches.
- Requests send only the filename-derived/search title, use bounded connect/read timeouts, a descriptive User-Agent and JSON responses. No API key is required for these adapters and no key is stored in the repository.
- Search results are ranked by the existing local matcher and shown in the manual Download Library editor with provider and confidence labels. The user must explicitly choose a result; no silent match or automatic rename occurs.
- Database schema version 2 adds provider, provider ID, canonical title, artwork URL reference and year fields with a non-destructive SQLite migration from version 1. The selected candidate is saved only when the user confirms and presses Save.
- Manual season/episode values are now checked for positive integers; season/episode cannot be saved without a series title.
- Limitations: metadata lookup is currently initiated manually from the editor; artwork is stored as a provider URL reference but is not downloaded/cached or rendered yet. TMDb is not connected. Provider terms/rate limits and real-device network behavior still need release review.
- Code commits in this batch: 8881b9bb9982f84a1d889d798e13eab7f231380f (provider adapters), aa6e24758688208c0d88c6905bbc02bee20452d (search/confirmation UI), 24d443271d6e1298d1d0cc35d831a8eb80340a73 (network/parser hardening), 69d47ecf487103517fbf510659cd6ce4357a9e04 (SQLite migration), c6cad2c0bdbea5f2489eecf5717c6cd1c8fa0a06 (persist confirmed metadata).
- Latest verified baseline before this batch: commit 8128bac8f162556420134410d10c5a92e0c8f930 passed Android CI run 52257963861 (debug APK + JVM unit tests). This batch needs its own head-commit CI.
- Next: run CI for the latest branch head; fix any build/test errors. Then add artwork cache/thumbnail display and retained multi-WebView tab switching, followed by device testing.


## Artwork cache and retained tab checkpoint — 2026-12-28
- Added a bounded 30 MB artwork disk cache in app cache storage. Only HTTPS URLs are accepted; redirects must remain HTTPS; raster image MIME types are allow-listed; each image is capped at 5 MB; connect/read timeouts and cancellation checks are enabled.
- Cached images are decoded at a reduced sample size and shown in Download Library. The provider artwork URL remains in SQLite; cache files are disposable and can be recreated online.
- Connected the existing BrowserTabStore to the browser UI with an 8-tab limit, tab list, new-tab action, switch and close actions.
- WebView instances are retained in memory by tab ID when switching away and destroyed when a tab is closed or the browser composable is disposed. Tab page URL/title metadata updates as navigation completes.
- Tab sessions are currently memory-only and do not survive process death. Private-tab mode, full lifecycle suspension/memory pressure policy, and persisted session restore are not implemented.
- Latest code checkpoint: f9f3fa301aeb1626f96445a0cffdc511853a7236 added GraphQL query construction fix, HTTPS artwork cache and thumbnail UI; ee060ec4234d0cc07779666e4e41928df93cec13 connected tab switching.
- CI for the latest tab integration commit is queued/running; verify the branch-head run before treating this checkpoint as build-verified.

- Follow-up tab fix: when switching to a blank tab, the host no longer falls back to the previous tab's URL; opening a saved shortcut from a blank tab now records the URL in that tab before WebView creation.


## Browser session restore checkpoint — 2026-12-28
- Added a versioned, compact session codec for tab IDs, URLs, titles and selected-tab identity.
- Session data is saved in app-private SharedPreferences whenever tab metadata or selection changes; it is restored when the browser UI starts.
- Restores up to the browser's 8-tab limit and only accepts HTTP(S) URLs with a host and no embedded user-info. Unsafe or malformed URLs are restored as blank tabs rather than loaded.
- Private-tab records are excluded from persistence. No private-browsing mode is exposed yet.
- This restores tab URLs and titles, not the full WebView back/forward history, form state, or authenticated website sessions. Cookie behavior remains controlled by Android WebView.
- Added JVM tests for multi-tab round-trip, selected tab, unsafe URL handling, malformed data, private-tab exclusion and tab limit.
- Implementation commits: e25cb5758d020f0c7aa43c0c5864d2adc470a5d9 (tab store + codec), d55671acdcc50c7de1cd46f4c47cc3427aee7821 (Activity integration), pending test commit.
- CI for previous retained-tab checkpoint remains in progress at the time this batch started. This new session-restore batch must pass its own branch-head CI before it is considered verified.
- Next: verify CI; then test cold-start restoration and WebView memory/lifecycle behavior on a physical Android device.


## Session restore implementation head — 2026-12-28
- Latest branch head after session codec tests and fixture correction: 0971cae940906f9e573c7f6e093c428c68026f49.
- Test suite uses real Kotlin newline escapes for unknown-version and corrupt-payload cases.
- Android CI runs for this batch are queued/in progress (latest push run 52261403292; latest PR run 52261393801). Do not call the batch verified until the head SHA has a completed successful build and test run.
- PR #1 remains Open/Draft/Unmerged; repository visibility remains Public.


## Advanced ad-blocking foundation — 2026-12-28
- Replaced the starter exact-domain matcher with a lightweight Adblock Plus-style network rule parser.
- Supported syntax: `||domain^`, wildcards, separator tokens, exception rules (`@@`), hosts-file entries, common resource types, `$third-party` and `$~third-party`.
- Requests are evaluated with WebView first-party URL, main-frame status and Accept header. Main-frame navigation is not blocked.
- Added EasyList and EasyPrivacy HTTPS subscription downloader with 5 MB per-list cap, bounded timeouts, HTTPS-only redirects, app-private cache and offline reuse.
- Added Privacy Shield controls for updating lists and adding custom rules; custom rules are stored in app-private preferences.
- Unsupported options and cosmetic rules are ignored safely. This is not a full EasyList-compatible engine: domain-scoped rules, scriptlets, cosmetic filters and some option combinations remain unsupported.
- Added unit coverage for rule matching, exceptions, third-party/resource type options, hosts entries, allowlist, rule replacement and unsupported syntax.
- A previous CI run exposed a duplicated malformed tail in MediaMetadataRepository.kt (introduced in the prior metadata query fix); duplicate tail removed at commit 9b64248731149a25eb02c083bf63c665c782ab7c.
- Latest feature commits include 3a4a33f (rule parser), 265f3f2 (subscription downloader), 14cedca (UI), 47558ef (allowlist), f30b902 (tests).
- Current branch-head CI is queued/running; do not call verified until the latest head has successful debug APK build and unit tests.


- Follow-up hardening: immutable rule snapshots, 30,000-rule cap, 2,000-character line cap, and cosmetic-exception syntax rejection.
- Corrected same-site third-party test to match the implemented request-context semantics.


## Privacy controls checkpoint — 2026-12-28
- Per-site ad-block exceptions are now persisted in app-private preferences and restored when the blocker initializes. The Privacy Shield button toggles the current website between allowed and blocked states; removing an exception also removes its persisted entry.
- Added a user-confirmed Clear Browsing Data action for all retained tabs: WebView cache/history/form data, cookies and Web Storage are cleared. The confirmation warns that websites may sign the user out.
- These controls are implemented but are not verified until Android CI completes for the current branch head. Real-device verification is still required.
- Latest feature commits: a6d87d6 (persist site exceptions), 8d8e2ed (correct exception removal), dc3646e (confirmed browsing-data cleanup).
- Next: verify CI; then add explicit per-site permission handling, favicon capture for saved shortcuts, and a WebView memory/lifecycle policy. Encrypted vault, private tabs, reader mode and device testing remain incomplete.


## Website shortcut favicon checkpoint — 2026-12-28
- WebView page icons are now captured and cached in app-private `files/favicons`; saved shortcuts display the cached favicon with a generic globe fallback.
- Favicon cache is bounded to the 64 most recently modified images. Cache is disposable and can be rebuilt as pages are revisited; icon availability depends on the website supplying one.
- Latest code commit: 7e0e05e49acf14ab33080931bd78247099ab5013. CI for this head is pending; do not mark verified until build and unit tests pass.


## Low-memory WebView policy — 2026-12-28
- Added a small WebView registry shared by tab UI and Activity memory callbacks.
- When Android reports `TRIM_MEMORY_RUNNING_LOW` or `onLowMemory`, inactive tab WebViews are stopped, detached, destroyed and removed from the registry. Their tab URL/title metadata remains in the session store; reopening the tab creates a fresh WebView and reloads its URL.
- The currently selected tab is preserved. This intentionally sacrifices background page state/history for memory recovery; this is not full WebView state restoration.
- Cleanup ordering was corrected so Activity disposal destroys WebViews before clearing the registry.
- Latest implementation commit: 49921ccbb7c65eee20e2c618a53912bd8fc61f77. CI and physical low-memory testing are pending.


## Reader mode checkpoint — 2026-12-28
- Added a text-only Reader view for the active page, extracting the document title and visible body text through WebView JavaScript and presenting it in a scrollable Compose dialog.
- Extracted text is capped at 30,000 characters. This is a basic text extraction, not a full readability parser; navigation, repeated page text and other clutter may remain. It does not modify the source page.
- Latest code commits: 2df36c5 (reader extraction/UI), eb35a11 (scroll state import). CI is pending; feature not verified until latest branch-head build/tests pass.


## Retained-tab reload correction — 2026-12-28
- Fixed a tab-switch regression: selecting an already-retained WebView no longer calls `loadUrl` again, so its current page and in-memory back/forward history are preserved.
- A newly created WebView, including one recreated after low-memory trimming, still loads the tab's saved URL once.
- Commit: 7a8b613af8f8df0daa98a2c61b1533ef3eceb824.
- CI for the current head must complete before this correction is considered verified.
- Next: inspect the latest Android CI run, then continue lifecycle and external-navigation safety review. PR #1 remains Draft and unmerged.


## Safe navigation policy — 2026-12-28
- Added a strict navigation classifier: valid HTTP(S) URLs remain in WebView; only explicit `tel:`, `mailto:` and `sms:` links may open Android's chooser; unknown schemes, `intent:`, `file:`, `content:`, `data:`, `javascript:`, malformed URLs and URLs with embedded credentials are blocked.
- External contact handlers are opened only for main-frame navigations. Subframe custom-scheme navigations are denied.
- Added JVM tests for allowed schemes, malformed/oversized URLs, credentials and dangerous/unsupported schemes.
- This is navigation hardening, not a full browser security audit. Website permission requests still need explicit deny/consent handling before camera/microphone/geolocation features are exposed.
- Commits: 61c24d96133cfc414520a82642fb7f39056e3702 (policy), fe4918f8e26e88ad27bdb7a0f6e1b0923c130e09 (tests), af0f80f401314951b57e9596cfcfd67970fe45dc (WebView integration).
- Current head CI must pass before this work is considered verified. PR #1 remains Open/Draft/Unmerged.


## CI compile-error correction — 2026-12-28
- Inspected failed Android CI logs and corrected all three WebView cleanup assignments that attempted to set the non-null `webViewClient` property to null; cleanup now installs a neutral `WebViewClient()`.
- Corrected the Clear Browsing Data confirmation dialog's missing Compose lambda brace.
- These were compiler errors in the previous head; verify the newest branch-head Android CI build and JVM tests before calling the branch healthy.
- Fix commit: 9af966900f5d05e786cc20b861c89d6fddbbb6b6.


## Website device-permission default deny — 2026-12-28
- Explicitly deny WebView camera/microphone permission requests and geolocation prompts; geolocation is also disabled in WebSettings.
- No Android runtime permission is requested or silently granted. A future consent flow must show the requesting origin and separately request Android runtime permissions before granting.
- This keeps sites from accessing device sensors through the current browser shell; file chooser and media playback behavior remain separate features.
- Commits: e02cbc501f4d8a439b1271d23be3987bbc28e58e and 1cd87650f1aed7d203e3d9f73635575dec00f903.
- Verify current branch-head CI before treating the permission policy as build-verified.


## WebView origin isolation hardening — 2026-12-28
- Disabled WebView file URL access, file-to-file URL access, universal file URL access and direct content URI access. The system file picker remains a separate user-initiated upload flow.
- Disabled third-party cookies while retaining first-party cookies for normal site sessions.
- Kept mixed content blocked and Safe Browsing enabled.
- Added the missing explicit BitmapFactory import used by artwork thumbnail decoding.
- Navigation policy and device permission default-deny are documented above. CI is still pending on the latest head; do not treat this as build-verified until the current branch-head workflow passes.
- Commit: 6eedc4dc0b9a9321cbe367db72b5215748f90652.

## Bug-audit checkpoint — 2026-12-28
- Latest branch-head CI exposed four Kotlin compile blockers: three invalid newline character escapes in BrowserSessionCodec and an unsupported WebSettings.geolocationEnabled property. Replaced the codec delimiters with real newline characters and removed the unavailable property; geolocation remains explicitly denied through WebChromeClient.onGeolocationPermissionsShowPrompt.
- Manual navigation review found that opening a URL from Home could leave a retained WebView on its previous page. Home navigation now explicitly loads the new URL into the retained WebView; newly created tabs continue to load their stored initial URL.
- Hardened external contact-link validation against percent-encoded CR/LF characters and added a regression test for mail-header injection-shaped targets.
- BrowserTabStore now rejects a zero-tab configuration and deduplicates restored tab IDs before applying the maximum tab count.
- Added session-codec regression coverage for actual newline characters, Bangla/Unicode titles, delimiters and URL query content.
- Fix commits: 52433f2 (session newline escapes), 2be551d (unsupported WebSettings property), 7850fc4 (retained WebView Home navigation), 23ca9e0 (session round-trip test), e7b2636 (encoded line-break rejection), 58449e1 (policy regression test), 571995f (tab-store invariants).
- The newest head still requires a completed successful Android debug APK build and JVM unit-test run. Do not treat this audit batch as verified until CI passes; physical-device testing is also outstanding.

## Back navigation and request-path performance audit — 2026-12-28
- Replaced inline Android Back branching with a pure BrowserBackPolicy that resolves the topmost UI state first: fullscreen video, media editor, clear-data confirmation, privacy shield, reader, downloads, tab switcher, WebView history, then browser Home. At the blank Home screen it returns NONE, leaving Android's normal Activity back behavior intact.
- Added JVM tests for modal priority, WebView history versus Home, and blank Home behavior.
- Activity lookup now unwraps ContextWrapper layers before checking fullscreen state; this avoids relying on LocalContext being a direct MainActivity instance.
- The visible toolbar Back action now returns to Home when WebView has no previous history instead of appearing unresponsive.
- Optimized ad-block request matching to iterate an immutable rule snapshot without allocating a temporary filtered list for every subresource request. Exception rules still override matching block rules.
- Commits: 1dd3908 (initial Back handler), 53ebd72 (back policy), 478803d (back policy tests), 75acdca (request-path allocation reduction).
- Verification pending: newest Android CI build and JVM tests must pass. Physical Android Back, gesture navigation, video fullscreen, tab-switch and low-memory behavior still require device testing.

- Follow-up history fix: WebViewClient.doUpdateVisitedHistory increments a Compose-observed navigation revision and updates the active tab URL. This makes same-URL pushState/hash/history changes refresh the Android Back decision instead of incorrectly falling through to Home.
- Download cancellation now removes its Download Library metadata row after asking DownloadManager to remove the active task; previously the stale row could remain with no matching DownloadManager status.
- Follow-up commits: cd9fb3d (history revision), 9ef71c7 (cancelled-download cleanup). Latest CI remains pending.

## Download filename safety audit — 2026-12-28
- Found that organizer metadata could preserve slash/backslash path segments from a suggested download filename. Since retry builds its destination from the stored name, an unsafe name could reach a later destination path.
- Added DownloadOrganizer.safeFileName: strips path components, replaces separators/control characters, trims unsafe leading/trailing dots and caps the filename length. Both the first DownloadManager destination and SQLite metadata now use the sanitized name, so Retry uses the same safe value.
- Added a regression test for traversal-like slash/backslash filenames. Commits: 1452e7a (sanitizer), c121881 (persist safe name), 2fc4602 (Kotlin escape correction), 7aca59f (regression test).
- Android CI for the latest branch head is pending; no build/test success is claimed yet.

## WebView crash recovery and download-origin hardening — 2026-12-28
- Added WebViewClient.onRenderProcessGone handling. A dead renderer's WebView is removed from the tab registry, detached and destroyed; the active tab recreates a fresh WebView instead of retaining an unusable instance.
- Activity lookup for website file picker and video fullscreen now unwraps ContextWrapper layers rather than assuming LocalContext is directly MainActivity.
- DownloadManager requests now accept only validated credential-free HTTP(S) URLs; custom, file, javascript and other schemes are rejected before enqueue.
- Corrected an over-escaped filename sanitization regex so it removes control characters and path separators, and added a control-character regression assertion.
- Commits: 58c61df (renderer recovery and Activity lookup), 2c711d2 (regex correction), 2253102 (control-character regression test), 627c2e8 (safe download URL policy), 61eabfa (download URL tests), 32e0b32 (download listener enforcement).
- Current CI runs are queued/in progress; verify latest branch-head debug APK build and JVM tests before considering this batch validated. Renderer crash, fullscreen, file picker and low-memory behavior still require physical-device testing.

## Download and WebChrome callback resilience — 2026-12-28
- Website download requests now attach the current WebView cookie header when available, alongside the user-agent, improving downloads from sites that require an active signed-in session. This does not guarantee success for expiring signed URLs, POST-only downloads, or sites with additional custom headers.
- File-picker callbacks now receive an explicit cancellation result if the owning Activity cannot be resolved, avoiding a page-side file chooser callback being left pending.
- Fullscreen video requests are explicitly declined through the WebView callback if the owning Activity is unavailable.
- Commit: 168b760.
- Latest CI for branch head 168b760 is queued/in progress. No CI pass is claimed; device tests are still needed for authenticated downloads, file picker cancellation, fullscreen transitions, and renderer recovery.


## Tab callback and download request lifecycle audit — 2026-12-28
- Fixed download request construction so the optional Cookie header is added independently and DownloadManager notification/destination settings are always applied even when no cookie exists. The previous safe-call chain could skip request configuration or fail Kotlin compilation because the nullable `let` result is Unit.
- Progress callbacks now update the shared progress indicator only when they belong to the currently selected tab and its current WebView; background tabs can no longer overwrite the foreground loading bar.
- Closing a tab now detaches its WebView from any parent and removes child views before destroying it, matching the low-memory cleanup order and reducing attached-view lifecycle hazards.
- These changes require the latest branch-head Android CI build and JVM tests; actual tab switching and download flows still require Redmi 13C testing.


## Stale WebView callback isolation — 2026-12-28
- Navigation-history, page-start, page-finish and progress callbacks now verify that their WebView is still the registered instance for that tab before mutating tab/session/UI state.
- Foreground-only state (address, current URL, loading progress, blocked-request count and Back-handler revision) is updated only for the selected tab; background tabs may still update their own URL/title metadata.
- This prevents callbacks from a closed tab, a WebView destroyed under memory pressure, or a replaced renderer instance from overwriting current browser UI state.
- Commit: 2f1cb7c4f05c90aba57167d792c343ff8604cff9.
- Requires branch-head CI and physical-device stress testing; callback races are reduced by identity checks but cannot be fully validated without rapid tab switching and low-memory tests on Android.


## Foreground loading-state consistency — 2026-12-28
- Switching tabs now clears the previous tab's loading indicator before attaching the selected tab's retained WebView.
- Starting a foreground navigation resets progress to zero while updating the URL/address; stale and background WebView callbacks remain excluded by the registered-instance checks above.
- This avoids a completed/old tab's progress state lingering while the selected page is idle or loading independently.
- Commit: 6f0235da11149dcd3ba4c11ddd3fba7540b0e489.
- Latest branch-head CI and Redmi 13C tab-switch stress testing remain required.


## Download status robustness (2026-12-28)
- Download progress percentage now uses overflow-safe ratio conversion; very large files can no longer overflow during `bytesDownloaded * 100`.
- Download status parsing checks required cursor columns before reading, avoiding a crash on vendor DownloadManager implementations that omit required fields.
- Added JVM tests for unknown totals, negative/completed values and near-`Long.MAX_VALUE` byte counts.
- Awaiting branch-head CI; Android vendor behavior and real-device downloads still require physical testing.


## Download Library consistency (2026-12-28)
- Initial downloads now roll back the queued DownloadManager task if its library row cannot be inserted, preventing an untracked download from being reported as successfully registered.
- Retry now verifies that the existing library row was updated to the new DownloadManager ID; if linking fails, the newly queued retry is removed instead of leaving a detached task.
- These failure paths are guarded in the UI flow; CI and device-level DownloadManager behavior remain to be verified.


## Metadata and cache edge cases (2026-12-28)
- Episode filename parsing rejects zero-valued season/episode markers instead of classifying invalid names as episodes.
- Added regression coverage for `S00E02`, `S01E000`, `Episode 000`, and `0x03`.
- Artwork cache now rejects invalid zero/negative cache budgets and refuses a single image larger than the total cache budget, preventing a one-file cache-limit violation.
- Confirming a provider metadata candidate now updates the canonical series title and its organizer folder in one SQLite transaction, preserving the existing season value and preventing title/folder mismatch.
- Provider matches remain suggestions; confirmation is still explicit. CI and real-device validation are pending.


## URL authority validation hardening — 2026-12-28
- HTTP(S) navigation and downloads now reject invalid/out-of-range ports, empty explicit ports, malformed DNS labels, whitespace/control characters and scoped IPv6 literals.
- DNS host validation uses the platform IDN ASCII rules without performing DNS/network lookups; bracketed IPv6 literals remain supported.
- Added regression tests for valid IPv6/standard ports and malformed authorities/ports, plus whitespace and download-port rejection.
- This remains a URL syntax/authority check, not a full browser security audit. Latest branch-head CI and physical-device navigation tests are required before validation.


## Fullscreen video window-state cleanup — 2026-12-28
- Fullscreen video now records and restores the decor view's previous system-UI visibility flags instead of always forcing system bars visible on exit.
- The Activity preserves any pre-existing keep-screen-on setting and temporarily keeps the display awake only while a custom fullscreen video view is active.
- Fullscreen state is cleared before notifying WebView's custom-view callback to make callback re-entry harmless; missing decor containers reject the fullscreen request cleanly.
- Build/test verification and physical orientation, Back, app-backgrounding and repeated enter/exit tests remain pending.


## Exact large-file progress arithmetic — 2026-12-28
- CI confirmed the APK compiled, but the JVM suite exposed a precision defect: Double rounded the ratio of (Long.MAX_VALUE - 1) to Long.MAX_VALUE to 100%, causing the expected 99% test to fail.
- Replaced floating-point percentage conversion with exact BigInteger integer arithmetic. This avoids multiplication overflow and preserves the final-byte distinction for very large downloads.
- The existing regression test already covers this boundary. Re-run the latest branch-head APK build and all JVM tests; the earlier CI failure is not considered fixed until a new run passes.


## First-half reliability work — 2026-12-28
- CI review confirmed the debug APK assembled successfully, while the unit-test job failed because the large-file progress test expected 50% for (Long.MAX_VALUE / 2) / Long.MAX_VALUE. Integer floor semantics correctly produce 49%; the regression assertion now matches the documented integer percentage behavior. The near-maximum final-byte case remains 99%.
- Download Retry now revalidates its stored source as a safe credential-free HTTP(S) URL and reuses the current WebView user-agent and available cookies. Signed/expired URLs and sites requiring POST/custom headers can still reject retries.
- Browser session snapshots now avoid persisting a private tab as the selected tab when that private tab is active; the first eligible regular tab becomes the restored selection.
- Added tab-store tests for private-tab selection exclusion, duplicate/private restore filtering, and invalid zero-tab capacity.
- These are code changes awaiting the latest branch-head Android CI result. Real Redmi 13C memory-pressure, repeated-tab-switch, retry/download, fullscreen/orientation and scrolling tests remain outstanding and cannot be certified by JVM CI alone.


## Second-half reliability work — 2026-12-28
- Session restoration now delegates URL acceptance to the same strict navigation policy used by live navigation and downloads. Malformed ports, credential-bearing URLs, and unsupported schemes are no longer restored into WebView.
- Added session regression coverage for out-of-range/empty ports, embedded credentials, safe URL retention, and selecting a safe restored tab when the saved selection is unsafe.
- Filter subscription refresh now downloads every configured list before changing the active cache, stages both files, and uses rollback copies if installation fails. This prevents a network failure on the later subscription from leaving the browser with a mixed-age filter cache.
- Latest Android CI is queued/running for the current branch head. Device-level WebView lifecycle, low-memory behavior, video orientation/fullscreen, and Redmi 13C responsiveness still require physical testing. The browser remains based on Android System WebView rather than a bundled Chromium engine.


## Branding and project status refresh — 2026-12-28
- Added an adaptive Android launcher icon (dark navy shield, warm gold crown mark) with round and standard launcher resources, and connected both icon variants in AndroidManifest.xml.
- Updated README status to describe the actual feature set, explicitly disclose the Android System WebView engine choice, and distinguish CI validation from physical-device testing.
- At the time of this checkpoint, selectable light/dark theme, full accessibility, encrypted vault, full EasyList compatibility, and Redmi 13C device testing remained open. The theme gap was subsequently closed in the Theme implementation follow-up below. The current engine decision is Android System WebView rather than a separately bundled Chromium fork.
- Launcher resource and documentation commits are on `feature/browser-foundation`; the latest branch-head CI is queued/running and must pass before this batch is considered build-verified.


## Corrective engineering checkpoint — 2026-12-28
- The earlier phase checkboxes above are historical planning notes and are not a reliable live status ledger; use this corrective checkpoint and the README status for the current implementation state.
- Historical finding at this checkpoint: MainActivity then used a hard-coded darkColorScheme. This specific gap was resolved by the later Theme implementation follow-up below; the README now accurately describes the selectable theme.
- Confirmed CI state before this checkpoint: push run 52271993118 and pull-request run 52272002757 both reached the "Build debug APK" step and remained in progress; unit tests had not started. GitHub did not yet expose job logs while those steps were running. No latest-head CI success is claimed.
- Filter cache rollback hardening: if both rename and copy restoration fail, the old cache backup is now deliberately retained on disk rather than deleted in the finally block. This protects the only remaining copy for manual recovery. The new change requires its own CI and fault-injection test coverage.
- Still not release-ready: encrypted private vault, full filter-list compatibility, complete accessibility pass, robust private-tab UX, backup/restore, and physical-device validation are outstanding. A separately bundled Chromium fork is not part of the chosen WebView architecture.
- Physical-device-only acceptance tests cannot be completed by GitHub Actions. They must be run on the target Redmi 13C (or equivalent Android device) before release.
- Next: verify CI on the newest branch head; add deterministic tests for transactional filter-cache rollback; correct any failing tests/build issues; then continue accessibility and physical-device validation.


## Theme implementation follow-up — 2026-12-28
- Implemented a persisted Light theme switch in Privacy Shield; the choice is saved in app preferences and restored on the next launch.
- Added coordinated light/dark Material color schemes and palette values for the browser shell, surfaces, primary text, muted text and accent. Existing layout direction and navigation actions were preserved.
- Made the bottom action strip horizontally scrollable so all eight actions remain reachable on narrow phones instead of being compressed into one row.
- Code commits: 549de23cb833e6e87ba379cd1424bd7a949166ab (theme and scrollable action strip), f53d24d546d0ff69fb9e2d37e8a5d7c33cec7ec3 (import and palette correction).
- The earlier dark-only gap recorded in the corrective checkpoint is now resolved in code. CI for the latest code commit is queued/in progress and must pass before the theme work is considered build-verified.
- Remaining UI work: contrast/accessibility audit in both themes, screen-size and font-scale checks, and target-device responsiveness testing.


## CI root-cause correction — 2026-12-28
- Investigated failed PR workflow run 52272002757 (job 161651049257). The Android build did not reach Kotlin compilation: Gradle dependency resolution failed because Maven Central returned HTTP 429 Too Many Requests for many unrelated artifacts. The unit-test step was skipped because the APK build step failed first.
- The matching push workflow run 52271993118 for the same branch-head commit later completed successfully, including both debug APK assembly and JVM unit tests. This confirms the PR failure was transient dependency throttling, not proof of a source-code compile failure.
- Updated `.github/workflows/android-ci.yml`: CI runs on push, pull-request updates and manual dispatch. Push and PR events use the same source-branch concurrency group, so only the newest run for that branch continues and duplicate runs do not download dependencies simultaneously. APK build and unit-test commands each have up to three bounded attempts with short cooldowns for transient dependency-service failures.
- Workflow hardening commit: d4d4d3cc9b2be720653560ffcd5ec147d002a733. The next CI run must validate this workflow change and the latest browser code; do not use the earlier successful run as proof for later commits.


## Final documentation alignment — 2026-12-28
- README and architecture notes now agree that the user-selectable Light theme is implemented and that Android System WebView is the deliberate Chromium-based engine choice for the low-memory-first release.
- A separately bundled Chromium fork is documented as intentionally out of scope, not an unresolved blocker. Private browsing with isolated cookies/storage remains unavailable; session persistence exclusion alone is not incognito mode.


## Accessibility semantics follow-up — 2026-12-28
- Bottom action controls and saved-site shortcut cards now expose button roles in Compose semantics, improving how assistive technologies identify their interactive behavior.
- Commit: c5386af06c98807665717e454aec7cb4366c7f3f. This small UI semantics change still needs inclusion in a fresh successful CI run and a screen-reader review on Android.
- CI workflow was adjusted again to retain both push and pull-request checks while grouping them by source branch; the newest event cancels a superseded run instead of running two Gradle dependency downloads in parallel. Workflow commit: b78ad491ca91d9abff43af33a1609b35d7c0b083.
