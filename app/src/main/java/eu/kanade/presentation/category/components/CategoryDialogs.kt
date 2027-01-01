package eu.kanade.presentation.category.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.icerock.moko.resources.StringResource
import eu.kanade.core.preference.asToggleableState
import eu.kanade.presentation.category.CategoryTypeBadge
import eu.kanade.presentation.category.sortedByHierarchy
import eu.kanade.presentation.category.visualName
import eu.kanade.tachiyomi.ui.category.CategoryManagerSort
import eu.kanade.tachiyomi.ui.category.categorySortOrderOf
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategorySortOrder
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Composable
fun CategoryCreateDialog(
    // KMK --> type-aware subcategory creation passes [onCreateWithSubcategoryType] instead.
    onDismissRequest: () -> Unit,
    onCreate: (String) -> Unit = {},
    categories: ImmutableList<String>,
    // SY -->
    title: String = stringResource(MR.strings.action_add_category),
    extraMessage: String? = null,
    alreadyExistsError: StringResource = MR.strings.error_category_exists,
    // SY <--
    // KMK --> When true, the dialog also picks a subcategory role (Author / Artist /
    // Illustrator / Designer / None) and hands it to the branch below instead of [onCreate].
    subcategoryType: Boolean = false,
    onCreateWithSubcategoryType: ((String, Int?) -> Unit)? = null,
    maxLength: Int? = null,
    // KMK <--
) {
    var name by remember { mutableStateOf("") }
    // KMK --> Role of the created subcategory; defaults to unclassified whenever the picker
    // is active, matching the "no evidence, no role" behaviour of the dedicated dialog.
    var subcategoryTypeValue by remember { mutableStateOf<Int?>(null) }
    // KMK <--

    val focusRequester = remember { FocusRequester() }
    val trimmed = name.trim()
    val tooLong = maxLength != null && trimmed.length > maxLength
    val nameAlreadyExists = remember(trimmed, categories) {
        trimmed.isNotEmpty() && categories.any { it.equals(trimmed, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && !tooLong && !nameAlreadyExists,
                onClick = {
                    // KMK --> Role-carrying branch when the caller asked for a picker.
                    val createWithType = onCreateWithSubcategoryType
                    if (subcategoryType && createWithType != null) {
                        createWithType(trimmed, subcategoryTypeValue)
                    } else {
                        onCreate(trimmed)
                    }
                    // KMK <--
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            // SY -->
            Text(text = title)
            // SY <--
        },
        text = {
            // SY -->
            // KMK --> Scrollable: with the subcategory role picker the form outgrows a
            // fixed-height AlertDialog.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                // KMK <--
                extraMessage?.let { Text(it) }
                // SY <--

                OutlinedTextField(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(text = stringResource(MR.strings.name))
                    },
                    supportingText = {
                        val message = when {
                            tooLong -> stringResource(KMR.strings.category_manager_name_too_long, maxLength)
                            trimmed.isNotEmpty() && nameAlreadyExists -> stringResource(alreadyExistsError)
                            else -> stringResource(MR.strings.information_required_plain)
                        }
                        if (maxLength != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(text = message, modifier = Modifier.weight(1f))
                                Text(
                                    text = stringResource(KMR.strings.category_manager_name_counter, trimmed.length, maxLength),
                                    modifier = Modifier.padding(start = MaterialTheme.padding.small),
                                )
                            }
                        } else {
                            Text(text = message)
                        }
                    },
                    isError = (trimmed.isNotEmpty() && nameAlreadyExists) || tooLong,
                    singleLine = true,
                )
                // KMK --> Role choice only for subcategory creation; a top-level category keeps
                // the plain form.
                if (subcategoryType && onCreateWithSubcategoryType != null) {
                    SubcategoryTypePicker(type = subcategoryTypeValue, onType = { subcategoryTypeValue = it })
                }
                // KMK <--
                // SY -->
            }
            // SY <--
        },
    )

    LaunchedEffect(focusRequester) {
        // TODO: https://issuetracker.google.com/issues/204502668
        delay(0.1.seconds)
        focusRequester.requestFocus()
    }
}

