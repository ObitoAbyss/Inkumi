package eu.kanade.tachiyomi.ui.library

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.category.components.CreateSubcategoryDialog
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.library.DeleteLibraryMangaDialog
import eu.kanade.presentation.library.LibrarySettingsDialog
import eu.kanade.presentation.library.ResetInfoMangaDialog
import eu.kanade.presentation.library.components.AddTitlesToSeriesDialog
import eu.kanade.presentation.library.components.DisbandSeriesConfirmDialog
import eu.kanade.presentation.library.components.GroupIntoSeriesDialog
import eu.kanade.presentation.library.components.LibraryContent
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.RenameSeriesDialog
import eu.kanade.presentation.library.components.ReorderSeriesDialog
import eu.kanade.presentation.library.components.SeriesCoverDialog
import eu.kanade.presentation.library.components.SeriesCoverUrlDialog
import eu.kanade.presentation.library.components.SeriesFolderActionsDialog
import eu.kanade.presentation.library.components.SeriesFolderContent
import eu.kanade.presentation.library.components.SyncFavoritesConfirmDialog
import eu.kanade.presentation.library.components.SyncFavoritesProgressDialog
import eu.kanade.presentation.library.components.SyncFavoritesWarningDialog
import eu.kanade.presentation.manga.components.LibraryBottomActionMenu
import eu.kanade.presentation.more.onboarding.GETTING_STARTED_URL
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.data.download.DownloadCache
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.ui.browse.source.SourcesScreen
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.GlobalSearchScreen
import eu.kanade.tachiyomi.ui.category.CategoryScreen
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.toast
import exh.favorites.FavoritesSyncStatus
import exh.recs.RecommendsScreen
import exh.recs.batch.RecommendationSearchBottomSheetDialog
import exh.recs.batch.RecommendationSearchProgressDialog
import exh.recs.batch.SearchStatus
import exh.source.MERGED_SOURCE_ID
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import mihon.feature.migration.config.MigrationConfigScreen
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryGroup
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.library.model.SubcategoryUpdateScope
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.LocalAutoHideTopBarOnScroll
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.util.collectAsState as collectPreferenceAsState

