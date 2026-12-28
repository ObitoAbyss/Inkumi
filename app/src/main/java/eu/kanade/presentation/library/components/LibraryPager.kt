package eu.kanade.presentation.library.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.presentation.util.ActiveSharedFolder
import eu.kanade.presentation.util.FOLDER_FADE_IN_MS
import eu.kanade.presentation.util.FOLDER_FADE_OUT_MS
import eu.kanade.presentation.util.LocalFolderAnimatedVisibilityScope
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import eu.kanade.tachiyomi.ui.library.LibraryItem
import mihon.app.di.globalAppGraph
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.motion.rememberReducedMotion
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.plus

/**
 * Bundle-safe scroll-position store hoisted above `AnimatedContent` / `NavDisplay` so returning
 * from `MangaRoute` or closing a Series/Subcategory folder restores each view's exact scroll pixel.
 */
class LibraryScrollPositionStore(initial: Map<String, IntArray> = emptyMap()) {
    private val positions = initial.mapValuesTo(mutableMapOf()) { it.value.copyOf() }

    fun indexOf(key: String): Int = positions[key]?.getOrElse(0) { 0 } ?: 0

    fun offsetOf(key: String): Int = positions[key]?.getOrElse(1) { 0 } ?: 0

    fun save(key: String, index: Int, offset: Int) {
        positions[key] = intArrayOf(index, offset)
    }

    companion object {
        val Saver: Saver<LibraryScrollPositionStore, Any> = mapSaver(
            save = { store -> store.positions.mapValues { (_, v) -> v.copyOf() } },
            restore = { map ->
                LibraryScrollPositionStore(
                    map.mapNotNull { (k, v) -> (v as? IntArray)?.let { k to it } }.toMap(),
                )
            },
        )
    }
}

@Composable
fun rememberLibraryScrollPositionStore(): LibraryScrollPositionStore =
    rememberSaveable(saver = LibraryScrollPositionStore.Saver) { LibraryScrollPositionStore() }

@Composable
internal fun rememberStoredLazyGridState(
    store: LibraryScrollPositionStore,
    key: String,
): LazyGridState {
    val gridState = remember(key) {
        LazyGridState(
            firstVisibleItemIndex = store.indexOf(key),
            firstVisibleItemScrollOffset = store.offsetOf(key),
        )
    }
    LaunchedEffect(gridState, key) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            store.save(key, index, offset)
        }
    }
    return gridState
}

@Composable
internal fun rememberStoredLazyListState(
    store: LibraryScrollPositionStore,
    key: String,
): LazyListState {
    val listState = remember(key) {
        LazyListState(
            firstVisibleItemIndex = store.indexOf(key),
            firstVisibleItemScrollOffset = store.offsetOf(key),
        )
    }
    LaunchedEffect(listState, key) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            store.save(key, index, offset)
        }
    }
    return listState
}

@Composable
internal fun rememberStoredLazyStaggeredGridState(
    store: LibraryScrollPositionStore,
    key: String,
): LazyStaggeredGridState {
    val gridState = key(key) {
        rememberLazyStaggeredGridState(
            initialFirstVisibleItemIndex = store.indexOf(key),
            initialFirstVisibleItemScrollOffset = store.offsetOf(key),
        )
    }
    LaunchedEffect(gridState, key) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            store.save(key, index, offset)
        }
    }
    return gridState
}