@Composable
fun CategoryRenameDialog(
    onDismissRequest: () -> Unit,
    onRename: (String) -> Unit,
    categories: ImmutableList<String>,
    category: String,
    maxLength: Int? = null,
) {
    var name by remember { mutableStateOf(category) }

    val focusRequester = remember { FocusRequester() }
    val trimmed = name.trim()
    val originalTrimmed = category.trim()
    val valueHasChanged = trimmed != originalTrimmed
    val tooLong = maxLength != null && trimmed.length > maxLength
    val nameAlreadyExists = remember(trimmed, originalTrimmed, categories) {
        trimmed.isNotEmpty() &&
            !trimmed.equals(originalTrimmed, ignoreCase = true) &&
            categories.any { it.equals(trimmed, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && valueHasChanged && !tooLong && !nameAlreadyExists,
                onClick = {
                    onRename(trimmed)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(text = stringResource(MR.strings.action_rename_category))
        },
        text = {
            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                value = name,
                onValueChange = { name = it },
                label = { Text(text = stringResource(MR.strings.name)) },
                supportingText = {
                    val message = when {
                        tooLong -> stringResource(KMR.strings.category_manager_name_too_long, maxLength)
                        trimmed.isNotEmpty() && valueHasChanged && nameAlreadyExists -> stringResource(MR.strings.error_category_exists)
                        else -> stringResource(MR.strings.information_required_plain)
                    }
                    if (maxLength != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = message, modifier = Modifier.weight(1f))
                            Text(
                                text = stringResource(KMR.strings.category_manager_name_counter, trimmed.length, maxLength),
                                modifier = Modifier.padding(start = MaterialTheme.padding.small),
                            )
                        }
                    } else {
                        Text(text = message)
                    }
                },
                isError = (trimmed.isNotEmpty() && valueHasChanged && nameAlreadyExists) || tooLong,
                singleLine = true,
            )
        },
    )

    LaunchedEffect(focusRequester) {
        // TODO: https://issuetracker.google.com/issues/204502668
        delay(0.1.seconds)
        focusRequester.requestFocus()
    }
}

@Composable
fun CategoryDeleteDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    // SY -->
    category: String = "",
    title: String = stringResource(MR.strings.delete_category),
    text: String = stringResource(MR.strings.delete_category_confirmation, category),
    // SY <--
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = {
                onDelete()
                onDismissRequest()
            }) {
                Text(text = stringResource(MR.strings.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            // SY -->
            Text(text = title)
            // SY <--
        },
        text = {
            // SY -->
            Text(text = text)
            // SY <--
        },
    )
}

