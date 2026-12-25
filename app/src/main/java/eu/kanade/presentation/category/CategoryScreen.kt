package eu.kanade.presentation.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import eu.kanade.presentation.category.components.CategoryFloatingActionButton
import eu.kanade.presentation.category.components.CategoryListItem
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.ui.category.CategoryScreenState
import kotlinx.collections.immutable.ImmutableList
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.service.CategoryTreeHandler
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.components.material.topSmallPaddingValues
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.util.plus

@Composable
fun CategoryScreen(
    state: CategoryScreenState.Success,
    onClickCreate: () -> Unit,
    onClickRename: (Category) -> Unit,
    onClickDelete: (Category) -> Unit,
    onChangeOrder: (Category, Int) -> Unit,
    // KMK -->
    onClickHide: (Category) -> Unit,
    onClickOptions: (Category) -> Unit,
    onClickCreateSubcategory: (Category) -> Unit,
    onSortAlphabetical: (Boolean) -> Unit,
    // KMK <--
    navigateUp: () -> Unit,
) {
    val lazyListState = rememberLazyListState()
    var showSortMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.action_edit_categories),
                navigateUp = navigateUp,
                // KMK -->
                actions = {
                    if (!state.isEmpty) {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.SortByAlpha,
                                contentDescription = stringResource(KMR.strings.category_sort),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(KMR.strings.category_sort_asc)) },
                                onClick = {
                                    showSortMenu = false
                                    onSortAlphabetical(false)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(KMR.strings.category_sort_desc)) },
                                onClick = {
                                    showSortMenu = false
                                    onSortAlphabetical(true)
                                },
                            )
                        }
                    }
                },
                // KMK <--
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            CategoryFloatingActionButton(
                lazyListState = lazyListState,
                onCreate = onClickCreate,
            )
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
            // KMK -->
            onClickHide = onClickHide,
            onClickOptions = onClickOptions,
            onClickCreateSubcategory = onClickCreateSubcategory,
            // KMK <--
        )
    }
}

@Composable
private fun CategoryContent(
    categories: ImmutableList<Category>,
    lazyListState: LazyListState,
    paddingValues: PaddingValues,
    onClickRename: (Category) -> Unit,
    onClickDelete: (Category) -> Unit,
    onChangeOrder: (Category, Int) -> Unit,
    // KMK -->
    onClickHide: (Category) -> Unit,
    onClickOptions: (Category) -> Unit,
    onClickCreateSubcategory: (Category) -> Unit,
    // KMK <--
) {
    // KMK -->
    var collapsedParentIds by remember { mutableStateOf(emptySet<Long>()) }
    val subCountByParentId = remember(categories) {
        categories.filter { it.parentId != 0L }.groupingBy { it.parentId }.eachCount()
    }
    val displayNodes = remember(categories) {
        CategoryTreeHandler.flattenForDisplay(categories)
    }
    val depthById = remember(displayNodes) {
        displayNodes.associate { it.category.id to it.depth }
    }
    val visibleCategories = remember(displayNodes, collapsedParentIds, categories) {
        val parentOf = categories.associate { it.id to it.parentId }
        displayNodes
            .map { it.category }
            .filter { cat ->
                var parent = parentOf[cat.id] ?: 0L
                var hiddenByCollapse = false
                var hops = 0
                while (parent != 0L && hops++ <= parentOf.size) {
                    if (parent in collapsedParentIds) {
                        hiddenByCollapse = true
                        break
                    }
                    parent = parentOf[parent] ?: 0L
                }
                !hiddenByCollapse
            }
    }
    val categoriesState = remember { visibleCategories.toMutableStateList() }
    // KMK <--
    val reorderableState = rememberReorderableLazyListState(lazyListState, paddingValues) { from, to ->
        val item = categoriesState.removeAt(from.index)
        categoriesState.add(to.index, item)
        onChangeOrder(item, to.index)
    }

    LaunchedEffect(visibleCategories) {
        if (!reorderableState.isAnyItemDragging) {
            categoriesState.clear()
            categoriesState.addAll(visibleCategories)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = lazyListState,
        contentPadding = paddingValues +
            topSmallPaddingValues +
            PaddingValues(horizontal = MaterialTheme.padding.medium),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        items(
            items = categoriesState,
            key = { category -> category.key },
        ) { category ->
            val subCount = subCountByParentId[category.id] ?: 0
            val isExpanded = category.id !in collapsedParentIds
            ReorderableItem(reorderableState, category.key) {
                CategoryListItem(
                    modifier = Modifier.animateItem(),
                    category = category,
                    onRename = { onClickRename(category) },
                    onDelete = { onClickDelete(category) },
                    // KMK -->
                    onHide = { onClickHide(category) },
                    onOptions = { onClickOptions(category) },
                    onCreateSubcategory = { onClickCreateSubcategory(category) }.takeIf { category.parentId == 0L },
                    depth = depthById[category.id] ?: 0,
                    subcategoryCount = subCount,
                    expanded = isExpanded,
                    onToggleExpand = {
                        collapsedParentIds = if (isExpanded) {
                            collapsedParentIds + category.id
                        } else {
                            collapsedParentIds - category.id
                        }
                    }.takeIf { subCount > 0 },
                    // KMK <--
                )
            }
        }
    }
}

private val Category.key inline get() = "category-$id"
