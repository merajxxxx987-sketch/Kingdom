# Product Specification — Kingdom Browser

## Goal
A mobile-first Android browser with one-handed controls, practical content blocking and an organized local download library.

## Main journeys
### Browse
User enters a complete HTTP/HTTPS URL. Plain text is not silently sent to a search engine. Saved websites can be revisited from the home screen.

### Download and organize
1. User downloads a file through a supported website link.
2. Ordinary files are stored separately from series episodes.
3. Filename parser detects patterns such as S01E02, 1x02, Episode 02 and Ep 02.
4. Probable title, season and episode are extracted. Original filename is preserved by default.
5. For anime, drama and TV series, the app can search metadata providers to identify the canonical title and available artwork.
6. When one strong match is found, show the match and let the user confirm; when uncertain, show candidates and ask the user. Never silently guess.
7. Store the provider ID, canonical title, aliases, poster/banner reference, attribution and user's correction locally.
8. Group episodes under Anime & Series/<Canonical title>/Season NN. Sort by numeric season and episode, not download completion time.
9. Put unknown episodes/specials into Needs review rather than inventing an order.
10. Cached metadata and the existing library remain available offline.

### Metadata and artwork
- Anime candidates: AniList, with Jikan/Kitsu as optional fallback sources.
- TV/drama candidates: TVmaze; TMDb may provide additional artwork where its API key, terms and attribution requirements are satisfied.
- Provider results are suggestions, not proof of the downloaded file's contents.
- Artwork priority: confirmed provider poster/banner, website favicon, user-selected image. No arbitrary scraping or fabricated logo.
- Respect provider rate limits, cache results, and provide retry/manual search.
- No API keys embedded in source code or committed to Git.

### Download controls
The library should show active/completed/failed status and progress, and support safe open/share/cancel/retry actions where Android DownloadManager permits. Manual title/season/episode correction must update grouping without changing file bytes. Moving/renaming requires user confirmation.

## Screens
Home, Browser, Tabs, Incognito window, Downloads, Website Library, Privacy Dashboard, Reader and Settings. Bottom navigation should remain reachable with one hand. Dark-first with optional light theme.

## Privacy and performance
Local-first, no account and no analytics by default. Metadata requests occur only when needed for organizing, are cached, and must not block browsing. Do not send downloaded file contents to metadata providers; only send normalized title queries. Provide offline fallback and a clear way to disable online metadata lookup.

## Non-goals
No full Chromium fork, Chrome extensions, VPN, DRM/paywall bypass, forced news feed, or guaranteed removal of every advertisement.


### Download Library status checkpoint
The current library displays Android DownloadManager state and available byte progress while open. It supports cancelling active/pending downloads, opening and sharing completed downloads, retrying eligible failed HTTP(S) downloads, and editing series/season/episode metadata. Status polling stops when the dialog is closed. Retry may fail for expired signed URLs, POST-only requests or sites requiring custom headers. Metadata edits update the library's organization data only; they do not move or rename the physical file.


## Current metadata organizer behavior
The manual media editor can query AniList (with Jikan/Kitsu fallback) for anime or TVmaze for series. It displays ranked candidates with provider and confidence labels. The user must select a candidate and press Save before provider metadata is stored. Search sends only a title string, never the downloaded file. Provider artwork references are cached and displayed as thumbnails with bounded HTTPS image handling. Metadata lookup requires an internet connection; existing download organization remains local/offline.


## Artwork and tab behavior
Confirmed provider artwork URLs may be cached locally and shown as thumbnails in Download Library. Cache files are temporary and can be removed by Android; the app can fetch them again when online. Artwork downloads are HTTPS-only, size-bounded, and limited to common raster image formats.
The browser supports up to eight regular in-memory tabs. Incognito runs in a dedicated Android process using a separate WebView data-directory suffix (Android 9+). It is excluded from recents, blocks screenshots, disables autofill/view-state saving and downloads, is not persisted, and clears cookies, cache, history and Web Storage on startup and close. It does not provide VPN or network anonymity. Incognito still requires CI and physical-device validation.
