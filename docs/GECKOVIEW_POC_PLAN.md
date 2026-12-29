# GeckoView feasibility experiment

Date: 2026-12-29
Branch: `experiment/geckoview-poc`
Baseline: `feature/browser-foundation`

## Goal

Measure whether a GeckoView-backed browser surface is a better fit than the current Android System WebView engine for Kingdom on the target low-memory Android device. This is an isolated experiment, not an engine migration.

## Verified facts

- The supplied legacy APK embeds GeckoView APIs (`Geckoview`, `GeckoRuntime`, `GeckoSession`) and a large Gecko native engine (`libxul.so`, approximately 160 MB in the inspected APK).
- Kingdom currently uses AndroidX WebKit / Android System WebView.
- Mozilla's current consumer quick-start requires a GeckoView Maven artifact, Mozilla's Maven repository, Java 17 compatibility, a process-scoped `GeckoRuntime`, and explicit `GeckoSession` open/attach/load lifecycle. Runtime creation is documented as once per process. See https://source.firefox.dev/docs/mobile/android/geckoview/consumer/geckoview-quick-start.html
- Mozilla describes GeckoView as a self-contained browser engine distributed with the app. See https://mozilla.github.io/geckoview/

## Experiment boundaries

1. Do not replace or edit Kingdom's production `MainActivity` or WebView implementation in this branch.
2. Do not package the reference APK's opaque native libraries directly. Use the official GeckoView Maven artifact and its matching native payload only.
3. Keep the experiment isolated behind a dedicated module/activity or flavor. The existing app remains the fallback and baseline.
4. Resolve and pin an actually published GeckoView stable artifact from Mozilla Maven before adding the dependency. Do not guess a version from the reference APK's user-agent/build strings.
5. Start with the device ABI supported by the Redmi 13C and ensure the artifact includes that ABI. Avoid ABI splits that omit the device's native engine.
6. Implement explicit runtime/session ownership, activity lifecycle cleanup, process-death recovery, and a minimal test page before adding browser features.

## Measurement protocol

Compare the current WebView baseline and GeckoView experiment on the same Redmi 13C, same network, same test pages, and after a cold app start:

- APK size and installed size
- cold-start time and first meaningful page paint
- memory use after idle, one page, three tabs, and media playback
- page-load responsiveness and scroll smoothness
- video start delay, dropped/stuttering playback, fullscreen behavior, and audio continuity
- behavior after backgrounding, process reclaim, rotation, and reopening
- crash-free repeated open/close cycles

Record device Android version, available RAM, ABI, GeckoView artifact version, and test conditions with the results. A CI build alone does not prove runtime suitability.

## Decision gate

Keep WebView as production engine unless GeckoView builds successfully, runs reliably on the target device, and demonstrates a meaningful standards/media/reliability benefit without unacceptable APK-size, startup, or memory cost. If it fails any critical low-end-device gate, stop the migration and apply relevant browser UX/media improvements to the existing WebView implementation instead.

## Current status

- [x] Isolated experiment branch created from `feature/browser-foundation`.
- [x] Existing production branch left untouched.
- [x] Mozilla integration requirements and measurement gates documented.
- [ ] Verify currently published stable Maven coordinate and ABI packaging.
- [ ] Add isolated GeckoView proof-of-concept module/activity.
- [ ] Build and inspect APK size / native ABI contents in CI.
- [ ] Install and benchmark on Redmi 13C.
- [ ] Decide whether to keep or discard the experiment.

## Important limitation

The available source inspection does not provide the reference app's original source project. Compiled DEX and native libraries are not a drop-in source project. Component licenses and notices must be verified separately before copying or redistributing any third-party code or assets.


## CI note

The repository workflow currently runs on pushes to `main` and `feature/**`; this experiment is kept on a `feature/` branch so its commits receive the same Android build, unit-test, and lint checks as the browser baseline.
