# Development Roadmap — Kingdom Browser

## Phase 0 — Repository foundation
- [x] Create project README.
- [x] Record product specification.
- [x] Record engine/security architecture.
- [x] Record staged roadmap.
- [x] Add Android Gradle project scaffold (Compose + WebView).
- [x] Add initial browser shell, URL-only validation, starter blocker and download listener.
- [x] Add Android CI workflow definition (execution still unverified).
- [ ] Verify GitHub Actions actually runs; inspect build logs before claiming success.

## Phase 1 — Usable browser shell
- [ ] Compose app shell and dark/light theme.
- [ ] Home screen and URL-only address validation.
- [ ] Chromium WebView host with back/forward/reload.
- [ ] Website Library and favicon/title capture.
- [x] Add a UI-independent tab metadata store with selection, close, and maximum-tab safeguards.
- [ ] Connect the tab store to retained WebView instances and build the tab switcher UI.

Acceptance: installable debug APK; open HTTPS sites; save/reopen sites; navigate and switch tabs without UI freeze.

## Phase 2 — Downloads and media experience
- [x] Initial DownloadManager integration (download history UI still pending).
- [x] Route ordinary files to a dedicated Kingdom/Files folder.
- [x] Detect common SxxExx, NxNN, Episode NN and Ep NN filename patterns and route likely episodes into per-series/season folders.
- [x] Add deterministic episode-number sorting and filename/folder sanitization helpers with JVM tests.
- [x] Persist download metadata in a local SQLite library and show a basic in-app Download Library list.
- [ ] Add manual series naming/confirmation UI for ambiguous filenames and expose file open/delete/status actions.
- [ ] Add series artwork/favicon metadata and artwork cache; never scrape/assume a logo if the source has none.
- [ ] Add locked private vault using Android Keystore-backed encryption and biometric/device credential unlock.
- [x] WebChromeClient fullscreen custom-view handling (device validation pending).
- [x] Web file chooser support for upload inputs (device validation pending).
- [ ] External link and intent safety rules.
- [ ] Reader mode for supported article pages.

Acceptance: ordinary downloads, video fullscreen, file upload chooser, and unsupported downloads fail visibly and safely.

## Phase 3 — Privacy and blocker
- [ ] Filter-list source/license review.
- [ ] Native filter parser and matching tests.
- [x] Starter domain request blocking integration (not a full filter-list engine).
- [x] In-memory per-site allowlist and blocker enable/disable controls.
- [ ] Persistent per-site settings and full filter-list parser.
- [ ] Privacy dashboard and filter update controls.
- [ ] False-positive diagnostics.

Acceptance: test pages show expected blocked requests; allowlisted site restores functionality; media compatibility regression suite passes.

## Phase 4 — Browser quality
- [ ] Private tabs and cleanup behavior.
- [ ] Site permissions and permission history.
- [ ] Clear browsing data.
- [ ] Backup/restore bookmarks and settings.
- [ ] Tab discard and memory safeguards.
- [ ] Accessibility and localization.

Acceptance: private session data does not appear in regular history; backup excludes secrets; app remains usable on a low-memory Android device.

## Phase 5 — Release readiness
- [ ] Security review.
- [ ] Device compatibility matrix.
- [ ] Automated CI tests and APK artifact.
- [ ] Release signing setup (owner-managed secrets).
- [ ] Privacy policy and third-party filter attribution.
- [ ] Versioned release notes and rollback plan.

## Current checkpoint — 2026-12-28
- Branch: `feature/browser-foundation`
- Latest known commit: `594376ec433951aaadb152c788513533f222d635`
- Repository visibility: Public (unchanged).
- Implemented in code: Compose/WebView shell, URL-only validation, saved website shortcuts, initial DownloadManager hook, fullscreen video custom-view callback, file chooser callback, starter domain blocker, blocker toggle, in-memory per-site allowlist, tab metadata store, URL/blocker/tab-store JVM tests.
- CI: Android Actions runs have been queued/in progress; successful build and test result not confirmed yet. Verify the latest run before marking this checkpoint build-verified.
- Known limitations: one active tab only; no true multi-tab state yet; blocker is a short domain list and does not provide comprehensive ad/tracker removal; allowlist is in-memory and resets on app restart; download history UI and persistent metadata need implementation; series artwork and encrypted vault are not implemented; fullscreen and file chooser need real-device testing.
- Exact next task: verify CI run 52254112824 for commit 594376ec433951aaadb152c788513533f222d635; fix any build/test failure. Then implement a persistent Room-backed Download Library with manual series correction, artwork metadata, and Android Keystore-backed encrypted vault; after that connect BrowserTabStore to retained WebView instances.

## Resume protocol

When work pauses, update this file with the last completed phase, current branch and commit SHA, CI status, known bugs, and the exact next task. Do not mark a task complete without a build/test result.


## Additional browser capabilities (planned)
- [ ] QR/barcode scan to open a validated URL.
- [ ] Translate page and text-to-speech/read aloud.
- [ ] Desktop site mode and find-in-page.
- [ ] Share page, print/save as PDF, and copy clean link.
- [ ] Site permission center (camera, microphone, location, notifications).
- [ ] Safe Browsing warning flow and HTTPS/security indicators.
- [ ] Import/export bookmarks; portable settings backup.
- [ ] Android Autofill Framework compatibility (never collect passwords directly).
- [ ] Per-site compatibility mode and blocker diagnostics.
- [ ] Optional split-screen / side-by-side tabs on supported devices.
- [ ] Reader mode controls (font, spacing, theme, reading progress).
- [ ] Private tabs with isolated/cleared session data.
- [ ] Background download queue, pause/resume where supported, checksum display.
- [ ] Custom start-page widgets, optional only; no forced news feed.


## Download library checkpoint — 2026-12-28
- Ordinary downloads are routed under Downloads/Kingdom/Files.
- Recognized episode filenames are routed under Downloads/Kingdom/Anime & Series/<Series>/Season NN (or directly under the series folder if no season is present).
- Filename detection currently supports S01E02, 1x02, Episode 02, and Ep 02 patterns.
- Episode ordering is based on season/episode number in a pure Kotlin model, not the order files finish downloading.
- Ambiguous or unusual filenames may be misclassified; manual series correction and a persistent library database are not yet implemented.
- Artwork/logo association, download list UI, resume/retry controls, and encrypted locked vault are planned, not implemented.


## Persistent Download Library checkpoint — 2026-12-28
- Added SQLite-backed `DownloadLibraryStore` with durable metadata records linked to Android DownloadManager IDs.
- Browser download listener inserts metadata after DownloadManager accepts a download.
- Added a basic in-app Download Library dialog showing filename, series/season/episode metadata, and destination folder.
- Download records remain after app restarts because they are stored in app-private SQLite.
- Current UI is metadata-only: live progress/status, opening files, deletion/cancellation, manual metadata editing, and artwork are not implemented.
- No encrypted vault exists yet. The current database `locked` field is metadata only and MUST NOT be presented as file protection.
- Latest checkpoint before docs update: `bd6a530360b8d2dc0dd582cf3f906b20a3366715`.
- Next: verify Android CI, then add DownloadManager status/progress refresh, open/delete actions, manual series correction, and finally a separately encrypted Keystore-backed vault.
