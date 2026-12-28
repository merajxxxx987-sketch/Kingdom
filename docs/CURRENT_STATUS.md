# Current Engineering Status — Kingdom Browser

Last updated: 2026-12-28
Branch: `feature/browser-foundation`
Latest verified branch-head commit: `2a958237168ace1aff196eae047318b718cfa3af`
Latest verified batch: `2a958237168ace1aff196eae047318b718cfa3af` (CI successful)
Pull request: #1 (Open, Draft, Unmerged)
Target device: Redmi 13C / Android 15

## Verification

GitHub Actions run `52297899644` for commit `2a958237168ace1aff196eae047318b718cfa3af` completed successfully:
- Debug APK assembly: success
- JVM unit tests: success
- Workflow artifact upload: success

This is CI verification only. It does not prove installation, runtime behavior, video playback, DownloadManager behavior, memory stability, or UI responsiveness on a physical phone.

## Implemented in the current branch

- Kotlin, Jetpack Compose and Android System WebView (Chromium-based; no separately bundled Chromium engine).
- URL-only navigation with strict HTTP(S) authority validation and safe handling of external intents.
- Saved website shortcuts, favicon capture, light/dark theme, reader text view and adaptive launcher icon.
- Up to eight browser tabs with retained WebViews, session URL/title persistence, stale-callback isolation and background-tab trimming on memory pressure.
- Default-deny web permissions, Safe Browsing, disabled file/content URL access, blocked mixed content and disabled third-party cookies.
- DownloadManager integration with organized destination planning, live status/progress, open/share/cancel/retry actions and SQLite Download Library metadata.
- Filename-based episode hints, manual metadata correction, AniList/Jikan/Kitsu/TVmaze candidate lookup, explicit candidate confirmation and bounded HTTPS artwork cache.
- Starter request blocker, EasyList/EasyPrivacy cache refresh with staged install/rollback, supported ABP-like network rules and persisted enable/disable preference.
- Regression tests for URL policy, session restore, tab store, filename parsing, metadata matching, download progress, blocker parsing, filter-cache rollback and artwork URL safety.
- Download Library database reads and mutations from browser UI flows run on IO dispatchers rather than blocking Compose's main thread.
- Media metadata edits now persist the user's selected provider candidate and organizer fields in one SQLite transaction; duplicate DownloadManager IDs are ignored without replacing existing library rows.
- Artwork requests validate HTTPS destinations and every redirect, reject local/private network destinations, and cap decoded image dimensions.
- Metadata catalogue responses are capped at 2 MiB and redirects are manually validated as safe HTTPS destinations.

## Important limitations — not release-ready

- **Private Vault is not implemented.** The legacy `locked` database field is metadata only; it does not encrypt or protect files.
- **True Incognito is not implemented.** Excluding a private tab from saved session metadata is not isolated cookies, cache or web storage.
- Backup/restore v1 is implemented for bookmarks, theme, blocker enabled state, custom rules and site allowlist. It excludes cookies, passwords, browsing history, tabs, downloads and downloaded file contents. Import validates the complete file before changing app preferences.
- The blocker supports a useful subset of network rules, not complete EasyList/EasyPrivacy compatibility; cosmetic and scriptlet rules are not supported.
- TMDb is not integrated. Artwork attribution UI and provider-term review remain open.
- Editing organizer metadata changes SQLite labels/folder planning only; it does not physically move or rename DownloadManager files.
- WebView session restoration does not restore full history, form state or authenticated page state. Memory-trimmed tabs reload their last URL.
- Retry cannot guarantee replay of expired signed URLs, POST bodies or custom request headers.
- Accessibility review (TalkBack, contrast, large text/font scaling) is incomplete.
- Favicon cache may retain duplicate entries for URL variants; cache lifecycle and bitmap memory behavior need further review.

## Required physical-device acceptance

On the Redmi 13C, verify:
1. Rapidly switch, open and close tabs; background a tab and return after memory pressure.
2. Scroll the home page, settings and Download Library at normal and enlarged font sizes.
3. Download, pause/fail, retry, cancel, open and share ordinary files and media.
4. Play video, enter/exit fullscreen, rotate, press Back and background/restore the app.
5. Confirm permission prompts are denied by default and clear-data warnings are accurate.
6. Check light/dark contrast and TalkBack labels.

## Next engineering priorities

1. Review remaining DownloadManager calls and UI coroutine cancellation behavior; confirm no database access remains on the main thread.
2. Add focused lifecycle/stress tests around tab/WebView registration, trimming and disposal.
3. Fix any issues found in code review, then run CI on the exact branch head.
4. Design Vault and Incognito as separate security features before implementation; do not reuse the current metadata-only lock or session exclusion as a substitute.
5. Complete device testing before release or signing.

## Repository safety

Keep changes on `feature/browser-foundation`. Do not merge PR #1, modify `main`, or change repository visibility without explicit user approval.
\n\n## Backup/Restore v1 and hardening — 2026-12-28\n- Added SAF-based JSON export/import for bookmarks, theme, blocker preference, custom filter rules and per-site allowlist. Import is size-bounded and validates the full payload before applying it.\n- Backup files intentionally exclude cookies, saved passwords, browsing history, open tabs, downloads and downloaded file contents; this is a settings/bookmarks backup, not a full device migration.\n- Hardened codec parsing: malformed JSON and missing fields return a controlled validation error; the version must be a numeric exact match; bookmarks reject credential-bearing, unsupported-scheme and port-zero URLs; allowed-site hosts reject whitespace and trailing-dot ambiguity.\n- Added regression tests for malformed JSON, missing fields, string versions, invalid ports and malformed hosts.\n- CI run 52297899644 for commit 2a958237168ace1aff196eae047318b718cfa3af passed Debug APK assembly, JVM unit tests and artifact upload. The hardening edits in this section require a new CI run.\n- Device-level SAF import/export, storage-provider cancellation and restore-state behavior remain unverified on Redmi 13C.\n