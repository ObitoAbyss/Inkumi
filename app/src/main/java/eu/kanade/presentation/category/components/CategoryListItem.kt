package eu.kanade.presentation.category.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.TrackStatus
import sh.calvin.reorderable.ReorderableCollectionItemScope
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
private val INLINE_ACTIONS_BREAKPOINT = 420.dp
// KMK <--

@Composable
fun ReorderableCollectionItemScope.CategoryListItem(
    category: Category,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    // KMK -->
    onHide: () -> Unit,
    onOptions: () -> Unit,
    onCreateSubcategory: (() -> Unit)? = null,
    depth: Int = 0,
    subcategoryCount: Int = 0,
    expanded: Boolean = true,
    onToggleExpand: (() -> Unit)? = null,
    // KMK <--
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.padding(start = (depth * 20).dp),
    ) {
        BoxWithConstraints {
            // KMK --> Collapse secondary actions into an overflow menu on phone widths so the
            // category name remains readable instead of being squeezed by 4+ icon buttons.
            val useOverflow = maxWidth < INLINE_ACTIONS_BREAKPOINT
            // KMK <--

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRename)
                    .padding(vertical = MaterialTheme.padding.small)
                    .padding(
                        start = MaterialTheme.padding.small,
                        end = MaterialTheme.padding.small,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DragHandle,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(MaterialTheme.padding.small)
                        .draggableHandle(),
                )
                // KMK -->
                if (onToggleExpand != null && subcategoryCount > 0) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                        )
                    }
                } else if (depth > 0) {
                    Icon(
                        imageVector = Icons.Outlined.SubdirectoryArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .size(16.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = category.name,
                            color = LocalContentColor.current.let {
                                if (category.hidden) it.copy(alpha = 0.6f) else it
                            },
                            textDecoration = TextDecoration.LineThrough.takeIf { category.hidden },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (subcategoryCount > 0) {
                            Badge {
                                Text(text = subcategoryCount.toString())
                            }
                        }
                    }
                    val statusLabel = category.trackStatus?.let { statusInt ->
                        TrackStatus.entries.firstOrNull { it.int == statusInt }?.let {
                            stringResource(KMR.strings.category_badge_smart, stringResource(it.res))
                        }
                    }
                    val intervalLabel = category.updateInterval?.let {
                        stringResource(KMR.strings.category_badge_interval, it)
                    }
                    val metaParts = listOfNotNull(statusLabel, intervalLabel)
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (useOverflow) {
                    CategoryActionsOverflow(
                        hidden = category.hidden,
                        onRename = onRename,
                        onOptions = onOptions,
                        onCreateSubcategory = onCreateSubcategory,
                        onHide = onHide,
                        onDelete = onDelete,
                    )
                } else {
                    if (onCreateSubcategory != null) {
                        IconButton(onClick = onCreateSubcategory) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = stringResource(KMR.strings.action_create_subcategory),
                            )
                        }
                    }
                    IconButton(onClick = onOptions) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(KMR.strings.category_settings),
                        )
                    }
                    IconButton(onClick = onRename) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(MR.strings.action_rename_category),
                        )
                    }
                    IconButton(onClick = onHide) {
                        Icon(
                            imageVector = if (category.hidden) {
                                Icons.Outlined.Visibility
                            } else {
                                Icons.Outlined.VisibilityOff
                            },
                            contentDescription = stringResource(KMR.strings.action_hide),
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(MR.strings.action_delete),
                        )
                    }
                }
                // KMK <--
            }
        }
    }
}

// KMK -->
@Composable
private fun CategoryActionsOverflow(
    hidden: Boolean,
    onRename: () -> Unit,
    onOptions: () -> Unit,
    onCreateSubcategory: (() -> Unit)?,
    onHide: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    IconButton(onClick = { expanded = true }) {
        Icon(
            imageVector = Icons.Outlined.MoreVert,
            contentDescription = stringResource(MR.strings.action_menu_overflow_description),
        )
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
    ) {
        if (onCreateSubcategory != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.action_create_subcategory)) },
                leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null) },
                onClick = {
                    expanded = false
                    onCreateSubcategory()
                },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(KMR.strings.category_settings)) },
            leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
            onClick = {
                expanded = false
                onOptions()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(MR.strings.action_rename_category)) },
            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            onClick = {
                expanded = false
                onRename()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(KMR.strings.action_hide)) },
            leadingIcon = {
                Icon(
                    imageVector = if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                )
            },
            onClick = {
                expanded = false
                onHide()
            },
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(MR.strings.action_delete)) },
            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
            onClick = {
                expanded = false
                onDelete()
            },
        )
    }
}
// KMK <--