@Composable
fun ChangeCategoryDialog(
    initialSelection: ImmutableList<CheckboxState<Category>>,
    onDismissRequest: () -> Unit,
    onEditCategories: () -> Unit,
    onConfirm: (List<Long>, List<Long>) -> Unit,
) {
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.56f).dp
    if (initialSelection.isEmpty()) {
        FloatingCategorySheet(
            onDismissRequest = onDismissRequest,
            maxHeight = maxSheetHeight,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(MR.strings.action_move_category),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(MR.strings.information_empty_category_dialog),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onDismissRequest,
                            modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Text(text = stringResource(MR.strings.action_cancel))
                        }
                        Button(
                            onClick = {
                                onDismissRequest()
                                onEditCategories()
                            },
                            modifier = Modifier.height(32.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        ) {
                            Text(text = stringResource(MR.strings.action_edit_categories))
                        }
                    }
                }
            }
        }
        return
    }
    var selection by remember { mutableStateOf(initialSelection) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(CategoryManagerSort.MANUAL) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var collapsedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val sortLabels = remember {
        mapOf(
            CategoryManagerSort.MANUAL to KMR.strings.category_manager_sort_manual,
            CategoryManagerSort.AZ to KMR.strings.category_manager_sort_az,
            CategoryManagerSort.ZA to KMR.strings.category_manager_sort_za,
            CategoryManagerSort.DATE_ADDED_NEWEST to KMR.strings.category_manager_sort_date_added_newest,
            CategoryManagerSort.DATE_ADDED_OLDEST to KMR.strings.category_manager_sort_date_added_oldest,
            CategoryManagerSort.DATE_MODIFIED_NEWEST to KMR.strings.category_manager_sort_date_modified_newest,
            CategoryManagerSort.DATE_MODIFIED_OLDEST to KMR.strings.category_manager_sort_date_modified_oldest,
        )
    }

    val parentIdById = remember(selection) {
        selection.associate { it.value.id to it.value.parentId }
    }
    val autoIncludedParentIds = remember(selection) {
        computeAutoIncludedParentIds(selection)
    }
    val effectiveIncludedCount = remember(selection, parentIdById) {
        selection
            .filter { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }
            .flatMapTo(mutableSetOf()) { it.value.id.withAncestorChain(parentIdById) }
            .size
    }
    val mixedCount = remember(selection) {
        selection.count { it is CheckboxState.TriState.Exclude }
    }
    val rows = remember(selection, sortMode, searchQuery, collapsedIds) {
        buildSetCategoryRows(
            selection = selection,
            sortOrder = categorySortOrderOf(sortMode),
            query = searchQuery.trim(),
            collapsedIds = collapsedIds,
        )
    }
    val parentIdsWithSubs = remember(selection) {
        val ids = selection.mapTo(mutableSetOf()) { it.value.id }
        selection
            .map { it.value }
            .filter { it.parentId != 0L && it.parentId in ids }
            .mapTo(mutableSetOf()) { it.parentId }
    }
    val hasHierarchy = parentIdsWithSubs.isNotEmpty()
    val anyParentExpanded = hasHierarchy && parentIdsWithSubs.any { it !in collapsedIds }

    val subtitle = when {
        effectiveIncludedCount > 0 && mixedCount > 0 ->
            stringResource(KMR.strings.set_categories_selected_mixed, effectiveIncludedCount, mixedCount)
        effectiveIncludedCount > 0 ->
            stringResource(KMR.strings.category_manager_selected_count, effectiveIncludedCount)
        mixedCount > 0 ->
            stringResource(KMR.strings.set_categories_mixed_count, mixedCount)
        else ->
            stringResource(KMR.strings.set_categories_uncategorized)
    }

    FloatingCategorySheet(
        onDismissRequest = onDismissRequest,
        maxHeight = maxSheetHeight,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact header: title + inline count + 32.dp search toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(MR.strings.action_move_category),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    IconButton(
                        onClick = {
                            if (searchExpanded) {
                                searchExpanded = false
                                searchQuery = ""
                            } else {
                                searchExpanded = true
                            }
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = stringResource(
                                if (searchExpanded) MR.strings.action_close else KMR.strings.category_manager_search,
                            ),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchExpanded) {
                CategorySearchField(
                    query = searchQuery,
                    onQuery = { searchQuery = it },
                    placeholder = KMR.strings.category_manager_search,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            // Compact utility strip: 28.dp sort chip + smart collapse/expand toggle chip
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        FilterChip(
                            selected = sortMode != CategoryManagerSort.MANUAL,
                            onClick = { sortMenuOpen = true },
                            modifier = Modifier.height(28.dp),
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
                                    text = activeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                        DropdownMenu(
                            expanded = sortMenuOpen,
                            onDismissRequest = { sortMenuOpen = false },
                        ) {
                            SET_CATEGORY_SORT_MODES.forEach { mode ->
                                val labelRes = sortLabels[mode] ?: return@forEach
                                val isActive = mode == sortMode
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(labelRes),
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isActive) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                    },
                                    trailingIcon = if (isActive) {
                                        {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        sortMenuOpen = false
                                        sortMode = mode
                                    },
                                )
                            }
                        }
                    }
                    if (hasHierarchy) {
                        Spacer(modifier = Modifier.width(8.dp))
                        FilterChip(
                            selected = false,
                            onClick = {
                                collapsedIds = if (anyParentExpanded) {
                                    parentIdsWithSubs
                                } else {
                                    emptySet()
                                }
                            },
                            modifier = Modifier.height(28.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = if (anyParentExpanded) {
                                        Icons.Outlined.UnfoldLess
                                    } else {
                                        Icons.Outlined.UnfoldMore
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(
                                        if (anyParentExpanded) {
                                            KMR.strings.category_manager_collapse_all
                                        } else {
                                            KMR.strings.category_manager_expand_all
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }

            val currentSelection by rememberUpdatedState(selection)
            val handleToggle: (Long) -> Unit = remember {
                { categoryId ->
                    val list = currentSelection
                    val index = list.indexOfFirst { it.value.id == categoryId }
                    if (index != -1) {
                        val mutableList = list.toMutableList()
                        mutableList[index] = list[index].next()
                        selection = mutableList.toList().toImmutableList()
                    }
                }
            }
            val handleToggleExpand: (Long) -> Unit = remember {
                { categoryId ->
                    collapsedIds = if (categoryId in collapsedIds) {
                        collapsedIds - categoryId
                    } else {
                        collapsedIds + categoryId
                    }
                }
            }

            val trimmedQuery = searchQuery.trim()
            if (rows.isEmpty() && trimmedQuery.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp, horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(KMR.strings.category_manager_no_search_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(
                        items = rows,
                        key = { it.state.value.id },
                    ) { row ->
                        SelectableCategoryCard(
                            row = row,
                            isAutoIncluded = row.state.value.id in autoIncludedParentIds,
                            onToggle = handleToggle,
                            onToggleExpand = handleToggleExpand,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(durationMillis = 120),
                                placementSpec = tween(durationMillis = 160),
                                fadeOutSpec = tween(durationMillis = 100),
                            ),
                        )
                    }
                }
            }

            // Compact sticky footer
            HorizontalDivider()
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            onDismissRequest()
                            onEditCategories()
                        },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(MR.strings.action_edit),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(MR.strings.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                    Button(
                        onClick = {
                            onDismissRequest()
                            val included = selection
                                .filter { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }
                                .flatMap { it.value.id.withAncestorChain(parentIdById) }
                                .toSet()
                            val excluded = (
                                selection
                                    .filter { it is CheckboxState.State.None || it is CheckboxState.TriState.None }
                                    .mapTo(mutableSetOf()) { it.value.id }
                                ) - included
                            onConfirm(included.toList(), excluded.toList())
                        },
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = if (effectiveIncludedCount > 0) {
                                stringResource(KMR.strings.set_categories_ok_count, effectiveIncludedCount)
                            } else {
                                stringResource(MR.strings.action_ok)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingCategorySheet(
    onDismissRequest: () -> Unit,
    maxHeight: Dp,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val offsetY = remember { Animatable(0f) }
    val dismissThresholdPx = remember(density) { with(density) { 110.dp.toPx() } }
    val dismissTargetPx = remember(density, maxHeight) {
        with(density) { maxHeight.toPx() } + dismissThresholdPx
    }
    val dragState = rememberDraggableState { delta ->
        scope.launch {
            offsetY.snapTo((offsetY.value + delta).coerceAtLeast(0f))
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 16.dp)
                    .heightIn(max = maxHeight)
                    .graphicsLayer { translationY = offsetY.value },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 3.dp,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .draggable(
                                state = dragState,
                                orientation = Orientation.Vertical,
                                onDragStopped = { velocity ->
                                    if (offsetY.value >= dismissThresholdPx || velocity >= 900f) {
                                        scope.launch {
                                            offsetY.animateTo(
                                                targetValue = dismissTargetPx,
                                                animationSpec = tween(durationMillis = 180),
                                            )
                                            onDismissRequest()
                                        }
                                    } else {
                                        scope.launch {
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            )
                                        }
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.size(width = 32.dp, height = 3.5.dp),
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        ) {}
                    }
                    content()
                }
            }
        }
    }
}

@Composable
private fun SelectableCategoryCard(
    row: SetCategoryRow,
    isAutoIncluded: Boolean,
    onToggle: (Long) -> Unit,
    onToggleExpand: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val checkbox = row.state
    val categoryId = checkbox.value.id
    val isIncluded = checkbox is CheckboxState.State.Checked || checkbox is CheckboxState.TriState.Include
    val isMixed = checkbox is CheckboxState.TriState.Exclude
    val cardShape = remember(row.isTopLevel) {
        RoundedCornerShape(if (row.isTopLevel) 10.dp else 9.dp)
    }
    val containerColor = when {
        isIncluded -> MaterialTheme.colorScheme.secondaryContainer
        isMixed -> MaterialTheme.colorScheme.tertiaryContainer
        row.isTopLevel -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = when {
        isIncluded -> MaterialTheme.colorScheme.onSecondaryContainer
        isMixed -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        isIncluded -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        isMixed -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
        !row.isTopLevel -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        else -> BorderStroke(1.dp, Color.Transparent)
    }
    val branchColor = MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!row.isTopLevel) {
                    Modifier.drawBehind {
                        val gutterWidth = 18.dp.toPx()
                        val lineX = gutterWidth * 0.45f
                        val midY = size.height * 0.5f
                        val stroke = 1.5.dp.toPx()
                        drawLine(
                            color = branchColor,
                            start = Offset(lineX, 0f),
                            end = Offset(lineX, if (row.isLastSub) midY else size.height),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = branchColor,
                            start = Offset(lineX, midY),
                            end = Offset(gutterWidth, midY),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .padding(start = if (row.isTopLevel) 0.dp else 18.dp),
            shape = cardShape,
            color = containerColor,
            contentColor = contentColor,
            border = border,
        ) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (row.isTopLevel) 34.dp else 30.dp)
                        .clickable { onToggle(categoryId) }
                        .padding(
                            horizontal = 6.dp,
                            vertical = if (row.isTopLevel) 5.dp else 4.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (checkbox) {
                        is CheckboxState.TriState -> {
                            TriStateCheckbox(
                                state = checkbox.asToggleableState(),
                                onClick = { onToggle(categoryId) },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        is CheckboxState.State -> {
                            Checkbox(
                                checked = checkbox.isChecked,
                                onCheckedChange = { onToggle(categoryId) },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = checkbox.value.visualName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (row.isTopLevel) FontWeight.Medium else FontWeight.Normal,
                        ),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp),
                    )

                    if (checkbox.value.parentId != 0L) {
                        CategoryTypeBadge(type = checkbox.value.type)
                    }

                    if (isMixed) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                            modifier = Modifier.padding(start = 5.dp),
                        ) {
                            Text(
                                text = stringResource(KMR.strings.set_categories_mixed_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }

                    if (isAutoIncluded) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(start = 5.dp),
                        ) {
                            Text(
                                text = stringResource(KMR.strings.set_categories_auto_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }

                    if (row.isTopLevel && row.subCount > 0) {
                        val subCountDescription = pluralStringResource(
                            KMR.plurals.set_categories_subcategory_count,
                            row.subCount,
                            row.subCount,
                        )
                        Surface(
                            shape = RoundedCornerShape(percent = 50),
                            color = if (isIncluded) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .padding(start = 5.dp)
                                .semantics { contentDescription = subCountDescription },
                        ) {
                            Text(
                                text = row.subCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isIncluded) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                        IconButton(
                            onClick = { onToggleExpand(categoryId) },
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(28.dp),
                        ) {
                            Icon(
                                imageVector = if (row.collapsed) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                contentDescription = stringResource(
                                    if (row.collapsed) KMR.strings.category_set_expand else KMR.strings.category_set_collapse,
                                ),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// KMK -->
/** Modes the Set Categories dialog can offer: all of [CategoryManagerSort] except the two
 * count-based ones, because a bare selection list has no counts to rank the rows by. */
private val SET_CATEGORY_SORT_MODES = listOf(
    CategoryManagerSort.MANUAL,
    CategoryManagerSort.AZ,
    CategoryManagerSort.ZA,
    CategoryManagerSort.DATE_ADDED_NEWEST,
    CategoryManagerSort.DATE_ADDED_OLDEST,
    CategoryManagerSort.DATE_MODIFIED_NEWEST,
    CategoryManagerSort.DATE_MODIFIED_OLDEST,
)

// KMK --> The full set, for callers that also have per-category counts (Edit Categories).
internal val ALL_CATEGORY_SORT_MODES = listOf(
    CategoryManagerSort.MANUAL,
    CategoryManagerSort.AZ,
    CategoryManagerSort.ZA,
    CategoryManagerSort.MOST_ITEMS,
    CategoryManagerSort.LEAST_ITEMS,
    CategoryManagerSort.DATE_ADDED_NEWEST,
    CategoryManagerSort.DATE_ADDED_OLDEST,
    CategoryManagerSort.DATE_MODIFIED_NEWEST,
    CategoryManagerSort.DATE_MODIFIED_OLDEST,
)
// KMK <--

/** One rendered row of the Set Categories dialog: either a top-level category (optionally
 * carrying its subcategories) or a subcategory row. */
internal data class SetCategoryRow(
    val state: CheckboxState<Category>,
    val isTopLevel: Boolean,
    val subCount: Int = 0,
    val collapsed: Boolean = false,
    val isLastSub: Boolean = false,
)

/**
 * Returns unchecked (or [CheckboxState.TriState.None]) parent category ids that will be
 * auto-included via [withAncestorChain] because at least one of their descendants is
 * checked or included.
 */
internal fun computeAutoIncludedParentIds(selection: List<CheckboxState<Category>>): Set<Long> {
    if (selection.isEmpty()) return emptySet()
    val parentIdById = selection.associate { it.value.id to it.value.parentId }
    val allIncluded = selection
        .filter { it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include }
        .flatMapTo(mutableSetOf()) { it.value.id.withAncestorChain(parentIdById) }
    val uncheckedIds = selection
        .filter { it is CheckboxState.State.None || it is CheckboxState.TriState.None }
        .mapTo(mutableSetOf()) { it.value.id }
    return allIncluded.intersect(uncheckedIds)
}

/**
 * Flattens [selection] into dialog rows: every root followed by its subcategories, both
 * ordered by [sortOrder] (via [sortedByHierarchy]). A collapsed root hides its subs until
 * expanded (or until a search is active, which ignores the collapse state like Edit
 * Categories does). Subcategories whose root disappeared from the selection are appended
 * at the end so they stay reachable.
 */
internal fun buildSetCategoryRows(
    selection: List<CheckboxState<Category>>,
    sortOrder: CategorySortOrder,
    query: String,
    collapsedIds: Set<Long>,
): List<SetCategoryRow> {
    if (selection.isEmpty()) return emptyList()
    val ordered = selection.map { it.value }.sortedByHierarchy(sortOrder)
    val byId = selection.associateBy { it.value.id }
    val ids = ordered.mapTo(mutableSetOf()) { it.id }
    val subsByParent = mutableMapOf<Long, MutableList<Category>>()
    val orphans = mutableListOf<Category>()
    ordered.filter { it.parentId != 0L }.forEach { sub ->
        if (sub.parentId in ids) {
            subsByParent.getOrPut(sub.parentId) { mutableListOf() }.add(sub)
        } else {
            orphans.add(sub)
        }
    }
    return buildList {
        ordered.filter { it.parentId == 0L }.forEach { parent ->
            val subs = subsByParent[parent.id].orEmpty()
            if (query.isEmpty()) {
                val collapsed = parent.id in collapsedIds && subs.isNotEmpty()
                add(SetCategoryRow(byId.getValue(parent.id), isTopLevel = true, subCount = subs.size, collapsed = collapsed))
                if (!collapsed) {
                    subs.forEachIndexed { index, sub ->
                        add(
                            SetCategoryRow(
                                state = byId.getValue(sub.id),
                                isTopLevel = false,
                                isLastSub = index == subs.lastIndex,
                            ),
                        )
                    }
                }
            } else {
                // A root name match keeps the whole subtree visible for context; otherwise
                // only the subcategories that matched, under their parent header.
                val parentMatches = parent.name.contains(query, ignoreCase = true)
                val matching = subs.filter { it.name.contains(query, ignoreCase = true) }
                if (parentMatches || matching.isNotEmpty()) {
                    add(SetCategoryRow(byId.getValue(parent.id), isTopLevel = true, subCount = subs.size))
                    val visibleSubs = if (parentMatches) subs else matching
                    visibleSubs.forEachIndexed { index, sub ->
                        add(
                            SetCategoryRow(
                                state = byId.getValue(sub.id),
                                isTopLevel = false,
                                isLastSub = index == visibleSubs.lastIndex,
                            ),
                        )
                    }
                }
            }
        }
        orphans.forEach { sub ->
            if (query.isEmpty() || sub.name.contains(query, ignoreCase = true)) {
                add(SetCategoryRow(byId.getValue(sub.id), isTopLevel = false))
            }
        }
    }
}
// KMK <--

/**
 * The sort dropdown shared by the Edit Categories screen and the Set Categories dialog.
 * [modes] selects the entries it offers; the count-based modes are only meaningful where
 * per-category counts exist.
 */
@Composable
internal fun CategorySortModeDropdown(
    sortMode: Int,
    onSortMode: (Int) -> Unit,
    modes: List<Int>,
    // KMK --> The manager sorts subcategories (and theirs); the Set Categories dialog sorts
    // whole categories, so the prompt wording is the caller's choice.
    sortTitle: StringResource = KMR.strings.category_manager_sort,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val labels = remember {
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
    Box(modifier = modifier) {
        TextButton(onClick = { menuOpen = true }) {
            Text("${stringResource(sortTitle)}: ${stringResource(labels[sortMode] ?: KMR.strings.category_manager_sort_manual)}")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            modes.forEach { mode ->
                labels[mode]?.let { labelRes ->
                    DropdownMenuItem(
                        text = { Text(stringResource(labelRes)) },
                        onClick = {
                            menuOpen = false
                            onSortMode(mode)
                        },
                    )
                }
            }
        }
    }
}
// KMK <--

/**
 * Returns [id] together with every ancestor category id up to the root, so marking a
 * subcategory always marks its parents as well.
 */
internal fun Long.withAncestorChain(parentIdById: Map<Long, Long>): Set<Long> {
    val chain = mutableSetOf(this)
    var cursor = parentIdById[this] ?: 0L
    while (cursor != 0L && chain.add(cursor)) {
        cursor = parentIdById[cursor] ?: 0L
    }
    return chain
}

internal fun Long.withAncestorChain(categories: List<Category>): Set<Long> =
    withAncestorChain(categories.associate { it.id to it.parentId })
