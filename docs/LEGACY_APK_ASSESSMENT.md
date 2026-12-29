# Legacy APK assessment and integration plan

Date: 2026-12-29
Target project: Kingdom Browser
Reference artifact: user-provided `base.apk` (approximately 219 MB)

## What was verified

- The APK is a ZIP-based Android package with an `AndroidManifest.xml`, one `classes.dex`, Android resources, and native libraries including an `arm64-v8a` directory.
- It contains `assets/omni.ja` and `assets/addons/ublock-origin.xpi`. These are strong indicators of Mozilla/Firefox-family packaged components, but this inspection does not establish the exact application version, upstream source revision, or complete engine configuration.
- Embedded license/notice files include an MPL 2.0 license under `assets/consent/LICENSE`, an MIT license naming Bouncy Castle under `META-INF/LICENSE.md`, and an Apache-2.0 notice for Eclipse Jakarta Dependency Injection under `META-INF/NOTICE.md`.
- The APK contains compiled DEX bytecode, not the original Kotlin/Java source tree. The original source project, build scripts, resource source files, and complete dependency/license inventory cannot be recovered from the ZIP listing alone.

## Important distinction

The presence of a license file in an APK does not automatically mean that every file in the APK is governed by that same license. The notices above appear component-specific. Before copying or redistributing any third-party code, binaries, branding, or assets, the relevant component's license and required source/notices must be identified. The original author's death or a deleted GitHub account does not by itself transfer copyright or establish public-domain status.

## Integration approach

1. Keep the current Kingdom source as the buildable application baseline; do not replace it with the reference APK binary.
2. Use the reference APK as a behavioral and feature reference while inspecting its package metadata, assets, and DEX where tooling permits.
3. Reimplement compatible behavior in Kingdom's Kotlin source, preserving Kingdom branding and the current low-memory-first Android System WebView architecture unless a separately justified engine migration is approved.
4. Maintain a component-level third-party notices inventory and include the required source/license materials before distributing any covered components.
5. Run GitHub Actions Debug APK assembly, JVM tests, and Android Lint after source changes. Treat CI as build verification only; Redmi 13C runtime testing remains necessary.

## Current limitation

A full source extraction and a faithful rebuild of the reference browser cannot be claimed from the APK alone. This environment currently has no verified JADX/apktool installation or Android SDK/Gradle toolchain available for local decompilation/building. Further DEX analysis or a reproducible build needs suitable tooling and, ideally, the original upstream source archive/repository or documented license/source-offer details.

## Next technical work

- Continue auditing the current Kingdom WebView initialization, lifecycle, media playback, tab retention, and memory-pressure behavior.
- Compare observable APK behavior against the Kingdom implementation and implement improvements in source rather than copying opaque binaries.
- Build a test APK through the repository's GitHub Actions workflow after the next verified source changes.
