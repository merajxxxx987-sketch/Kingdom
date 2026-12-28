# Development Roadmap — Kingdom Browser

## Phase 0 — Repository foundation
- [x] Create project README.
- [x] Record product specification.
- [x] Record engine/security architecture.
- [x] Record staged roadmap.
- [ ] Add Android Gradle project scaffold.
- [ ] Add CI debug build and lint.

## Phase 1 — Usable browser shell
- [ ] Compose app shell and dark/light theme.
- [ ] Home screen and URL-only address validation.
- [ ] Chromium WebView host with back/forward/reload.
- [ ] Website Library and favicon/title capture.
- [ ] Basic tab manager with lifecycle-safe WebView handling.

Acceptance: installable debug APK; open HTTPS sites; save/reopen sites; navigate and switch tabs without UI freeze.

## Phase 2 — Downloads and media experience
- [ ] DownloadManager integration and download history.
- [ ] Video fullscreen/custom view handling.
- [ ] File chooser support for website uploads.
- [ ] External link and intent safety rules.
- [ ] Reader mode for supported article pages.

Acceptance: ordinary downloads, video fullscreen, file upload chooser, and unsupported downloads fail visibly and safely.

## Phase 3 — Privacy and blocker
- [ ] Filter-list source/license review.
- [ ] Native filter parser and matching tests.
- [ ] Request blocking integration.
- [ ] Per-site shield and allowlist.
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

## Resume protocol

When work pauses, update this file with the last completed phase, current branch and commit SHA, CI status, known bugs, and the exact next task. Do not mark a task complete without a build/test result.
