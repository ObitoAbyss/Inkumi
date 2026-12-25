package eu.kanade.presentation.library.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Composable
fun LibraryContent(
    categories: List<Category>,
    // KMK -->
    activeCategoryIndex: Int,
    hideSubcategoryAllChip: Boolean = false,
    // KMK <--
    searchQuery: String?,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    currentPage: Int,
    hasActiveFilters: Boolean,
    showPageTabs: Boolean,
    onChangeCurrentPage: (Int) -> Unit,
    onClickManga: (Long) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onToggleSelection: (Category, LibraryManga) -> Unit,
    onToggleRangeSelection: (Category, LibraryManga) -> Unit,
    // KMK -->
    onClickFolder: (Category, LibraryDisplayEntry.SeriesFolder) -> Unit,
    onLongClickFolder: (Category, LibraryDisplayEntry.SeriesFolder) -> Unit,
    // KMK <--
    onRefresh: () -> Boolean,
    onGlobalSearchClicked: () -> Unit,
    getItemCountForCategory: (Category) -> Int?,
    getDisplayMode: (Int) -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    getItemsForCategory: (Category) -> List<LibraryDisplayEntry>,
) {
    // KMK --> Nest subcategories under their top-level parent tab with a subcategory chip row.
    val categoryIds = remember(categories) { categories.mapTo(mutableSetOf()) { it.id } }
    val topLevelCategories = remember(categories, categoryIds) {
        categories.filter { it.parentId == 0L || it.parentId !in categoryIds }
    }
    val subMap = remember(categories, categoryIds) {
        categories.filter { it.parentId != 0L && it.parentId in categoryIds }.groupBy { it.parentId }
    }
    val selectedSubByParent = remember { mutableStateMapOf<Long, Long>() }

    val initialTopIndex = remember(categories, topLevelCategories, currentPage) {
        val activeCat = categories.getOrNull(currentPage)
        if (activeCat == null) {
            0
        } else {
            val idx = topLevelCategories.indexOfFirst {
                it.id == activeCat.id || it.id == activeCat.parentId
            }
            if (idx >= 0) idx else 0
        }
    }

    val combinedEntriesFor: (Category) -> List<LibraryDisplayEntry> = { parent ->
        val subs = subMap[parent.id].orEmpty().filterNot { it.excludeFromAll }
        if (subs.isEmpty()) {
            getItemsForCategory(parent)
        } else {
            buildList {
                addAll(getItemsForCategory(parent))
                subs.forEach { addAll(getItemsForCategory(it)) }
            }.distinctBy { it.key }
        }
    }
    // KMK <--

    Column(
        modifier = Modifier.padding(
            top = contentPadding.calculateTopPadding(),
            start = contentPadding.calculateStartPadding(LocalLayoutDirection.current),
            end = contentPadding.calculateEndPadding(LocalLayoutDirection.current),
        ),
    ) {
        val pagerState = rememberPagerState(initialTopIndex) { topLevelCategories.size }

        val scope = rememberCoroutineScope()
        var isRefreshing by remember(pagerState.currentPage) { mutableStateOf(false) }

        val activeTopCategory = topLevelCategories.getOrNull(pagerState.currentPage)
        val activeSubs = remember(activeTopCategory, subMap) {
            activeTopCategory?.let { subMap[it.id] }.orEmpty()
        }

        if (showPageTabs && topLevelCategories.isNotEmpty() && (topLevelCategories.size > 1 || !topLevelCategories.first().isSystemCategory)) {
            LaunchedEffect(topLevelCategories, activeCategoryIndex) {
                // KMK -->
                val activeCat = categories.getOrNull(activeCategoryIndex)
                val targetTopIndex = activeCat?.let { cat ->
                    topLevelCategories.indexOfFirst { it.id == cat.id || it.id == cat.parentId }
                }?.takeIf { it >= 0 } ?: 0
                val clamped = targetTopIndex.coerceAtMost(topLevelCategories.lastIndex.coerceAtLeast(0))
                if (clamped != pagerState.currentPage) {
                    pagerState.scrollToPage(clamped)
                }
                // KMK <--
            }
            LibraryTabs(
                categories = topLevelCategories,
                pagerState = pagerState,
                getItemCountForCategory = { cat ->
                    val subs = subMap[cat.id].orEmpty().filterNot { it.excludeFromAll }
                    if (subs.isEmpty()) {
                        getItemCountForCategory(cat)
                    } else {
                        combinedEntriesFor(cat).size
                    }
                },
                onTabItemClick = {
                    scope.launch {
                        pagerState.animateScrollToPage(it)
                    }
                },
            )
        }

        // KMK --> Horizontal subcategory chip bar inside a parent category tab.
        if (activeTopCategory != null && activeSubs.isNotEmpty()) {
            val defaultSubId = if (hideSubcategoryAllChip) activeSubs.first().id else 0L
            val rawSelectedSubId = selectedSubByParent[activeTopCategory.id]
            val selectedSubId = when {
                rawSelectedSubId == null -> defaultSubId
                hideSubcategoryAllChip && rawSelectedSubId == 0L -> defaultSubId
                rawSelectedSubId != 0L && activeSubs.none { it.id == rawSelectedSubId } -> defaultSubId
                else -> rawSelectedSubId
            }
            LaunchedEffect(activeTopCategory.id, selectedSubId) {
                selectedSubByParent[activeTopCategory.id] = selectedSubId
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!hideSubcategoryAllChip) {
                    FilterChip(
                        selected = selectedSubId == 0L,
                        onClick = {
                            selectedSubByParent[activeTopCategory.id] = 0L
                            val rawIdx = categories.indexOfFirst { it.id == activeTopCategory.id }
                            if (rawIdx >= 0) onChangeCurrentPage(rawIdx)
                        },
                        label = { Text(stringResource(KMR.strings.category_all_subcategories)) },
                    )
                }
                activeSubs.forEach { sub ->
                    FilterChip(
                        selected = selectedSubId == sub.id,
                        onClick = {
                            selectedSubByParent[activeTopCategory.id] = sub.id
                            val rawIdx = categories.indexOfFirst { it.id == sub.id }
                            if (rawIdx >= 0) onChangeCurrentPage(rawIdx)
                        },
                        label = {
                            Text(
                                text = sub.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            HorizontalDivider()
        }
        // KMK <--

        PullRefresh(
            refreshing = isRefreshing,
            enabled = selection.isEmpty(),
            onRefresh = {
                val started = onRefresh()
                if (!started) return@PullRefresh
                scope.launch {
                    // Fake refresh status but hide it after a second as it's a long running task
                    isRefreshing = true
                    delay(1.seconds)
                    isRefreshing = false
                }
            },
        ) {
            LibraryPager(
                state = pagerState,
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                hasActiveFilters = hasActiveFilters,
                selection = selection,
                searchQuery = searchQuery,
                onGlobalSearchClicked = onGlobalSearchClicked,
                getCategoryForPage = { page ->
                    val parent = topLevelCategories[page]
                    val selectedSubId = selectedSubByParent[parent.id] ?: 0L
                    if (selectedSubId != 0L) {
                        subMap[parent.id]?.firstOrNull { it.id == selectedSubId } ?: parent
                    } else {
                        parent
                    }
                },
                getDisplayMode = getDisplayMode,
                getColumnsForOrientation = getColumnsForOrientation,
                getItemsForCategory = { cat ->
                    if (cat.parentId == 0L && subMap[cat.id].orEmpty().isNotEmpty()) {
                        combinedEntriesFor(cat)
                    } else {
                        getItemsForCategory(cat)
                    }
                },
                onClickManga = { category, manga ->
                    if (selection.isNotEmpty()) {
                        onToggleSelection(category, manga)
                    } else {
                        onClickManga(manga.manga.id)
                    }
                },
                onLongClickManga = onToggleRangeSelection,
                // KMK -->
                onClickFolder = onClickFolder,
                onLongClickFolder = onLongClickFolder,
                // KMK <--
                onClickContinueReading = onContinueReadingClicked,
            )
        }

        LaunchedEffect(pagerState.currentPage, topLevelCategories) {
            val top = topLevelCategories.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
            val selectedSubId = selectedSubByParent[top.id] ?: 0L
            val targetId = if (selectedSubId != 0L && subMap[top.id]?.any { it.id == selectedSubId } == true) {
                selectedSubId
            } else {
                top.id
            }
            val rawIndex = categories.indexOfFirst { it.id == targetId }
            if (rawIndex >= 0) {
                onChangeCurrentPage(rawIndex)
            }
        }
    }
}
