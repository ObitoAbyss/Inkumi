package eu.kanade.tachiyomi.ui.manga

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.ResultEventBus
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import com.materialkolor.ktx.blend
import dev.chrisbanes.haze.HazeState
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.core.util.ifSourcesLoaded
import eu.kanade.domain.manga.model.hasCustomCover
import eu.kanade.presentation.browse.components.BulkFavoriteDialogs
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.manga.ChapterSettingsDialog
import eu.kanade.presentation.manga.DuplicateMangaDialog
import eu.kanade.presentation.manga.EditCoverAction
import eu.kanade.presentation.manga.MangaScreen
import eu.kanade.presentation.manga.components.ClearMangaDialog
import eu.kanade.presentation.manga.components.CoverCropDialog
import eu.kanade.presentation.manga.components.DeleteChaptersDialog
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.manga.components.MangaCoverDialog
import eu.kanade.presentation.manga.components.MangaReadingStatsDialog
import eu.kanade.presentation.manga.components.ScanlatorFilterDialog
import eu.kanade.presentation.manga.components.SetIntervalDialog
import eu.kanade.presentation.manga.components.StartRereadDialog
import eu.kanade.presentation.manga.components.StopRereadDialog
import eu.kanade.presentation.more.settings.screen.SettingsEhRoute
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.presentation.util.ActiveSharedManga
import eu.kanade.presentation.util.LocalBackStackDepth
import eu.kanade.presentation.util.LocalRootNavAnimatedContentScope
import eu.kanade.presentation.util.mangaCoverSharedElement
import eu.kanade.tachiyomi.data.coil.MangaCoverMetadata
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.isLocalOrStub
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.BulkFavoriteViewModel
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionsRoute
import eu.kanade.tachiyomi.ui.browse.source.SmartSearchConfig
import eu.kanade.tachiyomi.ui.manga.merged.EditMergedSettingsDialog
import eu.kanade.tachiyomi.ui.setting.addSettingsRoute
import eu.kanade.tachiyomi.util.system.openInBrowser
import exh.source.anyIs
import exh.source.getMainSource
import exh.source.isEhBasedSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.globalAppGraph
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.MangaNotesRoute
import mihon.core.navigation.MangaRoute
import mihon.core.navigation.MigrationConfigRoute
import mihon.core.navigation.PaletteRoute
import mihon.core.navigation.SettingsRoute
import mihon.core.navigation.SourcePreferencesRoute
import mihon.core.navigation.TrackInfoDialogRoute
import mihon.core.navigation.domain.SettingsDestination
import mihon.core.navigation.util.LocalAssistContentManager
import mihon.core.navigation.util.LocalBackStack
import mihon.core.navigation.util.replace
import mihon.feature.migration.dialog.MigrateMangaDialog
import mihon.presentation.core.util.isTabletUi
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.model.StubSource
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.source.local.isLocal
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