data object LibraryTab : Tab {
    private fun readResolve(): Any = LibraryTab

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_library_enter)
            return TabOptions(
                index = 0u,
                title = stringResource(MR.strings.label_library),
                icon = rememberAnimatedVectorPainter(image, isSelected),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        requestOpenSettingsSheet()
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current

        val screenModel = rememberScreenModel { LibraryScreenModel() }
        val settingsScreenModel = rememberScreenModel { LibrarySettingsScreenModel() }
        val state by screenModel.state.collectAsState()

        val snackbarHostState = remember { SnackbarHostState() }

        // KMK --> Series folder gallery cover picker
        var pendingCoverSeriesId by remember { mutableStateOf<Long?>(null) }
        val seriesCoverPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia(),
        ) { uri ->
            val targetId = pendingCoverSeriesId
            pendingCoverSeriesId = null
            if (uri != null && targetId != null) {
                screenModel.setSeriesCoverFromUri(targetId, uri)
            }
        }
        val openSeriesFolder = state.openSeriesFolder
        // KMK <--

        val onClickRefresh: (Category?) -> Boolean = { category ->
            // SY -->
            val started = LibraryUpdateJob.startNow(
                context = context,
                category = if (state.groupType == LibraryGroup.BY_DEFAULT) category else null,
                group = state.groupType,
                groupExtra = when (state.groupType) {
                    LibraryGroup.BY_DEFAULT -> null
                    LibraryGroup.BY_SOURCE, LibraryGroup.BY_TRACK_STATUS -> category?.id?.toString()
                    LibraryGroup.BY_STATUS -> category?.id?.minus(1)?.toString()
                    else -> null
                },
            )
            // SY <--
            scope.launch {
                val msgRes = when {
                    !started -> MR.strings.update_already_running
                    category != null -> MR.strings.updating_category
                    else -> MR.strings.updating_library
                }
                snackbarHostState.showSnackbar(context.stringResource(msgRes))
            }
            started
        }

        Scaffold(
            topBar = { scrollBehavior ->
                // KMK --> Dedicated toolbar when browsing inside a series folder
                if (openSeriesFolder != null && !state.selectionMode) {
                    AppBar(
                        title = openSeriesFolder.name,
                        subtitle = pluralStringResource(
                            KMR.plurals.series_title_count,
                            openSeriesFolder.memberCount,
                            openSeriesFolder.memberCount,
                        ),
                        navigateUp = screenModel::closeSeries,
                        actions = {
                            AppBarActions(
                                buildList {
                                    add(
                                        AppBar.Action(
                                            title = stringResource(KMR.strings.action_add_titles_to_series),
                                            icon = Icons.Outlined.PlaylistAdd,
                                            onClick = { screenModel.openAddTitlesToSeriesDialog(openSeriesFolder) },
                                        ),
                                    )
                                    if (openSeriesFolder.memberCount > 1) {
                                        add(
                                            AppBar.Action(
                                                title = stringResource(KMR.strings.action_reorder_series),
                                                icon = Icons.Outlined.SwapVert,
                                                onClick = { screenModel.openReorderSeriesDialog(openSeriesFolder) },
                                            ),
                                        )
                                    }
                                    add(
                                        AppBar.Action(
                                            title = stringResource(KMR.strings.action_update_series),
                                            icon = Icons.Outlined.Refresh,
                                            onClick = {
                                                val started = screenModel.updateSeriesManga(openSeriesFolder.seriesId)
                                                scope.launch {
                                                    val msgRes = if (started) {
                                                        KMR.strings.updating_series
                                                    } else {
                                                        MR.strings.update_already_running
                                                    }
                                                    snackbarHostState.showSnackbar(context.stringResource(msgRes))
                                                }
                                            },
                                        ),
                                    )
                                    add(
                                        AppBar.OverflowAction(
                                            title = stringResource(KMR.strings.action_rename_series),
                                            onClick = { screenModel.openRenameSeriesDialog(openSeriesFolder) },
                                        ),
                                    )
                                    add(
                                        AppBar.OverflowAction(
                                            title = stringResource(KMR.strings.action_change_series_cover),
                                            onClick = { screenModel.openSeriesCoverDialog(openSeriesFolder) },
                                        ),
                                    )
                                    add(
                                        AppBar.OverflowAction(
                                            title = stringResource(KMR.strings.action_disband_series),
                                            onClick = { screenModel.openDisbandSeriesDialog(openSeriesFolder) },
                                        ),
                                    )
                                }.toPersistentList(),
                            )
                        },
                        scrollBehavior = scrollBehavior.takeIf { LocalAutoHideTopBarOnScroll.current },
                    )
                } else {
                    val title = state.getToolbarTitle(
                        defaultTitle = stringResource(MR.strings.label_library),
                        defaultCategoryTitle = stringResource(MR.strings.label_default),
                        page = state.coercedActiveCategoryIndex,
                    )
                    LibraryToolbar(
                        hasActiveFilters = state.hasActiveFilters,
                        selectedCount = state.selection.size,
                        title = title,
                        onClickUnselectAll = screenModel::clearSelection,
                        onClickSelectAll = screenModel::selectAll,
                        onClickInvertSelection = screenModel::invertSelection,
                        onClickFilter = screenModel::showSettingsDialog,
                        onClickRefresh = { onClickRefresh(state.activeCategory) },
                        onClickGlobalUpdate = { onClickRefresh(null) },
                        onClickOpenRandomManga = {
                            scope.launch {
                                val randomItem = screenModel.getRandomLibraryItemForCurrentCategory()
                                if (randomItem != null) {
                                    navigator.push(MangaScreen(randomItem.libraryManga.manga.id))
                                } else {
                                    snackbarHostState.showSnackbar(
                                        context.stringResource(MR.strings.information_no_entries_found),
                                    )
                                }
                            }
                        },
                        onClickSyncNow = {
                            if (!SyncDataJob.isRunning(context)) {
                                SyncDataJob.startNow(context, manual = true)
                            } else {
                                context.toast(SYMR.strings.sync_in_progress)
                            }
                        },
                        // SY -->
                        onClickSyncExh = screenModel::openFavoritesSyncDialog.takeIf { state.showSyncExh },
                        isSyncEnabled = state.isSyncEnabled,
                        // SY <--
                        searchQuery = state.searchQuery,
                        onSearchQueryChange = screenModel::search,
                        onInvalidateDownloadCache = { context ->
                            Injekt.get<DownloadCache>().invalidateCache()
                            context.toast(MR.strings.download_cache_invalidated)
                        },
                        // KMK -->
                        // For scroll overlay when no tab, or when auto-hide header on scroll is enabled
                        scrollBehavior = scrollBehavior.takeIf {
                            LocalAutoHideTopBarOnScroll.current || !state.showCategoryTabs
                        },
                        // KMK <--
                    )
                }
                // KMK <--
            },
            bottomBar = {
                LibraryBottomActionMenu(
                    visible = state.selectionMode,
                    onChangeCategoryClicked = screenModel::openChangeCategoryDialog,
                    onMarkAsReadClicked = { screenModel.markReadSelection(true) },
                    onMarkAsUnreadClicked = { screenModel.markReadSelection(false) },
                    onDownloadClicked = screenModel::performDownloadAction
                        .takeIf { state.selectedManga.fastAll { !it.isLocal() } },
                    onDeleteClicked = screenModel::openDeleteMangaDialog,
                    onMigrateClicked = {
                        val selection = state
                            // KMK -->
                            .selectedManga
                            .filterNot { it.source == MERGED_SOURCE_ID }
                            .map { it.id }
                        // KMK <--
                        screenModel.clearSelection()
                        // KMK -->
                        if (selection.isEmpty()) {
                            context.toast(SYMR.strings.no_valid_entry)
                        } else {
                            // KMK <--
                            navigator.push(MigrationConfigScreen(selection))
                        }
                    },
                    // KMK -->
                    onMergeClicked = {
                        if (state.selection.size == 1) {
                            val manga = state.selectedManga.first()
                            // Invoke merging for this manga
                            screenModel.clearSelection()
                            val smartSearchConfig = SourcesScreen.SmartSearchConfig(manga.title, manga.id)
                            navigator.push(SourcesScreen(smartSearchConfig))
                        } else if (state.selection.isNotEmpty()) {
                            // Invoke multiple merge
                            val selectedManga = state.selectedManga
                            screenModel.clearSelection()
                            scope.launchIO {
                                val mergingMangas = selectedManga.filterNot { it.source == MERGED_SOURCE_ID }
                                val mergedMangaId = screenModel.smartSearchMerge(selectedManga.toPersistentList())
                                snackbarHostState.showSnackbar(context.stringResource(SYMR.strings.entry_merged))
                                if (mergedMangaId != null) {
                                    val result = snackbarHostState.showSnackbar(
                                        message = context.stringResource(KMR.strings.action_remove_merged),
                                        actionLabel = context.stringResource(MR.strings.action_remove),
                                        withDismissAction = true,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        screenModel.removeMangas(
                                            mangas = mergingMangas,
                                            deleteFromLibrary = true,
                                            deleteChapters = false,
                                        )
                                    }
                                    navigator.push(MangaScreen(mergedMangaId))
                                } else {
                                    snackbarHostState.showSnackbar(context.stringResource(SYMR.strings.merged_references_invalid))
                                }
                            }
                        } else {
                            screenModel.clearSelection()
                            context.toast(SYMR.strings.no_valid_entry)
                        }
                    },
                    onSelectionUpdateClicked = {
                        val started = screenModel.updateSelectedManga()
                        scope.launch {
                            val msgRes = if (started) {
                                KMR.strings.updating
                            } else {
                                MR.strings.update_already_running
                            }
                            if (started) {
                                screenModel.clearSelection()
                            }
                            snackbarHostState.showSnackbar(context.stringResource(msgRes))
                        }
                    },
                    onCreateSubcategoryClicked = {
                        screenModel.openCreateSubcategoryDialog()
                    }.takeIf {
                        state.activeCategory?.isSystemCategory == false
                    },
                    onGroupIntoSeriesClicked = {
                        screenModel.openGroupIntoSeriesDialog(state.selection.toList())
                    },
                    onRemoveFromSeriesClicked = {
                        screenModel.removeFromSeries(state.selection.toList())
                    }.takeIf { state.selectedInAnySeries },
                    // KMK <--
                    // SY -->
                    onClickCleanTitles = screenModel::cleanTitles.takeIf { state.showCleanTitles },
                    onClickCollectRecommendations = screenModel::showRecommendationSearchDialog.takeIf { state.selection.size > 1 },
                    onClickAddToMangaDex = screenModel::syncMangaToDex.takeIf { state.showAddToMangadex },
                    // KMK -->
                    // onClickResetInfo = screenModel::resetInfo.takeIf { state.showResetInfo },
                    onClickResetInfo = screenModel::openResetInfoMangaDialog.takeIf { state.showResetInfo },
                    // KMK <--
                    // SY <--
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { contentPadding ->
            when {
                state.isLoading -> {
                    LoadingScreen(Modifier.padding(contentPadding))
                }
                state.searchQuery.isNullOrEmpty() && !state.hasActiveFilters && state.isLibraryEmpty -> {
                    val handler = LocalUriHandler.current
                    EmptyScreen(
                        stringRes = MR.strings.information_empty_library,
                        modifier = Modifier.padding(contentPadding),
                        actions = persistentListOf(
                            EmptyScreenAction(
                                stringRes = MR.strings.getting_started_guide,
                                icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                onClick = { handler.openUri(GETTING_STARTED_URL) },
                            ),
                        ),
                    )
                }
                else -> {
                    // KMK --> Smooth open/close transition for custom series folders
                    val onContinueReading: ((LibraryManga) -> Unit)? = { it: LibraryManga ->
                        scope.launchIO {
                            val chapter = screenModel.getNextUnreadChapter(it.manga)
                            if (chapter != null) {
                                context.startActivity(
                                    ReaderActivity.newIntent(context, chapter.mangaId, chapter.id),
                                )
                            } else {
                                snackbarHostState.showSnackbar(context.stringResource(MR.strings.no_next_chapter))
                            }
                        }
                        Unit
                    }.takeIf { state.showMangaContinueButton }

                    AnimatedContent(
                        targetState = openSeriesFolder,
                        contentKey = { it?.seriesId },
                        transitionSpec = {
                            if (targetState != null) {
                                (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f)) togetherWith
                                    fadeOut(tween(150))
                            } else {
                                fadeIn(tween(180)) togetherWith
                                    (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.96f))
                            }
                        },
                        label = "seriesFolderTransition",
                    ) { activeFolder ->
                        if (activeFolder != null) {
                            val displayMode by screenModel.getDisplayMode()
                            val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                            val columns by screenModel.getColumnsForOrientation(isLandscape)
                            val activeCategory = state.activeCategory
                            SeriesFolderContent(
                                entries = state.openSeriesEntries,
                                displayMode = displayMode,
                                columns = if (displayMode != LibraryDisplayMode.List) columns else 0,
                                contentPadding = contentPadding,
                                selection = state.selection,
                                onClickManga = { manga ->
                                    if (state.selection.isNotEmpty() && activeCategory != null) {
                                        screenModel.toggleSelection(activeCategory, manga)
                                    } else {
                                        navigator.push(MangaScreen(manga.manga.id))
                                    }
                                },
                                onLongClickManga = { manga ->
                                    if (activeCategory != null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        screenModel.toggleRangeSelection(activeCategory, manga)
                                    }
                                },
                                onContinueReadingClicked = onContinueReading,
                                onRefresh = {
                                    val started = screenModel.updateSeriesManga(activeFolder.seriesId)
                                    scope.launch {
                                        val msgRes = if (started) {
                                            KMR.strings.updating_series
                                        } else {
                                            MR.strings.update_already_running
                                        }
                                        snackbarHostState.showSnackbar(context.stringResource(msgRes))
                                    }
                                    started
                                },
                                onAddTitles = { screenModel.openAddTitlesToSeriesDialog(activeFolder) },
                            )
                        } else {
                            val libraryPrefs = remember { Injekt.get<LibraryPreferences>() }
                            val hideSubcategoryAllChip by libraryPrefs.hideSubcategoryAllChip.collectPreferenceAsState()
                            val subcategoryFolderLayout by libraryPrefs.subcategoryFolderLayout.collectPreferenceAsState()
                            val subcategoryUpdateScope by libraryPrefs.subcategoryUpdateScope.collectPreferenceAsState()
                            LibraryContent(
                                categories = state.displayedCategories,
                                // KMK -->
                                activeCategoryIndex = state.coercedActiveCategoryIndex,
                                getSubcategoriesForCategory = { state.getSubcategoriesForCategory(it) },
                                activeSubCategoryId = state.activeSubCategoryId,
                                onSelectSubcategory = screenModel::selectSubcategory,
                                useFolderLayout = subcategoryFolderLayout,
                                getFolderData = { state.getFolderData(it) },
                                showAllChip = !hideSubcategoryAllChip,
                                // KMK <--
                                searchQuery = state.searchQuery,
                                selection = state.selection,
                                contentPadding = contentPadding,
                                currentPage = state.coercedActiveCategoryIndex,
                                hasActiveFilters = state.hasActiveFilters,
                                showPageTabs = state.showCategoryTabs || !state.searchQuery.isNullOrEmpty(),
                                onChangeCurrentPage = screenModel::updateActiveCategoryIndex,
                                onClickManga = { navigator.push(MangaScreen(it)) },
                                onContinueReadingClicked = onContinueReading,
                                onToggleSelection = screenModel::toggleSelection,
                                onToggleRangeSelection = { category, manga ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    screenModel.toggleRangeSelection(category, manga)
                                },
                                onClickFolder = { _, folder ->
                                    if (state.selection.isNotEmpty()) {
                                        screenModel.toggleFolderSelection(folder)
                                    } else {
                                        screenModel.openSeries(folder.seriesId)
                                    }
                                },
                                onLongClickFolder = { _, folder ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    screenModel.openSeriesActionsDialog(folder)
                                },
                                onRefresh = {
                                    val targetCategory = state.activeCategory?.let { cat ->
                                        if (
                                            cat.parentId != 0L &&
                                            subcategoryUpdateScope == SubcategoryUpdateScope.WHOLE_CATEGORY
                                        ) {
                                            state.displayedCategories.firstOrNull { it.id == cat.parentId } ?: cat
                                        } else {
                                            cat
                                        }
                                    }
                                    onClickRefresh(targetCategory)
                                },
                                onGlobalSearchClicked = {
                                    navigator.push(GlobalSearchScreen(screenModel.state.value.searchQuery ?: ""))
                                },
                                getItemCountForCategory = { state.getItemCountForCategory(it) },
                                getDisplayMode = { screenModel.getDisplayMode() },
                                getColumnsForOrientation = { screenModel.getColumnsForOrientation(it) },
                                getItemsForCategory = { state.getDisplayEntriesForCategory(it) },
                            )
                        }
                    }
                    // KMK <--
                }
            }
        }

        val onDismissRequest = screenModel::closeDialog
        when (val dialog = state.dialog) {
            is LibraryScreenModel.Dialog.SettingsSheet -> run {
                LibrarySettingsDialog(
                    onDismissRequest = onDismissRequest,
                    screenModel = settingsScreenModel,
                    category = state.activeCategory,
                    // SY -->
                    hasCategories = state.libraryData.categories.fastAny { !it.isSystemCategory },
                    // SY <--
                    // KMK -->
                    categories = state.libraryData.categories.filterNot(Category::isSystemCategory),
                    // KMK <--
                )
            }
            is LibraryScreenModel.Dialog.ChangeCategory -> {
                ChangeCategoryDialog(
                    initialSelection = dialog.initialSelection,
                    onDismissRequest = onDismissRequest,
                    onEditCategories = {
                        // KMK -->
                        // screenModel.clearSelection()
                        // KMK <--
                        navigator.push(CategoryScreen())
                    },
                    onConfirm = { include, exclude ->
                        screenModel.clearSelection()
                        screenModel.setMangaCategories(dialog.manga, include, exclude)
                    },
                )
            }
            is LibraryScreenModel.Dialog.DeleteManga -> {
                DeleteLibraryMangaDialog(
                    containsLocalManga = dialog.manga.any(Manga::isLocal),
                    onDismissRequest = onDismissRequest,
                    onConfirm = { deleteManga, deleteChapter ->
                        screenModel.removeMangas(dialog.manga, deleteManga, deleteChapter)
                        screenModel.clearSelection()
                    },
                )
            }
            // KMK -->
            is LibraryScreenModel.Dialog.ResetInfoManga -> {
                ResetInfoMangaDialog(
                    onDismissRequest = onDismissRequest,
                    onConfirm = { screenModel.resetInfo(dialog.manga.map(Manga::id)) },
                )
            }
            is LibraryScreenModel.Dialog.GroupIntoSeries -> {
                GroupIntoSeriesDialog(
                    existingSeries = state.seriesGroups,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { name -> screenModel.groupIntoSeries(name, dialog.mangaIds) },
                )
            }
            is LibraryScreenModel.Dialog.CreateSubcategory -> {
                CreateSubcategoryDialog(
                    onDismissRequest = onDismissRequest,
                    onCreate = { name, type ->
                        screenModel.createSubcategoryFromSelection(
                            parent = dialog.parent,
                            mangaIds = dialog.mangaIds,
                            name = name,
                            type = type,
                        )
                    },
                    artist = dialog.suggestedArtist,
                    author = dialog.suggestedAuthor,
                )
            }
            is LibraryScreenModel.Dialog.SeriesActions -> {
                SeriesFolderActionsDialog(
                    folder = dialog.folder,
                    onDismissRequest = onDismissRequest,
                    onOpenSeries = { screenModel.openSeries(dialog.folder.seriesId) },
                    onSelectAll = { screenModel.toggleFolderSelection(dialog.folder) },
                    onUpdateSeries = {
                        val started = screenModel.updateSeriesManga(dialog.folder.seriesId)
                        scope.launch {
                            val msgRes = if (started) KMR.strings.updating_series else MR.strings.update_already_running
                            snackbarHostState.showSnackbar(context.stringResource(msgRes))
                        }
                    },
                    onDownloadUnread = { screenModel.downloadSeriesUnread(dialog.folder.seriesId) },
                    onRename = { screenModel.openRenameSeriesDialog(dialog.folder) },
                    onChangeCover = { screenModel.openSeriesCoverDialog(dialog.folder) },
                    onReorder = { screenModel.openReorderSeriesDialog(dialog.folder) },
                    onAddRemoveTitles = { screenModel.openAddTitlesToSeriesDialog(dialog.folder) },
                    onDisband = { screenModel.openDisbandSeriesDialog(dialog.folder) },
                )
            }
            is LibraryScreenModel.Dialog.RenameSeries -> {
                RenameSeriesDialog(
                    currentName = dialog.currentName,
                    onDismissRequest = onDismissRequest,
                    onRename = { newName -> screenModel.renameSeries(dialog.seriesId, newName) },
                )
            }
            is LibraryScreenModel.Dialog.SeriesCover -> {
                SeriesCoverDialog(
                    folder = dialog.folder,
                    onDismissRequest = onDismissRequest,
                    onPickFromGallery = {
                        pendingCoverSeriesId = dialog.folder.seriesId
                        seriesCoverPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onEnterUrl = { screenModel.openSeriesCoverUrlDialog(dialog.folder) },
                    onSelectMemberCover = { mangaId ->
                        screenModel.setSeriesCoverFromManga(dialog.folder.seriesId, mangaId)
                    },
                    onResetToCollage = { screenModel.resetSeriesCover(dialog.folder.seriesId) },
                )
            }
            is LibraryScreenModel.Dialog.SeriesCoverUrl -> {
                SeriesCoverUrlDialog(
                    initialUrl = dialog.initialUrl,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { url -> screenModel.setSeriesCoverUrl(dialog.seriesId, url) },
                )
            }
            is LibraryScreenModel.Dialog.ReorderSeries -> {
                ReorderSeriesDialog(
                    folder = dialog.folder,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { orderedIds -> screenModel.reorderSeries(dialog.folder.seriesId, orderedIds) },
                )
            }
            is LibraryScreenModel.Dialog.AddTitlesToSeries -> {
                val currentMemberIds = remember(state.seriesGroups, dialog.seriesId) {
                    state.seriesById[dialog.seriesId]?.members?.map { it.mangaId }?.toSet().orEmpty()
                }
                AddTitlesToSeriesDialog(
                    seriesName = dialog.seriesName,
                    allLibraryItems = state.libraryData.favorites,
                    currentMemberIds = currentMemberIds,
                    seriesNameByMangaId = state.seriesNameByMangaId,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { selectedIds -> screenModel.setSeriesMembers(dialog.seriesId, selectedIds) },
                )
            }
            is LibraryScreenModel.Dialog.DisbandSeries -> {
                DisbandSeriesConfirmDialog(
                    seriesName = dialog.seriesName,
                    onDismissRequest = onDismissRequest,
                    onConfirm = { screenModel.disbandSeries(dialog.seriesId) },
                )
            }
            // KMK <--
            // SY -->
            LibraryScreenModel.Dialog.SyncFavoritesWarning -> {
                SyncFavoritesWarningDialog(
                    onDismissRequest = onDismissRequest,
                    onAccept = {
                        onDismissRequest()
                        screenModel.onAcceptSyncWarning()
                    },
                )
            }
            LibraryScreenModel.Dialog.SyncFavoritesConfirm -> {
                SyncFavoritesConfirmDialog(
                    onDismissRequest = onDismissRequest,
                    onAccept = {
                        onDismissRequest()
                        screenModel.runSync()
                    },
                )
            }
            is LibraryScreenModel.Dialog.RecommendationSearchSheet -> {
                RecommendationSearchBottomSheetDialog(
                    onDismissRequest = onDismissRequest,
                    onSearchRequest = {
                        onDismissRequest()
                        screenModel.clearSelection()
                        screenModel.runRecommendationSearch(dialog.manga)
                    },
                )
            }
            // SY <--
            null -> {}
        }

        // SY -->
        SyncFavoritesProgressDialog(
            status = screenModel.favoritesSync.status.collectAsState().value,
            setStatusIdle = { screenModel.favoritesSync.status.value = FavoritesSyncStatus.Idle },
            openManga = { navigator.push(MangaScreen(it)) },
        )

        RecommendationSearchProgressDialog(
            status = screenModel.recommendationSearch.status.collectAsState().value,
            setStatusIdle = { screenModel.recommendationSearch.status.value = SearchStatus.Idle },
            setStatusCancelling = { screenModel.recommendationSearch.status.value = SearchStatus.Cancelling },
        )
        // SY <--

        BackHandler(
            enabled = state.selectionMode ||
                state.searchQuery != null ||
                openSeriesFolder != null ||
                state.activeSubCategoryId != null,
        ) {
            when {
                state.selectionMode -> screenModel.clearSelection()
                state.searchQuery != null -> screenModel.search(null)
                openSeriesFolder != null -> screenModel.closeSeries()
                // KMK -->
                state.activeSubCategoryId != null -> screenModel.selectSubcategory(null)
                // KMK <--
            }
        }

        LaunchedEffect(state.selectionMode, state.dialog) {
            HomeScreen.showBottomNav(!state.selectionMode)
        }

        LaunchedEffect(state.isLoading) {
            if (!state.isLoading) {
                (context as? MainActivity)?.ready = true

                // AM (DISCORD) -->
                with(DiscordRPCService) {
                    discordScope.launchIO { setScreen(context, DiscordScreen.LIBRARY) }
                }
                // <-- AM (DISCORD)
            }
        }

        // SY -->
        val recSearchState by screenModel.recommendationSearch.status.collectAsState()
        LaunchedEffect(recSearchState) {
            when (val current = recSearchState) {
                is SearchStatus.Finished.WithResults -> {
                    RecommendsScreen.Args.MergedSourceMangas(current.results)
                        .let(::RecommendsScreen)
                        .let(navigator::push)

                    screenModel.recommendationSearch.status.value = SearchStatus.Idle
                }
                is SearchStatus.Finished.WithoutResults -> {
                    context.toast(SYMR.strings.rec_no_results)
                    screenModel.recommendationSearch.status.value = SearchStatus.Idle
                }
                is SearchStatus.Cancelling -> {
                    screenModel.cancelRecommendationSearch()
                    screenModel.recommendationSearch.status.value = SearchStatus.Idle
                }
                else -> {}
            }
        }
        // SY <--

        LaunchedEffect(Unit) {
            launch { queryEvent.receiveAsFlow().collect(screenModel::search) }
            launch { requestSettingsSheetEvent.receiveAsFlow().collectLatest { screenModel.showSettingsDialog() } }
        }
    }

    // For invoking search from other screen
    private val queryEvent = Channel<String>()
    suspend fun search(query: String) = queryEvent.send(query)

    // For opening settings sheet in LibraryController
    private val requestSettingsSheetEvent = Channel<Unit>()
    private suspend fun requestOpenSettingsSheet() = requestSettingsSheetEvent.send(Unit)
}