@Composable
fun LibraryPager(
    state: PagerState,
    contentPadding: PaddingValues,
    hasActiveFilters: Boolean,
    selection: Set<Long>,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    getCategoryForPage: (Int) -> Category,
    getDisplayMode: (Int) -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    getItemsForCategory: (Category) -> List<LibraryDisplayEntry>,
    onClickManga: (Category, LibraryManga) -> Unit,
    onLongClickManga: (Category, LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    // KMK -->
    useFolderLayout: Boolean,
    activeSubCategoryId: Long?,
    getFolderData: (Category) -> Pair<List<Pair<Category, List<LibraryItem>>>, List<LibraryDisplayEntry>>,
    onSelectSubcategory: (Long) -> Unit,
    // KMK <--
    // INKUMI -->
    onOpenSeriesFolder: (Long) -> Unit,
    onLongClickSeriesFolder: (Long) -> Unit,
    onToggleSeriesFolderSelection: (Long) -> Unit,
    scrollPositionStore: LibraryScrollPositionStore = rememberLibraryScrollPositionStore(),
    // INKUMI <--
) {
    HorizontalPager(
        modifier = Modifier.fillMaxSize(),
        state = state,
        verticalAlignment = Alignment.Top,
    ) { page ->
        if (page !in ((state.currentPage - 1)..(state.currentPage + 1))) {
            // To make sure only one offscreen page is being composed
            return@HorizontalPager
        }
        val category = getCategoryForPage(page)
        val items = getItemsForCategory(category)

        // KMK --> The library's "67": the query is swallowed whole - no grid, no empty-state
        // text, no global-search escape hatch - and the server emoji takes the center of the
        // screen instead. Equality against the trimmed query is the whole gate: "67" alone
        // triggers it, any auxiliary text ("67 manga", "6 7", "676") reads as a normal search.
        // KMK <--
        if (searchQuery?.trim() == SIXTY_SEVEN_QUERY) {
            SixtySeven(contentPadding)
            return@HorizontalPager
        }

        if (items.isEmpty()) {
            LibraryPagerEmptyScreen(
                searchQuery = searchQuery,
                hasActiveFilters = hasActiveFilters,
                contentPadding = contentPadding,
                onGlobalSearchClicked = onGlobalSearchClicked,
            )
            return@HorizontalPager
        }

        val displayMode by getDisplayMode(page)
        val columns by if (displayMode != LibraryDisplayMode.List) {
            val configuration = LocalConfiguration.current
            val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            remember(isLandscape) { getColumnsForOrientation(isLandscape) }
        } else {
            remember { mutableIntStateOf(0) }
        }

        val selectionMode = selection.isNotEmpty()
        val onClickSeriesFolder: (Long) -> Unit = { seriesId ->
            if (selectionMode) {
                onToggleSeriesFolderSelection(seriesId)
            } else {
                onOpenSeriesFolder(seriesId)
            }
        }
        val onLongClickSeries: (Long) -> Unit = { seriesId ->
            if (selectionMode) {
                onToggleSeriesFolderSelection(seriesId)
            } else {
                onLongClickSeriesFolder(seriesId)
            }
        }

        val isCurrentPage = page == state.currentPage
        val baseScrollKey = "${category.id}-${activeSubCategoryId ?: "root"}"
        val reducedMotion = rememberReducedMotion()

        // KMK -->
        // Home-screen-style folder view: subcategories render as folders while
        // manga outside any subcategory are mixed in alongside them.
        val folderData = if (useFolderLayout && activeSubCategoryId == null && searchQuery.isNullOrEmpty()) {
            getFolderData(category).takeIf { it.first.isNotEmpty() }
        } else {
            null
        }
        val onClickMangaItem: (LibraryManga) -> Unit = { onClickManga(category, it) }
        val onLongClickMangaItem: (LibraryManga) -> Unit = { onLongClickManga(category, it) }

        AnimatedContent(
            targetState = Triple(folderData != null, activeSubCategoryId, displayMode),
            contentKey = { (isFolder, subId, mode) -> "$isFolder-$subId-${mode::class.simpleName}" },
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn(tween(FOLDER_FADE_IN_MS)) togetherWith fadeOut(tween(FOLDER_FADE_OUT_MS))
                }
            },
            label = "LibraryFolderTransition",
        ) { (showingFolders, subId, currentMode) ->
            if (isCurrentPage) {
                LaunchedEffect(transition.currentState, transition.targetState, transition.isRunning) {
                    if (
                        !transition.isRunning &&
                        transition.currentState == transition.targetState &&
                        ActiveSharedFolder.groupCategoryId != null
                    ) {
                        ActiveSharedFolder.clear()
                    }
                }
            }
            CompositionLocalProvider(LocalFolderAnimatedVisibilityScope provides this) {
                if (showingFolders && folderData != null) {
                    val (folders, looseItems) = folderData
                    val folderGridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-folder")
                    LibraryFolderGrid(
                        folders = folders,
                        looseItems = looseItems,
                        columns = columns,
                        displayMode = currentMode,
                        contentPadding = contentPadding,
                        selection = selection,
                        searchQuery = searchQuery,
                        onGlobalSearchClicked = onGlobalSearchClicked,
                        onClickFolder = { onSelectSubcategory(it.id) },
                        onClickManga = onClickMangaItem,
                        onLongClickManga = onLongClickMangaItem,
                        onClickContinueReading = onClickContinueReading,
                        onClickSeriesFolder = onClickSeriesFolder,
                        onLongClickSeriesFolder = onLongClickSeries,
                        enableSharedElement = isCurrentPage,
                        gridState = folderGridState,
                    )
                } else {
                    val groupSharedId = subId?.takeIf { useFolderLayout && isCurrentPage && ActiveSharedFolder.groupCategoryId == it }
                    val groupMatchIds = if (groupSharedId != null) ActiveSharedFolder.groupMatchMangaIds else emptySet()
                    when (currentMode) {
                        LibraryDisplayMode.List -> {
                            val listState = rememberStoredLazyListState(scrollPositionStore, "$baseScrollKey-list")
                            LibraryList(
                                items = items,
                                contentPadding = contentPadding,
                                selection = selection,
                                onClick = onClickMangaItem,
                                onLongClick = onLongClickMangaItem,
                                onClickContinueReading = onClickContinueReading,
                                searchQuery = searchQuery,
                                onGlobalSearchClicked = onGlobalSearchClicked,
                                onClickSeriesFolder = onClickSeriesFolder,
                                onLongClickSeriesFolder = onLongClickSeries,
                                enableSharedElement = isCurrentPage,
                                listState = listState,
                                groupFolderSharedId = groupSharedId,
                                groupFolderMatchMangaIds = groupMatchIds,
                            )
                        }
                        LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> {
                            val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-compact")
                            LibraryCompactGrid(
                                items = items,
                                showTitle = currentMode is LibraryDisplayMode.CompactGrid,
                                columns = columns,
                                contentPadding = contentPadding,
                                selection = selection,
                                onClick = onClickMangaItem,
                                onLongClick = onLongClickMangaItem,
                                onClickContinueReading = onClickContinueReading,
                                searchQuery = searchQuery,
                                onGlobalSearchClicked = onGlobalSearchClicked,
                                onClickSeriesFolder = onClickSeriesFolder,
                                onLongClickSeriesFolder = onLongClickSeries,
                                enableSharedElement = isCurrentPage,
                                gridState = gridState,
                                groupFolderSharedId = groupSharedId,
                                groupFolderMatchMangaIds = groupMatchIds,
                            )
                        }
                        LibraryDisplayMode.ComfortableGrid -> {
                            val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-comf")
                            LibraryComfortableGrid(
                                items = items,
                                columns = columns,
                                contentPadding = contentPadding,
                                selection = selection,
                                onClick = onClickMangaItem,
                                onLongClick = onLongClickMangaItem,
                                onClickContinueReading = onClickContinueReading,
                                searchQuery = searchQuery,
                                onGlobalSearchClicked = onGlobalSearchClicked,
                                onClickSeriesFolder = onClickSeriesFolder,
                                onLongClickSeriesFolder = onLongClickSeries,
                                enableSharedElement = isCurrentPage,
                                gridState = gridState,
                                groupFolderSharedId = groupSharedId,
                                groupFolderMatchMangaIds = groupMatchIds,
                            )
                        }
                        // KMK -->
                        LibraryDisplayMode.ComfortableGridPanorama -> {
                            val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-comf-pano")
                            LibraryComfortableGrid(
                                items = items,
                                columns = columns,
                                contentPadding = contentPadding,
                                selection = selection,
                                onClick = onClickMangaItem,
                                onLongClick = onLongClickMangaItem,
                                onClickContinueReading = onClickContinueReading,
                                searchQuery = searchQuery,
                                onGlobalSearchClicked = onGlobalSearchClicked,
                                usePanoramaCover = true,
                                onClickSeriesFolder = onClickSeriesFolder,
                                onLongClickSeriesFolder = onLongClickSeries,
                                enableSharedElement = isCurrentPage,
                                gridState = gridState,
                                groupFolderSharedId = groupSharedId,
                                groupFolderMatchMangaIds = groupMatchIds,
                            )
                        }
                        LibraryDisplayMode.StaggeredGrid -> {
                            // KMK --> Keyed on the page, so it marks once per visit rather than on every
                            // recomposition of the grid.
                            LaunchedEffect(page) {
                                runCatching {
                                    globalAppGraph.rotatingAchievementPool.markProgress("rotating_daily_extra_6")
                                }
                            }
                            val gridState = rememberStoredLazyStaggeredGridState(scrollPositionStore, "$baseScrollKey-staggered")
                            LibraryStaggeredGrid(
                                items = items,
                                columns = columns,
                                contentPadding = contentPadding,
                                selection = selection,
                                searchQuery = searchQuery,
                                onGlobalSearchClicked = onGlobalSearchClicked,
                                onClick = onClickMangaItem,
                                onLongClick = onLongClickMangaItem,
                                onClickSeriesFolder = onClickSeriesFolder,
                                onLongClickSeriesFolder = onLongClickSeries,
                                enableSharedElement = isCurrentPage,
                                gridState = gridState,
                                groupFolderSharedId = groupSharedId,
                                groupFolderMatchMangaIds = groupMatchIds,
                            )
                        }
                        // KMK <--
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPagerEmptyScreen(
    searchQuery: String?,
    hasActiveFilters: Boolean,
    contentPadding: PaddingValues,
    onGlobalSearchClicked: () -> Unit,
) {
    val msg = when {
        !searchQuery.isNullOrEmpty() -> MR.strings.no_results_found
        hasActiveFilters -> MR.strings.error_no_match
        else -> MR.strings.information_no_manga_category
    }

    Column(
        modifier = Modifier
            .padding(contentPadding + PaddingValues(8.dp))
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        if (!searchQuery.isNullOrEmpty()) {
            GlobalSearchItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally),
                searchQuery = searchQuery,
                onClick = onGlobalSearchClicked,
            )
        }

        EmptyScreen(
            stringRes = msg,
            modifier = Modifier.weight(1f),
        )
    }
}

// KMK --> The "67" Easter egg. The Discord CDN serves the same emoji id at any power-of-two
// size; 512 keeps the animation crisp on a phone screen rather than scaling the 128 variant
// the chat message linked. KMK <--
private const val SIXTY_SEVEN_QUERY = "67"

private const val SIXTY_SEVEN_EMOJI_URL =
    "https://cdn.discordapp.com/emojis/1544117645287366806.webp?size=512&animated=true"

@Composable
private fun SixtySeven(contentPadding: PaddingValues) {
    Box(
        modifier = Modifier
            .padding(contentPadding)
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = SIXTY_SEVEN_EMOJI_URL,
            contentDescription = null,
            modifier = Modifier.size(240.dp),
        )
    }
}
