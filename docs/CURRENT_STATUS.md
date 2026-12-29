# Kingdom Browser — Current Engineering Status

Last updated: 2026-12-29
Active branch: `feature/browser-foundation`
Current branch head before this status refresh: `f7a3e5e7d430bf482c8da4dc1de80ee9a411d914`
Pull request: #1 (Open, Draft, Unmerged)
Target device: Redmi 13C / Android 15

## Verification state

- PR workflow run [52470092691](https://github.com/merajxxxx987-sketch/Kingdom/actions/runs/52470092691) completed successfully, including Debug APK assembly, JVM unit tests, Android Lint, and artifact uploads. Its run commit was `144d9401506682c3f3bde1b0ae9896a4e803ab0b`; it predates branch head `f7a3e5e`.
- Push workflow run `52470117323` for `f7a3e5e` was cancelled. Therefore the current branch head still needs a fresh, successful CI run before it is marked verified.
- The successful run uploaded a debug APK artifact (about 17.9 MB) and an Android Lint report. This is a CI debug artifact, not a signed release APK.
- CI does not verify Android runtime behavior on the Redmi 13C.

## Implemented scope

- Kotlin, Jetpack Compose and Android System WebView (Chromium-based); no separately bundled Chromium engine.
- URL-only HTTP(S) navigation with strict URL/authority validation, saved-site shortcuts, favicons, light/dark theme, basic text Reader Mode and adaptive launcher icon.
- Up to eight regular tabs, URL/title session metadata persistence, stale WebView callback isolation, renderer-process recovery and background-tab trimming under memory pressure.
- Process-isolated Incognito on Android 9+ using a dedicated WebView data-directory suffix; startup/close profile cleanup, screenshot/autofill protection, default-deny web permissions and private downloads disabled.
- DownloadManager integration with progress/status, cancel/open/share/retry, SQLite Download Library metadata, filename-based episode hints and manual metadata correction.
- AniList/Jikan/Kitsu and TVmaze metadata candidates with explicit user confirmation; bounded HTTPS artwork cache.
- Starter network blocker with supported ABP-like rule subset, EasyList/EasyPrivacy cache refresh, staged installation and rollback.
- Settings/bookmark JSON backup and restore with validation; excludes passwords, cookies, history, tabs, downloads and downloaded file contents.
- JVM regression coverage for navigation, sessions/tabs, download progress/filenames, metadata matching, blocker rules, filter-cache rollback and artwork URL safety.

## Known limitations (not hidden release blockers)

- The blocker is a supported network-rule subset, not full EasyList/EasyPrivacy compatibility; cosmetic filters and scriptlets are not supported.
- TMDb is not integrated; artwork attribution/provider-term review remains open.
- Download organizer folder/name metadata does not physically move or rename DownloadManager files. The Download Library `locked` field is metadata only, not encryption or file protection; no active Vault feature is included.
- Retry cannot guarantee replay of expired signed URLs, POST bodies or custom request headers.
- WebView process restoration does not restore full history, form state or authenticated page state; trimmed background tabs reload their last URL.
- Incognito does not hide browsing from websites, ISP, DNS provider or network administrator. Its cleanup/isolation still requires Android-device verification.
- Accessibility review (TalkBack, contrast and large font scale) and favicon cache lifecycle/memory review remain incomplete.

## Remaining acceptance work

### CI / repository
1. Run Debug APK assembly, JVM unit tests and Android Lint against the latest branch head; fix any failures and repeat.
2. Review the final source diff and update this status with the exact verified commit and run.

### Redmi 13C / Android 15 — required physical tests
1. Install and cold-launch; repeat app background/foreground, force-stop/restart and process-death recovery.
2. Rapidly open, switch, close and restore tabs; trigger memory pressure and check for blank tabs, stale callbacks, crashes and UI lag.
3. Launch/close Incognito repeatedly; verify profile isolation and cleanup, Recents exclusion, screenshot blocking, permission denial and safe failure if cleanup times out.
4. Test real downloads: pending/running/paused/failed/completed states, cancel, retry, open and share; check stale DownloadManager records and storage permissions.
5. Test video fullscreen enter/exit, rotation, Back, app background/restore and file-picker cancellation.
6. Review light/dark contrast, TalkBack labels, touch targets, clipping/overlap and enlarged font sizes.

## Release gate and repository safety

- A successful CI run is necessary but not sufficient for release.
- Do not merge PR #1, modify `main`, publish a release or create a Final APK until the final audit and device acceptance are complete and the user explicitly approves the Final APK step.
- Keep all implementation work on `feature/browser-foundation`. Do not add deferred features (advanced privacy protection, Bangla page translator, smart tab groups, offline pages, find-in-page or backup extras) during this reliability phase.