@Composable
fun MangaScreen(
    mangaId: Long,
    /**
     * If it is opened from Source then it will auto expand the manga description.
     * - `true`: Expand description if it's not favorited
     * - `false`: Don't expand description
     */
    fromSource: Boolean = false,
    // SY --> smart search ("find in another source") continuity
    smartSearchOrigTitle: String? = null,
    smartSearchOrigMangaId: Long? = null,
    // SY <--
) {
    val smartSearchConfig = smartSearchOrigTitle?.let { SmartSearchConfig(it, smartSearchOrigMangaId) }
    val assistContentManager = LocalAssistContentManager.current

    val sourcesLoaded = ifSourcesLoaded()
    val backStack = LocalBackStack.current
    val resultEventBus = LocalResultEventBus.current
    val isTabletUi = isTabletUi()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navAnimatedScope = LocalRootNavAnimatedContentScope.current ?: LocalNavAnimatedContentScope.current
    val navTransition = navAnimatedScope.transition
    val isNavTransitionRunning = navTransition.isRunning || navTransition.currentState != navTransition.targetState

    val currentDepth = LocalBackStackDepth.current
    val ownedSharedEntry = remember(currentDepth, mangaId) {
        ActiveSharedManga.entryFor(currentDepth, mangaId)
    }
    DisposableEffect(ownedSharedEntry, currentDepth) {
        onDispose {
            if (ownedSharedEntry != null && currentDepth >= backStack.size) {
                ActiveSharedManga.popEntry(ownedSharedEntry)
            }
        }
    }

    val usePanoramaCover by globalAppGraph.uiPreferences.usePanoramaCoverMangaInfo().collectAsState()
    val topAlignCover by globalAppGraph.uiPreferences.topAlignCover().collectAsState()
    val themeCoverBased by globalAppGraph.uiPreferences.themeCoverBased().collectAsState()
    val shimmerCoverModifier = Modifier.mangaCoverSharedElement(
        mangaId = mangaId,
        isDestination = true,
    )
    val cachedCoverData = ownedSharedEntry?.coverData
    val cachedRatio = (cachedCoverData?.ratio ?: MangaCoverMetadata.getRatio(mangaId))
        ?.takeIf { it > 0f }
        ?.coerceIn(DomainMangaCover.MIN_COVER_RATIO, DomainMangaCover.MAX_COVER_RATIO)
        ?: DomainMangaCover.DEFAULT_COVER_RATIO
    val isCachedPanorama = usePanoramaCover && (1f / cachedRatio) <= eu.kanade.presentation.manga.components.RatioSwitchToPanorama
    val shimmerCoverTemplate = if (isCachedPanorama) MangaCover.Panorama else MangaCover.Book
    val shimmerCoverContent: (@Composable (Modifier) -> Unit)? = cachedCoverData?.let { cover ->
        { mod ->
            shimmerCoverTemplate(
                modifier = mod
                    .clip(MaterialTheme.shapes.extraSmall)
                    .mangaCoverSharedElement(
                        mangaId = mangaId,
                        isDestination = true,
                    ),
                data = cover,
                showLoadingSpinner = false,
                useImageRatio = true,
            )
        }
    }
    val renderShimmer: @Composable () -> Unit = {
        val slotSharedModifier = if (shimmerCoverContent == null) shimmerCoverModifier else Modifier
        TachiyomiTheme(
            seedColor = cachedCoverData?.vibrantCoverColor?.let { Color(it) }.takeIf { themeCoverBased },
            animate = false,
        ) {
            if (isTabletUi) {
                tachiyomi.presentation.core.components.MangaDetailTabletShimmer(
                    coverModifier = slotSharedModifier,
                    coverRatio = cachedRatio,
                    coverContent = shimmerCoverContent,
                )
            } else {
                tachiyomi.presentation.core.components.MangaDetailShimmer(
                    coverModifier = slotSharedModifier,
                    coverRatio = cachedRatio,
                    isPanorama = isCachedPanorama,
                    topAlignCover = topAlignCover,
                    coverContent = shimmerCoverContent,
                )
            }
        }
    }

    if (!sourcesLoaded) {
        renderShimmer()
        return
    }

    val screenModel = assistedMetroViewModel<MangaViewModel, MangaViewModel.Factory> {
        create(
            context = context,
            mangaId = mangaId,
            isFromSource = fromSource,
            smartSearched = smartSearchConfig != null,
        )
    }

    val state by screenModel.state.collectAsStateWithLifecycle()
    val reducedMotion = tachiyomi.presentation.core.motion.rememberReducedMotion()

    // Swap directly into MangaDetailContent as soon as data is ready; matching seedColor,
    // coverRatio, and topAlignCover keep shimmer-to-content seamless without dark flashes.
    val successState = state as? MangaViewModel.State.Success
    if (successState == null) {
        renderShimmer()
        return
    }

    // KMK -->
    val bulkFavoriteScreenModel = metroViewModel<BulkFavoriteViewModel>()
    val bulkFavoriteState by bulkFavoriteScreenModel.state.collectAsState()

    val showingRelatedMangasScreen = rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = bulkFavoriteState.selectionMode || showingRelatedMangasScreen.value) {
        when {
            bulkFavoriteState.selectionMode -> bulkFavoriteScreenModel.backHandler()
            showingRelatedMangasScreen.value -> showingRelatedMangasScreen.value = false
        }
    }

    val content = @Composable {
        Crossfade(
            targetState = showingRelatedMangasScreen.value,
            animationSpec = tachiyomi.presentation.core.motion.InkumiMotion.floatSpec(
                durationMillis = tachiyomi.presentation.core.motion.InkumiMotion.SHORT_DURATION,
                easing = tachiyomi.presentation.core.motion.InkumiMotion.EMPHASIZED,
                reducedMotion = reducedMotion,
            ),
            label = "manga_related_crossfade",
        ) { showRelatedMangasScreen ->
            when (showRelatedMangasScreen) {
                true -> RelatedMangasScreen(
                    screenModel = screenModel,
                    successState = successState,
                    bulkFavoriteScreenModel = bulkFavoriteScreenModel,
                    navigateUp = { showingRelatedMangasScreen.value = false },
                    backStack = backStack,
                    resultEventBus = resultEventBus,
                    scope = scope,
                )
                false -> MangaDetailContent(
                    context = context,
                    assistContentManager = assistContentManager,
                    screenModel = screenModel,
                    successState = successState,
                    bulkFavoriteScreenModel = bulkFavoriteScreenModel,
                    showRelatedMangasScreen = { showingRelatedMangasScreen.value = true },
                    backStack = backStack,
                    resultEventBus = resultEventBus,
                    isTabletUi = isTabletUi,
                    smartSearchConfig = smartSearchConfig,
                    scope = scope,
                )
            }
        }
    }

    // Apply cached seedColor synchronously on frame 1, and defer async palette updates (and color
    // animation) until the hero enter transition finishes so the full tree doesn't recolor mid-flight.
    var effectiveSeedColor by remember(mangaId) { mutableStateOf(successState.seedColor) }
    LaunchedEffect(successState.seedColor, isNavTransitionRunning) {
        if (!isNavTransitionRunning) {
            effectiveSeedColor = successState.seedColor
        }
    }
    TachiyomiTheme(
        seedColor = effectiveSeedColor.takeIf { screenModel.themeCoverBased },
        animate = !isNavTransitionRunning,
    ) {
        content()
    }

    BulkFavoriteDialogs(
        bulkFavoriteScreenModel = bulkFavoriteScreenModel,
        dialog = bulkFavoriteState.dialog,
    )
}

