# Inkumi – AI Agent Guide
**Generated:** 2026-12-22  
**Branch:** master

Inkumi (applicationId app.inkumi\) \u2014 Android manga/novel reader (min SDK 26, target 36, compile 37, JVM 17 / Kotlin) forked from **Hyoukan** / **Komikku** (Mihon + TachiyomiSY). Stack: Jetpack Compose + Material3, Jetpack Navigation 3, SQLDelight, Metro DI.

---

## First Step on Every Task (Mandatory)

1. **Check the Module Map & Quick Jump Index below first** \u2014 never blindly scan all modules.
2. **Search \docs/FILE_MAP.md\** whenever an exact file path is needed.
3. **Follow local \AGENTS.md\** files inside any module you enter.

---

## Module Map (Gradle modules from \settings.gradle.kts\)

| Module | Purpose |
|--------|---------|
| \:app\ | UI, activities, Metro DI (\AppGraph\), workers, build variants, package roots: \eu.kanade.*\, \exh.*\, \mihon.*\ |
| \:domain\ | 116 interactors, 28 models, 18 repo interfaces (\	achiyomi.domain.*\, \mihon.domain.*\, \exh.*\) |
| \:data\ | SQLDelight DB (23 tables, 46 migrations), 18 \*RepositoryImpl\ (\	achiyomi.data.*\) |
| \:core:common\ | Network (OkHttp), prefs framework, storage, utils, logging |
| \:core:metro\ | Metro DI bridge (\GraphProvider\, \metroGraph()\ for \Context.appGraph\) |
| \:core:concurrency\ | Coroutine dispatch helpers |
| \:core:archive\ | CBZ/EPUB archive reading + encryption |
| \:core-metadata\ | Comic-info metadata parsing |
| \:core:navigation\ | Navigation 3 (Nav3) setup |
| \:core:viewmodel\ | \StateViewModel\ base, \launchIO\/\withIOContext\ helpers |
| \:source-api\ / \:source-local\ | Extension Source API (KMP) + local manga/novel source |
| \:presentation-core\ | Shared Compose components, Material3 customizations, SettingsItems system |
| \:presentation-widget\ | Glance home-screen widget |
| \:i18n\ | Mihon/shared strings \u2192 \MR\ (moko-resources, \ase/\ only) |
| \:i18n-kmk\ | **Komikku/Inkumi-specific strings \u2192 \KMR\** (\ase/\ only) |
| \:i18n-sy\ | TachiyomiSY strings \u2192 \SYMR\ (\ase/\ only) |
| \:flagkit\ | Country-flag drawables |
| \:telemetry\ | Firebase/Crashlytics (noop unless \-Pinclude-telemetry\) |
| \:macrobenchmark\ | Macrobenchmark tests |
| \:yakuyomi-engine\ / \:yakuyomi-stub\ | MTL wrapper (flavor \mtl\) / no-op stub (flavor \
omtl\) |
| \:llamatik-native\ | Vendored llamatik/llama.cpp runtime (Vulkan, 64-bit ABIs) |
| \:mtl-spine\ | Pure MTL orchestration spine shared by both MTL flavors |

---

## Inkumi Unique Features \u2014 Quick Jump Index

*Exact paths from \docs/FILE_MAP.md\. Update this index when major files move.*

| Feature | Key Files / Folders |
|---------|---------------------|
| **Multi-Account AniList Tracking** | `app/src/main/java/eu/kanade/tachiyomi/data/track/anilist/`, `app/src/main/java/eu/kanade/domain/track/`, `app/src/main/java/eu/kanade/presentation/track/`, `domain/src/main/java/tachiyomi/domain/track/`, `data/src/main/java/tachiyomi/data/track/` |
| **Custom Series Folders (Franchise Grouping)** | `app/src/main/java/eu/kanade/presentation/library/components/LibraryFolderGrid.kt`, `app/src/main/java/eu/kanade/presentation/library/components/SeriesFolderContent.kt`, `app/src/main/java/eu/kanade/presentation/library/components/SeriesFolderItem.kt`, `domain/src/main/java/tachiyomi/domain/category/`, `data/src/main/java/tachiyomi/data/category/` |
| **Floating Navigation Bar & Tab Customization** | app/src/main/java/eu/kanade/domain/ui/model/NavBarConfig.kt, app/src/main/java/eu/kanade/domain/ui/model/NavTabPolicy.kt, app/src/main/java/eu/kanade/presentation/components/NavTabIcons.kt\, app/src/main/java/eu/kanade/presentation/more/settings/screen/appearance/SettingsNavbarTabsScreen.kt, app/src/main/java/mihon/core/navigation/AppNavGraph.kt\ |
| **Auto-Hide Header & Nav Bar on Scroll** | app/src/main/java/eu/kanade/presentation/components/ (scroll-aware components)\, \presentation-core/src/main/java/tachiyomi/presentation/core/components/material/Scaffold.kt\ |
| **WebGPU Reader & Shaders (\.wgsl\ / ArtCNN)** | app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/\, \external/webgpuviewer-houri/\ |
| **Branding: app.inkumi\ package ID** | app/build.gradle.kts\, app/src/main/AndroidManifest.xml\, app/src/main/java/mihon/app/di/AppGraph.kt\ |
| **GitHub Actions Workflows** | \.github/workflows/\ (build_push, build_pull_request, auto_release, etc.) |

