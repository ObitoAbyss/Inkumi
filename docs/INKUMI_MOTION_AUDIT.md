# Inkumi — Complete Motion Design & Animation Architecture Audit

> **Document Type:** Read-Only Architecture Inspection & Motion Design Roadmap  
> **Date:** 2026-12-24  
> **Scope:** Inspection and planning only. Zero Kotlin, Java, XML, Gradle, or resource files were modified, added, upgraded, or refactored.  
> **Target File:** `docs/INKUMI_MOTION_AUDIT.md`

---

## How to Read This Report

This document is written so that **both a non-programmer** and an **experienced Android developer** can use it as a practical reference before any animation code is written.

Throughout the report, four labels keep facts strictly separated:

| Label | Meaning |
|---|---|
| **EXISTS** | Verified directly in the project source code or configuration files. |
| **MISSING** | Checked in the codebase and confirmed absent right now. |
| **RECOMMENDED** | Proposed improvement based on what Inkumi actually supports today. |
| **NEEDS CHECK** | Could not be fully verified from source alone (for example, inside a third-party library or requires on-device profiling). |

If you encounter an unfamiliar Android or Compose term, jump to **Section 18 (Glossary of Technical Terms)** at the end, or read the short plain-English explanation inline.

---

## 1. Executive Summary

**In plain language:**  
Inkumi is already a much more modern and animation-ready app than a typical older fork. It runs on **Jetpack Compose** (Google's modern UI toolkit), uses **Navigation 3** (Google's newest screen-switching system), and already includes several polished motion features—such as rotating splash crystal animations, smooth bottom-tab fade transitions, slide animations between screens, animated navigation icons, floating bottom-bar auto-hide on scroll, swipeable chapter actions, drag-to-reorder lists, custom elastic pull-to-switch-chapter gestures in the readers, a page-turn overlay for web novels, and a GPU-accelerated WebGPU manga reader with 13 page-turn transitions and 9 page-entry animations.

However, **motion in Inkumi is uneven and fragmented**. Think of it like a house where some rooms have soft-close doors and smart dimmers, while other rooms still have doors that slam shut:

1. **A shared motion rulebook already exists (`UiMotion.kt`), but almost nothing uses it.** Only `HomeScreen.kt` imports `UiMotion`. Every other screen invents its own durations (150 ms, 180 ms, 200 ms, 220 ms, 250 ms, 300 ms, 350 ms, 500 ms) or uses framework defaults.
2. **Several screens snap abruptly or have broken exit animations:**
   - Opening a manga details screen shows a shimmering skeleton placeholder that **hard-snaps** to the real page (the `Crossfade` wrapper is accidentally hardcoded to `targetState = true` and returns early, making it a no-op).
   - Pop-up sheets on tablets (`AdaptiveSheet.kt`) **disappear instantly** because `onDismissRequest()` runs right after setting `targetAlpha = 0f` without waiting for the fade-out animation to finish.
   - Switching to the Color Filter tab in `ReaderSettingsDialog.kt` **snaps** background dimming from `0.5f` to `0f`.
   - `MangaCoverDialog` and `NovelImageViewerDialog` (full-screen cover/illustration viewers) pop in and vanish with **zero transition and no drag-to-dismiss**.
   - Most library views (`LibraryCompactGrid`, `LibraryComfortableGrid`, `LibraryStaggeredGrid`, `LibraryList`, `LibraryFolderGrid`) **already have stable item IDs** (a prerequisite for smooth list sorting/filtering animations), yet **none of them animate item moves or additions**.
3. **High-profile "hero" transitions do not exist yet, and no dependency upgrade is needed to build many of them:**
   - Compose Animation (`1.12.0` / `1.12.1` in Gradle cache) already includes `SharedTransitionLayout`, `sharedElement`, and `sharedBounds` (**0 usages** today).
   - `PredictiveBackHandler` (**0 usages** today) is missing, and `MainActivity`'s `NavDisplay` ignores edge-swipe progress in `predictivePopTransitionSpec` even though `android:enableOnBackInvokedCallback="true"` is already turned on in the manifest!
4. **System "Reduce / Turn off animations" support is inconsistent.** `App.kt` carefully checks `animatorDurationScale` before enabling Coil image crossfades, and `ReaderPageImageView` scales zoom durations—yet `SeriesCover.kt` and `MangaInfoBox.kt` pass `.crossfade(true)`, **overriding** the global opt-out. Meanwhile, Compose transitions inside `UiMotion` and screens do not read a unified reduced-motion setting.
5. **The three reader engines are completely separate worlds.** Inkumi does *not* have a single reader. Manga can run on **WebGPU** (`WebGpuViewer` / `WebGpuViewerContinuous`) or **legacy Android Views** (`PagerViewer` / `WebtoonViewer`), while books run on **Readium 3.4.0** (`ReadiumEpubViewer`, for local/downloaded `.epub` files) or a **custom WebView** (`NovelWebViewer`, for web novels/plain text/fallback). Reader animation ideas must respect each engine separately.

**Bottom line:** You do **not** need new animation libraries. Inkumi already bundles Compose Animation, `material-motion-compose-core`, `haze`, `reorderable`, and `swipe`. The smartest path is **fixing the existing rough edges and centralizing `UiMotion` first**, then adding safe **list/micro-interaction/sheet improvements**, and only later attempting **shared-element hero transitions and real predictive back**.

---

## 2. Project Architecture Overview

Inkumi (`applicationId = "app.inkumi"`) is an Android manga and novel reader forked from **Hyoukan / Komikku** (built on **Mihon** + **TachiyomiSY**).

### Key Technical Versions (Verified from `gradle/*.versions.toml` and `build.gradle.kts`)

| Technology | Version / Value | Plain-English Role |
|---|---|---|
| Android Gradle Plugin (`agp_version`) | `9.3.2` | Builds and packages the Android app. |
| Kotlin (`kotlin_version`) | `2.4.10` | Primary programming language (`external/webgpuviewer-houri` uses `2.4.20`). |
| SDK Levels | Reported in `AGENTS.md`: min 26, target 36, compile 37 | Supports Android 8.0+ (`minSdk 26`). Exact `AndroidConfig.kt` values were not re-read in this pass (**NEEDS CHECK**). |
| Compose BOM (`compose-bom`) | `2026.08.00` (app); `2026.09.00` (`webgpuviewer-houri`) | Coordinates Jetpack Compose library versions. Gradle cache contains `androidx.compose.animation:1.12.0` and `1.12.1`. |
| Material 3 (`material3`) | **Forced to `1.4.0`** (`app/build.gradle.kts`) | Visual design components. Forced to stay compatible with `materialKolor:5.0.1` because transitive `1.5.0-alpha` caused crashes in minified builds. |
| MaterialKolor (`materialKolor`) | `5.0.1` | Generates dynamic cover-based color themes (`DynamicMaterialExpressiveTheme`). |
| Navigation 3 (`nav3_version`) | `1.2.0-rc01` (pre-release) | Modern screen-stack navigation replacing Voyager. |
| `material-motion-compose-core` | `2.0.1` (`soup.compose.material.motion`) | Provides `materialSharedAxisX*` and `materialFadeThrough*` transitions already used by Inkumi. |
| Haze (`dev.chrisbanes.haze`) | `1.7.3` | Glassmorphism blur effect (currently used on `MangaCoverDialog` over `MangaScreen`). |
| Reorderable (`sh.calvin.reorderable`) | `3.1.0` | Drag-and-drop list reordering with smooth animations. |
| Swipe (`me.saket.swipe`) | `1.3.0` | Swipe-left/right actions on list rows (`SwipeableActionsBox`). |
| Readium Kotlin Toolkit (`readium`) | `3.4.0` | Renders real `.epub` books (`EpubNavigatorFragment`). |
| Coil 3 (`coil-bom`) | `3.6.0` | Loads and caches cover images and manga thumbnails. |
| SubsamplingScaleImageView | `66e0db195d` | Tiled zoomable image view for legacy manga reader and image lightboxes. |
| PhotoView | `2.3.0` (also noted in `app/build.gradle.kts` as bundled in Readium AAR) | Zoomable view for animated GIF/WebP manga pages. |
| DirectionalViewPager | `1.0.0` | Classic Android View pager for legacy L2R/R2L/Vertical manga reading. |
| `ca.mpreg:webgpuviewer` | Local composite build (`external/webgpuviewer-houri`) | GPU-accelerated manga rendering engine (Mihon v60 layered port). |
| Activity Compose | `1.13.0` | Connects Android Activities to Compose and system back handling. |
| Lifecycle (`lifecycle_version`) | `2.11.0` | Manages screen state lifetimes including `lifecycle-viewmodel-navigation3`. |
| Metro DI (`metro`) | `1.4.2` | Dependency injection (wiring services and ViewModels together). |
| `android:enableOnBackInvokedCallback` | `true` (`AndroidManifest.xml:52`) | Opts the app into Android 13+/14+ Predictive Back callbacks. |

### Already-Enabled Compose Compiler Opt-Ins (`app/build.gradle.kts:231-244`)
- `ExperimentalAnimationApi`
- `ExperimentalAnimationGraphicsApi`
- `ExperimentalMaterial3Api`
- `ExperimentalMaterial3ExpressiveApi`
- `ExperimentalFoundationApi`
- `ExperimentalComposeUiApi`

*(This means Inkumi is already configured to use experimental Compose animation and graphics APIs without modifying Gradle flags.)*

---

## 3. Project Structure Map

Counts below are verified `.kt` file counts inside each module's `src/` directory:

| Module | `.kt` Files | Role in Inkumi | Motion Relevance |
|---|---:|---|---|
| `:app` | 1,413 | All app screens, ViewModels, readers, themes, activities, workers | **Primary** — almost all UI & motion lives here |
| `:presentation-core` | 54 | Reusable Compose components (`AdaptiveSheet`, `CollapsibleBox`, `PullToSwitchContainer`, `Shimmer`, `Scaffold`, `NavigationBar`, `VerticalFastScroller`, `Scrollbar`, `LoadingScreen`, `EmptyScreen`) | **Primary** — best home for shared motion utilities & primitives |
| `:core:navigation` | 8 | Navigation 3 routes (`AppRoutes.kt`), `TopLevelBackStack`, `OverlaySheetScene`, `TwoPaneSettingsScene`, `SnapshotStateStack` | **High** — controls scene transitions & tablet split animation |
| `:external/webgpuviewer-houri` | composite build | WebGPU renderer, `Transition*.kt` (16 files), `PageEntryMotion.kt`, `PageEntryChunks.kt`, `PageTurnMotion.kt`, `ComposePageHost.kt` | **High** — owns WebGPU manga page-entry & page-turn animations |
| `:domain` | 262 | Business models, repository interfaces, interactors | Low (only if adding motion preference models) |
| `:data` | 54 | SQLDelight database and repository implementations | None for UI motion |
| `:core:common` | 75 | Preferences framework, network, logging, device memory tier (`DeviceMemory*.kt`) | Indirect (`DeviceTier` can inform low-end motion fallbacks) |
| `:core:viewmodel` | 2 | `StateViewModel` base & coroutine helpers | None directly |
| `:core:archive` | 23 | CBZ/EPUB archive reading | None directly |
| `:core:concurrency` / `:core:metro` / `:core-metadata` | 4 / 3 / 2 | Coroutines, DI bridge, comic-info metadata | None directly |
| `:source-api` / `:source-local` | 61 / 12 | Extension API and local manga/novel source | None directly |
| `:presentation-widget` | 11 | Glance home-screen widget | Out of scope (remote widget views don't support Compose transitions) |
| `:macrobenchmark` | 2 | `BaselineProfileGenerator.kt`, `StartupBenchmark.kt` | Useful for benchmarking frame drops later |
| `:telemetry` / `:flagkit` | 5 / 0 | Analytics (opt-in) / country-flag drawables | None |
| `:i18n`, `:i18n-kmk`, `:i18n-sy` | resources | Localized strings (`MR`, `KMR`, `SYMR`) | Only if adding reduced-motion/animation labels (`i18n-kmk`) |
| `:mtl-spine`, `:yakuyomi-stub` | (no `src` counted) | Translation orchestration / stub | None directly |

### Important Entry Points (`AndroidManifest.xml`)
- **Main UI host:** `eu.kanade.tachiyomi.ui.main.MainActivity` (`singleTop`, splash screen, Nav3 `NavDisplay`). Six `<activity-alias>` entries (`Default`, `Midnight`, `Sakura`, `Ocean`, `Ember`, `Paper`) launch it.
- **Separate reader window:** `eu.kanade.tachiyomi.ui.reader.ReaderActivity` (`singleTask`, classic Activity with `ReaderActivityBinding` + Compose overlay, S-Pen remote actions, NOT a Nav3 route).
- **Auxiliary Activities:** `DeepLinkActivity` (trampoline), `UnlockActivity`, `WebViewActivity`, `CloudflareChallengeActivity`, `ExtensionInstallActivity`, `TrackLoginActivity`, `AnimePlanetLoginActivity`, `GoogleDriveLoginActivity`, `EhLoginActivity`, `InterceptActivity`, `DatabaseRecoveryActivity`, `CrashActivity` (`:error_handler` process), `CaptureActivity` (ZXing barcode scanner).

> **Note on pre-existing uncommitted work:** `git status -s` showed uncommitted user edits in 14 files (including `ReadiumEpubViewer.kt`, `WebtoonViewer.kt`, `UiPreferences.kt`, `SettingsAppearanceRoute.kt`, `MangaViewModel.kt`, and workflow/config files). None were touched by this audit.

---

## 4. Screen and Component Inventory

### 4.1 Top-Level Tabs (Hosted inside `HomeScreen.kt`'s nested `NavDisplay`)
All five top-level tabs live in `eu.kanade.tachiyomi.ui.home.TopLevelRoute`:

| Tab | Screen File | ViewModel | Opens / Connects To | Key Containers |
|---|---|---|---|---|
| Library | `ui/library/LibraryTab.kt` | `LibraryViewModel` | `MangaRoute`, `ReaderActivity` (continue button), `GlobalSearchRoute`, series folder drill-in | `HorizontalPager` (`LibraryPager`), `LazyLibraryGrid` (`LibraryCompactGrid`, `LibraryComfortableGrid`, `LibraryFolderGrid`), `LazyVerticalStaggeredGrid` (`LibraryStaggeredGrid`), `FastScrollLazyColumn` (`LibraryList`), `SeriesFolderContent` |
| Updates | `ui/updates/UpdatesTab.kt` | `UpdatesViewModel`, `UpdatesSettingsViewModel` | `MangaRoute`, `ReaderActivity`, `UpcomingRoute`, `DownloadQueueRoute` (tab reselect) | `LazyColumn` (`UpdatesUiItem`), `SwipeableActionsBox`, `AdaptiveSheet` filter |
| History | `ui/history/HistoryTab.kt` | `HistoryViewModel`, `HistorySettingsViewModel` | `MangaRoute`, `ReaderActivity`, `CategoryRoute`, `DuplicateMangaDialog`, `MigrateMangaDialog` | `LazyColumn` (`HistoryScreen`), `AdaptiveSheet` filter |
| Browse | `ui/browse/BrowseTab.kt` | `ExtensionsViewModel`, `FeedViewModel`, `BulkFavoriteViewModel`, `AnizenMultiFeedViewModel` | `GlobalSearchRoute` (tab reselect), `BrowseSourceRoute`, `SourceFeedRoute`, `ExtensionDetailsRoute`, `MigrateMangaRoute` | `TabbedScreen` (`HorizontalPager` across Sources, Feed, Extensions, Migrate), nested `AnizenMultiFeedScreen` (`HorizontalPager`) |
| More | `ui/more/MoreTab.kt` | `MoreViewModel` | `DownloadQueueRoute`, `CategoryRoute`, `StatsRoute`, `SettingsRoute`, `BatchAddRoute`, `LibraryUpdateErrorRoute`, hidden tabs | Scrollable menu (`MoreScreen`) with `AnimatedImageVector` incognito icon |

### 4.2 Major Pushed Screens (Hosted inside `MainActivity`'s root `NavDisplay`)

| Domain | Screens / Routes | Rendering Notes |
|---|---|---|
| **Manga Details** | `MangaRoute` (`ui/manga/MangaScreen.kt`, `presentation/manga/MangaScreen.kt`), `MangaNotesRoute`, `ChapterPreviewRoute`, `ScanlatorPreferenceRoute`, `PaletteRoute`, `MetadataViewRoute`, `PagePreviewRoute`, `RelatedMangasScreen` (in-place `Crossfade`), `TrackInfoDialogRoute` (`OverlaySheetScene`) | `MangaScreen` uses `HazeState`/`hazeSource`, collapsing top-bar alpha, `LazyColumn` for info + chapters, `SwipeableActionsBox` on chapter rows, draggable read FAB, `MangaCoverDialog` with `hazeEffect`. |
| **Browse / Search / Migration** | `GlobalSearchRoute`, `BrowseSourceRoute`, `SourceFeedRoute`, `ExtensionDetailsRoute`, `ExtensionFilterRoute`, `ExtensionsRoute`, `SourcesFilterRoute`, `SourcePreferencesRoute`, `ExtensionStoresRoute`, `MigrateMangaRoute`, `MigrateSearchRoute`, `MigrateSourceSearchRoute`, `MigrationConfigRoute`, `MigrationListRoute`, `SmartSearchRoute`, `SmartSearchSourcesRoute`, `RecommendsRoute`, `MergedRecommendsRoute`, `BrowseRecommendsRoute`, `BrowseMergedRecommendsRoute`, `BatchAddRoute` | `GlobalSearchScreen`, `FeedScreen`, `SourceFeedScreen`, `RecommendsScreen` use `Crossfade` + `animateItem()`. `MigrationConfigScreen` uses `ReorderableItem` + `AnimatedVisibility`. |
| **Library Management & Utility** | `CategoryRoute`, `SourceCategoryRoute`, `SortTagRoute`, `BiometricTimesRoute`, `DuplicateMangaRoute`, `DownloadQueueRoute`, `StorageOverviewRoute`, `StatsRoute`, `LibraryUpdateErrorRoute`, `UpcomingRoute`, `ImportSessionsRoute`, `ImportSessionRoute`, `ImportEntrySearchRoute` | **Critical:** `DownloadQueueScreen` wraps a **classic Android `RecyclerView` + `FlexibleAdapter`**, NOT a Compose `LazyColumn`! `CategoryScreen` uses `ReorderableItem`. |
| **Settings & Info** | `SettingsRoute` (`TwoPaneSettingsScene` on tablets), `SettingsSearchRoute`, 20+ `Settings*Route` screens (`Appearance`, `AppIdentity`, `NavbarTabs`, `Library`, `Reader`, `BookReading`, `Download`, `Tracking`, `Connection`, `Browse`, `Data`, `Discord`, `Security`, `Eh`, `Webhook`, `Achievements`, `Advanced`, `SourceHealth`, `NovelPlugins`, `Debug`), `AboutRoute`, `AppLanguageRoute`, `CreateBackupRoute`, `RestoreBackupRoute`, `DownloadedContentRoute`, `OpenSourceLicensesRoute`, `OpenSourceLibraryLicenseRoute`, `AppCustomThemeColorPickerRoute`, `SyncSettingsSelectorRoute`, `SyncTriggerOptionsRoute`, `ClearDatabaseRoute`, `BackupSchemaRoute`, `DebugInfoRoute`, `LogViewerRoute`, `WorkerInfoRoute`, `DiscordAccountsRoute`, `AniListAccountsRoute`, `DiscordLoginRoute` | `SettingsNavbarTabsScreen` uses `ReorderableItem`. `SettingsAchievementsRoute` uses two-card `CustomPreference` rows to avoid starting off-screen infinite animations. |
| **System / Updates / Onboarding** | `OnboardingRoute`, `NewUpdateRoute`, `ComingUpdatesRoute`, `WhatsNewRoute`, `RoadmapRoute`, `DeepLinkRoute`, `WebViewRoute` (`SnapshotStateStack`) | `OnboardingScreen` uses `AnimatedContent` + `materialSharedAxisX`. |

### 4.3 Reader Subsystem (`ReaderActivity.kt` — separate `Activity`)

| Viewer Engine | Class / Files | Technology | Selected When (`ViewerRegistry.kt` / `NovelWebViewer.kt`) |
|---|---|---|---|
| **WebGPU Manga (Paged)** | `WebGpuViewer.kt` + `external/webgpuviewer-houri` | GPU `SurfaceView` + Compose overlays | `highQualityRenderer` on, device available, non-text, L2R/R2L/Vertical |
| **WebGPU Manga (Continuous)** | `WebGpuViewerContinuous.kt` + `external/webgpuviewer-houri` | GPU `SurfaceView` + Compose overlays | `highQualityRenderer` on, `!webGpuPagedOnly`, device available, non-text, Webtoon/Continuous Vertical |
| **Legacy Manga (Paged)** | `PagerViewer.kt` (`L2RPagerViewer`, `R2LPagerViewer`, `VerticalPagerViewer`) + `Pager.kt` + `ReaderPageImageView.kt` | Classic `DirectionalViewPager` + `SubsamplingScaleImageView` / `PhotoView` | Fallback when WebGPU off/unavailable, non-text, paged modes |
| **Legacy Manga (Webtoon)** | `WebtoonViewer.kt` + `WebtoonRecyclerView.kt` + `WebtoonSubsamplingImageView.kt` | Classic `RecyclerView` + `SubsamplingScaleImageView` / `AppCompatImageView` | Fallback when WebGPU off/unavailable, non-text, webtoon modes |
| **Readium EPUB** | `ReadiumEpubViewer.kt` | Readium 3.4.0 `EpubNavigatorFragment` (Fragment + WebView inside `FragmentContainerView`) + Compose `pullPillOverlay` | Text chapter whose `TextPageLoader.epubUri != null` (local/downloaded `.epub`) |
| **Novel WebView** | `NovelWebViewer.kt` + `NovelPageTurnOverlay.kt` + `NovelPageLayout.kt` + `NovelAutoScroll.kt` | Custom Android `WebView` + classic overlay `View` | Text chapters without direct `epubUri` (web novels, plain text, plugins, EPUB fallback) |

### 4.4 Reusable Sheets, Dialogs, Popups, and Chrome
- **`AdaptiveSheet`** (`presentation-core/.../AdaptiveSheet.kt`, wrapped by `app/.../components/AdaptiveSheet.kt`): **16 caller files** (32 hits). **0 usages of M3 `ModalBottomSheet`!** Used by `ChapterListDialog`, `NovelTocDialog`, `NovelSearchDialog`, `ReaderSettingsDialog` (via `TabbedDialog`), `ReadingModeSelectDialog`, `OrientationSelectDialog`, `PageBookmarksDialog`, `ReaderPageActionsDialog`, `SourceFilterDialog`, `SourceFeedDialogs`, `TrackInfoDialog`, `DuplicateMangaDialog`, `CoverCropDialog`, `RecommendationSearchBottomSheetDialog`, `MigrationConfigScreenSheet`.
- **`AlertDialog`**: **211 hits across 79 files** (uses custom layout helper `AlertDialogContent` in `presentation-core/.../material/AlertDialog.kt` inside M3 `AlertDialog`).
- **`DropdownMenu`**: **36 hits across 18 files** (wrapped in `app/.../components/DropdownMenu.kt` over `androidx.compose.material3.DropdownMenu` with no custom animation wrapper).
- **`AppBar` / `SearchToolbar`** (`app/.../components/AppBar.kt`): Switches `titleContent` with a plain `if (searchQuery == null)` — no animated search transform.
- **`AnimatedFloatingSearchBox`** (`app/.../components/SourceSearchBox.kt`): Slides/expands based on scroll direction (`listState.isItemScrollingUp()`).
- **`AppStateBanners`** (`app/.../components/Banners.kt`): Stacked status strips (`Updating`, `Syncing`, `Restoring`, `Indexing`, `DownloadedOnly`, `Incognito`, `CloudflareBypass`) with `AnimatedVisibility(expandVertically/shrinkVertically)`.
- **Navigation Bars** (`presentation-core/.../material/NavigationBar.kt`): Custom docked `NavigationBar` and floating pill `FloatingNavigationBar` + `FloatingNavigationBarItem`.
- **Feedback States:** `LoadingScreen.kt` (pulsing `CircularProgressIndicator`), `CombinedCircularProgressIndicator` (`AnimatedContent` between indeterminate/determinate + rotating ring), `Shimmer.kt` (`Modifier.shimmer()`), `EmptyScreen.kt` (static random kaomoji face, no animation).

---

## 5. Existing Animation System

### 5.1 Quantitative Inventory of Animation APIs in Inkumi

Scanned across **1,359 Kotlin files** in `app/src/main`, `presentation-core/src/main`, `core/navigation/src/main`, and `presentation-widget/src/main`:

| API / Mechanism | Hits | Files | Status |
|---|---:|---:|---|
| `AnimatedVisibility` | 52 | 20 | **EXISTS** (widely used, inconsistent specs) |
| `Crossfade` | 44 | 14 | **EXISTS** (includes Coil `.crossfade(...)` calls; 2 in `MangaScreen` are no-ops!) |
| `rememberReorderable` / `ReorderableItem` | 35 | 8 | **EXISTS** (Categories, Feed order, Source feed order, Navbar tabs, Scanlator priority, Migration config, WebGPU shaders, Series reorder dialog) |
| `animateItem` | 32 | 22 | **EXISTS** (Browse/Extensions/Feed/GlobalSearch/Category/Manga/Storage/SettingsNavbar/Migration/Recommends — **NOT** in Library grids!) |
| `ValueAnimator` / `overridePendingTransition` | 31 | 11 | **EXISTS** (Splash crystal spin, Activity XML transitions, `NovelPageTurnOverlay`, `ReadiumEpubViewer` pull, `WebtoonViewer` pull, `WebtoonRecyclerView` zoom/fling) |
| `animateFloatAsState` | 27 | 11 | **EXISTS** (Manga top bar alpha, download ring progress, summary expand, bottom action weight, `AdaptiveSheet` tablet alpha, `PullToSwitchContainer`, webview progress, migration progress) |
| `Animatable` | 24 | 7 | **EXISTS** (Chip/Button elevation, `MangaNotesDisplay` fade, `VerticalFastScroller`, `Scrollbar` — plus 3 Android `drawable.Animatable` hits for GIF/WebP) |
| `animateColorAsState` | 24 | 8 | **EXISTS** (`FloatingNavigationBarItem`, `PullToSwitchContainer`, `ReadButtonColors`, `MangaBottomActionMenu`, `BasePreferenceWidget` highlight pulse, `ThemeColorPickerWidget`, `TrackingPreferenceWidget`, `LibraryUpdateErrorUiItem`) |
| `graphicsLayer` | 22 | 9 | **EXISTS** (GPU-friendly transforms in `PullToSwitchContainer`, `CoverCropDialog`, `ChapterNavigator`, `ReaderContentOverlay`, `ReadiumEpubViewer`, `WebtoonViewer`, `HyoukanWebGpuLoading`, `ReaderChromePages`) |
| `AnimatedImageVector` / `animatedVectorResource` | 15 | 6 | **EXISTS** (`anim_library_enter`, `anim_updates_enter`, `anim_history_enter`, `anim_browse_enter`, `anim_more_enter`, `anim_incognito`, `anim_caret_down`) |
| `materialSharedAxis*` | 13 | 3 | **EXISTS** (`MainActivity`, `TwoPaneSettingsScene`, `OnboardingScreen`) |
| `rememberInfiniteTransition` | 12 | 6 | **EXISTS** (`Shimmer`, `LoadingScreen`, `CombinedCircularProgressIndicator`, `BrowseSourceLoadingItem`, `AchievementTierAnimation`, `HyoukanWebGpuLoading`) |
| `UiMotion` | 11 | 2 | **EXISTS** (defined in `UiMotion.kt`, **only imported by `HomeScreen.kt`!**) |
| `haze` (`hazeSource` / `hazeEffect`) | 9 | 2 | **EXISTS** (only `MangaScreen` → `MangaCoverDialog`) |
| `animateContentSize` | 8 | 5 | **EXISTS** (actually 6 live usages; 2 hits are comments warning *not* to use it in `TabbedDialog` and `TrackInfoDialogHome`!) |
| `animateDpAsState` | 6 | 3 | **EXISTS** (drag elevation in `MigrateMangaScreen`, `LibraryUpdateErrorScreen`, padding in `ExtensionsScreenItems`) |
| `materialFadeThrough*` | 4 | 1 | **EXISTS** (`HomeScreen.kt` tab switching) |
| `SwipeableActionsBox` | 4 | 2 | **EXISTS** (`MangaChapterListItem.kt`, `UpdatesUiItem.kt`) |
| `BackHandler` | 66 | 28 | **EXISTS** (many custom back handlers; see Predictive Back blocker!) |
| `AnimatedContent` | 11 | 5 | **EXISTS** (`Home` toolbar/folder drill-in in `LibraryTab`, `OnboardingScreen`, `CalendarHeader`, `CombinedCircularProgressIndicator`, `TwoPaneSettingsScene`) |
| `SharedTransitionLayout` / `sharedElement` / `sharedBounds` | **0** | **0** | **MISSING** |
| `PredictiveBackHandler` | **0** | **0** | **MISSING** |
| `updateTransition` | **0** | **0** | **MISSING** |
| `animateItemPlacement` | **0** | **0** | **MISSING** (replaced by `animateItem`) |
| `animateIntAsState` / `animateOffsetAsState` / `animateValueAsState` | **0** | **0** | **MISSING** |
| `materialElevationScale` / `materialFade` | **0** | **0** | **MISSING** |
| `MotionScheme` | **0** | **0** | **MISSING** |

*(Note: `LocalReducedMotion` regex matched 19 lines in 4 files, which are `AchievementTierAnimation` + `AchievementsContent` + `SettingsAchievementsRoute`'s `animationsEnabled` toggle, plus `AnimationExtensions.kt`'s `animatorDurationScale`.)*

### 5.2 Existing Motion Utilities & Infrastructure

| File | What It Does | Assessment |
|---|---|---|
| `app/src/main/java/eu/kanade/presentation/util/UiMotion.kt` | Defines `EMPHASIZED`, `EMPHASIZED_DECELERATE`, `EMPHASIZED_ACCELERATE` + 6 constants (`SCREEN_ENTER=300`, `SCREEN_EXIT=250`, `TAB_DURATION=220`, `SHEET_FADE_IN=220`, `SHEET_FADE_OUT=90`, `NAV_BAR_DURATION=220`). | **Good foundation, badly underused.** Only `HomeScreen.kt` uses it; `presentation-core` cannot even import it because it lives in `:app`! |
| `app/src/main/java/eu/kanade/presentation/util/FastScrollAnimateItem.kt` | `Modifier.animateItemFastScroll()` — calls `animateItem(fadeInSpec = null, fadeOutSpec = null)` to avoid fade flicker while fast-scrolling (workaround for Google Issue #352584409). | **Great pattern to keep and standardize.** |
| `app/src/main/java/eu/kanade/tachiyomi/util/system/AnimationExtensions.kt` | `Context.animatorDurationScale` reading `Settings.Global.ANIMATOR_DURATION_SCALE`. | Only used in `App.kt` (Coil) and `ReaderPageImageView.kt` (zoom duration). Should power a Compose reduced-motion helper too! |
| `presentation-core/.../components/PullToSwitchContainer.kt` + `app/.../reader/ChapterPullTransition.kt` | Two-phase elastic pull-to-switch-chapter container with `PullArrowPill` and `PullArrowIcon`. | Already polished, GPU-composited (`graphicsLayer`). Note: `ReadiumEpubViewer` and `WebtoonViewer` duplicate the `ValueAnimator` pull/overlay math instead of sharing a controller. |
| `presentation-core/.../components/Shimmer.kt` | `Modifier.shimmer()` + `MangaDetailShimmer`, `MangaDetailTabletShimmer`, `ChapterListShimmer`, `MangaListShimmer`, `FeedShimmer`. | `FeedShimmer` is explicitly noted as unused (`FeedCardShimmer.kt:39`); `Shimmer` runs infinite transition even if reduced motion is on. |
| `app/src/main/java/eu/kanade/presentation/library/components/AchievementTierAnimation.kt` | Quantized infinite gradient sweep (`TIER_PROGRESS_STEPS = 24`) to reduce recomposition from 60 fps brush allocation. | Smart optimization! Respects its own `animationsEnabled` toggle. |
| `app/src/main/res/anim/` and `res/anim-v33/` | `shared_axis_x_{push,pop}_{enter,exit}.xml` for Activity-to-Activity transitions (`ReaderActivity`, `WebViewActivity`, `AnimePlanetLoginActivity`, `InterceptActivity`, `EhLoginActivity`). | Clean; API 33+ uses `30dp` slide, older uses `5%p`. Matches Compose `materialSharedAxisX` conceptually. |

### 5.3 Duplicated / Inconsistent Motion Patterns Found

1. **Splash vs. In-App Easing & Durations:**
   - `MainActivity.kt` splash uses `FastOutSlowInInterpolator` / `LinearOutSlowInInterpolator` with 650 ms spin loop + 900 ms exit (`SPLASH_EXIT_ANIM_DURATION`).
   - `HomeScreen.kt` uses `UiMotion.NAV_BAR_DURATION` (220 ms) + `UiMotion.TAB_DURATION` (220 ms).
   - `ReaderAppBars.kt` uses hardcoded `tween(200)` slide and `tween(150)` fade (ignores `UiMotion`).
   - `AdaptiveSheet.kt` uses hardcoded `tween(350)` (ignores `UiMotion.SHEET_FADE_IN = 220` / `SHEET_FADE_OUT = 90`).
   - `MangaScreen.kt` uses `scaleIn(tween(200))` for its FAB; `DownloadQueueScreen.kt` uses default `scaleIn() + fadeIn()` with no duration; `LibraryBottomActionMenu` has a **`delayMillis = 300`** on `expandVertically` whereas `MangaBottomActionMenu` has **0 delay**!
   - `LibraryTab.kt` hardcodes `180/150 ms` for toolbar and `220/240/180 ms` for folder slide.
2. **Pull-to-Switch-Chapter Logic Duplicated 3 Ways:**
   - `PullToSwitchContainer.kt` (Compose `spring(0.78f, StiffnessMediumLow)` + `scaleY` stretch)
   - `ReadiumEpubViewer.kt` (manual `ValueAnimator` 220 ms `DecelerateInterpolator`, pure translation, no `scaleY`)
   - `WebtoonViewer.kt` (manual `ValueAnimator` 220 ms `DecelerateInterpolator`, pure translation, no `scaleY`)
   *(Note: Pure translation in `ReadiumEpubViewer` and `WebtoonViewer` is deliberately better for sharp bitmaps/text than `PullToSwitchContainer`'s `scaleY` stretch!)*
3. **Hardcoded Coil `.crossfade(true)` Bypasses System Animation Opt-Out:**
   - `App.kt:543-545` deliberately omits `crossfade` when `animatorDurationScale == 0f`.
   - `SeriesCover.kt:67,89` and `MangaInfoBox.kt:116,234,257,339,365` override that with `.crossfade(true)`.
4. **Dead / No-Op Animation Code:**
   - `ui/manga/MangaScreen.kt:125,152`: `Crossfade(targetState = true)` wraps the loading shimmer and immediately returns — it never crossfades to `MangaDetailContent`.
   - `ReaderActivity.kt:1647`: Checks `window.sharedElementEnterTransition is MaterialContainerTransform`, yet **0 callers** anywhere in `app/src/main` call `makeSceneTransitionAnimation` or set `transitionName`.

---

## 6. Current Navigation Map

Inkumi uses **Navigation 3** with **two nested `NavDisplay` hosts** plus **separate Android `Activity` launches** for the reader and external tools:

```mermaid
flowchart TD
    Main["MainActivity (Root NavDisplay - materialSharedAxisX)"]
    Home["HomeRoute (Nested NavDisplay - materialFadeThrough 220ms)"]
    Lib["TopLevelRoute.Library"]
    Upd["TopLevelRoute.Updates"]
    His["TopLevelRoute.History"]
    Bro["TopLevelRoute.Browse (HorizontalPager)"]
    Mor["TopLevelRoute.More"]

    Manga["MangaRoute (MangaScreen)"]
    Notes["MangaNotesRoute"]
    Preview["ChapterPreviewRoute"]
    Track["TrackInfoDialogRoute (OverlaySheetScene)"]
    Scanlator["ScanlatorPreferenceRoute"]
    Palette["PaletteRoute"]
    Meta["MetadataViewRoute"]
    PagePrev["PagePreviewRoute"]
    Recs["RecommendsRoute / BrowseRecommendsRoute"]
    GlobalSearch["GlobalSearchRoute"]
    BrowseSrc["BrowseSourceRoute"]
    SrcFeed["SourceFeedRoute"]
    Upcoming["UpcomingRoute"]
    Downloads["DownloadQueueRoute"]
    Cats["CategoryRoute"]
    Stats["StatsRoute"]
    Storage["StorageOverviewRoute"]
    Settings["SettingsRoute (TwoPaneSettingsScene on tablet)"]
    SettingsDetail["Settings*Route (20+ screens)"]
    Reader["ReaderActivity (Separate Activity - XML shared_axis_x)"]
    CoverDlg["MangaCoverDialog (Compose Dialog + Haze)"]
    ImgDlg["NovelImageViewerDialog (Compose Dialog)"]

    Main --> Home
    Home --> Lib
    Home --> Upd
    Home --> His
    Home --> Bro
    Home --> Mor

    Lib -->|"Click series/manga"| Manga
    Lib -->|"Continue button"| Reader
    Lib -->|"Folder tile (in-place AnimatedContent)"| Lib
    Upd -->|"Click cover"| Manga
    Upd -->|"Click chapter"| Reader
    Upd -->|"Calendar"| Upcoming
    His -->|"Click cover"| Manga
    His -->|"Resume"| Reader
    Bro -->|"Tab reselect"| GlobalSearch
    Bro -->|"Source"| BrowseSrc
    Bro -->|"Feed"| SrcFeed
    Mor -->|"Queue"| Downloads
    Mor -->|"Categories"| Cats
    Mor -->|"Stats"| Stats
    Mor -->|"Settings"| Settings
    Settings -->|"Category click"| SettingsDetail

    Manga -->|"Tap cover"| CoverDlg
    Manga -->|"Click chapter"| Reader
    Manga -->|"Notes"| Notes
    Manga -->|"Preview"| Preview
    Manga -->|"Track"| Track
    Manga -->|"Scanlator"| Scanlator
    Manga -->|"Palette"| Palette
    Manga -->|"Metadata"| Meta
    Manga -->|"Page preview"| PagePrev
    Manga -->|"Recommendations"| Recs
    Reader -->|"Long-press book image"| ImgDlg
```

### Current Transitions by Relationship

| Navigation Relationship | Current Transition | Recommended Transition | Reason |
|---|---|---|---|
| **Top-level Tabs** (`HomeScreen` nested `NavDisplay`) | `materialFadeThrough` (`220ms`, `initialScale = 1f`) | Keep fade-through (optionally tune with subtle scale `0.98f`? Only if tested; current `1f` avoids cover flicker) | Tabs are peers, not parent→child. Sliding tabs horizontally implies hierarchy that doesn't exist. |
| **Root push/pop** (`MainActivity` `NavDisplay`) | `materialSharedAxisXIn/Out` (`300ms` default inside soup library) for **every** route | Differentiate by relationship: **Shared element / fade-through** for `MangaRoute` from covers, **SharedAxisX** for drill-downs, **SharedAxisY / slide-up** for modal-like screens (`PaletteRoute`, `MangaNotesRoute`, `GlobalSearchRoute`, `SettingsSearchRoute`) | Different relationships feel clearer when motion communicates *where* you went (deeper vs. modal vs. lateral). |
| **Predictive Back** (`MainActivity` `NavDisplay`) | Same `materialSharedAxisXIn/Out` (does **not** mirror swipe progress properly) | True progress-driven scale/translation predictive pop spec | Makes edge-swipe back feel tactile and native on Android 14–16. |
| **Overlay route** (`TrackInfoDialogRoute` via `OverlaySheetScene`) | Custom `OverlaySheetScene` over `previousEntries` wrapping `AdaptiveSheet` | Keep `OverlaySheetScene`; improve `AdaptiveSheet` scrim fade & tablet exit wait | Prevents abrupt backdrop changes and fixes instant tablet dismissal. |
| **Tablet Settings** (`TwoPaneSettingsScene`) | `AnimatedContent` with `materialSharedAxisX(forward = true)` (always slides **forward**!) | Direction-aware `forward = isPushing` or subtle fade-through for switching sibling categories | Currently clicking a different settings category always slides left-to-right even when moving upward in the list. |
| **Library → Series Folder** (`LibraryTab.kt:464`) | `AnimatedContent` (fade + horizontal slide `it/6` & `-it/8`) | Keep and migrate hardcoded timings to `UiMotion` | Already smooth and communicates drilling into a folder nicely. |
| **MainActivity → `ReaderActivity`** | XML `shared_axis_x_push/pop` via `overrideActivityTransition` (API 34+) / `overridePendingTransition` | Keep XML fade-zoom or subtle shared-axis (cross-Activity shared element is high risk!) | Separate `singleTask` Activity with GPU `SurfaceView` / WebView makes hero transforms fragile. |
| **Browse sub-tabs** (`TabbedScreen` `HorizontalPager`) | `animateScrollToPage` + swipe | Keep; optionally polish indicator transition | Standard M3 pager behavior. |
| **Manga → `RelatedMangasScreen`** (`ui/manga/MangaScreen.kt:178`) | `Crossfade` | SharedAxisX or keep `Crossfade` | Works cleanly; `SharedAxisX` would match pushing deeper. |

---

## 7. Animation Opportunity Map

| Screen / Component | Current Behaviour | Proposed Animation | Difficulty | Impact | Relevant Files |
|---|---|---|---|---|---|
| `AdaptiveSheet` (all 16 sheets) | Tablet snaps away instantly (`targetAlpha = 0f` then immediate `onDismissRequest()`); no backdrop dim fade inside component; hardcoded `350ms` | Wait for tablet fade-out before dismissing; add smooth scrim alpha tied to drag offset; unify timing with `UiMotion` | **Easy** | **High** | `presentation-core/.../components/AdaptiveSheet.kt`, `app/.../components/AdaptiveSheet.kt` |
| `MangaScreen` shimmer → content | Hard snap (`Crossfade(targetState = true)` is a no-op with early `return`) | Real loading→loaded crossfade + slight vertical settle | **Easy** | **High** | `app/.../ui/manga/MangaScreen.kt` (lines 125–162) |
| `SeriesCover` & `MangaInfoBox` image crossfade | Hardcoded `.crossfade(true)` ignores `animatorDurationScale == 0` | Remove `.crossfade(true)` override so `App.kt`'s global reduced-motion-aware config applies | **Easy** | **Medium** | `app/.../presentation/library/components/SeriesCover.kt`, `app/.../presentation/manga/components/MangaInfoBox.kt` |
| `UiMotion` adoption & unification | Only `HomeScreen` uses `UiMotion`; other screens hardcode 150–500 ms | Move `UiMotion` to `:presentation-core`, add reduced-motion scaling & springs, migrate `ReaderAppBars`, `AdaptiveSheet`, `MangaBottomActionMenu`, `LibraryTab`, `DownloadQueueScreen` | **Easy** | **High** | `app/.../presentation/util/UiMotion.kt`, `presentation-core/...` |
| `MangaActionRow` favorite/tracking/reread buttons | Icon/color swap instantly on tap | Spring scale pop ("heart beat") + `animateColorAsState` + `Crossfade` icon | **Easy** | **Medium** | `app/.../presentation/manga/components/MangaActionRow.kt` |
| `ChapterDownloadIndicator` | Hard `when` branch swap between NotDownloaded → Downloading → Downloaded → Error | `AnimatedContent` (scale + fade) between states, keep smooth ring progress | **Easy** | **Medium** | `app/.../presentation/manga/components/ChapterDownloadIndicator.kt` |
| `ReaderSettingsDialog` Color Filter tab dim | `window?.setDimAmount(0f/0.5f)` snaps abruptly | Animate dim amount smoothly with `Animatable` / `ValueAnimator` | **Easy** | **Low-Med** | `app/.../presentation/reader/settings/ReaderSettingsDialog.kt` |
| `WebGpuViewerSettings` shader parameter expand | `if (expanded) ShaderParams(...)` snaps open/closed | `AnimatedVisibility(expandVertically + fadeIn)` + rotating chevron | **Easy** | **Low-Med** | `app/.../ui/reader/viewer/webgpu/upstream/WebGpuViewerSettings.kt` |
| `EmptyScreen` / `InfoScreen` | Instant appearance with static kaomoji | Gentle entrance fade + slight vertical float (disabled under reduced motion) | **Easy** | **Low** | `presentation-core/.../screens/EmptyScreen.kt` |
| `Library` grids & list sorting/filtering | Stable `key`s already exist, **0 `animateItem()`** | Add `animateItemFastScroll()` (or `animateItem()` with `UiMotion` spring) to all 5 library layouts | **Easy–Moderate** | **High** | `LibraryCompactGrid.kt`, `LibraryComfortableGrid.kt`, `LibraryStaggeredGrid.kt`, `LibraryList.kt`, `LibraryFolderGrid.kt`, `SeriesFolderContent.kt` |
| `SearchToolbar` expand/collapse | Hard `if (searchQuery == null)` swap in `TopAppBar` | `AnimatedContent` (fade + slight horizontal slide) between title and search field + icon swap | **Moderate** | **Medium** | `app/.../presentation/components/AppBar.kt` |
| `MangaScreen` header parallax & cover settle | Top bar alpha fades; backdrop blur image is static during scroll | Subtle `graphicsLayer` parallax (`translationY`) + gentle scale on cover backdrop tied to `chapterListState` | **Moderate** | **Medium** | `app/.../presentation/manga/MangaScreen.kt`, `MangaInfoBox.kt` |
| `MangaScreen` chapter list & `Updates` / `History` | `MangaScreenChapters` uses `key` but no `animateItem()`; `HistoryScreen` uses fragile `hashCode()` keys | Replace fragile `hashCode()` keys where possible; add `animateItemFastScroll()` on chapter filter/sort changes | **Moderate** | **Medium** | `MangaScreenChapters.kt`, `HistoryScreen.kt`, `UpdatesUiItem.kt` |
| `MangaCoverDialog` & `NovelImageViewerDialog` | Instant `Dialog` pop-in/out; no drag-to-dismiss | Animated backdrop fade + scale-in/out + vertical drag-to-dismiss on unzoomed image | **Moderate** | **High** | `MangaCoverDialog.kt`, `NovelImageViewerDialog.kt` |
| `NavDisplay` route-specific transitions | One-size-fits-all `materialSharedAxisX` for every route | Route metadata (`TransitionStyle`: SharedAxisX, SharedAxisY/Modal, FadeThrough) consumed in `MainActivity` | **Moderate** | **Medium-High** | `core/navigation/...`, `MainActivity.kt` |
| `TwoPaneSettingsScene` directionality | Always `materialSharedAxisX(forward = true)` | Track previous category index or use fade-through for sibling switches, X-axis for sub-screens | **Moderate** | **Low-Med** | `core/navigation/.../TwoPaneSettingsScene.kt` |
| **Shared Element: Cover → `MangaRoute`** | None (hard X-axis push between grids and details) | `SharedTransitionLayout` wrapping `MainActivity`'s `NavDisplay`, passing scope via `CompositionLocal` to grids & `MangaInfoBox` | **Hard** | **Very High** | `MainActivity.kt`, `HomeScreen.kt`, `Library*Grid.kt`, `UpdatesUiItem.kt`, `HistoryScreen.kt`, `MangaInfoBox.kt`, `MangaScreen.kt` |
| **Shared Element: Cover → `MangaCoverDialog`** | Instant `Dialog` overlay with Haze blur | Move lightbox from separate `Dialog` window into an in-window overlay inside `SharedTransitionLayout` so cover animates smoothly to full screen and back | **Hard** | **High** | `ui/manga/MangaScreen.kt`, `MangaCoverDialog.kt` |
| **True Predictive Back (in-app)** | `NavDisplay` ignores swipe progress; 66 `BackHandler` calls across 28 files snap immediately | Upgrade `predictivePopTransitionSpec` to use edge/progress + migrate key `BackHandler`s (search bars, selection modes, `AdaptiveSheet`, folder drill-in) to `PredictiveBackHandler` | **Hard** | **High** | `MainActivity.kt`, `HomeScreen.kt`, `AdaptiveSheet.kt`, plus 28 files with `BackHandler` |
| **Download Queue list animations** | Classic `RecyclerView` + `FlexibleAdapter` inside `AndroidView` | Either configure `DefaultItemAnimator` (moderate) or migrate `DownloadQueueScreen` to Compose `LazyColumn` + `Reorderable` (hard) | **Moderate** (View) / **Hard** (Compose) | **Medium** | `ui/download/DownloadQueueScreen.kt`, `DownloadAdapter.kt` |
| **Cross-Activity hero transition (`Manga` → `ReaderActivity`)** | Dead `MaterialContainerTransform` check in `ReaderActivity.kt:1647`, XML `shared_axis_x` | **NOT recommended** (cross-Activity + `singleTask` + GPU `SurfaceView`/WebView) | **Very Hard** | **Low** (high risk) | `ReaderActivity.kt`, 12 callers of `ReaderActivity.newIntent` |
| **3D realistic physics page curl in Readium EPUB** | Readium 3.4.0 owns `EpubNavigatorFragment` rendering internally | **NOT recommended** (requires modifying/forking Readium internals or glitchy WebView canvas capture) | **Very Hard** | **Low-Med** | Third-party `readium-navigator:3.4.0` AAR |
| **Heavy decorative effects on every library scroll** (continuous blur/shimmer/parallax per card) | Static cards (fast scrolling) | **NOT recommended** (jank + GPU memory drain on low-end devices) | **Very Hard** (to keep smooth) | **Negative** | Library grids |

---

## 8. Detailed Animation Recommendations

Below are the concrete design proposals organized by the 12 categories from your audit brief.

### A. Shared Element Transitions
- **Plain-English explanation:** When you tap a book cover in the Library, instead of the old screen sliding away and a brand-new copy appearing elsewhere, that exact cover smoothly flies and grows into its spot on the Details screen.
- **Inkumi status:** **MISSING** (0 usages of `SharedTransitionLayout`, `sharedElement`, or `sharedBounds`).
- **Feasibility:** Compose Animation `1.12.0` **already supports this**—no new dependency is needed.
- **Best candidates in Inkumi:**
  1. **Library / Updates / History / Browse / Related → `MangaRoute` cover artwork** (`LibraryCompactGrid`, `LibraryComfortableGrid`, `LibraryStaggeredGrid`, `LibraryList`, `LibraryFolderGrid`, `SeriesFolderContent`, `UpdatesUiItem`, `HistoryScreen`, `RelatedMangasRow` → `MangaInfoBox`). **Unique key:** `"manga-cover-${mangaId}"` (Wait: beware duplicate keys if the same manga appears simultaneously in `RelatedMangasRow` or `HorizontalPager` offscreen pages! Scope keys by `sourceTag` or only enable on the active page/entry).
  2. **`MangaInfoBox` cover → `MangaCoverDialog` full-screen cover:** Currently **blocked** because `MangaCoverDialog` uses a Compose `Dialog`, which creates a separate Android Window—Compose shared elements cannot fly across two separate Windows! Switching it to an in-window overlay inside `MangaScreen` (with `BackHandler` and haze) unlocks true hero expansion AND smooth dismissal back to the thumbnail.
  3. **Novel illustration thumbnail → `NovelImageViewerDialog`:** Very hard because the thumbnail lives *inside* a WebView (`ReadiumEpubViewer` or `NovelWebViewer`), where Compose does not know the exact screen rectangle of the tapped `<img>` without extra JS/hit-test bounding-box plumbing.

### B. Container Transformations
- **Search bar (`SearchToolbar` in `AppBar.kt`):** Smoothly morph between title + search icon and text field + clear/back icons using `AnimatedContent` and subtle width/alpha transitions (no separate overlay window required).
- **Compact FAB / pills (`MangaScreen` Read FAB, `DownloadQueueScreen` Pause/Resume FAB):** Already expand/shrink text cleanly and scale in/out, just with inconsistent specs.
- **MangaCard → `MangaRoute`:** Full container transform (expanding rounded rectangle surface) is visually heavy when combined with `MangaInfoBox`'s blurred backdrop and `Haze`. Prefer **cover-only shared element + crossfade/fade-through body** for smoother 60/120 fps performance.
- **Reader `ChapterNavigator` seek bubble:** Show a subtle animated page/chapter tooltip pill when dragging the slider (optional polish; keep zero lag during dragging).

### C. Screen Navigation Transitions
- **EXISTS:**
  - `MainActivity`: `materialSharedAxisXIn/Out` for all pushed routes.
  - `HomeScreen`: `materialFadeThroughIn/Out` (`220ms`, `initialScale = 1f`) for the 5 bottom tabs.
  - `TwoPaneSettingsScene`: `materialSharedAxisX(forward = true)` for tablet right-hand detail pane.
  - `OnboardingScreen`: `materialSharedAxisX(forward = targetState > initialState)`.
  - External Activities (`ReaderActivity`, `WebViewActivity`, etc.): XML `shared_axis_x_*.xml`.
- **RECOMMENDED:** Add a small `NavMetadataKey<NavTransitionType>` in `:core:navigation` (just like `OverlaySheetScene.OverlaySheetKey` and `TwoPaneSettingsScene.ListKey` already work!) with 3–4 simple modes:
  - `SharedAxisX` (default drill-downs: `BrowseSourceRoute`, `Settings*Route`, `ExtensionDetailsRoute`, etc.)
  - `SharedAxisY` or subtle vertical slide + fade (focused editors/search: `GlobalSearchRoute`, `SettingsSearchRoute`, `MangaNotesRoute`, `PaletteRoute`)
  - `FadeThrough` (detail handoffs when shared-element covers are active, or sibling replacements)
  - `None` / instant when reduced motion is enabled.
- Fix `TwoPaneSettingsScene` so switching between sibling settings sections uses fade-through (or knows direction) instead of always sliding left-to-right.

### D. Expand and Collapse Animations
- **EXISTS:** `CollapsibleBox.kt` (uses default `AnimatedVisibility`), `ExpandableMangaDescription.kt` (custom `Layout` + `animateFloatAsState` + `animatedVectorResource(R.drawable.anim_caret_down)` + `animateContentSize(spring())` on tags!), `UpdatesUiItem.kt` (expandable grouped updates with `anim_caret_down`), `PreferenceItem.kt` (`StatusWrapper` with `expandVertically + fadeIn`), `ExhUtils.kt` (auto-scroll drawer).
- **MISSING / OPPORTUNITIES:**
  - `WebGpuViewerSettings.kt` (`SamplerItem` line 231, `ShaderList` line 294): Shader parameter drawers snap open/closed with raw `if (expanded)`. Wrap with `AnimatedVisibility` + rotating chevron.
  - `CollapsibleBox.kt`: Swap abrupt `ExpandLess`/`ExpandMore` icon flip for rotating `graphicsLayer { rotationZ = ... }` or the existing `R.drawable.anim_caret_down` animated vector for visual consistency with `MangaScreen` and `UpdatesUiItem`.
  - Check `MangaScreen` chapter filter/notes sections and `SettingsSearchScreen` results for smooth size changes.

### E. List and Grid Animations
- **EXISTS:** 22 files already use `animateItem()` or `animateItemFastScroll()` (including `SourcesScreen`, `ExtensionsScreen`, `FeedScreen`, `GlobalSearchScreen`, `CategoryScreen`, `StorageScreenContent`, `SettingsNavbarTabsScreen`, `ScanlatorPreferenceScreen`, `MigrationConfigScreen`, `RecommendsScreen`, `HistoryScreen`, `UpdatesUiItem`).
- **GREAT NEWS:** All 5 library layouts (`LibraryCompactGrid`, `LibraryComfortableGrid`, `LibraryStaggeredGrid`, `LibraryList`, `LibraryFolderGrid`) **already use stable `key = { it.key }`!**
- **GAP:** None of those library layouts actually apply `.animateItem()` / `.animateItemFastScroll()`!
- **Watch out for 2 gotchas:**
  1. On huge libraries (1,000+ manga), fade-in/out animations during fast scrolling trigger Google Issue #352584409 (already noted in `FastScrollAnimateItem.kt`). Use `animateItemFastScroll()` (placement animation only, `fadeInSpec = null, fadeOutSpec = null`) or disable placement animations above a threshold / while fast-scrolling!
  2. **Fragile `hashCode()` keys:** `HistoryScreen.kt:181` (`"history-${it.hashCode()}"`), `SourcesScreen.kt:121`, `ExtensionsScreen.kt:158`, and `MangaScreenChapters.kt:116` (`MissingCount`) use `.hashCode()`. Hash-based keys can break item-identity animations when unrelated fields change (e.g., reading progress updates). Replace with stable IDs (like `history.id` or `chapterId`) before enabling stronger animations.
  3. **Download Queue (`DownloadQueueScreen.kt`)** is a classic `RecyclerView` + `FlexibleAdapter`. Compose `animateItem()` does not apply to it. Short-term: ensure a lightweight `ItemAnimator` is enabled (with change animations disabled on progress ticks to avoid flicker!). Long-term: only migrate to Compose `LazyColumn` if planned independently.

### F. Micro-interactions
- **Favorite button (`MangaActionRow.kt`):** Currently swaps `FavoriteBorder` ↔ `Favorite` and tint instantly. Add a subtle spring bounce (`scale` 1.0 → 1.18 → 1.0) + `animateColorAsState` + `Crossfade` on the icon.
- **Bookmark / Reread / Tracking buttons (`MangaActionRow.kt` & `ReaderAppBars.kt`):** Smooth tint + subtle pop on state change.
- **Download button (`ChapterDownloadIndicator.kt`):** Currently switches `when (downloadState)` instantly. Wrap with `AnimatedContent` (quick scale + fade, e.g., 150 ms) while preserving the existing smooth `ProgressAnimationSpec` ring inside `DownloadingIndicator` and `UpscalingIndicator`.
- **Empty & Loading states (`EmptyScreen.kt`, `LoadingScreen.kt`):** Gentle fade-in so errors/empty states don't startle the user. Keep `LoadingScreen` pulse subtle and respect reduced motion.
- **Press feedback on clickable cards:** Compose Material3 ripple is already present; optionally avoid heavy scale-on-press on every library card (can interfere with scrolling feel and long-press drag selection). Keep subtle scale feedback reserved for primary buttons/chips if desired.
- **Switches & checkboxes:** Standard Material3 components already animate thumb position and checkmark fill. Just avoid overriding them unnecessarily.
- **Achievement cards (`SettingsAchievementsRoute.kt`):** Already well-guarded by `animationsEnabled` + quantized 24-step brush updates + 2-card `LazyColumn` row splitting.

### G. Bottom Sheets, Dialogs and Popups
- **`AdaptiveSheet.kt` (BIGGEST quick win in this category!):**
  - **Bug verified at lines 62–74:** On tablets, `internalOnDismissRequest` sets `targetAlpha = 0f` and calls `onDismissRequest()` immediately in the same coroutine tick—Compose removes the dialog before a single exit frame renders! Fix: wait for the fade-out animation (e.g., `Animatable` or `LaunchedEffect` awaiting animation completion) before invoking `onDismissRequest()`.
  - **Missing backdrop scrim animation:** On phones, `AdaptiveSheet` relies on the platform `Dialog` dim window instead of drawing a Compose scrim whose alpha smoothly follows drag position (`anchoredDraggableState`).
  - **Timing inconsistency:** Hardcoded `tween(350)` instead of `UiMotion` tokens (e.g., enter ~240 ms emphasized decelerate, exit ~160 ms emphasized accelerate — snappy exit feels much faster!).
  - **Optional upgrade:** Add subtle `graphicsLayer` scale (`0.96f → 1f`) + fade on tablet modal entrance/exit.
- **`AlertDialog` (79 files):** Compose M3 `AlertDialog` uses the system Dialog window animation (usually instant/basic fade). Keep standard system behavior or consider a very gentle scale+fade only on a centralized wrapper—do NOT manually rewrite all 79 call sites!
- **`DropdownMenu` (18 files):** Material3 `DropdownMenu` already includes its built-in scale+alpha expand animation from its anchor point. Only check `DefaultDropdownMenuOffset` so menus don't visually jump awkwardly.
- **`ReaderSettingsDialog.kt`:** Animate `window.setDimAmount` smoothly (over ~200 ms) when switching to/from the `ColorFilter` tab.

### H. Scroll-linked Animations
- **EXISTS:**
  - `MangaScreen.kt`: `titleAlpha` and `backgroundAlpha` driven by `derivedStateOf` on `chapterListState` (animated with `animateFloatAsState`).
  - `Scaffold.kt`: `LocalAutoHideTopBarOnScroll` drives `TopAppBarDefaults.enterAlwaysScrollBehavior`.
  - `HomeScreen.kt`: `autoHideConnection` hides/shows `FloatingNavigationBar` on scroll with `slideInVertically`/`slideOutVertically` (`UiMotion.NAV_BAR_DURATION = 220ms`).
  - `AnimatedFloatingSearchBox`: shows/hides based on `listState.isItemScrollingUp()`.
  - `MangaScreen` & `DownloadQueueScreen` FABs: collapse/expand label based on scroll direction (`shouldExpandFAB()` / `fabExpanded`).
- **RECOMMENDED:**
  - **Subtle parallax on `MangaInfoBox` backdrop** (`translationY` = scroll offset × `0.3f`, read strictly inside `graphicsLayer { ... }` so it doesn't trigger recomposition!). Guard against overscroll/pull-to-refresh glitches and disable under reduced motion.
  - **Note:** Keep `LazyColumn` / `LazyGrid` scroll headers *simple*. Avoid animating blur radius dynamically on scroll (`Modifier.blur()` re-renders expensive offscreen buffers every frame and causes severe frame drops on Android < 12 or mid-range GPUs!).

### I. Image Viewer Animations
Inkumi has **two** full-screen Compose image lightboxes:
1. **`MangaCoverDialog.kt`** (uses `WebGpuRenderer` `ImageViewer` or `ReaderPageImageView` with `SubsamplingScaleImageView`/`PhotoView`, wrapped in `Dialog` with `hazeEffect` blur).
2. **`NovelImageViewerDialog.kt`** (uses `ReaderPageImageView`, wrapped in `Dialog` with solid reader background).

- **Current gaps:**
  - Both appear and vanish instantly with **no fade/scale transition**.
  - Neither supports **drag-to-dismiss** (swiping down on an unzoomed image to close smoothly).
  - Pinch-to-zoom and double-tap zoom are already handled well inside `SubsamplingScaleImageView` (`zoomDuration = 400/500ms` scaled by `animatorDurationScale`), `PhotoView`, and `WebGpuRenderer` (`ImageViewer`).
- **Important architectural constraint:** Both use `AndroidView` / `SurfaceView` inside a separate `Dialog` window.
  - *Easy/Moderate path:* Add fade + slight scale entrance/exit + vertical drag-to-dismiss (checking zoom scale == fitted/1x before intercepting vertical drag, so zoomed panning is never hijacked!).
  - *Hard path:* True thumbnail-to-fullscreen hero animation requires moving `MangaCoverDialog` out of `Dialog` into an in-window overlay inside `MangaScreen` / `SharedTransitionLayout`.

### J. Reader Animations
Covered in full dedicated detail in **Section 13** below (because WebGPU Manga, Legacy Manga, Readium EPUB, and Novel WebView are four completely different architectures).

### K. Predictive Back
- **Plain-English explanation:** On Android 14+, when you start swiping from the side of the screen to go back, the current page shrinks slightly and peeks the previous page underneath so you can see where you're going—and cancel by swiping back.
- **EXISTS:**
  - `AndroidManifest.xml:52` already sets `android:enableOnBackInvokedCallback="true"`!
  - `MainActivity.kt:449` and `HomeScreen.kt:365` already define `predictivePopTransitionSpec` on `NavDisplay`.
- **THE CATCH / BLOCKER:**
  1. `MainActivity`'s `predictivePopTransitionSpec` just returns the exact same `materialSharedAxisXIn/Out` as normal pop—it does not feel like a true gesture-scrubbed scale/peek transition (`scaleOut`/`scaleIn` + `fadeOut`).
  2. `HomeScreen`'s nested `NavDisplay` returns `tabContentSpec` (cross-fade) for `predictivePopTransitionSpec`.
  3. **66 `BackHandler` calls in 28 files** intercept the back gesture *before* Predictive Back can animate—including `MangaScreen.kt`, `LibraryTab.kt`, `AdaptiveSheet.kt`, `HistoryScreen.kt`, `UpdatesScreen.kt`, `SourcesScreen.kt`, `BrowseSourceScreen.kt`, `GlobalSearchScreen.kt`, `OnboardingScreen.kt`, `WebViewScreenContent.kt`, `MigrationConfigScreen.kt`, `MigrationListScreen.kt`, etc.
  4. **0 usages of `PredictiveBackHandler`.**
- **IMPORTANT WARNING:** Notice the existing `KMK` comments in `MainActivity.kt:413-430` and `Navigation.kt:79-83`! Nav3 `1.2.0-rc01` has a known race where a stale-enabled `onBack` callback can fire twice and try to empty the back stack (which crashes `NavDisplay`). **Any Predictive Back changes MUST preserve the `if (backStack.size > 1)` floor guard!**

### L. Other Opportunities Discovered
1. **`AppStateBanners` (`Banners.kt`):** Currently `enter = expandVertically(), exit = shrinkVertically()` with default specs. Adding `fadeIn/fadeOut` + `UiMotion` duration makes status banners (Incognito, Updating, Syncing, Cloudflare bypass) feel softer and less abrupt.
2. **Pull-to-switch-chapter consolidation:** `ReadiumEpubViewer` and `WebtoonViewer` both hand-roll `ValueAnimator(220ms)` + `PullArrowPill` overlay. Extracting a shared pull physics config (not forcing `scaleY` bitmap stretch!) keeps the feel identical across readers.
3. **Reader menu bar sync (`ReaderAppBars.kt`):** Currently uses hardcoded 200 ms slide + 150 ms fade. Connecting it to `UiMotion` (and optionally disabling slide under e-ink mode!) improves e-ink responsiveness dramatically. *(Wait: `HyoukanWebGpuPresentation` already selects no page transition under e-ink—extending that to chrome bars is a great domain-specific polish!)*
4. **Onboarding step indicator / finish transition (`OnboardingScreen.kt`):** Already uses `materialSharedAxisX`; ensure finish transition back to `HomeRoute` feels clean and doesn't trip the root-floor guard.

---

## 9. Easy / Moderate / Hard / Very Hard Classification

Effort is stated relatively (**S** = tiny / focused, **M** = multi-file / coordinated, **L** = architectural / cross-system, **XL** = major rewrite or risky third-party work) rather than invented calendar days.

### 1. Easy — Quick Wins (Relative Effort: S)

| # | Recommendation | Why It's Easy | Key Files | Reuses | Risks | UX Benefit | Testing |
|---|---|---|---|---|---|---|---|
| E1 | Fix `MangaScreen` no-op shimmer `Crossfade` | Replace dead `Crossfade(targetState = true)` with proper state-driven `Crossfade` around loading vs. success | `ui/manga/MangaScreen.kt` | Compose `Crossfade`, `MangaDetailShimmer` | Ensure `MangaViewModel` state transitions cleanly and doesn't flicker on cached manga | **High** — kills jarring pop-in on every manga open | Open slow online manga, cached local manga, tablet split |
| E2 | Fix `AdaptiveSheet` instant tablet dismissal & unify timings | Await animation completion before calling `onDismissRequest()`; replace hardcoded `350ms` with `UiMotion` | `presentation-core/.../AdaptiveSheet.kt` | `Animatable` / `animateFloatAsState`, `UiMotion` | Guard against double-dismiss if user taps backdrop twice during exit | **High** — all 16 sheets feel polished on tablets & consistent on phones | Tap outside, press Back, double-tap dismiss, drag-dismiss on phone & tablet |
| E3 | Respect `animatorDurationScale` in `SeriesCover` & `MangaInfoBox` | Remove hardcoded `.crossfade(true)` so `App.kt`'s Coil config wins | `SeriesCover.kt`, `MangaInfoBox.kt` | Existing `App.kt` Coil setup | None (images still crossfade normally when animations are ON) | **Medium** — faster/cleaner scrolling with animations disabled | Toggle Android Animator Duration Scale to 0× and 1×; scroll Library |
| E4 | Promote & centralize `UiMotion` in `:presentation-core` | Move existing object, add spring & reduced-motion helpers, replace hardcoded durations in `ReaderAppBars`, `MangaBottomActionMenu`, `LibraryBottomActionMenu`, `Banners`, `LibraryTab`, `DownloadQueueScreen` | `UiMotion.kt` (moved/bridged), `ReaderAppBars.kt`, `MangaBottomActionMenu.kt`, `Banners.kt`, `LibraryTab.kt`, `DownloadQueueScreen.kt` | Existing `UiMotion` | Keep compatibility alias or update ~6 import sites; check `spotlessCheck` | **High** — consistent app-wide motion rhythm | Visual check across tabs, reader bars, selection menus, banners |
| E5 | `MangaActionRow` & `ChapterDownloadIndicator` micro-interactions | Small self-contained `AnimatedContent` / spring scale on icons; zero navigation changes | `MangaActionRow.kt`, `ChapterDownloadIndicator.kt` | Compose `AnimatedContent`, `animateColorAsState`, `animateFloatAsState` | Keep hit targets unchanged; keep progress ring smooth during fast ticks | **Medium** — instant tactile confirmation when favoriting or downloading | Rapidly tap favorite, queue/cancel/finish downloads, scroll chapter list |
| E6 | Animate `WebGpuViewerSettings` shader param expand & `CollapsibleBox` caret | Local `AnimatedVisibility` + caret rotation | `WebGpuViewerSettings.kt`, `CollapsibleBox.kt` | `AnimatedVisibility`, `anim_caret_down` | Check inside scrollable `TabbedDialog` (remember `TabbedDialog` comment: never put `animateContentSize` on the `HorizontalPager`!) | **Low-Med** — removes abrupt UI jumps | Expand/collapse shader params and source filters repeatedly |
| E7 | Smooth `ReaderSettingsDialog` Color Filter window dim | Animate `window.attributes.dimAmount` instead of snapping | `ReaderSettingsDialog.kt` | `Animatable` or `ValueAnimator` | Cancel animation on tab switch / dismiss to avoid stale dim | **Low-Med** — comfortable transition when adjusting color filters | Swipe rapidly between General and Color Filter tabs |
| E8 | Gentle `EmptyScreen` / `LoadingScreen` polish | Add optional fade-in with reduced-motion guard | `presentation-core/.../EmptyScreen.kt`, `LoadingScreen.kt` | Compose `Animatable` / `graphicsLayer` | Don't delay error readability; zero infinite loops on `EmptyScreen` | **Low** — softer feedback states | Trigger empty search, offline error, and loading screens |
| E9 | Add `animateItemFastScroll()` to Library grids & list | Stable keys already exist (`it.key`); one modifier per `items {}` block | `LibraryCompactGrid.kt`, `LibraryComfortableGrid.kt`, `LibraryStaggeredGrid.kt`, `LibraryList.kt`, `LibraryFolderGrid.kt` | Existing `animateItemFastScroll()` | Watch for Google Issue #352584409 & performance on 1,000+ item libraries; test sorting/filtering bursts | **High** — library feels alive when sorting, filtering, adding/removing | Sort/filter 500+ items, toggle folder view, fast-scroll drag |

### 2. Moderate — Requires Some Work (Relative Effort: M)

| # | Recommendation | Why It's Moderate | Key Files | Risks | UX Benefit | Testing |
|---|---|---|---|---|---|---|
| M1 | `SearchToolbar` animated expand/collapse | Touches shared toolbar used across many tabs/screens; must preserve focus/keyboard timing | `app/.../components/AppBar.kt` | Keyboard opening lag or broken `FocusRequester` timing | **Medium** — smoother search entry everywhere | Test Library, Browse, Extensions, History search + rapid open/close |
| M2 | Route-aware navigation transitions (`NavTransitionType` metadata) | Coordinate metadata keys in `:core:navigation`, `AppNavGraph.kt`, and `MainActivity.kt` `NavDisplay` + fix `TwoPaneSettingsScene` directionality | `core/navigation/...`, `AppNavGraph.kt`, `MainActivity.kt`, `TwoPaneSettingsScene.kt` | Verify `NavDisplay` reads entry metadata cleanly across `TwoPaneSettingsScene` & `OverlaySheetScene` | **Medium-High** — motion matches navigation meaning (drill-in vs. modal vs. tab) | Navigate deep chains on phone and tablet; rapid back-press stress test |
| M3 | `MangaScreen` scroll-linked cover parallax | Coordinate `chapterListState` offset inside `graphicsLayer` with `PullRefresh` and `HazeState` | `presentation/manga/MangaScreen.kt`, `MangaInfoBox.kt` | Recomposition if offset is read outside `graphicsLayer`; visual gap during pull-to-refresh or tablet layout | **Medium** — adds subtle depth to series details | Phone + tablet, panorama cover mode, pull-to-refresh, fast fling |
| M4 | `AdaptiveSheet` gesture-coupled scrim + Predictive Back polish | Replace platform dim with Compose scrim tied to `AnchoredDraggableState` offset + handle back cancellation | `presentation-core/.../AdaptiveSheet.kt`, `app/.../components/AdaptiveSheet.kt` | `Dialog` window `dimAmount = 0f` interaction with status/nav bars and `ColorFilter` tab! | **Medium-High** — dragging a sheet feels natively physical | Test every sheet type, especially `ReaderSettingsDialog` Color Filter tab! |
| M5 | `MangaCoverDialog` & `NovelImageViewerDialog` entrance/exit + drag-to-dismiss | Wrap `AndroidView` in animated backdrop + intercept vertical drag **only when unzoomed** | `MangaCoverDialog.kt`, `NovelImageViewerDialog.kt` | Gesture conflict with `SubsamplingScaleImageView`, `PhotoView`, and `WebGpuRenderer` pan/zoom! | **High** — lightboxes feel fluid instead of abrupt | Unzoomed drag-down, zoomed pan, double-tap zoom, WebGPU vs. legacy renderer |
| M6 | Replace fragile `hashCode()` keys & add `animateItemFastScroll()` on History & Chapters | Must verify data-model uniqueness across merged/grouped rows | `HistoryScreen.kt`, `MangaScreenChapters.kt`, `SourcesScreen.kt`, `ExtensionsScreen.kt` | Duplicate key crashes `LazyColumn` immediately if uniqueness assumption is wrong! | **Medium** — smooth chapter filter & history removal | Test duplicate history dates, merged manga chapters, missing-chapter gaps |
| M7 | E-ink / Reduced-Motion unified mode | Add `LocalReducedMotion` CompositionLocal (reading `animatorDurationScale` + optional app pref) and wire into `UiMotion`, `Shimmer`, `LoadingScreen`, `ReaderAppBars` | `core/common` or `presentation-core`, `MainActivity.kt`, `ReaderActivity.kt` | Easy to forget one custom animator; test dynamic toggle when returning from Android Settings | **High** (accessibility & e-ink devices) | Test with Android Animator Scale = 0, e-ink reader theme, low-RAM profile |
| M8 | `DownloadQueueScreen` View `ItemAnimator` polish | Classic `RecyclerView` + `FlexibleAdapter` needs change-animation suppression on progress ticks | `DownloadQueueScreen.kt`, `DownloadAdapter.kt` | Progress updates every second can cause row flash if `supportsChangeAnimations` stays true | **Medium** — smooth queue reorder/cancel/complete without flicker | Enqueue 20 downloads, pause/resume, drag-reorder, cancel while downloading |
| M9 | `NovelWebViewer` page-turn polish (optional subtle ease / interrupt safety) | Coordinate `NovelPageTurnOverlay` animator cancellation on rapid taps and reduce-motion check | `NovelPageTurnOverlay.kt`, `NovelWebViewer.kt` | Must preserve `EpubTurnRecoveryHarness` & bitmap recycling rules in `reader/AGENTS.md`! | **Medium** — prevents overlapping/leaked animations during rapid tapping | Rapid taps in paged & double-page modes, RTL/vertical writing, low memory |

### 3. Hard — Major Implementation (Relative Effort: L)

| # | Recommendation | Why It's Hard | Key Files | Risks | UX Benefit | Testing |
|---|---|---|---|---|---|---|
| H1 | **Shared Element: Cover → `MangaRoute`** | Needs `SharedTransitionLayout` wrapping `MainActivity`'s `NavDisplay`, passing scope cleanly through `HomeScreen`'s **nested** `NavDisplay` + `HorizontalPager` + `MangaInfoBox`, handling duplicate keys (same manga in multiple tabs/related rows), and keeping `NavDisplay` transitions & `TwoPaneSettingsScene` stable | `MainActivity.kt`, `HomeScreen.kt`, `Library*Grid.kt`, `UpdatesUiItem.kt`, `HistoryScreen.kt`, `BrowseSource*`, `RelatedMangasRow.kt`, `MangaInfoBox.kt`, `MangaScreen.kt` | Frame drops during transition if backdrop blur/Haze redraws; broken key collisions; interaction with `Nav3 1.2.0-rc01`; lost cover when `MangaRoute` loads asynchronously | **Very High** — signature modern Android feel | Test every entry source (Library, Folder, Updates, History, Browse, Related), quick back-out mid-transition, rotation, tablet split |
| H2 | **In-window `MangaCoverDialog` + Shared Element hero expansion** | Requires converting `Dialog` to an in-window overlay inside `MangaScreen` (same Window as `SharedTransitionLayout`), replicating edge-to-edge/status bar/back handling, and hosting `WebGpuRenderer` `SurfaceView` cleanly during animation | `ui/manga/MangaScreen.kt`, `MangaCoverDialog.kt` | `SurfaceView` z-ordering / clipping glitches during scale transitions! (WebGPU `SurfaceView` does not clip/transform identically to Compose layers on all Android versions.) | **High** — fluid cover preview | Test on both WebGPU and legacy `ReaderPageImageView`, API 26–36, with Haze blur |
| H3 | **True app-wide Predictive Back** | Must redesign `MainActivity` + `HomeScreen` `predictivePopTransitionSpec` AND audit/migrate up to 28 files with `BackHandler` (`SelectionMode`, search bars, `AdaptiveSheet`, `Onboarding`, `WebView`, `ScanlatorPreferenceScreen`) while respecting Nav3's double-pop race guard | `MainActivity.kt`, `HomeScreen.kt`, `AdaptiveSheet.kt`, 28 `BackHandler` files | Breaking Nav3 back-stack floor guard → empty stack crash! Also conflicts with horizontal pager edge swipes | **High** — best-in-class gesture navigation feel | Test edge-swipe cancel AND commit on every screen, API 34+, rapid double-back |
| H4 | **Migrate `DownloadQueueScreen` from `RecyclerView` to Compose `LazyColumn`** | Replaces `FlexibleAdapter` + drag-and-drop binding with Compose + `Reorderable` | `DownloadQueueScreen.kt`, `DownloadAdapter.kt`, `DownloadQueueViewModel.kt` | Feature parity risk (drag handles, swipe/cancel, multi-group headers, real-time progress perf) | **Medium** — unifies theming/motion with rest of app | Large queue stress test (100+ items), drag reorder, live progress updates |

### 4. Very Hard / Not Recommended Right Now (Relative Effort: XL)

| # | Recommendation | Why It Belongs Here |
|---|---|---|
| V1 | **Cross-Activity Hero Transition (`MangaScreen` → `ReaderActivity`)** | `ReaderActivity` is a separate `singleTask` Activity hosting GPU `SurfaceView`, `WebView`, or `FragmentContainerView` (`Readium`). Attempting shared-element transitions across Activities causes black frames, orientation-change crashes (note the existing API 26 comment at `ReaderActivity.kt:1648`), and zero payoff for the risk. |
| V2 | **Realistic 3D Physics Page Curl inside `ReadiumEpubViewer`** | Readium 3.4.0 owns `EpubNavigatorFragment`'s internal WebView and paginator. Forking Readium or overlaying live screenshots every frame fights Readium's own touch handling and risks memory churn, crashes, and broken text selection/links. |
| V3 | **Converting `NovelWebViewer` or `ReadiumEpubViewer` to native Compose text** | Explicitly rejected in `ui/reader/AGENTS.md`: EPUBs rely on full HTML/CSS (drop caps, ruby, vertical writing, tables, publisher stylesheets). Rebuilding a browser engine in Compose would take months and reduce compatibility. |
| V4 | **Continuous per-item blur, shimmer, or 3D tilt during Library scrolling** | Hurts battery and drops frames on mid/low-end phones. Inkumi already targets low-RAM tiers carefully (`App.kt` memory monitor + `DeviceTier`). |
| V5 | **Upgrading `material3` to `1.5.0-alpha` solely for new Expressive `MotionScheme` APIs** | Explicitly documented in `app/build.gradle.kts:249-256` as causing **`AbstractMethodError` crashes in minified builds** with `materialKolor:5.0.1`. Do NOT do this! |
| V6 | **Novel illustration thumbnail → `NovelImageViewerDialog` hero morph** | Thumbnail coordinates live inside a sandboxed WebView DOM, across two different engines (`Readium` and `NovelWebViewer`). Too fragile for the tiny benefit over a smooth fade+scale lightbox. |

---

## 10. Priority and Impact Assessment

| Priority | Group / Items | Why This Priority | Shared Architecture (Implement Together) |
|---|---|---|---|
| **Priority 1 — Do First** (High value, Easy) | **E4** (`UiMotion` in `:presentation-core`), **E1** (fix `MangaScreen` no-op shimmer `Crossfade`), **E2** (fix `AdaptiveSheet` tablet exit bug), **E3** (respect `animatorDurationScale` in `SeriesCover`/`MangaInfoBox`), **E9** (Library `animateItemFastScroll()`), **E5** (`MangaActionRow` & `ChapterDownloadIndicator` micro-interactions) | Eliminates actual visual bugs (instant sheet close, no-op shimmer, bypassed reduced-motion), creates one motion foundation, and makes the two most-used screens (Library & Manga Details) feel immediately smoother with minimal risk. | **Bundle E4 + E2 + E3** (foundation & bug fixes). **Bundle E1 + E5** (Manga screen polish). |
| **Priority 2 — Do Next** (Useful, Moderate) | **M7** (`LocalReducedMotion` + e-ink mode), **M4** (`AdaptiveSheet` scrim + drag polish), **M5** (`MangaCoverDialog` & `NovelImageViewerDialog` fade/scale/drag-dismiss), **M2** (route-aware `NavTransitionType` + fix `TwoPaneSettingsScene`), **M1** (`SearchToolbar` animation), **M3** (`MangaScreen` parallax), **M6** (safe History/Chapter keys + `animateItemFastScroll()`), **M8** (DownloadQueue `ItemAnimator`), **E6/E7/E8** (remaining small polishes), **M9** (Novel overlay cancellation/reduced-motion) | Builds noticeably smoother navigation, lightboxes, search, and accessibility on top of Priority 1's `UiMotion` without touching fragile cross-layer architectures. | **Bundle M7 + E3 + E4** (accessibility). **Bundle M2 + TwoPane fix**. **Bundle M5** (both lightboxes together since both wrap `ReaderPageImageView`). |
| **Priority 3 — Consider Later** (Advanced, Hard) | **H1** (Shared Element cover → `MangaRoute`), **H2** (In-window `MangaCoverDialog` + hero cover), **H3** (True Predictive Back + `BackHandler` migration), **H4** (Compose `DownloadQueueScreen`) | Delivers "flagship" polish, but requires deeper coordination across nested Nav3 hosts, `SurfaceView` quirks, and 28 `BackHandler` sites. Wait until Nav3 (`1.2.0-rc01`) reaches stable if possible. | **H1 + H2** share `SharedTransitionLayout` & cover-key convention. Do **H3** only as its own carefully tested milestone. |
| **Not Recommended** | **V1** (cross-Activity hero to Reader), **V2** (3D curl in Readium), **V3** (Compose EPUB engine), **V4** (heavy library scroll FX), **V5** (`material3:1.5.0-alpha`), **V6** (WebView img hero morph) | High crash/jank/maintenance risk or broken dependency pairing (`materialKolor:5.0.1`), with minimal real-world benefit over simpler alternatives. | — |

---

## 11. Technical Dependencies and Blockers

Every item below is **verified in the repository** — nothing is guessed.

| Blocker / Constraint | Plain-Language Explanation | Affected Features | Needs Dependency Upgrade? |
|---|---|---|---|
| **`UiMotion.kt` lives in `:app`, not `:presentation-core`** | Shared components like `AdaptiveSheet`, `CollapsibleBox`, `NavigationBar`, and `Shimmer` cannot import `UiMotion` because `:presentation-core` sits *below* `:app` in the dependency graph. | Centralized motion system (E4, E2, M7) | **No** — just move/re-export the file to `:presentation-core`. |
| **`material3` pinned to `1.4.0`** (`app/build.gradle.kts:254-258`) | Newer `1.5.0-alpha` crashes text fields in minified builds due to `materialKolor:5.0.1`. | Any M3 Expressive `1.5.x` motion API | **Do NOT upgrade** until `materialKolor` supports stable M3 `1.5+`. Use existing Compose Animation `1.12.0` APIs instead! |
| **Navigation 3 is `1.2.0-rc01` (pre-release) with a stale-`onBack` double-pop race** (`MainActivity.kt:413-430`, `Navigation.kt:79-83`) | Pressing Back rapidly during a transition can invoke `onBack` twice and crash with `"backstack cannot be empty"`. | Route transitions (M2), Shared elements (H1), Predictive Back (H3) | **No upgrade required** for basic transitions/shared elements, **but** wait for stable Nav3 or test heavily for H1/H3 and keep the root-floor guards! |
| **66 `BackHandler` calls across 28 files** | Classic `BackHandler` intercepts Back without providing gesture progress, blocking Predictive Back animations on those screens/states. | Predictive Back (H3) | **No** (`PredictiveBackHandler` is in `activity-compose:1.13.0`, already bundled). |
| **Nested `NavDisplay` + `HorizontalPager`** (`MainActivity` → `HomeScreen` → `LibraryPager`) | Covers sit two navigation layers deep inside a pager that keeps adjacent pages alive. Shared-element keys must stay unique across composed offscreen pages! | Shared element cover → `MangaRoute` (H1) | **No** (Compose Animation `1.12.0` includes `SharedTransitionLayout`). |
| **`Dialog` creates a separate Android Window** | `MangaCoverDialog`, `NovelImageViewerDialog`, and `AdaptiveSheet` render inside `Dialog(...)`. Shared-element animations cannot travel from a screen Window into a separate Dialog Window. | Hero cover zoom into lightbox (H2) | **No** — requires refactoring to in-window overlay instead. |
| **`SurfaceView` / `AndroidView` inside lightboxes & readers** | `WebGpuRenderer` (`SurfaceView`), `SubsamplingScaleImageView`, `PhotoView`, and `WebView` draw outside Compose's canvas. Scaling/clipping them smoothly in animations can flicker or fail to clip on older Android versions. | H2, M5, V1 | **No** — architectural platform limit. |
| **`DownloadQueueScreen` uses `RecyclerView` + `FlexibleAdapter`** | Compose list modifiers (`animateItem`) do not work on classic Android `RecyclerView`. | Download queue animations (M8 / H4) | **No**. |
| **`ReadiumEpubViewer` uses third-party `readium-navigator:3.4.0` AAR** | Page turns, touch zones, and scrolling inside `.epub` books are owned by Readium's `EpubNavigatorFragment` WebView. | EPUB page turns (V2) | Upgrading Readium would not automatically unlock custom Compose curl effects. |
| **Fragile `hashCode()` `LazyColumn` keys** (`HistoryScreen.kt:181`, `SourcesScreen.kt:121`, `ExtensionsScreen.kt:158`, `MangaScreenChapters.kt:116`) | Using `.hashCode()` as an item key can confuse Compose about which row moved vs. was replaced, causing wrong animations or crashes on hash collisions. | List animations (M6) | **No** — just switch to stable domain IDs. |
| **Hardcoded `.crossfade(true)` in `SeriesCover.kt` & `MangaInfoBox.kt`** | Overrides `App.kt`'s `animatorDurationScale` check, forcing crossfades even when the user disabled system animations. | Accessibility / Reduced Motion (E3, M7) | **No**. |
| **Zero `androidTest` UI tests** (`app/src/androidTest` has 0 `.kt` files) | No automated Compose UI/screenshot tests exist to catch animation regressions or gesture bugs; verification must be manual on-device (plus pure unit/harness tests). | All phases | Adding Compose UI tests later would be optional (see Section 16). |
| **Large libraries & `animateItem()` fade bug** (Google Issue #352584409) | Default `animateItem()` fades items in/out awkwardly during fast scrolling. | Library & long-list animations (E9, M6) | **No** — use existing `animateItemFastScroll()`. |
| **Dynamic `Modifier.blur()` cost** | Re-blurring every scroll frame lags mid/low-end GPUs, especially on Android < 12. | Manga header parallax (M3), `Haze` + shared element (H1) | **No** — keep blur radius static; animate `alpha`/`translationY` only. |

**Summary on dependency upgrades:** **Zero** new animation libraries or upgrades are needed for Priority 1, Priority 2, or even `SharedTransitionLayout` / `PredictiveBackHandler`. Every recommended feature uses packages Inkumi already compiles with today.

---

## 12. Proposed Centralized Motion Architecture

*(Proposal ONLY — no files were created or modified.)*

### Why Centralize?
Today, `UiMotion.kt` lives inside `:app`, so `:presentation-core` cannot use it, and most files pick arbitrary numbers (`150`, `180`, `200`, `220`, `250`, `300`, `350`, `500`). Moving a **small, practical** motion kit into `:presentation-core` lets *every* module speak the same visual language—without inventing unnecessary abstractions or over-engineering.

### Proposed File Layout (Minimal & Maintainable)

```text
presentation-core/src/main/java/tachiyomi/presentation/core/motion/
├── InkumiMotion.kt          # Core durations, easings, and reusable spring/tween specs
├── InkumiReducedMotion.kt   # LocalReducedMotion CompositionLocal + animatorScale helper
├── InkumiTransitions.kt     # Small helper builders (fade/slide/scale/sheet/banner enter & exit)
└── SharedElementKeys.kt     # (Add ONLY when starting Phase 3 / H1) Consistent key builders
```

*(Note: Keep `app/src/main/java/eu/kanade/presentation/util/UiMotion.kt` either removed after updating its single importer `HomeScreen.kt`, or temporarily aliased to `InkumiMotion` during migration.)*

### What Each Proposed File Would Do (in Plain Language)

| File | Responsibility | Keep It Simple Rule |
|---|---|---|
| `InkumiMotion.kt` | One single table of **durations** (e.g. `Quick = 120ms`, `Short = 180ms`, `Tab = 220ms`, `ScreenEnter = 300ms`, `ScreenExit = 250ms`, `SheetEnter = 260ms`, `SheetExit = 180ms`, `NavBar = 220ms`), **easings** (the existing `EMPHASIZED`, `EMPHASIZED_DECELERATE`, `EMPHASIZED_ACCELERATE`), and **reusable springs** (e.g. `MicroBounce` for favorite heart, `GentleSettle` for layout placement). | Just constants and tiny factory functions—no giant class hierarchies. |
| `InkumiReducedMotion.kt` | Holds `LocalReducedMotion = compositionLocalOf { false }` and a tiny helper that reads Android's `ANIMATOR_DURATION_SCALE` (plus an optional future "Reduce animations" toggle or e-ink override). When active, motion specs return instant `snap()` or pure quick `fade` instead of slides/scales/infinite pulses. | One place decides "should this animate?" so individual screens don't forget. |
| `InkumiTransitions.kt` | Provides ready-to-use `EnterTransition`/`ExitTransition` pairs for Inkumi's recurring patterns: `bannerEnter()`/`bannerExit()`, `barSlideEnter(edge)`/`barSlideExit(edge)`, `fabScaleEnter()`/`fabScaleExit()`, `sectionExpand()`/`sectionCollapse()`, `dialogScrimSpec()`. | Only extract patterns used in **3+ places**—don't wrap one-off animations. |
| `SharedElementKeys.kt` | *(Deferred until H1)* Centralizes string key templates like `mangaCoverKey(mangaId, scopeTag)` so senders (`Library`, `Updates`, `History`) and receivers (`MangaInfoBox`) never drift out of sync due to typos. | Wait until Priority 3 actually needs it (YAGNI). |

### Companion Navigation Key (`:core:navigation`)
*(Add during M2)* A tiny `NavMetadataKey<NavTransitionType>` alongside `OverlaySheetScene.OverlaySheetKey` and `TwoPaneSettingsScene.ListKey` so routes in `AppNavGraph.kt` can opt into `SharedAxisX` (default), `SharedAxisY`, or `FadeThrough` cleanly.

---

## 13. Reader-Specific Animation Recommendations

Inkumi's reader is **four distinct rendering engines** behind `ReaderActivity.kt`. Never assume an animation built for one works on another!

### 13.1 WebGPU Manga Reader (`WebGpuViewer` / `WebGpuViewerContinuous` + `external/webgpuviewer-houri`)
**What ALREADY EXISTS (very rich!):**
- **14 paged transition enum values** (`ReaderPreferences.TransitionAnimation`): `NONE`, `BASIC`, `FLIP`, `FLIP_LEFT`, `FLIP_RIGHT`, `STACK_LEFT`, `STACK_RIGHT`, `STACK_UP`, `STACK_DOWN`, `SPHERE`, `CUBE_INSIDE`, `CUBE_OUTSIDE`, `FADE`, `FADE_WHITE` (backed by 16 `Transition*.kt` files in `webgpuviewer-houri`).
- **Dual-page transition setting** (`transitionAnimationDual()`).
- **Sub-pixel spring rest threshold** (`PageTurnMotion.OFFSET_VISIBILITY_THRESHOLD = 0.0001f`) to eliminate settling jumps on Basic, flip, and cube turns.
- **9 continuous page-entry animations** (`PageEntryAnimation`): `NONE`, `CONNECTED_TILE` (default), `FADE_IN`, `GROW_IN`, `SLIDE_SIDE`, `TILES`, `JIGSAW`, `ASSEMBLER`, `MASONRY` — with a **viewport-gated clock**, **bounded staggered queue** (`PageEntryQueue`, max 2 concurrent, max 4 waiting), and user-configurable speed (`pref_page_entry_duration`, 25%–400%).
- **Custom GPU loading screen** (`HyoukanWebGpuLoading.kt` rotating `R.drawable.ic_houri`).
- **E-ink awareness:** `HyoukanWebGpuPresentation` already disables transitions under e-ink mode.
- **Double-tap zoom animation speed** (`pref_double_tap_anim_speed`, default 500 ms).

**What can be safely improved (NO renderer rewrite needed):**
1. **Unify `ReaderAppBars` & `ReaderSettingsDialog` chrome animations** with `UiMotion`, and **disable bar slides / shimmer / spinner rotation under e-ink or reduced motion**.
2. **Animate `WebGpuViewerSettings` shader parameter expansion** (E6).
3. **Verify `PageEntryAnimation` behavior under reduced motion** — when `animatorDurationScale == 0`, consider defaulting entry animations to `NONE` (needs coordination with `WebGpuSettingsBridge.kt`, which keeps upstream boundaries clean!).
4. **Do NOT** layer Compose page transitions on top of `WebGpuViewer`—the GPU engine already owns page rendering, and double-animating creates flickering seams and wasted GPU bandwidth.

### 13.2 Legacy Manga Reader (`PagerViewer` / `WebtoonViewer`)
**What ALREADY EXISTS:**
- `PagerViewer` (`DirectionalViewPager`): Hardware-accelerated slide between pages (`pageTransitionsPager()`), plus `SubsamplingScaleImageView` (`EASE_OUT_QUAD` pan 250 ms, scaled double-tap zoom) and `PhotoView` (animated GIFs/WebPs).
- `WebtoonViewer` (`WebtoonRecyclerView`): Smooth native RecyclerView scrolling, `ValueAnimator` double-tap zoom (200 ms) and zoom-fling (400 ms), **plus** optional pull-to-switch-chapter overlay (`pref_pull_to_switch_chapter`, 220 ms `ValueAnimator` + `PullArrowPill`).
- Note: `WebtoonViewer` and `PagerViewer` deliberately do **not** run WebGPU's 13 shader transitions or 9 chunked entry styles.

**Safe improvements:**
1. **Unify `ReaderAppBars` & `ReaderTransitionView` polish** (don't animate heavy `ReaderTransitionView` cards on scroll!).
2. **Optional subtle `pageTransitionsPager` reduced-motion guard:** respect `animatorDurationScale == 0` for `WebtoonRecyclerView.zoom()` / `zoomFling()` (currently hardcoded `200ms` / `400ms`, unlike `ReaderPageImageView`, which *does* multiply by `animatorDurationScale`!).
3. **Do NOT** build custom 3D flip/cube page-turn shaders inside legacy `DirectionalViewPager`—users who want those already have the WebGPU reader!

### 13.3 Readium EPUB Reader (`ReadiumEpubViewer.kt` — Real `.epub` Archives)
**What ALREADY EXISTS:**
- Backed by Readium 3.4.0's `EpubNavigatorFragment` (a Fragment wrapping WebView(s) inside `FragmentContainerView`).
- Three reading layouts via `pref_novel_page_mode`: Continuous scroll, Paged (1 column), Double (2 columns).
- **Custom elastic behind-sheet pull-to-switch-chapter gesture** (`pullPillOverlay` ComposeView + `fragmentContainer.translationX/Y` pure GPU translation + 220 ms `ValueAnimator` rebound + haptic `CLOCK_TICK` + `PullArrowPill` / `PullArrowIcon`).
- Loading spinner (`ProgressBar`) before publication opens.

**Critical facts & honest limitations:**
- **Readium owns internal page-to-page turns and scrolling.** `NovelPageTurnOverlay` is **NOT** used by `ReadiumEpubViewer`!
- **Safe improvements (Compose/host layer only):**
  1. Fade out `loadingSpinner` and fade in `fragmentContainer` cleanly when Readium finishes opening a book (instead of an abrupt visibility toggle).
  2. Respect `animatorDurationScale == 0` on `releasePull()`'s 220 ms `ValueAnimator` rebound (snap cleanly if reduced motion is on).
  3. Polish **reader toolbar, `NovelTocDialog`, `NovelSearchDialog`, `NovelHighlightSheet`, `NovelFootnoteDialog`** (all Compose / `AdaptiveSheet`) and **`NovelImageViewerDialog`** (M5).
  4. **Whole-book progress indicator** (`NovelBookProgressIndicator`): check if animating small progress updates gently helps or distracts (**NEEDS CHECK** — avoid animating if distracting while reading!).
- **Do NOT** try to build custom 3D page curl over Readium's `FragmentContainerView` (see V2).

### 13.4 Novel WebView Reader (`NovelWebViewer.kt` — Web Novels, Plain Text, Fallback)
**What ALREADY EXISTS:**
- Custom Android `WebView` with CSS multi-column pagination (`NovelPageLayout.kt`, `KmkPaged` JS bridge), horizontal fling-to-turn (`swipeTurn`), continuous append/prepend scroll window (`NovelContinuous.kt`), and `NovelAutoScroll.kt` (rAF-paced smooth scrolling).
- **Already has `NovelPageTurnOverlay.kt` + `PageTurnAnimation.kt`!** One-sided bitmap snapshot overlay with 5 user-selectable modes: `NONE`, `SLIDE_HORIZONTAL`, `SLIDE_VERTICAL`, `FADE`, `CURL` (3D `rotationY` with perspective `cameraDistance = 6000 * density` and dynamic spine shadow gradient!), plus configurable `pageTurnSpeedMs`.
- **Intentional design invariant:** Never capture the *next* page (races the compositor); recycle the snapshot on every outcome including cancel/error.

**Safe improvements:**
1. **Check rapid-tap / interruption safety in `NovelPageTurnOverlay.kt`:** Looking at `NovelPageTurnOverlay.kt:111-129`, `run()` calls `parent.addView(this, ...)` without cancelling an in-flight `ValueAnimator` or removing `this` from `parent` first! If a user taps twice faster than `pageTurnSpeedMs`, `addView(this)` can throw **`IllegalStateException: The specified child already has a parent`** or recycle a bitmap still being drawn. *(Check `NovelWebViewer` call sites carefully before changing!)*
2. **Respect `animatorDurationScale == 0`** (treat as `PageTurnAnimation.NONE` so no snapshot bitmap is allocated when animations are turned off!).
3. **Reader chrome & dialogs:** Same Compose benefits as Readium (`ReaderAppBars`, `AdaptiveSheet`, `NovelImageViewerDialog`).
4. **Chapter-turn transition:** Optional subtle fade when advancing across chapter boundaries in `NovelWebViewer` (`advanceDocument` / `retreatDocument`) — keep instant option for e-ink/reduced motion.
5. **Do NOT** replace `NovelPageTurnOverlay`'s one-sided snapshot architecture with dual-snapshot capture (explicitly warned against in `reader/AGENTS.md`).

### Reader Summary Matrix

| Capability | WebGPU Manga | Legacy Manga | Readium EPUB | Novel WebView |
|---|---|---|---|---|
| Page turn animations | **EXISTS** (13 styles + `NONE`) | Basic slide (Pager) / scroll (Webtoon) | Owned by Readium AAR | **EXISTS** (`SLIDE_H`, `SLIDE_V`, `FADE`, `CURL`, `NONE`) |
| Continuous entry animations | **EXISTS** (8 styles + `NONE`) | None | None | None (continuous DOM append) |
| Pull-to-switch-chapter | Not in this audit's verified hits (**NEEDS CHECK**) | **EXISTS** (Webtoon only, opt-in) | **EXISTS** (V + H elastic pull) | None (tap/scroll-edge turn) |
| Toolbar show/hide | **EXISTS** (`ReaderAppBars`) | **EXISTS** (`ReaderAppBars`) | **EXISTS** (`ReaderAppBars`) | **EXISTS** (`ReaderAppBars`) |
| Uses `NovelPageTurnOverlay`? | No | No | **No** | **Yes** |
| Safe Compose animation surface | Bars, dialogs, settings | Bars, dialogs, settings | Bars, dialogs, sheets, pull pill, spinner fade | Bars, dialogs, sheets, overlay safety |

---

## 14. Performance, Accessibility and Stability Considerations

| Concern | Current Risk in Inkumi | Mitigation / Design Rule |
|---|---|---|
| **Low-end Android devices** | Inkumi explicitly manages `DeviceTier` (`core:common/.../DeviceMemory*.kt`) and `largeHeap="true"`. Infinite animations, dynamic blurs, and GPU-heavy shared elements can drop frames. | Animate GPU-composited properties only (`alpha`, `translationX/Y`, `scaleX/Y`, `rotationZ` inside `graphicsLayer { ... }`). Never animate `Modifier.blur()` radius, `height`/`padding` on large lists, or per-card shadows during scrolling. Keep `AchievementTierAnimation`'s 24-step quantization pattern. |
| **Smooth scrolling** | Library grids, Updates, History, and Chapters hold hundreds to thousands of rows. | Use `animateItemFastScroll()` (placement only, no fade) to avoid Google Issue #352584409. Read scroll offsets inside `graphicsLayer { ... }` lambdas, never directly in `@Composable` body, to prevent full-screen recomposition on every pixel scrolled. |
| **Memory usage** | Cover art, WebGPU textures, and `NovelPageTurnOverlay` full-screen bitmaps compete for RAM. | Keep `NovelPageTurnOverlay`'s strict recycle-on-end (and recycle-on-cancel!) contract. Do not allocate snapshot bitmaps when reduced motion is enabled. Keep `WebGpuViewer`'s existing `MemoryPressure` hooks untouched. |
| **Image loading** | `SeriesCover.kt` and `MangaInfoBox.kt` force `.crossfade(true)`, allocating crossfade animations on every fast scroll even when animations are off. | Remove hardcoded `.crossfade(true)` overrides (E3) so `App.kt`'s `animatorDurationScale`-aware Coil config controls it globally. |
| **Recomposition** | Raw `Float` state reads from infinite transitions or scroll positions cause 60 fps recompositions. | Always prefer lambda-based modifiers (`.graphicsLayer { alpha = ... }`, `.offset { IntOffset(...) }`) and `derivedStateOf` for boolean thresholds (like `MangaScreen`'s `isFirstItemVisible`). |
| **Reader responsiveness & gestures** | Any animation that delays tap-to-turn, swallows edge drags, or blocks pinch-to-zoom ruins reading. | **Zero input blocking:** animations must be interruptible (`withInterruptible(true)` in SSIV, cancelable `ValueAnimator`/`Animatable` elsewhere). In lightboxes (M5), never intercept vertical drag-to-dismiss while zoomed in. |
| **Navigation interruption & rapid taps** | Nav3 `1.2.0-rc01` can double-dispatch `onBack`, crashing if `HomeRoute` is popped. | Always keep the `if (backStack.size > 1)` floor guard in `MainActivity.kt` and `HomeScreen.kt`. Test rapid double-tapping back buttons and tab switches during transitions. |
| **Android version compatibility** | `minSdk 26` (Android 8.0) through `targetSdk 36`. `overrideActivityTransition` is API 34+; `enableOnBackInvokedCallback` / Predictive Back behaves fully on API 34+; `Modifier.blur()` only blurs cleanly on API 31+ (RenderEffect). | Keep API 34+ / `<34` guards for Activity transitions. Never rely on `Modifier.blur()` for legibility on API 26–30 (keep tint/scrim fallbacks, as `MangaInfoBox` already does with `alpha(0.2f)` + gradient). |
| **Reduced Motion & Accessibility** | Android `ANIMATOR_DURATION_SCALE` is currently only checked in `App.kt` and `ReaderPageImageView.kt`. Screen readers (TalkBack) and vestibular-sensitive users can be disoriented by sliding/zooming/spinning effects. | Introduce `LocalReducedMotion` (M7) combining `animatorDurationScale == 0f`, optional user preference, and reader e-ink mode. Under reduced motion: **disable** parallax, spinning/pulsing loaders, page-turn slides/curls, and hero zooms; **simplify** screen/sheet/tab transitions to instant `snap()` or fast subtle fade (<= 100 ms); **keep** functional progress bars (determinate) and state color changes. |
| **E-ink devices** | Sliding bars, fades, and shimmer loops cause severe e-ink ghosting and battery drain. | Reuse `LocalReducedMotion` (or an e-ink signal) to snap `ReaderAppBars`, `AdaptiveSheet`, and `NovelPageTurnOverlay` cleanly. |
| **Fallback rule** | If an animation cannot run (missing shared-element key, cancelled gesture, unavailable GPU, interrupted layout, or reduced motion), the UI must **immediately settle to the correct final state** with full usability—never leave an item invisible (`alpha = 0f`) or a dialog un-dismissable. | Design every animation around target state first; animations are purely decorative transitions *toward* a state that already works instantaneously. |

---

## 15. Phased Implementation Roadmap

Each phase is shippable, independently reviewable, and keeps existing behavior protected. **Wait for explicit user sign-off before coding each phase.**

### Phase 0 — Foundation & Instant Bug Fixes (Priority 1, Easy)
1. **What to implement:**
   - Move `UiMotion` to `presentation-core/.../motion/InkumiMotion.kt` (+ keep durations/easings/springs; update `HomeScreen.kt`).
   - Add `InkumiReducedMotion.kt` (`LocalReducedMotion` reading `animatorDurationScale`, provided in `MainActivity.kt` and `ReaderActivity.kt`).
   - Add `InkumiTransitions.kt` with shared enter/exit helpers.
   - Fix `SeriesCover.kt` & `MangaInfoBox.kt` hardcoded `.crossfade(true)` overrides.
   - Fix `AdaptiveSheet.kt` tablet exit bug (await fade-out before `onDismissRequest()`) and unify sheet timing.
2. **Screens affected:** Global (Home, Library, all 16 `AdaptiveSheet` dialogs, Reader bars).
3. **Likely files:** `UiMotion.kt` (moved/aliased), `presentation-core/.../motion/*`, `AdaptiveSheet.kt`, `HomeScreen.kt`, `MainActivity.kt`, `ReaderActivity.kt`, `SeriesCover.kt`, `MangaInfoBox.kt`.
4. **Protect:** Root back-stack guard, `AdaptiveSheet` drag-to-dismiss on phone, `ReaderSettingsDialog` `ColorFilter` dim behavior.
5. **Dependencies:** None.
6. **Test:** Scroll Library with Animator Scale `0x` and `1x`; open/dismiss 3+ sheets on phone & tablet (including double-tap dismiss).
7. **Done looks like:** Tablet sheets fade out smoothly before vanishing; disabling system animations genuinely stops cover crossfades and reduces chrome motion.

### Phase 1 — Manga Details, Library Lists & Micro-Interactions (Priority 1, Easy)
1. **What to implement:**
   - Fix the no-op `Crossfade(targetState = true)` in `ui/manga/MangaScreen.kt` so shimmer smoothly crossfades into `MangaDetailContent`.
   - Connect `ReaderAppBars.kt`, `MangaBottomActionMenu.kt`, `LibraryBottomActionMenu`, `Banners.kt`, `LibraryTab.kt`, and `DownloadQueueScreen.kt` to `InkumiMotion` / `InkumiTransitions`.
   - Add `animateItemFastScroll()` to `LibraryCompactGrid`, `LibraryComfortableGrid`, `LibraryStaggeredGrid`, `LibraryList`, `LibraryFolderGrid`.
   - Add subtle state micro-interactions in `MangaActionRow.kt` and `ChapterDownloadIndicator.kt`.
   - Polish `WebGpuViewerSettings` shader expansion, `CollapsibleBox` caret, `ReaderSettingsDialog` Color Filter window dim animation, and `EmptyScreen` / `LoadingScreen` reduced-motion support.
2. **Screens affected:** Library (all layouts), Manga Details, Reader chrome & settings, App state banners.
3. **Likely files:** `ui/manga/MangaScreen.kt`, `MangaActionRow.kt`, `ChapterDownloadIndicator.kt`, `Library*Grid.kt`, `LibraryList.kt`, `ReaderAppBars.kt`, `MangaBottomActionMenu.kt`, `Banners.kt`, `WebGpuViewerSettings.kt`, `CollapsibleBox.kt`, `ReaderSettingsDialog.kt`, `EmptyScreen.kt`, `LoadingScreen.kt`.
4. **Protect:** Library fast-scrolling smoothness, chapter swipe actions, `TabbedDialog` pager sizing invariant (do NOT add `animateContentSize` to `TabbedDialog`'s `HorizontalPager`!).
5. **Dependencies:** Phase 0.
6. **Test:** Open online + local manga, sort/filter large library (500+ entries), fast-scroll drag, rapidly tap favorite & download icons, toggle e-ink/reduced motion.
7. **Done looks like:** No abrupt pop-in on Manga details, crisp responsive sorting in Library, smooth micro-feedback on favorite/download icons, consistent timings everywhere.

### Phase 2 — Navigation Polish, Lightboxes, Search & Reader Chrome Safety (Priority 2, Moderate)
1. **What to implement:**
   - Add `NavTransitionType` metadata key in `:core:navigation` and wire route-appropriate transitions in `MainActivity.kt` + fix `TwoPaneSettingsScene.kt` directionality.
   - Add animated `SearchToolbar` transition in `AppBar.kt`.
   - Add subtle scroll-linked backdrop parallax in `MangaInfoBox.kt` / `MangaScreen.kt` (read inside `graphicsLayer` only).
   - Add fade + scale + unzoomed drag-to-dismiss to `MangaCoverDialog.kt` and `NovelImageViewerDialog.kt`.
   - Replace fragile `hashCode()` keys in `HistoryScreen`, `SourcesScreen`, `ExtensionsScreen`, `MangaScreenChapters` (verify uniqueness first!) and add `animateItemFastScroll()`.
   - Polish `AdaptiveSheet` phone scrim alpha coupled to drag offset.
   - Configure `DownloadQueueScreen` `RecyclerView` `ItemAnimator` (suppressing progress-tick change flash).
   - Harden `NovelPageTurnOverlay.kt` rapid-tap cancellation + respect `animatorDurationScale == 0` in `NovelPageTurnOverlay`, `ReadiumEpubViewer.releasePull()`, and `WebtoonRecyclerView`.
2. **Screens affected:** Global navigation, tablet Settings, Search toolbars, Cover & Book Image lightboxes, History, Chapters, Download Queue, Novel/Readium/Webtoon readers.
3. **Likely files:** `core/navigation/...`, `AppNavGraph.kt`, `MainActivity.kt`, `TwoPaneSettingsScene.kt`, `AppBar.kt`, `MangaScreen.kt`, `MangaInfoBox.kt`, `MangaCoverDialog.kt`, `NovelImageViewerDialog.kt`, `HistoryScreen.kt`, `MangaScreenChapters.kt`, `AdaptiveSheet.kt`, `DownloadQueueScreen.kt`, `NovelPageTurnOverlay.kt`, `ReadiumEpubViewer.kt`, `WebtoonRecyclerView.kt`.
4. **Protect:** Zoom/pan gestures in lightboxes, keyboard focus in `SearchToolbar`, `EpubTurnRecoveryHarness` contract in novel reader, `ReaderSettingsDialog` Color Filter zero-dim behavior, `NavDisplay` empty-stack guards.
5. **Dependencies:** Phase 0 (and Phase 1 for `MangaScreen` stability).
6. **Test:** Deep navigation chains + rapid back presses on phone & tablet; zoomed pan vs. unzoomed drag-down in both lightboxes; rapid taps in `NovelWebViewer` paged/double mode; 20-item download queue live updates.
7. **Done looks like:** Navigation motion conveys hierarchy, lightboxes drag away smoothly without fighting zoom, and novel/EPUB/Webtoon readers respect system animation scale with zero crashes on rapid input.

### Phase 3 — Flagship Transitions & Predictive Back (Priority 3, Hard — Opt-In Milestones)
*(Each milestone can be decided independently after Phase 2 is reviewed on-device.)*
1. **Milestone 3A — Shared Element Cover → `MangaRoute` (H1):** Wrap `MainActivity`'s `NavDisplay` in `SharedTransitionLayout`, add `SharedElementKeys.kt`, share scope via `CompositionLocal`, wire `Library` grids + `Updates` + `History` → `MangaInfoBox`. Carefully guard against duplicate keys inside `HorizontalPager` / `RelatedMangasRow`.
2. **Milestone 3B — In-Window `MangaCoverDialog` Hero Cover (H2):** Convert `MangaCoverDialog` from separate `Dialog` window into an in-window overlay inside `MangaScreen` so the cover flies smoothly to full-screen and back. Test `WebGpuRenderer` `SurfaceView` clipping thoroughly on real devices!
3. **Milestone 3C — True Predictive Back (H3):** Upgrade `predictivePopTransitionSpec` for progress-scrubbed peek/scale, then incrementally migrate high-traffic `BackHandler` sites (`AdaptiveSheet`, `LibraryTab`, `MangaScreen`, `SourcesScreen`, `BrowseSourceScreen`, `HistoryScreen`, `UpdatesScreen`, `OnboardingScreen`) to `PredictiveBackHandler`.
4. **Milestone 3D (Optional) — Compose `DownloadQueueScreen` (H4):** Only pursue if replacing `FlexibleAdapter` is desired for maintenance anyway.
5. **Dependencies:** Phases 0–2 + ideally stable Nav3 (past `1.2.0-rc01`).
6. **Test:** Full on-device regression across Android 8–16, low-RAM device/emulator, tablet split view, mid-transition cancellation, rapid gestures, and `macrobenchmark` frame-timing comparison.

---

## 16. Testing Strategy

Because Inkumi currently has **0 Kotlin files in `app/src/androidTest`** and builds are opt-in, verification must combine three layers:

1. **Automated Offline Checks (No full device build needed):**
   - `scripts/kotlinc-check/check.sh <changed_files.kt>` (fast syntax check).
   - `scripts/kotlinc-check/run-harness.sh` — mandatory if touching anything in `viewer/novel/` (`EpubTurnRecoveryHarness`, `NovelSwipe`) or `viewer/webgpu/` (`PageEntryMotion`, `PageTurnMotion`, `LoadingPolicyHarness`).
   - Existing unit tests (`app/src/test`, 127 `.kt` files) + `./gradlew spotlessCheck` (CI gate).
2. **Manual On-Device / Emulator Verification Matrix (Required for every animation phase):**
   - **Normal motion (1×)** AND **Slow motion (5× or 10× in Developer Options)** to catch clipped corners, double-blending, wrong z-order, or premature snap-backs.
   - **Reduced motion (0× Animator Duration Scale)** to verify instant/simplified fallbacks and zero stuck `alpha = 0f` states.
   - **Phone portrait, Phone landscape, and Tablet split-screen** (`TwoPaneSettingsScene`, `AdaptiveSheet` tablet branch).
   - **Rapid stress tests:** Double-tap Back during screen transitions (checks Nav3 root-floor guard!), rapid tab switching, rapid taps in `NovelWebViewer` paged mode, rapid zoom/drag-dismiss in lightboxes, sorting/filtering a 500+ entry Library mid-scroll.
   - **Low-end / high-refresh-rate check:** Verify 60/90/120 Hz smoothness with Android GPU Profiling bars (look for bars spiking above the green line during scrolls/transitions).
   - **Reader matrix:** Test WebGPU paged + continuous, Legacy Pager + Webtoon, Readium EPUB, and Novel WebView separately.
3. **Optional Future Automated UI Testing:**
   - Consider adding a small set of Compose UI tests (`app/src/androidTest`) for critical invariants (`AdaptiveSheet` actually calls `onDismissRequest`, `MangaScreen` transitions out of loading, root back stack never empties) and extending `:macrobenchmark` (`StartupBenchmark.kt`) with a scroll/navigation frame-timing benchmark (`FrameTimingMetric`) before Phase 3.

---

## 17. Uncertainties and Things Requiring Further Investigation

To stay 100% honest and avoid guessing, these areas were **not** exhaustively inspected or verified in this audit:

1. **Exact `minSdk` / `targetSdk` / `compileSdk` in `buildSrc/.../AndroidConfig.kt`:** Cited from `AGENTS.md` (26 / 36 / 37); re-read `AndroidConfig.kt` before relying on exact API constants.
2. **Full body of all 1,413 `:app` Kotlin files:** This audit read key core files in full (`MainActivity`, `HomeScreen`, `AppNavGraph`, `AppRoutes`, `Navigation`, `OverlaySheetScene`, `TwoPaneSettingsScene`, `UiMotion`, `AdaptiveSheet`, `CollapsibleBox`, `Shimmer`, `PullToSwitchContainer`, `NavigationBar`, `Scaffold`, `AppBar`, `TabbedScreen`, `TabbedDialog`, `Banners`, `EmptyScreen`, `LoadingScreen`, `CircularProgressIndicator`, `MangaScreen`, `MangaInfoBox`, `ExpandableMangaDescription`, `MangaActionRow`, `ChapterDownloadIndicator`, `MangaBottomActionMenu`, `MangaCoverDialog`, `NovelImageViewerDialog`, `NovelPageTurnOverlay`, `PageTurnAnimation`, `ReadiumEpubViewer` partial, `ViewerRegistry`, `ReaderAppBars`, `ChapterNavigator`, `ReaderTransitionView`, `PagerViewer` partial, `Pager`, `WebtoonViewer` partial, `WebtoonRecyclerView`, `ReaderPageImageView` partial, `HyoukanWebGpuLoading`, `WebGpuViewerSettings` partial, `WebGpuSettingsBridge` partial, `PageEntryMotion`, `PageTurnMotion`, `LibraryPager` partial, `LibraryCompactGrid`, `LibraryFolderGrid` partial, `SeriesCover`, `SeriesFolderContent`, `DownloadQueueScreen`, `TachiyomiTheme`, `OnboardingScreen`, `BrowseTab`, `UpdatesTab`, `HistoryTab`, `MoreTab`, `ReaderSettingsDialog`, `NovelReaderDialogs`, `AchievementTierAnimation`, `AnimationExtensions`, `FastScrollAnimateItem`, `SourceSearchBox` partial, `RelatedMangasRow` partial, `ExhUtils` partial, `MangaNotesDisplay`, `BasePreferenceWidget` partial, `PreferenceItem` partial, `DropdownMenu`, `AlertDialog` partial) and searched API patterns across all 1,359 UI `.kt` files. Individual secondary screens (`StatsScreen`, `UpcomingScreen`, `MigrationListScreen`, `ImportSession*Screen`, `CategoryScreen`, `PaletteScreen`, `ChapterPreviewScreen`, `PagePreviewScreen`, `BrowseSourceScreen`, `ExtensionDetailsScreen`, and the 20+ individual `Settings*Route.kt` files) were **not** read line-by-line.
3. **Full internals of `external/webgpuviewer-houri`:** Shader/render files (`TileRenderer.kt`, `WebGpuRenderer.kt`, `Transition*.kt`, `PageEntryChunks.kt`, C++ files) were mapped by filename and `viewer/webgpu/AGENTS.md`, not audited line-by-line.
4. **Full 3,047+ lines of `NovelWebViewer.kt`:** Audited via `reader/AGENTS.md` and targeted symbol searches; verify exact call sites of `runPageTurn` / `pageTurnOverlay.run()` before changing cancellation behavior in Phase 2 (`M9`).
5. **Readium 3.4.0 internal animations:** `EpubNavigatorFragment` lives in an external AAR; exact internal page-turn/scroll animation flags available in Readium `3.4.0` were **not** inspected.
6. **Material 3 `1.4.0` `MotionScheme` availability:** Codebase has `0` usages; did not decompile the `material3:1.4.0` AAR to verify whether `MotionScheme` exists in `1.4.0` vs. `1.5.0`. Regardless, Inkumi's own `InkumiMotion` covers everything needed safely.
7. **On-device `SurfaceView` clipping behavior:** How `WebGpuRenderer`'s `SurfaceView` behaves inside a scaled/translated Compose overlay (`H2`) depends on Android version and GPU driver; must be tested on real hardware before committing to `H2`.
8. **Duplicate `key` risk in `HorizontalPager` / `RelatedMangasRow`:** Before implementing `H1`, verify every screen that renders multiple copies of the same manga cover simultaneously.
9. **Other modules not audited in detail:** `domain/` (262 files), `data/` (54 files), `source-api/` (61 files), `source-local/` (12 files), `core/common/` (75 files, aside from `UiPreferences` / memory references), `core/archive/` (23 files), `telemetry/`, `mtl-spine/`, `yakuyomi-stub/`, `presentation-widget/` (11 files), `i18n*`.
10. **Non-UI performance baselines:** No runtime GPU profiling, memory profiling, or Gradle build was executed during this read-only audit.

---

## 18. Glossary of Technical Terms

| Term | Plain-English Meaning | Why It Matters for Inkumi |
|---|---|---|
| **Activity** | An independent Android screen window (like a separate mini-program inside the app). | `MainActivity` hosts almost all screens; `ReaderActivity` is a separate Activity, making hero cover transitions between them very hard. |
| **AnimatedContent** | A Compose wrapper that smoothly animates whenever its content switches from state A to state B (e.g., loading → content, title → search box). | Ideal for `SearchToolbar` (M1), `ChapterDownloadIndicator` (E5), and already used in `LibraryTab` folder drill-in. |
| **AnimatedVisibility** | A Compose wrapper that smoothly fades/slides/expands a piece of UI when it appears or disappears. | Already used 52 times in Inkumi (`ReaderAppBars`, `Banners`, `MangaBottomActionMenu`). |
| **animateItem / animateItemFastScroll** | Tells a scrolling list/grid to smoothly slide items when they reorder, appear, or vanish. Inkumi's `animateItemFastScroll` skips fading to prevent a known Compose scroll flicker bug. | Adding it to Library grids (E9) makes sorting and filtering feel fluid without flicker. |
| **animatorDurationScale** | Android's system-wide "Animation speed" setting (0× = animations turned off). | `App.kt` reads it for Coil crossfades, and `ReaderPageImageView` reads it for zoom speed—most other Compose animations in Inkumi currently ignore it. |
| **BackHandler / PredictiveBackHandler** | Code that intercepts the phone's Back button/swipe. `BackHandler` reacts only at the end; `PredictiveBackHandler` tracks finger drag progress in real time. | Inkumi has 66 `BackHandler` calls and 0 `PredictiveBackHandler` calls—this blocks fluid predictive-back animations on those screens. |
| **Container Transform** | An animation where a small box (like a card or search bar) smoothly morphs shape and size into a larger surface. | Great for search bars; heavier for full book cards with blurred backdrops. |
| **Crossfade** | Simple dissolve where the old view fades out while the new view fades in. | Used 44 times across Inkumi (though 2 in `ui/manga/MangaScreen.kt` are accidentally hardcoded no-ops!). |
| **Dialog (Compose Window)** | Opens content in a separate floating OS window above the app. | `AdaptiveSheet`, `MangaCoverDialog`, and `NovelImageViewerDialog` use `Dialog`, which prevents Compose shared-element covers from flying directly into them. |
| **Easing Curve** | The acceleration/deceleration "feel" of an animation (e.g. start fast, land gently). | `UiMotion.EMPHASIZED` (`cubic-bezier(0.2, 0, 0, 1)`) gives transitions a crisp Material 3 feel. |
| **Frame Drop / Jank** | When the phone takes too long (>16.6 ms at 60 Hz, >8.3 ms at 120 Hz) to draw one frame, making motion look stuttery. | Avoid animating `Modifier.blur()` or reading scroll positions outside `graphicsLayer` so scrolling stays silky. |
| **graphicsLayer** | A GPU shortcut in Compose that moves, scales, fades, or rotates UI *without* recalculating layout or recomposing code. | Inkumi already uses it in `PullToSwitchContainer`, `HyoukanWebGpuLoading`, and `materialSharedAxisX` — key to smooth low-end performance. |
| **Haze (`hazeSource` / `hazeEffect`)** | A Compose library that draws a frosted-glass blur behind overlays. | Used on `MangaScreen` → `MangaCoverDialog`. Keep blur radius static during animations to protect GPU speed. |
| **LazyColumn / LazyGrid / StaggeredGrid** | Smart scrolling lists that only create and draw the rows currently visible on screen. | Keeps memory low on huge libraries; requires **stable `key`s** for safe item animations. |
| **Material Shared Axis (X / Y)** | A Material Design transition that slides both screens slightly along X (left/right = forward/back) or Y (up/down = modal/sheet) while fading. | Inkumi already uses `materialSharedAxisX` for screen navigation via `material-motion-compose-core`. |
| **Micro-interaction** | Tiny animation on a single control (heart bounce, download icon morph, tab pill highlight). | Gives immediate feedback that a tap worked without slowing the user down. |
| **Navigation 3 (`NavDisplay`)** | Google's newer Compose navigation framework where the app directly owns the list of open screens (`backStack`) and composes them inside `NavDisplay`. | Inkumi uses `NavDisplay` in both `MainActivity` (root) and `HomeScreen` (tabs), with `1.2.0-rc01`. |
| **Parallax** | Moving a background layer slightly slower than the foreground content when scrolling, creating subtle depth. | Proposed gently for `MangaInfoBox`'s backdrop cover image (M3). |
| **Predictive Back** | Android 14+ gesture where swiping back shrinks/peeks the screen live under your finger before you let go. | Enabled in `AndroidManifest.xml`, but not yet wired to real progress-driven animations or `PredictiveBackHandler`. |
| **Recomposition** | When Compose re-runs a UI function to update the screen after data changes. Too much recomposition during animation causes stutter. | Reading animation values inside `graphicsLayer { ... }` avoids unnecessary recomposition. |
| **RecyclerView / FlexibleAdapter** | Android's older (pre-Compose) View-based scrolling list system. | Still used in `DownloadQueueScreen` and `WebtoonViewer`; Compose modifiers like `animateItem()` cannot be used directly on it. |
| **Reduced Motion** | Honoring user preferences (or e-ink screens) by turning off bouncing, sliding, spinning, and parallax, replacing them with instant changes or tiny fades. | Essential for accessibility, vestibular comfort, battery life, and e-ink readers. |
| **Shared Element Transition** | Moving/morphing one matching visual element (like a manga cover) seamlessly from Screen A to Screen B. | Supported by Inkumi's Compose `1.12.0` (`SharedTransitionLayout`), not yet implemented (`0` usages). |
| **Shimmer** | An animated gray sheen moving across placeholder boxes while real data loads. | Used on `MangaDetailShimmer` and `BrowseSourceLoadingItem`. |
| **Spring Animation** | Physics-based animation that settles naturally based on stiffness and damping (can interrupt cleanly mid-motion without snapping). | Best for interactive gestures, button bounces, and list item reordering. |
| **Stable Item Key** | A unique, unchanging ID (like `manga.id`) attached to each list row so Compose knows *which* row is which when the list sorts or filters. | Library grids already have stable keys (`it.key`); `HistoryScreen` currently uses fragile `hashCode()`. |
| **SurfaceView** | A dedicated raw GPU/video canvas punching through the normal Android UI layer. | Used by `WebGpuRenderer` (`ImageViewer`); tricky to clip/scale cleanly inside animated Compose overlays. |
| **WebView** | An embedded mini web browser inside an app. | Used by `NovelWebViewer` and `ReadiumEpubViewer` to render HTML/CSS EPUB books accurately. |

---

*End of audit. All findings are grounded in direct inspection of the Inkumi repository as of 2026-12-24. Zero existing source files, resources, or dependencies were modified.*


---

## 19. Implementation Results

> **Implementation Branch:** `test/inkumi-motion-implementation` (branched from `fix/epub-and-preview-polish` at commit `ca67dbbc3`)  
> **Date:** 2026-12-24  
> **Commit Policy:** Changes are kept **uncommitted** on `test/inkumi-motion-implementation` so every pre-existing user edit (`PROJECT_CONTEXT.md`, `app/build.gradle.kts`) remains completely untouched and reviewable.  
> **New Dependencies Added:** **None** (0 Gradle dependencies added or upgraded).

### 19.1 Implementation Status Summary

| Feature | Status | Files Modified / Added | Tests | Notes |
|---|---|---|---|---|
| Centralized `InkumiMotion` system (`:presentation-core`) + `UiMotion` bridge | **IMPLEMENTED** | `presentation-core/.../motion/InkumiMotion.kt` (new), `app/.../util/UiMotion.kt` | Compile (debug & release), Spotless, unit tests | Provides shared durations, M3 emphasized easings, micro/gentle springs, reduced-motion helpers, and standard enter/exit builders. `UiMotion` delegates to `InkumiMotion` for backwards compatibility. |
| System Reduced-Motion & Reader E-ink Mode (`LocalReducedMotion`) | **IMPLEMENTED** | `MainActivity.kt`, `ReaderActivity.kt`, `InkumiMotion.kt` | Compile, Spotless | Tracks `Settings.Global.ANIMATOR_DURATION_SCALE <= 0f` refreshed on `ON_RESUME`. In `ReaderActivity`, also ORs with `readerPreferences.webgpuEinkPreset()`. |
| Fix `MangaScreen` no-op shimmer `Crossfade` | **IMPLEMENTED** | `app/.../ui/manga/MangaScreen.kt` | Compile, Spotless | Replaced dead `Crossfade(targetState = true)` with a real state-driven `Crossfade(targetState = state is MangaViewModel.State.Success)` so the loading skeleton dissolves smoothly into `MangaDetailContent`. |
| Fix `AdaptiveSheet` tablet instant dismissal & unify sheet timings | **IMPLEMENTED** | `presentation-core/.../components/AdaptiveSheet.kt` | Compile, Spotless | Uses `Animatable` with `isDismissing` double-tap guard so tablet sheets finish their fade+scale exit before calling `onDismissRequest()`. Unifies durations to `SHEET_ENTER` (260 ms) / `SHEET_EXIT` (180 ms) and honors reduced motion. |
| Remove hardcoded Coil `.crossfade(true)` overrides | **IMPLEMENTED** | `SeriesCover.kt`, `MangaInfoBox.kt` | Compile, Spotless | Removed 7 forced `.crossfade(true)` calls so `App.kt`'s `animatorDurationScale`-aware Coil config governs covers globally. |
| Smooth `ReaderSettingsDialog` Color Filter window dim | **IMPLEMENTED** | `ReaderSettingsDialog.kt` | Compile, Spotless | Animates `window.setDimAmount` smoothly between `0f` and `0.5f` using `Animatable` (instant under reduced motion). |
| Library list & grid placement animations | **IMPLEMENTED** | `CommonMangaItem.kt`, `LibraryCompactGrid.kt`, `LibraryComfortableGrid.kt`, `LibraryStaggeredGrid.kt`, `LibraryList.kt`, `LibraryFolderGrid.kt` | Compile, Spotless | Added `Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)` (skipped when `rememberReducedMotion()` is true) while preserving all existing stable keys (`it.key`). Avoids fade flicker during fast scrolling (Google Issue #352584409). |
| `MangaActionRow` micro-interactions | **IMPLEMENTED** | `MangaActionRow.kt` | Compile, Spotless | Subtle `animateColorAsState`, `Crossfade` icon swap, and non-excessive spring scale pop (`0.84f → 1f`) when icon changes (favorite, tracking, reread, interval). Disabled under reduced motion. |
| `ChapterDownloadIndicator` state transitions | **IMPLEMENTED** | `ChapterDownloadIndicator.kt` | Compile, Spotless | Added `AnimatedContent` keyed strictly on `DownloadIndicatorState` category so frequent progress ticks never restart transitions while `DownloadingIndicator`'s ring animates smoothly. |
| `CollapsibleBox` caret rotation & expand/collapse | **IMPLEMENTED** | `presentation-core/.../components/CollapsibleBox.kt` | Compile, Spotless | Smooth 180° `graphicsLayer` chevron rotation + `InkumiMotion.sectionExpand/Collapse`. |
| `WebGpuViewerSettings` shader param expand/collapse | **IMPLEMENTED** | `viewer/webgpu/upstream/WebGpuViewerSettings.kt` | Compile, Spotless | Wrapped `ShaderParams` expansion in `AnimatedVisibility` + smooth chevron rotation. *(Note: file already had pre-existing drift in `scripts/webgpu-upstream/sync.py verify`.)* |
| `EmptyScreen` / `LoadingScreen` / `Shimmer` reduced-motion support | **IMPLEMENTED** | `EmptyScreen.kt`, `LoadingScreen.kt`, `Shimmer.kt` | Compile, Spotless | Stops infinite pulse/shimmer loops under reduced motion; adds subtle fade+settle entrance on `EmptyScreen`. |
| Standardize `HomeScreen`, `LibraryTab`, `Banners`, `MangaBottomActionMenu`, `DownloadQueueScreen`, `ReaderAppBars` | **IMPLEMENTED** | `HomeScreen.kt`, `LibraryTab.kt`, `Banners.kt`, `MangaBottomActionMenu.kt`, `DownloadQueueScreen.kt`, `ReaderAppBars.kt` | Compile, Spotless | Migrated hardcoded durations to `InkumiMotion` helpers and wired `LocalReducedMotion`. Also removed the awkward `300ms` delay on `LibraryBottomActionMenu`. |
| `SearchToolbar` animated title ↔ search field swap | **IMPLEMENTED** | `app/.../components/AppBar.kt` | Compile, Spotless | Subtle `AnimatedContent` fade + slight horizontal slide between title and `BasicTextField`, keeping `FocusRequester`, keyboard opening, and back handling intact. |
| `MangaCoverDialog` & `NovelImageViewerDialog` entrance/exit | **PARTIALLY IMPLEMENTED** | `MangaCoverDialog.kt`, `NovelImageViewerDialog.kt` | Compile, Spotless | Safe fade + subtle scale (`0.96f → 1f`) enter/exit with `isDismissing` guard and reduced-motion opt-out. **Drag-to-dismiss deliberately deferred** so zoomed panning on `WebGpuRenderer` `SurfaceView`, `SubsamplingScaleImageView`, and `PhotoView` can never be hijacked. |
| `NovelPageTurnOverlay` rapid-tap cancellation & reduced motion | **IMPLEMENTED** | `NovelPageTurnOverlay.kt` | Compile, Spotless | Added `cancel()`, `activeAnimator` identity guard (`this@apply`), `onDetachedFromWindow()` cleanup, safe bitmap recycling, and `isSystemReducedMotion()` short-circuit. |
| `ReadiumEpubViewer` spinner fade & reduced-motion pull rebound | **IMPLEMENTED** | `ReadiumEpubViewer.kt` | Compile, Spotless | Smooth 150 ms alpha fade-out on `loadingSpinner` when navigator attaches, and instant rebound under `isSystemReducedMotion()`. Preserved existing pull-to-switch fix from `d56dd0fc9`. |
| `WebtoonViewer` & `WebtoonRecyclerView` reduced-motion support | **IMPLEMENTED** | `WebtoonViewer.kt`, `WebtoonRecyclerView.kt` | Compile, Spotless | Snaps pull rebound, double-tap zoom, and zoom-fling cleanly when `animatorDurationScale <= 0f`. |
| Full shared-element cover → `MangaRoute` | **DEFERRED** | — | — | Intentionally deferred per Phase 4 (nested `NavDisplay` + `HorizontalPager` + duplicate-key risk). |
| In-window `MangaCoverDialog` hero morph & drag-to-dismiss | **DEFERRED** | — | — | Requires moving out of `Dialog` window + verifying `SurfaceView` clipping on real devices. |
| App-wide Predictive Back & 66 `BackHandler` migrations | **DEFERRED** | — | — | Deferred to avoid risking Nav3 `1.2.0-rc01` double-pop floor guards. |
| Cross-Activity hero transition (`MangaScreen` → `ReaderActivity`) | **DEFERRED** | — | — | High crash/black-frame risk across `singleTask` Activity + GPU `SurfaceView`/WebView. |
| 3D page curl inside Readium EPUB / rewriting reader engines | **DEFERRED** | — | — | Readium 3.4.0 owns `EpubNavigatorFragment` rendering internally. |
| Migrating `DownloadQueueScreen` to Compose | **DEFERRED** | — | — | Out of scope for motion-only branch; RecyclerView + `FlexibleAdapter` retained. |
| Continuous blur/shimmer/tilt on library items | **DEFERRED** | — | — | Avoided to protect scrolling FPS and battery on low-end devices. |

### 19.2 Exact Files Created and Modified

**Pre-existing user changes (preserved untouched):**
- `PROJECT_CONTEXT.md`
- `app/build.gradle.kts` (release signing configuration reading `inkumi-release.jks` + Gradle properties)

**New file created by this implementation:**
- `presentation-core/src/main/java/tachiyomi/presentation/core/motion/InkumiMotion.kt`

**Modified files by this implementation (32 source files):**
- `app/src/main/java/eu/kanade/presentation/components/AppBar.kt`
- `app/src/main/java/eu/kanade/presentation/components/Banners.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/CommonMangaItem.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/LibraryComfortableGrid.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/LibraryCompactGrid.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/LibraryFolderGrid.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/LibraryList.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/LibraryStaggeredGrid.kt`
- `app/src/main/java/eu/kanade/presentation/library/components/SeriesCover.kt`
- `app/src/main/java/eu/kanade/presentation/manga/components/ChapterDownloadIndicator.kt`
- `app/src/main/java/eu/kanade/presentation/manga/components/MangaActionRow.kt`
- `app/src/main/java/eu/kanade/presentation/manga/components/MangaBottomActionMenu.kt`
- `app/src/main/java/eu/kanade/presentation/manga/components/MangaCoverDialog.kt`
- `app/src/main/java/eu/kanade/presentation/manga/components/MangaInfoBox.kt`
- `app/src/main/java/eu/kanade/presentation/reader/NovelImageViewerDialog.kt`
- `app/src/main/java/eu/kanade/presentation/reader/appbars/ReaderAppBars.kt`
- `app/src/main/java/eu/kanade/presentation/reader/settings/ReaderSettingsDialog.kt`
- `app/src/main/java/eu/kanade/presentation/util/UiMotion.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/download/DownloadQueueScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/main/MainActivity.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaScreen.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderActivity.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/novel/NovelPageTurnOverlay.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/novel/ReadiumEpubViewer.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webgpu/upstream/WebGpuViewerSettings.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonRecyclerView.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/viewer/webtoon/WebtoonViewer.kt`
- `presentation-core/src/main/java/tachiyomi/presentation/core/components/AdaptiveSheet.kt`
- `presentation-core/src/main/java/tachiyomi/presentation/core/components/CollapsibleBox.kt`
- `presentation-core/src/main/java/tachiyomi/presentation/core/components/Shimmer.kt`
- `presentation-core/src/main/java/tachiyomi/presentation/core/screens/EmptyScreen.kt`
- `presentation-core/src/main/java/tachiyomi/presentation/core/screens/LoadingScreen.kt`

*(Total: 34 source files modified + 1 new Kotlin file, plus this audit document.)*

### 19.3 Bugs Discovered and Fixed During Implementation
1. **`MangaScreen.kt` no-op loading `Crossfade`:** Both loading guards wrapped shimmers in `Crossfade(targetState = true)` and returned early, so the real page always snapped in. Fixed with a real boolean `targetState = state is MangaViewModel.State.Success`.
2. **`AdaptiveSheet.kt` instant tablet exit:** `internalOnDismissRequest` set `targetAlpha = 0f` and called `onDismissRequest()` immediately in the same coroutine tick. Fixed with `Animatable` + `isDismissing` guard awaiting exit animation completion.
3. **Forced Coil `.crossfade(true)` overrides:** `SeriesCover.kt` (2 sites) and `MangaInfoBox.kt` (5 sites) overrode `App.kt`'s `animatorDurationScale`-aware crossfade configuration. Removed all 7 overrides.
4. **`NovelPageTurnOverlay.kt` rapid-tap lifecycle hazard:** Calling `run()` while a prior `ValueAnimator` was active did not cancel it, detach the view, or guard stale listeners. Fixed with `cancel()`, `activeAnimator` reference checks (`this@apply`), and `onDetachedFromWindow()` cleanup.
5. **Self-review catch during implementation:** Caught that `this` inside `ValueAnimator.apply { addUpdateListener { ... } }` resolves to `NovelPageTurnOverlay` rather than the `ValueAnimator`; fixed to `this@apply` before building. Also caught missing `animatorDurationScale` import in `WebtoonViewer.kt`.

### 19.4 Tests Executed and Results

| Check / Task | Result | Details |
|---|---|---|
| `:presentation-core:compileDebugKotlin` | **PASSED** | Zero errors. |
| `:app:compileDebugKotlin` | **PASSED** | Zero errors. |
| `:presentation-core:spotlessCheck` | **PASSED** | Clean. |
| `:app:spotlessCheck` (after `:app:spotlessApply`) | **PASSED** | Fixed import sorting & indentation in `HomeScreen.kt`, `MainActivity.kt`, and `ReaderActivity.kt`. |
| `:app:testDebugUnitTest` | **870 / 871 PASSED (1 pre-existing failure)** | Failed: `NavTabPolicyTest > UiPreferences migrates legacy toggles once and keeps show flags in sync()` (`AssertionFailedError` at `NavTabPolicyTest.kt:59`). Neither `UiPreferences.kt` nor `NavTabPolicy.kt` was modified by this task. |
| `:app:assembleRelease` | **PASSED** | Full R8 minified + shrunk release build succeeded in `5m 2s`. |
| `apksigner verify` (all 4 ABI-split APKs) | **PASSED** | Verified APK Signature Scheme v2 (`inkumi-release.jks`). |
| `scripts/webgpu-upstream/sync.py verify` | **PRE-EXISTING DRIFT** | Reported pre-existing drift across 20+ upstream files and missing `60^{commit}` ref; no `refresh --write` was run. |
| `scripts/kotlinc-check/run-harness.sh` | **NOT EXECUTED** | `bash` is not installed on PATH in this Windows environment; full Gradle compilation and unit tests ran instead. |
| On-device / emulator runtime tests | **NOT EXECUTED** | `adb devices` reported zero connected devices or emulators. |

### 19.5 Signed Release APK Details

| Field | Value |
|---|---|
| Variant | `release` |
| Application ID | `app.inkumi` |
| Version | `versionName = "0.1.0"`, `versionCode = 1` |
| Signing Keystore | Existing project `inkumi-release.jks` (credentials loaded via existing Gradle properties; no secrets logged or committed) |
| Signature Scheme | APK Signature Scheme v2 (`true`), 1 signer |
| Signer DN | `CN=Inkumi, OU=Mobile, O=obitoabyss-forks` |
| Certificate SHA-256 | `789a8858e28cec3d1bf1d28ef5900a779bbb449c70dfa45462667faf6840eb3e` |
| Certificate SHA-1 | `6f5b6786f3152633d9929d050f4fe9823ed3a059` |
| Key Algorithm | RSA 2048-bit |
| Update Compatibility | Signed with the project's existing release certificate (`inkumi-release.jks`), so it **can update** an existing `app.inkumi` install signed with that same certificate (note: `versionCode` was intentionally left at `1` as requested). |

**Generated ABI-split APKs (standard Gradle output directory):**
- `D:\Disk D\sarca\Coding Projects\projects\Inkumi\app\build\outputs\apk\release\app-arm64-v8a-release.apk` (`49,670,023` bytes / ~47.4 MiB) — *recommended for modern Android phones*
- `D:\Disk D\sarca\Coding Projects\projects\Inkumi\app\build\outputs\apk\release\app-armeabi-v7a-release.apk` (`42,574,735` bytes / ~40.6 MiB)
- `D:\Disk D\sarca\Coding Projects\projects\Inkumi\app\build\outputs\apk\release\app-x86-release.apk` (`53,170,975` bytes / ~50.7 MiB)
- `D:\Disk D\sarca\Coding Projects\projects\Inkumi\app\build\outputs\apk\release\app-x86_64-release.apk` (`52,965,953` bytes / ~50.5 MiB)

### 19.6 Manual On-Device Test Checklist (For You to Run)
Because no Android device/emulator was attached, please verify these flows on your phone/tablet after installing `app-arm64-v8a-release.apk`:
1. **Manga details loading:** Open an online manga (cold cache) and verify the shimmer smoothly dissolves into the details screen.
2. **Library animations:** Switch sort/filter order in Compact, Comfortable, Staggered, List, and Folder views; fast-scroll drag to confirm zero fade flicker.
3. **Micro-interactions:** Rapidly tap Favorite, Tracking, and chapter Download/Cancel icons; confirm smooth bounce/morph without blocking progress rings.
4. **Sheets & dialogs:** Open/dismiss sheets on phone and tablet (double-tap backdrop/Back). Switch to the Color Filter tab inside Reader Settings and verify smooth dim transition.
5. **Search toolbar:** Open/close search on Library, Browse, and History; confirm keyboard opens/closes cleanly and Back clears search before navigating away.
6. **Lightboxes:** Open `MangaCoverDialog` (WebGPU & legacy) and `NovelImageViewerDialog`; verify fade+scale open/close and normal pinch/pan zoom.
7. **Readers:** Test WebGPU manga, legacy Pager/Webtoon (including zoom/pull rebound), Readium EPUB (loading spinner fade + pull rebound), and Novel WebView (rapid taps during page-turn animation).
8. **Reduced Motion & E-ink:** Set Android **Animator duration scale** to **Off (0×)** in Developer Options (and toggle WebGPU E-ink preset in reader settings), return to Inkumi, and verify animations snap cleanly with no stuck/invisible views.

### 19.7 Confirmation of Scope & Safety
- All changes live strictly on branch `test/inkumi-motion-implementation`.
- Pre-existing edits to `PROJECT_CONTEXT.md` and `app/build.gradle.kts` were preserved untouched.
- Zero existing dependencies were upgraded or added, and zero keystores or APKs were committed.
- **Not claimed bug-free:** On-device runtime verification is still required using the checklist above.
