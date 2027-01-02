package eu.kanade.presentation.category

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.category.components.ALL_CATEGORY_SORT_MODES
import eu.kanade.presentation.category.components.CategoryFloatingActionButton
import eu.kanade.presentation.category.components.CategoryListItem
import eu.kanade.presentation.category.components.ReaderModePickerDialog
import eu.kanade.presentation.category.components.TrackStatusPickerDialog
import eu.kanade.presentation.category.components.UpdateIntervalPickerDialog
import eu.kanade.tachiyomi.data.track.TrackStatus
import eu.kanade.tachiyomi.ui.category.CategoryEvent
import eu.kanade.tachiyomi.ui.category.CategoryManagerSort
import eu.kanade.tachiyomi.ui.category.CategoryScreenState
import eu.kanade.tachiyomi.ui.category.categorySortOrderOf
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.core.common.i18n.stringResource as ctxStringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryType
import tachiyomi.domain.category.model.sortedForDisplay
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.components.material.topSmallPaddingValues
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.plus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryScreen(
    state: CategoryScreenState.Success,
    onClickCreate: () -> Unit,
    onClickRename: (Category) -> Unit,
    onClickDelete: (Category) -> Unit,
    onChangeOrder: (Category, Int) -> Unit,
    onClickHide: (Category) -> Unit,
    onToggleExcludeFromAll: (Category) -> Unit,
    onCreateSubcategory: (Category) -> Unit,
    onDuplicateSubcategory: (Category) -> Unit = {},
    onUndoDuplicate: (Long) -> Unit = {},
    duplicatedEvent: CategoryEvent.SubcategoryDuplicated? = null,
    onConsumeDuplicatedEvent: () -> Unit = {},
    onReparentSubcategory: (Category, Long, Int) -> Unit,
    searchQuery: String,
    onSearchQuery: (String) -> Unit,
    collapsedIds: Set<Long>,
    onToggleCollapsed: (Long) -> Unit,
    onExpandAll: () -> Unit,
    onCollapseAll: () -> Unit,
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    mangaCounts: ImmutableMap<Long, Int>,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    onToggleSelectMode: () -> Unit,
    onToggleSelection: (Long) -> Unit,
    onSelectVisible: (Set<Long>) -> Unit,
    onBulkHide: () -> Unit,
    onBulkShow: () -> Unit,
    onShowMoveDialog: () -> Unit,
    onShowMergeDialog: () -> Unit,
    onShowDeleteMany: () -> Unit,
    onSelectTrackStatus: (Category, Int?) -> Unit,
    onSelectUpdateInterval: (Category, Int?) -> Unit,
    onSelectReaderMode: (Category, Int?) -> Unit,
    readerModeFor: (Category) -> Int?,
    onSelectCategoryType: (Category, Int?) -> Unit = { _, _ -> },
    onToggleDefaultCategory: (Category) -> Unit = {},
    defaultCategoryId: Int = -1,
    navigateUp: () -> Unit,
) {
    val lazyListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var searchExpanded by remember { mutableStateOf(searchQuery.isNotEmpty()) }
    var visibleCategoryIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = selectMode || searchExpanded) {
        when {
            selectMode -> onToggleSelectMode()
            searchExpanded -> {
                searchExpanded = false
                onSearchQuery("")
            }
        }
    }

    val handleSwipeHide: (Category) -> Unit = { category ->
        val wasHidden = category.hidden
        onClickHide(category)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val messageRes = if (wasHidden) {
                KMR.strings.category_manager_unhid_snackbar
            } else {
                KMR.strings.category_manager_hid_snackbar
            }
            val result = snackbarHostState.showSnackbar(
                message = context.ctxStringResource(messageRes, category.name),
                actionLabel = context.ctxStringResource(MR.strings.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onClickHide(category.copy(hidden = !wasHidden))
            }
        }
    }

    LaunchedEffect(duplicatedEvent) {
        val event = duplicatedEvent ?: return@LaunchedEffect
        onConsumeDuplicatedEvent()
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = context.ctxStringResource(KMR.strings.category_manager_duplicated_snackbar, event.name),
                actionLabel = context.ctxStringResource(MR.strings.action_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onUndoDuplicate(event.createdId)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = { scrollBehavior ->
                when {
                    selectMode -> {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = onToggleSelectMode) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(MR.strings.action_close),
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = stringResource(KMR.strings.category_manager_selected_count, selectedIds.size),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            actions = {
                                IconButton(onClick = { onSelectVisible(visibleCategoryIds) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.SelectAll,
                                        contentDescription = stringResource(KMR.strings.category_manager_select_visible),
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            scrollBehavior = scrollBehavior,
                        )
                    }
                    searchExpanded -> {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(
                                    onClick = {
                                        searchExpanded = false
                                        onSearchQuery("")
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = stringResource(MR.strings.action_close),
                                    )
                                }
                            },
                            title = {
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQuery,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester),
                                    decorationBox = { innerTextField ->
                                        Box(
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            if (searchQuery.isEmpty()) {
                                                Text(
                                                    text = stringResource(KMR.strings.category_manager_search),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
                            },
                            actions = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQuery("") }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(MR.strings.action_close),
                                        )
                                    }
                                }
                            },
                            scrollBehavior = scrollBehavior,
                        )
                    }
                    else -> {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = navigateUp) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = stringResource(MR.strings.action_close),
                                    )
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = stringResource(MR.strings.action_edit_categories),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (state.categories.isNotEmpty()) {
                                        Text(
                                            text = pluralStringResource(
                                                KMR.plurals.category_manager_count,
                                                state.categories.size,
                                                state.categories.size,
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (!state.isEmpty) {
                                    IconButton(onClick = { searchExpanded = true }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = stringResource(KMR.strings.category_manager_search),
                                        )
                                    }
                                    IconButton(onClick = onToggleSelectMode) {
                                        Icon(
                                            imageVector = Icons.Outlined.Checklist,
                                            contentDescription = stringResource(KMR.strings.category_manager_select),
                                        )
                                    }
                                }
                            },
                            scrollBehavior = scrollBehavior,
                        )
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (selectMode) 80.dp else 0.dp),
                )
            },
            floatingActionButton = {
                if (!selectMode) {
                    CategoryFloatingActionButton(
                        lazyListState = lazyListState,
                        onCreate = onClickCreate,
                    )
                }
            },
        ) { paddingValues ->
            if (state.isEmpty) {
                EmptyScreen(
                    stringRes = MR.strings.information_empty_category,
                    modifier = Modifier.padding(paddingValues),
                )
                return@Scaffold
            }

            CategoryContent(
                categories = state.categories,
                lazyListState = lazyListState,
                paddingValues = paddingValues,
                onClickRename = onClickRename,
                onClickDelete = onClickDelete,
                onChangeOrder = onChangeOrder,
                onClickHide = onClickHide,
                onSwipeHide = handleSwipeHide,
                onToggleExcludeFromAll = onToggleExcludeFromAll,
                onCreateSubcategory = onCreateSubcategory,
                onDuplicateSubcategory = onDuplicateSubcategory,
                onReparentSubcategory = onReparentSubcategory,
                searchQuery = searchQuery,
                collapsedIds = collapsedIds,
                onToggleCollapsed = onToggleCollapsed,
                onExpandAll = onExpandAll,
                onCollapseAll = onCollapseAll,
                sortMode = sortMode,
                onSortMode = onSortMode,
                mangaCounts = mangaCounts,
                selectMode = selectMode,
                selectedIds = selectedIds,
                onEnterSelectMode = { categoryId ->
                    if (!selectMode) onToggleSelectMode()
                    onToggleSelection(categoryId)
                },
                onToggleSelection = onToggleSelection,
                onVisibleIdsChanged = { visibleCategoryIds = it },
                onSelectTrackStatus = onSelectTrackStatus,
                onSelectUpdateInterval = onSelectUpdateInterval,
                onSelectReaderMode = onSelectReaderMode,
                readerModeFor = readerModeFor,
                onSelectCategoryType = onSelectCategoryType,
                onToggleDefaultCategory = onToggleDefaultCategory,
                defaultCategoryId = defaultCategoryId,
            )
        }

        AnimatedVisibility(
            visible = selectMode,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = MaterialTheme.padding.medium, vertical = MaterialTheme.padding.medium),
        ) {
            CategoryBulkActionBar(
                hasSelection = selectedIds.isNotEmpty(),
                canMerge = selectedIds.size >= 2,
                onSelectVisible = { onSelectVisible(visibleCategoryIds) },
                onBulkHide = onBulkHide,
                onBulkShow = onBulkShow,
                onShowMoveDialog = onShowMoveDialog,
                onShowMergeDialog = onShowMergeDialog,
                onShowDeleteMany = onShowDeleteMany,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryContent(
    categories: ImmutableList<Category>,
    lazyListState: LazyListState,
    paddingValues: PaddingValues,
    onClickRename: (Category) -> Unit,
    onClickDelete: (Category) -> Unit,
    onChangeOrder: (Category, Int) -> Unit,
    onClickHide: (Category) -> Unit,
    onSwipeHide: (Category) -> Unit,
    onToggleExcludeFromAll: (Category) -> Unit,
    onCreateSubcategory: (Category) -> Unit,
    onDuplicateSubcategory: (Category) -> Unit,
    onReparentSubcategory: (Category, Long, Int) -> Unit,
    searchQuery: String,
    collapsedIds: Set<Long>,
    onToggleCollapsed: (Long) -> Unit,
    onExpandAll: () -> Unit,
    onCollapseAll: () -> Unit,
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    mangaCounts: ImmutableMap<Long, Int>,
    selectMode: Boolean,
    selectedIds: Set<Long>,
    onEnterSelectMode: (Long) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onVisibleIdsChanged: (Set<Long>) -> Unit,
    onSelectTrackStatus: (Category, Int?) -> Unit,
    onSelectUpdateInterval: (Category, Int?) -> Unit,
    onSelectReaderMode: (Category, Int?) -> Unit,
    readerModeFor: (Category) -> Int?,
    onSelectCategoryType: (Category, Int?) -> Unit,
    onToggleDefaultCategory: (Category) -> Unit,
    defaultCategoryId: Int,
) {
    val haptic = LocalHapticFeedback.current
    var trackStatusTarget by remember { mutableStateOf<Category?>(null) }
    var updateIntervalTarget by remember { mutableStateOf<Category?>(null) }
    var readerModeTarget by remember { mutableStateOf<Category?>(null) }
    var detailsTargetId by remember { mutableStateOf<Long?>(null) }
    var showSortSheet by remember { mutableStateOf(false) }
    val readerModeOverrides = remember { mutableStateMapOf<Long, Int?>() }

    val query = searchQuery.trim()
    val sorted = remember(categories, sortMode, mangaCounts) {
        categories.sortedForDisplay(categorySortOrderOf(sortMode), mangaCounts)
    }
    val topLevel = remember(sorted) { sorted.filter { it.parentId == 0L } }
    val subMap = remember(sorted) { sorted.filter { it.parentId != 0L }.groupBy { it.parentId } }
    val parentIdsWithSubs = remember(topLevel, subMap) {
        topLevel.mapNotNull { parent -> parent.id.takeIf { subMap[it].orEmpty().isNotEmpty() } }
    }
    val anyParentExpanded = remember(parentIdsWithSubs, collapsedIds) {
        parentIdsWithSubs.any { it !in collapsedIds }
    }

    val rows = remember(topLevel, subMap, query, collapsedIds, mangaCounts) {
        buildList {
            topLevel.forEach { parent ->
                val subs = subMap[parent.id].orEmpty()
                if (query.isEmpty()) {
                    val collapsed = parent.id in collapsedIds && subs.isNotEmpty()
                    add(CategoryRow(parent, isTopLevel = true, mangaCount = mangaCounts[parent.id] ?: 0, collapsed = collapsed))
                    if (!collapsed) {
                        subs.forEach { add(CategoryRow(it, isTopLevel = false, mangaCount = mangaCounts[it.id] ?: 0)) }
                    }
                } else {
                    val parentMatches = parent.name.contains(query, ignoreCase = true)
                    val matching = subs.filter { it.name.contains(query, ignoreCase = true) }
                    if (parentMatches || matching.isNotEmpty()) {
                        add(CategoryRow(parent, isTopLevel = true, mangaCount = mangaCounts[parent.id] ?: 0))
                        (if (parentMatches) subs else matching).forEach {
                            add(CategoryRow(it, isTopLevel = false, mangaCount = mangaCounts[it.id] ?: 0))
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(rows) {
        onVisibleIdsChanged(rows.mapTo(mutableSetOf()) { it.category.id })
    }

    // Manual drag-reorder only makes sense on the unfiltered, manually-sorted list.
    val reorderEnabled = query.isEmpty() && sortMode == CategoryManagerSort.MANUAL && !selectMode
    val rowState = remember { rows.toMutableStateList() }
    // Defer the DB commit until the drag ends: writing on every onMove
    // churns the categories flow mid-gesture and fights the drag, leaving rows stuck.
    var pendingDrop by remember { mutableStateOf<Pair<CategoryRow, Int>?>(null) }
    var wasDragging by remember { mutableStateOf(false) }

    val reorderableState = rememberReorderableLazyListState(lazyListState, paddingValues) { from, to ->
        // from.index/to.index are ABSOLUTE LazyColumn indices (they include the controls
        // item() above the category rows), so resolve rowState positions by stable item key
        // instead. Guard -1: the dragged row may hover the unwrapped header items.
        val fromRow = rowState.indexOfFirst { it.category.key == from.key }
        val toRow = rowState.indexOfFirst { it.category.key == to.key }
        if (fromRow == -1 || toRow == -1) return@rememberReorderableLazyListState
        val moved = rowState.removeAt(fromRow)
        rowState.add(toRow, moved)
        pendingDrop = moved to toRow
    }

    fun commitDrop(moved: CategoryRow, dropIndex: Int) {
        if (!moved.isTopLevel) {
            var newParentId = moved.category.parentId
            for (i in dropIndex - 1 downTo 0) {
                if (rowState[i].isTopLevel) {
                    newParentId = rowState[i].category.id
                    break
                }
            }
            if (newParentId != moved.category.parentId) {
                var countBefore = 0
                for (i in 0 until dropIndex) {
                    if (!rowState[i].isTopLevel) {
                        var parentForI = moved.category.parentId
                        for (k in i - 1 downTo 0) {
                            if (rowState[k].isTopLevel) {
                                parentForI = rowState[k].category.id
                                break
                            }
                        }
                        if (parentForI == newParentId) countBefore++
                    }
                }
                onReparentSubcategory(moved.category, newParentId, countBefore.coerceAtLeast(0))
                return
            }
            val simpleIndex = rowState.take(dropIndex).count { !it.isTopLevel && it.category.parentId == moved.category.parentId }
            onChangeOrder(moved.category, simpleIndex.coerceAtLeast(0))
        } else {
            val siblingIndex = rowState.take(dropIndex).count { it.isTopLevel }
            onChangeOrder(moved.category, siblingIndex.coerceAtLeast(0))
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (reorderableState.isAnyItemDragging && !wasDragging) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else if (!reorderableState.isAnyItemDragging && wasDragging) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pendingDrop?.let { (moved, index) ->
                pendingDrop = null
                commitDrop(moved, index)
            }
        }
        wasDragging = reorderableState.isAnyItemDragging
    }

    LaunchedEffect(rows) {
        if (!reorderableState.isAnyItemDragging) {
            rowState.clear()
            rowState.addAll(rows)
        }
    }

    val swipeActive = !reorderableState.isAnyItemDragging && !selectMode
    val sortLabels = remember {
        mapOf(
            CategoryManagerSort.MANUAL to KMR.strings.category_manager_sort_manual,
            CategoryManagerSort.AZ to KMR.strings.category_manager_sort_az,
            CategoryManagerSort.ZA to KMR.strings.category_manager_sort_za,
            CategoryManagerSort.MOST_ITEMS to KMR.strings.category_manager_sort_most,
            CategoryManagerSort.LEAST_ITEMS to KMR.strings.category_manager_sort_least,
            CategoryManagerSort.DATE_ADDED_NEWEST to KMR.strings.category_manager_sort_date_added_newest,
            CategoryManagerSort.DATE_ADDED_OLDEST to KMR.strings.category_manager_sort_date_added_oldest,
            CategoryManagerSort.DATE_MODIFIED_NEWEST to KMR.strings.category_manager_sort_date_modified_newest,
            CategoryManagerSort.DATE_MODIFIED_OLDEST to KMR.strings.category_manager_sort_date_modified_oldest,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = lazyListState,
        contentPadding = paddingValues +
            topSmallPaddingValues +
            PaddingValues(
                start = MaterialTheme.padding.medium,
                end = MaterialTheme.padding.medium,
                bottom = if (selectMode) 96.dp else 88.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        item(key = "category-manager-controls") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = sortMode != CategoryManagerSort.MANUAL,
                    onClick = { showSortSheet = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    },
                    label = {
                        val activeLabel = stringResource(
                            sortLabels[sortMode] ?: KMR.strings.category_manager_sort_manual,
                        )
                        Text(
                            text = "${stringResource(KMR.strings.category_manager_sort_label)}: $activeLabel",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (parentIdsWithSubs.isNotEmpty() && query.isEmpty()) {
                    Spacer(modifier = Modifier.width(MaterialTheme.padding.small))
                    TextButton(
                        onClick = if (anyParentExpanded) onCollapseAll else onExpandAll,
                    ) {
                        Icon(
                            imageVector = if (anyParentExpanded) {
                                Icons.Outlined.UnfoldLess
                            } else {
                                Icons.Outlined.UnfoldMore
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                if (anyParentExpanded) {
                                    KMR.strings.category_manager_collapse_all
                                } else {
                                    KMR.strings.category_manager_expand_all
                                },
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (query.isNotEmpty() && rowState.isEmpty()) {
            item(key = "category-manager-empty-search") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = stringResource(KMR.strings.category_manager_no_search_results),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(
                items = rowState,
                key = { it.category.key },
            ) { row ->
                ReorderableItem(reorderableState, row.category.key) { isDragging ->
                    val itemModifier = if (isDragging) {
                        Modifier
                    } else {
                        Modifier.animateItem()
                    }
                    CategoryListItem(
                        modifier = itemModifier,
                        category = row.category,
                        onRename = { onClickRename(row.category) },
                        onDelete = { onClickDelete(row.category) },
                        onHide = { onClickHide(row.category) },
                        onSwipeHide = { onSwipeHide(row.category) },
                        swipeEnabled = swipeActive,
                        isDragging = isDragging,
                        onToggleExcludeFromAll = ({ onToggleExcludeFromAll(row.category) }).takeIf { !row.isTopLevel },
                        onCreateSubcategory = ({ onCreateSubcategory(row.category) }).takeIf { row.isTopLevel },
                        onDuplicateSubcategory = ({ onDuplicateSubcategory(row.category) }).takeIf { !row.isTopLevel },
                        isTopLevel = row.isTopLevel,
                        subcategoryCount = if (row.isTopLevel) subMap[row.category.id]?.size ?: 0 else 0,
                        showDragHandle = reorderEnabled,
                        mangaCount = row.mangaCount,
                        expanded = (!row.collapsed).takeIf { row.isTopLevel && (subMap[row.category.id]?.size ?: 0) > 0 },
                        onToggleExpand = ({ onToggleCollapsed(row.category.id) }).takeIf { row.isTopLevel },
                        selected = (row.category.id in selectedIds).takeIf { selectMode },
                        onToggleSelection = ({ onToggleSelection(row.category.id) }).takeIf { selectMode },
                        onClickTrackStatus = { trackStatusTarget = row.category },
                        onClickUpdateInterval = { updateIntervalTarget = row.category },
                        onClickReaderMode = { readerModeTarget = row.category },
                        readerModeFlag = if (readerModeOverrides.containsKey(row.category.id)) {
                            readerModeOverrides[row.category.id]
                        } else {
                            readerModeFor(row.category)
                        },
                        isDefault = row.category.id.toInt() == defaultCategoryId,
                        onToggleDefault = { onToggleDefaultCategory(row.category) },
                        onClickDetails = { detailsTargetId = row.category.id },
                        onLongClick = ({ onEnterSelectMode(row.category.id) }).takeIf { !selectMode },
                    )
                }
            }
        }
    }

    if (showSortSheet) {
        CategorySortBottomSheet(
            sortMode = sortMode,
            sortLabels = sortLabels,
            onSelect = { mode ->
                onSortMode(mode)
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false },
        )
    }

    val detailsTarget = detailsTargetId?.let { id -> categories.firstOrNull { it.id == id } }
    if (detailsTarget != null) {
        CategoryDetailsBottomSheet(
            category = detailsTarget,
            mangaCount = mangaCounts[detailsTarget.id] ?: 0,
            isDefault = detailsTarget.id.toInt() == defaultCategoryId,
            readerModeFlag = if (readerModeOverrides.containsKey(detailsTarget.id)) {
                readerModeOverrides[detailsTarget.id]
            } else {
                readerModeFor(detailsTarget)
            },
            onToggleDefault = { onToggleDefaultCategory(detailsTarget) },
            onRename = {
                detailsTargetId = null
                onClickRename(detailsTarget)
            },
            onCreateSubcategory = if (detailsTarget.parentId == 0L) {
                {
                    detailsTargetId = null
                    onCreateSubcategory(detailsTarget)
                }
            } else {
                null
            },
            onDuplicateSubcategory = if (detailsTarget.parentId != 0L) {
                {
                    detailsTargetId = null
                    onDuplicateSubcategory(detailsTarget)
                }
            } else {
                null
            },
            onDelete = {
                detailsTargetId = null
                onClickDelete(detailsTarget)
            },
            onToggleHide = { onClickHide(detailsTarget) },
            onToggleExcludeFromAll = if (detailsTarget.parentId != 0L) {
                { onToggleExcludeFromAll(detailsTarget) }
            } else {
                null
            },
            onSelectCategoryType = { type -> onSelectCategoryType(detailsTarget, type) },
            onClickTrackStatus = { trackStatusTarget = detailsTarget },
            onClickUpdateInterval = { updateIntervalTarget = detailsTarget },
            onClickReaderMode = { readerModeTarget = detailsTarget },
            onDismiss = { detailsTargetId = null },
        )
    }

    trackStatusTarget?.let { target ->
        TrackStatusPickerDialog(
            currentStatus = target.trackStatus,
            onSelect = { status ->
                onSelectTrackStatus(target, status)
                trackStatusTarget = null
            },
            onDismiss = { trackStatusTarget = null },
        )
    }
    updateIntervalTarget?.let { target ->
        UpdateIntervalPickerDialog(
            currentIntervalDays = target.updateInterval,
            onSelect = { days ->
                onSelectUpdateInterval(target, days)
                updateIntervalTarget = null
            },
            onDismiss = { updateIntervalTarget = null },
        )
    }
    readerModeTarget?.let { target ->
        ReaderModePickerDialog(
            currentFlag = if (readerModeOverrides.containsKey(target.id)) {
                readerModeOverrides[target.id]
            } else {
                readerModeFor(target)
            },
            onSelect = { flag ->
                readerModeOverrides[target.id] = flag
                onSelectReaderMode(target, flag)
                readerModeTarget = null
            },
            onDismiss = { readerModeTarget = null },
        )
    }
}

@Composable
private fun CategoryBulkActionBar(
    hasSelection: Boolean,
    canMerge: Boolean,
    onSelectVisible: () -> Unit,
    onBulkHide: () -> Unit,
    onBulkShow: () -> Unit,
    onShowMoveDialog: () -> Unit,
    onShowMergeDialog: () -> Unit,
    onShowDeleteMany: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BulkActionItem(
                icon = Icons.Outlined.SelectAll,
                label = stringResource(KMR.strings.category_manager_select_visible),
                enabled = true,
                onClick = onSelectVisible,
            )
            BulkActionItem(
                icon = Icons.Outlined.VisibilityOff,
                label = stringResource(KMR.strings.action_hide),
                enabled = hasSelection,
                onClick = onBulkHide,
            )
            BulkActionItem(
                icon = Icons.Outlined.Visibility,
                label = stringResource(KMR.strings.category_manager_show),
                enabled = hasSelection,
                onClick = onBulkShow,
            )
            BulkActionItem(
                icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                label = stringResource(KMR.strings.category_manager_move),
                enabled = hasSelection,
                onClick = onShowMoveDialog,
            )
            BulkActionItem(
                icon = Icons.Outlined.CallMerge,
                label = stringResource(KMR.strings.category_manager_merge),
                enabled = canMerge,
                onClick = onShowMergeDialog,
            )
            BulkActionItem(
                icon = Icons.Outlined.Delete,
                label = stringResource(MR.strings.action_delete),
                enabled = hasSelection,
                isDestructive = true,
                onClick = onShowDeleteMany,
            )
        }
    }
}

@Composable
private fun BulkActionItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySortBottomSheet(
    sortMode: Int,
    sortLabels: Map<Int, dev.icerock.moko.resources.StringResource>,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = MaterialTheme.padding.large),
        ) {
            Text(
                text = stringResource(KMR.strings.category_manager_sort_label),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
            )
            Text(
                text = stringResource(KMR.strings.category_manager_sort_manual_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = MaterialTheme.padding.large,
                    end = MaterialTheme.padding.large,
                    top = 4.dp,
                    bottom = MaterialTheme.padding.small,
                ),
            )
            ALL_CATEGORY_SORT_MODES.forEach { mode ->
                val labelRes = sortLabels[mode] ?: return@forEach
                val selected = mode == sortMode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(mode) }
                        .padding(horizontal = MaterialTheme.padding.large, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDetailsBottomSheet(
    category: Category,
    mangaCount: Int,
    isDefault: Boolean,
    readerModeFlag: Int?,
    onToggleDefault: () -> Unit,
    onRename: () -> Unit,
    onCreateSubcategory: (() -> Unit)?,
    onDuplicateSubcategory: (() -> Unit)?,
    onDelete: () -> Unit,
    onToggleHide: () -> Unit,
    onToggleExcludeFromAll: (() -> Unit)?,
    onSelectCategoryType: (Int?) -> Unit,
    onClickTrackStatus: () -> Unit,
    onClickUpdateInterval: () -> Unit,
    onClickReaderMode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val trackStatusLabel = category.trackStatus
        ?.let { code -> TrackStatus.entries.firstOrNull { it.int == code }?.res }
        ?.let { stringResource(it) }
        ?: stringResource(KMR.strings.category_manager_not_set)
    val intervalLabel = category.updateInterval
        ?.let { days -> pluralStringResource(KMR.plurals.category_update_interval_days, days, days) }
        ?: stringResource(KMR.strings.category_update_interval_default)
    val readerLabel = readerModeFlag
        ?.let { flag -> ReadingMode.fromPreference(flag).takeUnless { it == ReadingMode.DEFAULT }?.stringRes }
        ?.let { stringResource(it) }
        ?: stringResource(KMR.strings.category_reader_mode_none)

    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MaterialTheme.padding.large)
                .padding(bottom = MaterialTheme.padding.extraLarge),
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pluralStringResource(KMR.plurals.series_title_count, mangaCount, mangaCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalIconButton(
                    onClick = onToggleDefault,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isDefault) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (isDefault) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
                ) {
                    Icon(
                        imageVector = if (isDefault) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = stringResource(KMR.strings.category_manager_default_toggle),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                FilledTonalButton(onClick = onRename) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(MR.strings.action_rename_category))
                }
                if (onCreateSubcategory != null) {
                    FilledTonalButton(onClick = onCreateSubcategory) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(KMR.strings.action_create_subcategory))
                    }
                }
                if (onDuplicateSubcategory != null) {
                    FilledTonalButton(onClick = onDuplicateSubcategory) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(KMR.strings.action_duplicate_subcategory))
                    }
                }
                FilledTonalButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(MR.strings.action_delete))
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleDefault)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(KMR.strings.category_manager_default_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(KMR.strings.category_manager_default_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = isDefault,
                    onCheckedChange = { onToggleDefault() },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleHide)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.category_manager_hide_in_library),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = category.hidden,
                    onCheckedChange = { onToggleHide() },
                )
            }

            if (onToggleExcludeFromAll != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleExcludeFromAll)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(KMR.strings.category_exclude_from_all),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = category.excludeFromAll,
                        onCheckedChange = { onToggleExcludeFromAll() },
                    )
                }
            }

            if (category.parentId != 0L) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = stringResource(KMR.strings.subcategory_type),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        null to KMR.strings.subcategory_type_none,
                        CategoryType.AUTHOR.ordinal to MR.strings.author,
                        CategoryType.ARTIST.ordinal to MR.strings.artist,
                        CategoryType.ILLUSTRATOR.ordinal to KMR.strings.subcategory_type_illustrator,
                        CategoryType.DESIGNER.ordinal to KMR.strings.subcategory_type_designer,
                    ).forEach { (ordinal, res) ->
                        FilterChip(
                            selected = category.type == ordinal,
                            onClick = { onSelectCategoryType(ordinal) },
                            label = { Text(stringResource(res)) },
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            CategoryDetailPickerRow(
                icon = Icons.Outlined.Flag,
                title = stringResource(KMR.strings.category_track_status),
                value = trackStatusLabel,
                onClick = onClickTrackStatus,
            )
            CategoryDetailPickerRow(
                icon = Icons.Outlined.Schedule,
                title = stringResource(KMR.strings.category_update_interval),
                value = intervalLabel,
                onClick = onClickUpdateInterval,
            )
            CategoryDetailPickerRow(
                icon = Icons.Outlined.ChromeReaderMode,
                title = stringResource(KMR.strings.category_reader_mode),
                value = readerLabel,
                onClick = onClickReaderMode,
            )
        }
    }
}

@Composable
private fun CategoryDetailPickerRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val Category.key inline get() = "category-$id"

private data class CategoryRow(
    val category: Category,
    val isTopLevel: Boolean,
    val mangaCount: Int = 0,
    val collapsed: Boolean = false,
)