@Composable
private fun MangaDetailContent(
    context: Context,
    assistContentManager: mihon.core.navigation.util.AssistContentManager,
    screenModel: MangaViewModel,
    successState: MangaViewModel.State.Success,
    bulkFavoriteScreenModel: BulkFavoriteViewModel,
    showRelatedMangasScreen: () -> Unit,
    backStack: androidx.navigation3.runtime.NavBackStack<androidx.navigation3.runtime.NavKey>,
    resultEventBus: androidx.navigation3.runtime.result.ResultEventBus,
    isTabletUi: Boolean,
    smartSearchConfig: SmartSearchConfig?,
    scope: CoroutineScope,
) {
    // KMK <--
    val haptic = LocalHapticFeedback.current
    val isHttpSource = remember { successState.source is HttpSource }
    var previewChapterId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(successState.manga, screenModel.source) {
        if (isHttpSource) {
            try {
                withIOContext {
                    assistContentManager.currentAssistUrl = getMangaUrl(screenModel.manga, screenModel.source)
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to get manga URL" }
            }
        }
    }

    // SY -->
    LaunchedEffect(Unit) {
        screenModel.redirectFlow
            .take(1)
            .onEach {
                backStack.replace(
                    MangaRoute(it.mangaId),
                )
            }
            .launchIn(this)
    }
    // SY <--

    // KMK -->
    val currentDepth = LocalBackStackDepth.current
    val initialCoverRatio = remember(successState.manga.id, currentDepth) {
        (
            ActiveSharedManga.entryFor(currentDepth, successState.manga.id)?.coverData?.ratio
                ?: MangaCoverMetadata.getRatio(successState.manga.id)
            )
            ?.takeIf { it > 0f }
            ?.coerceIn(DomainMangaCover.MIN_COVER_RATIO, DomainMangaCover.MAX_COVER_RATIO)
            ?.let { 1f / it }
            ?: (1f / DomainMangaCover.DEFAULT_COVER_RATIO)
    }
    val coverRatio = remember(successState.manga.id) { mutableFloatStateOf(initialCoverRatio) }
    val hazeState = remember { HazeState() }
    val fullCoverBackground = MaterialTheme.colorScheme.surfaceTint.blend(MaterialTheme.colorScheme.surface)

    val isHentaiEnabled: Boolean = globalAppGraph.exhPreferences.isHentaiEnabled().get()
    val isConfigurableSource = successState.source.anyIs<ConfigurableSource>() ||
        (successState.source.isEhBasedSource() && isHentaiEnabled)
    // KMK <--

    MangaScreen(
        state = successState,
        snackbarHostState = screenModel.snackbarHostState,
        nextUpdate = successState.manga.expectedNextUpdate,
        isTabletUi = isTabletUi(),
        chapterSwipeStartAction = screenModel.chapterSwipeStartAction,
        chapterSwipeEndAction = screenModel.chapterSwipeEndAction,
        navigateUp = backStack::removeLastOrNull,
        onChapterClicked = { openChapter(context, it) },
        onDownloadChapter = screenModel::runChapterDownloadActions.takeIf { !successState.source.isLocalOrStub() },
        onAddToLibraryClicked = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            screenModel.toggleFavorite()
        },
        // SY -->
        onWebViewClicked = {
            if (successState.mergedData == null) {
                openMangaInWebView(
                    backStack,
                    screenModel.manga,
                    screenModel.source,
                )
            } else {
                mergedMangaAction(
                    context,
                    backStack,
                    successState.mergedData,
                    // KMK -->
                    action = { _, nav, manga, source -> openMangaInWebView(nav, manga, source) },
                    titleRes = MR.strings.action_open_in_web_view,
                    // KMK <--
                )
            }
        }.takeIf { isHttpSource },
        // SY <--
        onWebViewLongClicked = {
            // KMK -->
            if (successState.mergedData == null) {
                // KMK <--
                copyMangaUrl(
                    context,
                    screenModel.manga,
                    screenModel.source,
                )
                // KMK -->
            } else {
                mergedMangaAction(
                    context,
                    backStack,
                    successState.mergedData,
                    action = { ctx, _, manga, source -> copyMangaUrl(ctx, manga, source) },
                    titleRes = MR.strings.action_copy_link,
                )
                // KMK <--
            }
        }.takeIf { isHttpSource },
        onTrackingClicked = {
            if (!successState.hasLoggedInTrackers) {
                backStack.addSettingsRoute(SettingsRoute(SettingsDestination.Tracking), isTabletUi)
            } else {
                screenModel.showTrackDialog()
            }
        },
        onTagSearch = { scope.launch { performGenreSearch(backStack, resultEventBus, it, screenModel.source!!) } },
        onFilterButtonClicked = screenModel::showSettingsDialog,
        onRefresh = screenModel::fetchAllFromSource,
        onContinueReading = { continueReading(context, screenModel.getNextUnreadChapter()) },
        onSearch = { query, global -> scope.launch { performSearch(backStack, resultEventBus, query, global) } },
        // KMK -->
        librarySearch = { query ->
            scope.launch { performSearch(backStack, resultEventBus, query, global = false, library = true) }
        },
        // KMK <--
        onCoverClicked = screenModel::showCoverDialog,
        onShareClicked = {
            // KMK -->
            if (successState.mergedData == null) {
                // KMK <--
                shareManga(context, screenModel.manga, screenModel.source)
                // KMK -->
            } else {
                mergedMangaAction(
                    context,
                    backStack,
                    successState.mergedData,
                    action = { ctx, _, manga, source -> shareManga(ctx, manga, source) },
                    titleRes = MR.strings.action_share,
                )
                // KMK <--
            }
        }.takeIf { isHttpSource },
        onDownloadActionClicked = screenModel::runDownloadAction.takeIf { !successState.source.isLocalOrStub() },
        onEditCategoryClicked = screenModel::showChangeCategoryDialog.takeIf { successState.manga.favorite },
        onEditFetchIntervalClicked = screenModel::showSetFetchIntervalDialog.takeIf {
            successState.manga.favorite
        },
        onMigrateClicked = {
            backStack.add(MigrationConfigRoute(successState.manga.id))
            Unit
        }.takeIf { successState.manga.favorite },
        // SY -->
        previewsRowCount = successState.previewsRowCount,
        onMetadataViewerClicked = {
            openMetadataViewer(
                backStack,
                successState.manga,
                // KMK -->
                successState.seedColor,
                // KMK <--
            )
        },
        onEditInfoClicked = screenModel::showEditMangaInfoDialog,
        onRecommendClicked = {
            openRecommends(backStack, screenModel.source?.getMainSource(), successState.manga)
        },
        onMergedSettingsClicked = screenModel::showEditMergedSettingsDialog,
        onMergeClicked = { openSmartSearch(backStack, successState.manga) },
        onMergeWithAnotherClicked = {
            mergeWithAnother(backStack, context, successState.manga, smartSearchConfig, screenModel::smartSearchMerge)
        },
        onOpenPagePreview = { page ->
            openPagePreview(context, successState.chapters.minByOrNull { it.chapter.sourceOrder }?.chapter, page)
        },
        onMorePreviewsClicked = { openMorePagePreviews(backStack, successState.manga) },
        // SY <--
        onEditNotesClicked = { backStack.add(MangaNotesRoute(manga = successState.manga)) },
        // KMK -->
        onReadingStatsClicked = screenModel::showReadingStatsDialog,
        // KMK <--
        onMultiBookmarkClicked = screenModel::bookmarkChapters,
        onMultiMarkAsReadClicked = screenModel::markChaptersRead,
        onMarkPreviousAsReadClicked = screenModel::markPreviousChapterRead,
        onMultiDeleteClicked = screenModel::showDeleteChapterDialog,
        // KMK -->
        onBlacklistClicked = screenModel::blacklistChapters,
        onSetBookmarkColor = screenModel::setBookmarkColor,
        // KMK <--
        onChapterSwipe = screenModel::chapterSwipe,
        onChapterSelected = screenModel::toggleSelection,
        onAllChapterSelected = screenModel::toggleAllSelection,
        onInvertSelection = screenModel::invertSelection,
        // KMK -->
        getMangaState = { screenModel.getManga(initialManga = it) },
        onClickSourceSettingsClicked = {
            when {
                successState.source.isEhBasedSource() && isHentaiEnabled ->
                    backStack.add(SettingsEhRoute)
                successState.source.anyIs<ConfigurableSource>() ->
                    backStack.add(SourcePreferencesRoute(successState.source.id))
                else -> {}
            }
            Unit
        }.takeIf { isConfigurableSource },
        onClearManga = { screenModel.showClearMangaDialog() },
        onOpenMangaFolder = {
            if (successState.mergedData == null) {
                screenModel.openMangaFolder(screenModel.source, screenModel.manga)
            } else {
                mergedMangaAction(
                    context,
                    backStack,
                    successState.mergedData,
                    action = { _, _, manga, source -> screenModel.openMangaFolder(source, manga) },
                    titleRes = KMR.strings.action_open_folder,
                )
            }
        }
            .takeIf { successState.source !is StubSource },
        onRelatedMangasScreenClick = {
            if (successState.isRelatedMangasFetched == null) {
                scope.launchIO { screenModel.fetchRelatedMangasFromSource(onDemand = true) }
            }
            showRelatedMangasScreen()
        },
        onRelatedMangaClick = { backStack.add(MangaRoute(it.id, true)) },
        onRelatedMangaLongClick = { bulkFavoriteScreenModel.addRemoveManga(it, haptic) },
        // KMK -->
        onSequelPrequelClick = { entry ->
            when (
                sequelPrequelAction(
                    inLibrary = sequelPrequelEntryKey(entry.relation.name, entry.url) in
                        successState.sequelPrequelInLibraryKeys,
                    isWebNovel = entry.isWebNovel,
                )
            ) {
                // A library entry opens even for a web novel; the browser is not a substitute.
                SequelPrequelAction.OPEN_LIBRARY -> scope.launch {
                    screenModel.resolveSequelPrequel(entry)?.let {
                        backStack.add(MangaRoute(it, true))
                    }
                        // Tracker-sourced entries (e.g. AniList siteUrl) don't resolve
                        // in-source: open them in the browser instead of no-op.
                        ?: entry.url.takeIf { it.startsWith("http") }?.let { context.openInBrowser(it) }
                }
                // Web novels are unreadable in the reader when they are not in the library.
                SequelPrequelAction.OPEN_BROWSER ->
                    entry.url.takeIf { it.startsWith("http") }?.let { context.openInBrowser(it) }
                // Stubs that aren't in the library go to a global search for the title instead of
                // opening an add-to-library stub screen.
                SequelPrequelAction.GLOBAL_SEARCH -> backStack.add(GlobalSearchRoute(entry.title))
            }
        },
        // KMK <--
        onSourceClick = {
            if (successState.source !is StubSource) {
                // KMK -->
                if (successState.mergedData == null) {
                    screenModel.source?.let { browseSource(backStack, smartSearchConfig, it, screenModel.useNewSourceNavigation) }
                } else {
                    mergedMangaAction(
                        context,
                        backStack,
                        successState.mergedData,
                        action = { _, nav, _, source ->
                            source?.let {
                                browseSource(nav, smartSearchConfig, it, screenModel.useNewSourceNavigation)
                            }
                        },
                        titleRes = MR.strings.browse,
                    )
                }
                // KMK <--
            } else {
                backStack.add(ExtensionsRoute(searchSource = successState.source.name))
            }
        },
        onCoverLoaded = { mangaCover, image -> screenModel.onCoverPaletteAvailable(mangaCover, image) },
        coverRatio = coverRatio,
        onPaletteScreenClick = { backStack.add(PaletteRoute(successState.seedColor?.toArgb())) },
        onStartRereadingClick = screenModel::showStartRereadDialog.takeIf { successState.manga.favorite },
        onStopRereadingClick = screenModel::showStopRereadDialog.takeIf { successState.manga.favorite },
        // KMK --> The escape hatch for a detection heuristic that guessed wrong. Only offered
        // where the question exists: an `.epub` in a local library, in the library already.
        onToggleEntryTypeClick = screenModel::toggleEntryType.takeIf {
            successState.manga.favorite && successState.manga.isLocal()
        },
        hazeState = hazeState,
        onPreviewChapterClicked = if (
            !successState.manga.isLightNovel &&
            successState.source !is eu.kanade.tachiyomi.source.text.TextSource
        ) {
            { chapter ->
                previewChapterId = chapter.id
            }
        } else {
            null
        },
        // KMK <--
    )

    var showScanlatorsDialog by remember { mutableStateOf(false) }

    val onDismissRequest = {
        screenModel.dismissDialog()
        // KMK -->
        if (screenModel.autoOpenTrack && screenModel.showTrackDialogAfterCategorySelection) {
            screenModel.showTrackDialogAfterCategorySelection = false
            if (successState.manga.favorite) screenModel.showTrackDialog()
        }
        // KMK <--
    }
    when (val dialog = successState.dialog) {
        null -> {}
        is MangaViewModel.Dialog.ChangeCategory -> {
            ChangeCategoryDialog(
                initialSelection = dialog.initialSelection,
                onDismissRequest = onDismissRequest,
                onEditCategories = { backStack.add(CategoryRoute) },
                onConfirm = { include, _ ->
                    screenModel.moveMangaToCategoriesAndAddToLibrary(dialog.manga, include)
                },
            )
        }
        is MangaViewModel.Dialog.DeleteChapters -> {
            DeleteChaptersDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = {
                    screenModel.toggleAllSelection(false)
                    screenModel.deleteChapters(dialog.chapters)
                },
            )
        }

        is MangaViewModel.Dialog.DuplicateManga -> {
            DuplicateMangaDialog(
                duplicates = dialog.duplicates,
                onDismissRequest = onDismissRequest,
                onConfirm = { screenModel.toggleFavorite(onRemoved = {}, checkDuplicate = false) },
                onOpenManga = {
                    backStack.add(MangaRoute(it.id))
                },
                onMigrate = { screenModel.showMigrateDialog(it) },
                // KMK -->
                targetManga = dialog.manga,
                // KMK <--
            )
        }

        is MangaViewModel.Dialog.Migrate -> {
            MigrateMangaDialog(
                current = dialog.current,
                target = dialog.target,
                // Initiated from the context of [dialog.target] so we show [dialog.current].
                onClickTitle = {
                    backStack.add(MangaRoute(dialog.current.id))
                },
                onDismissRequest = onDismissRequest,
            )
        }
        MangaViewModel.Dialog.SettingsSheet -> ChapterSettingsDialog(
            onDismissRequest = onDismissRequest,
            manga = successState.manga,
            onDownloadFilterChanged = screenModel::setDownloadedFilter,
            onUnreadFilterChanged = screenModel::setUnreadFilter,
            onBookmarkedFilterChanged = screenModel::setBookmarkedFilter,
            // KMK -->
            bookmarkColorFilter = successState.bookmarkColorFilter,
            onBookmarkColorFilterChanged = screenModel::setBookmarkColorFilter,
            // KMK <--
            onSortModeChanged = screenModel::setSorting,
            onDisplayModeChanged = screenModel::setDisplayMode,
            onSetAsDefault = screenModel::setCurrentSettingsAsDefault,
            onResetToDefault = screenModel::resetToDefaultSettings,
            scanlatorFilterActive = successState.scanlatorFilterActive,
            onScanlatorFilterClicked = { showScanlatorsDialog = true },
        )
        MangaViewModel.Dialog.TrackSheet -> {
            // KMK --> The track sheet is a Nav3 overlay destination now (OverlaySheetScene);
            // surface the request as a route push instead of a nested Voyager navigator.
            LaunchedEffect(Unit) {
                screenModel.dismissDialog()
                backStack.add(
                    TrackInfoDialogRoute(
                        mangaId = successState.manga.id,
                        mangaTitle = successState.manga.title,
                        sourceId = successState.source.id,
                    ),
                )
            }
            // KMK <--
        }
        MangaViewModel.Dialog.FullCover -> {
            val sm = assistedMetroViewModel<MangaCoverViewModel, MangaCoverViewModel.Factory> { create(successState.manga.id) }
            val manga by sm.state.collectAsState()
            val currentManga = manga ?: successState.manga
            // KMK -->
            var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
            // KMK <--
            val getContent = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
                if (it == null) return@rememberLauncherForActivityResult
                // KMK -->
                pendingCropUri = it
                // KMK <--
            }
            // KMK -->
            val externalStoragePermissionNotGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_DENIED
            val saveCoverPermissionRequester = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = {
                    sm.saveCover(context)
                },
            )
            // KMK <--
            MangaCoverDialog(
                manga = currentManga,
                snackbarHostState = sm.snackbarHostState,
                isCustomCover = remember(currentManga) { currentManga.hasCustomCover() },
                onShareClick = { sm.shareCover(context) },
                onSaveClick = {
                    // KMK -->
                    if (externalStoragePermissionNotGranted) {
                        saveCoverPermissionRequester.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    } else {
                        // KMK <--
                        sm.saveCover(context)
                    }
                },
                onEditClick = {
                    when (it) {
                        EditCoverAction.EDIT -> getContent.launch("image/*")
                        EditCoverAction.DELETE -> sm.deleteCustomCover(context)
                    }
                },
                onDismissRequest = onDismissRequest,
                // KMK -->
                hazeState = hazeState,
                backgroundColor = fullCoverBackground,
                coverRatio = coverRatio.floatValue.takeIf { it > 0f }?.let { 1f / it },
                // KMK <--
            )
            // KMK -->
            pendingCropUri?.let { source ->
                CoverCropDialog(
                    sourceUri = source,
                    onDismissRequest = { pendingCropUri = null },
                    onCropped = { cropped ->
                        pendingCropUri = null
                        sm.editCover(context, cropped) { screenModel.refreshManga() }
                        // KMK --> Only onCropped, not onUseOriginal: choosing the
                        // original is not a crop.
                        runCatching {
                            globalAppGraph.achievementManager.tryUnlockDirect("cover_cropped")
                        }
                    },
                    onUseOriginal = {
                        pendingCropUri = null
                        sm.editCover(context, source) { screenModel.refreshManga() }
                    },
                )
            }
            // KMK <--
        }
        is MangaViewModel.Dialog.SetFetchInterval -> {
            SetIntervalDialog(
                interval = dialog.manga.fetchInterval,
                nextUpdate = dialog.manga.expectedNextUpdate,
                onDismissRequest = onDismissRequest,
                onValueChanged = { interval: Int -> screenModel.setFetchInterval(dialog.manga, interval) }
                    .takeIf { screenModel.isUpdateIntervalEnabled },
            )
        }
        // KMK -->
        is MangaViewModel.Dialog.ReadingStats -> {
            MangaReadingStatsDialog(
                totalReadDuration = dialog.totalReadDuration,
                onDismissRequest = onDismissRequest,
            )
        }
        // KMK <--
        // SY -->
        is MangaViewModel.Dialog.EditMangaInfo -> {
            EditMangaDialog(
                manga = dialog.manga,
                // KMK -->
                coverRatio = coverRatio,
                // KMK <--
                onDismissRequest = screenModel::dismissDialog,
                onPositiveClick = screenModel::updateMangaInfo,
            )
        }

        is MangaViewModel.Dialog.EditMergedSettings -> {
            EditMergedSettingsDialog(
                mergedData = dialog.mergedData,
                onDismissRequest = screenModel::dismissDialog,
                onDeleteClick = screenModel::deleteMerge,
                onPositiveClick = screenModel::updateMergeSettings,
                // KMK -->
                onOpenEntryClick = { merge ->
                    merge.mangaId?.let {
                        backStack.add(MangaRoute(it))
                    }
                },
                // KMK <--
            )
        }
        // SY <--
        // KMK -->
        is MangaViewModel.Dialog.ClearManga -> {
            ClearMangaDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = screenModel::clearManga,
            )
        }
        // KMK -->
        is MangaViewModel.Dialog.ConfirmStartReread -> {
            StartRereadDialog(
                rereadCount = successState.manga.rereadCount,
                onDismissRequest = onDismissRequest,
                onConfirm = screenModel::startRereading,
            )
        }
        is MangaViewModel.Dialog.ConfirmStopReread -> {
            StopRereadDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = screenModel::stopRereading,
            )
        }
        // KMK <--
    }

    if (showScanlatorsDialog) {
        ScanlatorFilterDialog(
            availableScanlators = successState.availableScanlators,
            excludedScanlators = successState.excludedScanlators,
            onDismissRequest = { showScanlatorsDialog = false },
            onConfirm = screenModel::setExcludedScanlators,
        )
    }

    previewChapterId?.let { chapterId ->
        BackHandler {
            previewChapterId = null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.56f)),
        ) {
            ChapterPreviewScreen(
                mangaId = successState.manga.id,
                chapterId = chapterId,
                onDismiss = { previewChapterId = null },
            )
        }
    }
}