---

## Map Maintenance Rule

**Whenever major files or features are added, moved, or deleted:**
1. Update the Quick Jump Index in this \AGENTS.md\.
2. Ask the user to re-run \.\scripts\generate-file-map.ps1\ to refresh \docs/FILE_MAP.md\.

---

## Mandatory Rules for AI Agents

### Workflow Confirmation (Inkumi)
1. **Ask follow-up questions** before starting any task.
2. **Require double confirmation** before code changes (plan \u2192 go-ahead).
3. **Update \PROJECT_CONTEXT.md\** after decisions/commits.

### Builds Are Opt-In
- Do **not** build unless the user explicitly asks.
- When asked, prefer \scripts/bugsanitizer/run.sh --agent\ over \./gradlew\.

### Verify On-Device
- Every change must be verified on a running device/emulator via mobile MCP.
- Unit tests are first pass only \u2014 exercise the real app for the affected flow.

### Fast Offline Syntax Check
\ash
scripts/kotlinc-check/check.sh <file.kt>
scripts/kotlinc-check/run-harness.sh
\

### Git Rules
- Work on \master\. No feature branches unless asked.
- Do **not** commit unless asked. Push only when asked.
- Submodule pins: push submodule commit **before** superproject commit.
- Ported PRs: co-author the original author (\Co-authored-by:\).

### Internationalization (Strings)
| Kind | Module | Class | Base Folder |
|------|--------|-------|-------------|
| Inkumi/Komikku | \i18n-kmk/\ | \KMR\ | \i18n-kmk/src/commonMain/moko-resources/base/\ |
| Mihon/shared | \i18n/\ | \MR\ | \i18n/src/commonMain/moko-resources/base/\ |
| TachiyomiSY | \i18n-sy/\ | \SYMR\ | \i18n-sy/src/commonMain/moko-resources/base/\ |

**Never** add Inkumi strings to \i18n/\ or \i18n-sy/\. **Never** edit non-\ase\ locale files.

### Formatting & Verification (User Runs)
\ash
./gradlew spotlessApply
./gradlew spotlessCheck   # MUST pass (CI gate)
./gradlew assembleDebug   # or :app:compileDebugKotlin
\

### Local Properties
**NEVER** touch \local.properties\ or \external/*/local.properties\.

---

## Architecture Highlights

- **DI**: Metro (\dev.zacsweers.metro\) via \AppGraph\ (\mihon/app/di/AppGraph.kt\). \@Inject\ constructors. \context.appGraph.<accessor>\ / \globalAppGraph.<accessor>\. No new \uy.kohesive.injekt\ usage.
- **UI/Nav**: Navigation 3 (appndroidx.navigation3\), \@Serializable\ routes (\mihon.core.navigation.*Route\), single \NavDisplay\ in \MainActivity\. Metro ViewModels (\metroViewModel\, appssistedMetroViewModel\).
- **Activities**: \MainActivity\ (Nav3 host), \ReaderActivity\ (separate), \WebViewActivity\, \UnlockActivity\, OAuth activities, \DeepLinkActivity\ (trampoline).
- **Domain/Data**: One class per operation in \domain/.../interactor/\. SQLDelight in \data/src/main/sqldelight/tachiyomi/\.
- **Images**: Coil 3 (\coil3.*\, \context.imageLoader\).

---

## Key Files
- \App.kt\ \u2014 Injekt bootstrap, logging
- \MainActivity.kt\ \u2014 Nav3 host
- app/src/main/java/mihon/app/di/AppGraph.kt\ \u2014 Metro DI
- app/build.gradle.kts\, \settings.gradle.kts\
- \RELEASE_NOTES.md\ \u2014 User-facing changelog (validate: \python3 .github/scripts/release_notes.py --check\)










