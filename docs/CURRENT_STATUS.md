# Current engineering status — 2026-12-29

<details>
<summary>Latest checkpoint</summary>

- Active branch: `feature/browser-foundation`; `main` remains untouched and PR #1 remains Draft/unmerged.
- Latest code/CI workflow change: `f2947afd44b057d43da8f7bdf6cf718fd8d46651` (serialize Push and Pull Request Actions runs by source branch).
- CI run: [52469962127](https://github.com/merajxxxx987-sketch/Kingdom/actions/runs/52469962127) was in progress at the last check. Do not mark this commit verified until Debug APK assembly, JVM unit tests and Android Lint all pass.
- Previous verified app-source baseline: `3101354042371b416995477f48692714a86ef8d6` passed Debug APK assembly, JVM unit tests and Android Lint.
- Remaining release blockers: Redmi 13C runtime tests, Incognito repeated-launch/profile cleanup and isolation, DownloadManager real-world lifecycle, process-death/restart, fullscreen/orientation, TalkBack/contrast/large-font review, and final code audit.
- Final APK/release is not authorized. Do not merge PR #1, modify `main`, or publish a release without explicit user approval.

</details>

# Current Engineering Status — Kingdom Browser

Last updated: 2026-12-29
Branch: `feature/browser-foundation`
Latest verified app-source commit: `3101354042371b416995477f48692714a86ef8d6`
Pull request: #1 (Open, Draft, Unmerged)
Target device: Redmi 13C / Android 15

## Verification

GitHub Actions run `52307740887` for commit `afff5cb27af88bd28f641b50f9903199807fd706` completed successfully:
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

- **Incognito implementation passed CI; physical-device validation remains outstanding.** It uses a dedicated Android process and WebView data-directory suffix on Android 9+; clears the private profile before a new session and after close; blocks screenshots, disables autofill/view-state saving and private downloads; excludes its task from recents. It does not hide traffic from websites or network providers.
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

## Latest verified changes

- Incognito uses a separate Android process and WebView data-directory suffix on Android 9+; Android 8.x safely disables the unsupported feature. It denies web permissions/geolocation, disables autofill and private downloads, blocks screenshots, excludes its task from Recents, and clears cookies/storage/cache on startup and close. This passed CI but still needs device-level verification.
- Navigation validation explicitly rejects port zero; regression tests cover the edge case.
- CI workflow concurrency was adjusted so feature-branch push checks are not cancelled by PR checks.

## Next engineering priorities

1. Complete Redmi 13C acceptance: install APK, verify cold start, tab switching/trim/recreate, memory use and scrolling.
2. Test Incognito repeated launch, profile isolation, close cleanup, screenshots, permissions and Recents behavior on Android 9+.
3. Verify DownloadManager lifecycle, cancellation/retry/share, fullscreen video and orientation on-device.
4. Finish TalkBack, contrast and large-font review; address any device bugs before release.

## Repository safety

Keep changes on `feature/browser-foundation`. Do not merge PR #1, modify `main`, or change repository visibility without explicit user approval.


## Backup/Restore v1 and hardening — 2026-12-28
- Added SAF-based JSON export/import for bookmarks, theme, blocker preference, custom filter rules and per-site allowlist. Import is size-bounded and validates the full payload before applying it.
- Backup files intentionally exclude cookies, saved passwords, browsing history, open tabs, downloads and downloaded file contents; this is a settings/bookmarks backup, not a full device migration.
- Hardened codec parsing: malformed JSON and missing fields return a controlled validation error; the version must be a numeric exact match; bookmarks reject credential-bearing, unsupported-scheme and port-zero URLs; allowed-site hosts reject whitespace and trailing-dot ambiguity.
- Added regression tests for malformed JSON, missing fields, string versions, invalid ports and malformed hosts.
- CI run 52297899644 for commit 2a958237168ace1aff196eae047318b718cfa3af passed Debug APK assembly, JVM unit tests and artifact upload. The hardening edits in this section require a new CI run.
- Device-level SAF import/export, storage-provider cancellation and restore-state behavior remain unverified on Redmi 13C.


## Reliability checkpoint — 2026-12-29
- Current feature branch head: `3101354042371b416995477f48692714a86ef8d6` (`Avoid incognito cleanup race during configuration changes`).
- The immediately preceding commits keep the Downloads metadata editor open after a failed save and fit history/download/reader dialogs to short screens.
- GitHub Actions Android CI for `3101354042371b416995477f48692714a86ef8d6` completed successfully: Debug APK assembly, JVM unit tests and Android Lint passed (see workflow run associated with this commit).
- This CI result verifies the source state on the feature branch; it does not replace Redmi 13C runtime acceptance. Incognito repeated-launch/profile-cleanup, DownloadManager lifecycle, process-death recovery, fullscreen/orientation, accessibility and memory-pressure behavior remain device-only checks.
- Release remains blocked pending full code audit, final acceptance testing and explicit user approval. Do not merge PR #1 or modify `main`.