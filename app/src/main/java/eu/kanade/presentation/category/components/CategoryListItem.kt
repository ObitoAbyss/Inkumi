package eu.kanade.presentation.category.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
import eu.kanade.presentation.category.categoryTypeLabel
import eu.kanade.tachiyomi.data.track.TrackStatus
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import me.saket.swipe.SwipeAction
import me.saket.swipe.SwipeableActionsBox
import sh.calvin.reorderable.ReorderableCollectionItemScope
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Material 3 Expressive category management card using native theme tokens only.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReorderableCollectionItemScope.CategoryListItem(
    category: Category,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onHide: () -> Unit,
    onToggleExcludeFromAll: (() -> Unit)? = null,
    onCreateSubcategory: (() -> Unit)? = null,
    onDuplicateSubcategory: (() -> Unit)? = null,
    isTopLevel: Boolean = true,
    subcategoryCount: Int = 0,
    showDragHandle: Boolean = true,
    mangaCount: Int = 0,
    expanded: Boolean? = null,
    onToggleExpand: (() -> Unit)? = null,
    selected: Boolean? = null,
    onToggleSelection: (() -> Unit)? = null,
    onClickTrackStatus: (() -> Unit)? = null,
    onClickUpdateInterval: (() -> Unit)? = null,
    onClickReaderMode: (() -> Unit)? = null,
    readerModeFlag: Int? = null,
    isDefault: Boolean = false,
    onToggleDefault: (() -> Unit)? = null,
    isDragging: Boolean = false,
    swipeEnabled: Boolean = false,
    onSwipeHide: (() -> Unit)? = null,
    onClickDetails: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val isSelected = selected == true
    val cardScale by animateFloatAsState(
        targetValue = if (isDragging) 1.02f else 1f,
        label = "CategoryCardDragScale",
    )
    val dragElevation by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 0.dp,
        label = "category_drag_elevation",
    )
    val cardShape = remember(isTopLevel) {
        RoundedCornerShape(if (isTopLevel) 16.dp else 14.dp)
    }
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        isDragging -> MaterialTheme.colorScheme.surfaceContainerHigh
        isTopLevel -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isDragging -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        !isTopLevel -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        else -> null
    }
    val branchColor = MaterialTheme.colorScheme.outlineVariant

    val swipeHideAction = if (swipeEnabled && onSwipeHide != null) {
        val unhide = category.hidden
        SwipeAction(
            icon = {
                Icon(
                    imageVector = if (unhide) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(if (unhide) KMR.strings.action_unhide else KMR.strings.action_hide),
                    tint = if (unhide) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.padding(horizontal = MaterialTheme.padding.large),
                )
            },
            background = if (unhide) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.secondaryContainer
            },
            onSwipe = onSwipeHide,
        )
    } else {
        null
    }

    val trackStatusRes = remember(category.trackStatus) {
        category.trackStatus?.let { code -> TrackStatus.entries.firstOrNull { it.int == code }?.res }
    }
    val readerModeRes = remember(readerModeFlag) {
        readerModeFlag?.let { flag ->
            ReadingMode.fromPreference(flag).takeUnless { it == ReadingMode.DEFAULT }?.stringRes
        }
    }
    val typeLabel = if (!isTopLevel) categoryTypeLabel(category.type) else null
    val hasOverrides = (!isTopLevel && category.excludeFromAll) ||
        typeLabel != null ||
        trackStatusRes != null ||
        category.updateInterval != null ||
        readerModeRes != null
    var metaExpanded by remember(category.id) { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!isTopLevel) {
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .fillMaxHeight()
                    .drawBehind {
                        val lineX = size.width * 0.45f
                        val midY = size.height * 0.5f
                        val stroke = 1.5.dp.toPx()
                        drawLine(
                            color = branchColor,
                            start = Offset(lineX, 0f),
                            end = Offset(lineX, size.height),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = branchColor,
                            start = Offset(lineX, midY),
                            end = Offset(size.width, midY),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    },
            )
        }

        SwipeableActionsBox(
            modifier = Modifier
                .weight(1f)
                .shadow(elevation = dragElevation, shape = cardShape, clip = false)
                .clip(cardShape),
            startActions = listOfNotNull(swipeHideAction),
            swipeThreshold = 96.dp,
            backgroundUntilSwipeThreshold = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = cardShape,
                color = containerColor,
                contentColor = contentColor,
                border = border,
            ) {
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    val footerStartPadding = when {
                        showDragHandle -> 40.dp
                        selected != null -> 36.dp
                        else -> 12.dp
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (onToggleSelection != null) {
                                        onToggleSelection()
                                    } else {
                                        (onClickDetails ?: onRename)()
                                    }
                                },
                                onLongClick = onLongClick?.let { callback ->
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        callback()
                                    }
                                },
                            )
                            .padding(
                                start = if (showDragHandle || selected != null) 4.dp else 12.dp,
                                end = 6.dp,
                                top = 8.dp,
                                bottom = 8.dp,
                            ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Tier 1: Full-width title row with only drag/check, parent fold/folder badge, default star, and overflow menu.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (showDragHandle) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .draggableHandle(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DragHandle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            if (selected != null && onToggleSelection != null) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { onToggleSelection() },
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(28.dp),
                                )
                            }

                            if (isTopLevel && subcategoryCount > 0) {
                                if (expanded != null && onToggleExpand != null) {
                                    IconButton(
                                        onClick = onToggleExpand,
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            contentDescription = stringResource(
                                                if (expanded) KMR.strings.category_set_collapse else KMR.strings.category_set_expand,
                                            ),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ) {
                                            Text(subcategoryCount.toString())
                                        }
                                    },
                                    modifier = Modifier.padding(start = 2.dp, end = 8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else if (isTopLevel && !showDragHandle && selected == null) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(20.dp),
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = BidiFormatter.getInstance().unicodeWrap(category.name),
                                    style = if (isTopLevel) {
                                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                                    } else {
                                        MaterialTheme.typography.bodyLarge
                                    },
                                    color = if (category.hidden) {
                                        contentColor.copy(alpha = 0.6f)
                                    } else {
                                        contentColor
                                    },
                                    textDecoration = TextDecoration.LineThrough.takeIf { category.hidden },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isDefault) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = stringResource(MR.strings.label_default),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }

                            if (selected == null) {
                                CategoryActionsOverflow(
                                    isHidden = category.hidden,
                                    isDefault = isDefault,
                                    onToggleDefault = onToggleDefault,
                                    onRename = onRename,
                                    onHide = onHide,
                                    onToggleExcludeFromAll = onToggleExcludeFromAll,
                                    onDelete = onDelete,
                                    onCreateSubcategory = onCreateSubcategory?.takeIf { isTopLevel },
                                    onDuplicateSubcategory = onDuplicateSubcategory?.takeIf { !isTopLevel },
                                    onClickTrackStatus = onClickTrackStatus,
                                    onClickUpdateInterval = onClickUpdateInterval,
                                    onClickReaderMode = onClickReaderMode,
                                )
                            }
                        }

                        // Tier 2: Unified compact metadata pill + icon-only quick actions.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = footerStartPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(percent = 50),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { if (hasOverrides) metaExpanded = !metaExpanded },
                                enabled = hasOverrides,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (!hasOverrides) {
                                        Text(
                                            text = pluralStringResource(KMR.plurals.series_title_count, mangaCount, mangaCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                        )
                                    } else {
                                        if (mangaCount > 0) {
                                            Text(
                                                text = mangaCount.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        }
                                        if (typeLabel != null) {
                                            Text(
                                                text = typeLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                maxLines = 1,
                                            )
                                        }
                                        if (!isTopLevel && category.excludeFromAll) {
                                            Icon(
                                                imageVector = Icons.Outlined.FilterAltOff,
                                                contentDescription = stringResource(KMR.strings.category_manager_excluded_badge),
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                        if (trackStatusRes != null) {
                                            Icon(
                                                imageVector = Icons.Outlined.Bookmark,
                                                contentDescription = stringResource(trackStatusRes),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                        category.updateInterval?.let { days ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Schedule,
                                                    contentDescription = pluralStringResource(KMR.plurals.category_update_interval_days, days, days),
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Text(
                                                    text = "${days}d",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        if (readerModeRes != null) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                                                contentDescription = stringResource(readerModeRes),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                        Icon(
                                            imageVector = if (metaExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }

                            if (selected == null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (isTopLevel && onCreateSubcategory != null) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            onClick = onCreateSubcategory,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.CreateNewFolder,
                                                    contentDescription = stringResource(KMR.strings.action_create_subcategory),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    } else if (!isTopLevel && onDuplicateSubcategory != null) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            onClick = onDuplicateSubcategory,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ContentCopy,
                                                    contentDescription = stringResource(KMR.strings.action_duplicate_subcategory),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (category.hidden) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        contentColor = if (category.hidden) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        onClick = onHide,
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (category.hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = stringResource(
                                                    if (category.hidden) KMR.strings.action_unhide else KMR.strings.action_hide,
                                                ),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = hasOverrides && metaExpanded) {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = footerStartPadding, top = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (!isTopLevel && category.excludeFromAll) {
                                    CategoryMetaChip(
                                        label = stringResource(KMR.strings.category_manager_excluded_badge),
                                        icon = Icons.Outlined.FilterAltOff,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = onToggleExcludeFromAll,
                                    )
                                }
                                if (typeLabel != null) {
                                    CategoryMetaChip(
                                        label = typeLabel,
                                        icon = null,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                }
                                if (trackStatusRes != null) {
                                    CategoryMetaChip(
                                        label = stringResource(trackStatusRes),
                                        icon = Icons.Outlined.Bookmark,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = onClickTrackStatus,
                                    )
                                }
                                category.updateInterval?.let { days ->
                                    CategoryMetaChip(
                                        label = pluralStringResource(KMR.plurals.category_update_interval_days, days, days),
                                        icon = Icons.Outlined.Schedule,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = onClickUpdateInterval,
                                    )
                                }
                                if (readerModeRes != null) {
                                    CategoryMetaChip(
                                        label = stringResource(readerModeRes),
                                        icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = onClickReaderMode,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryMetaChip(
    label: String,
    icon: ImageVector?,
    containerColor: Color,
    contentColor: Color,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (onClick != null) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor,
            contentColor = contentColor,
            onClick = onClick,
            content = content,
        )
    } else {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = containerColor,
            contentColor = contentColor,
            content = content,
        )
    }
}

@Composable
private fun CategoryActionsOverflow(
    isHidden: Boolean,
    isDefault: Boolean,
    onToggleDefault: (() -> Unit)?,
    onRename: () -> Unit,
    onHide: () -> Unit,
    onToggleExcludeFromAll: (() -> Unit)?,
    onDelete: () -> Unit,
    onCreateSubcategory: (() -> Unit)?,
    onDuplicateSubcategory: (() -> Unit)? = null,
    onClickTrackStatus: (() -> Unit)? = null,
    onClickUpdateInterval: (() -> Unit)? = null,
    onClickReaderMode: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    IconButton(
        onClick = { expanded = true },
        modifier = Modifier.size(30.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.MoreVert,
            contentDescription = stringResource(MR.strings.action_menu_overflow_description),
            modifier = Modifier.size(20.dp),
        )
    }

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(MR.strings.action_rename_category)) },
            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
            onClick = {
                expanded = false
                onRename()
            },
        )
        if (onToggleDefault != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.category_manager_default_toggle)) },
                leadingIcon = {
                    Icon(
                        imageVector = if (isDefault) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = null,
                    )
                },
                onClick = {
                    expanded = false
                    onToggleDefault()
                },
            )
        }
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
        if (onDuplicateSubcategory != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.action_duplicate_subcategory)) },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                onClick = {
                    expanded = false
                    onDuplicateSubcategory()
                },
            )
        }
        if (onClickTrackStatus != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.category_track_status)) },
                leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                onClick = {
                    expanded = false
                    onClickTrackStatus()
                },
            )
        }
        if (onClickUpdateInterval != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.category_update_interval)) },
                leadingIcon = { Icon(Icons.Outlined.Schedule, contentDescription = null) },
                onClick = {
                    expanded = false
                    onClickUpdateInterval()
                },
            )
        }
        if (onClickReaderMode != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.category_reader_mode)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ChromeReaderMode, contentDescription = null) },
                onClick = {
                    expanded = false
                    onClickReaderMode()
                },
            )
        }
        DropdownMenuItem(
            text = {
                Text(stringResource(if (isHidden) KMR.strings.action_unhide else KMR.strings.action_hide))
            },
            leadingIcon = {
                Icon(
                    imageVector = if (isHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                )
            },
            onClick = {
                expanded = false
                onHide()
            },
        )
        if (onToggleExcludeFromAll != null) {
            DropdownMenuItem(
                text = { Text(stringResource(KMR.strings.category_exclude_from_all)) },
                leadingIcon = { Icon(Icons.Outlined.Checklist, contentDescription = null) },
                onClick = {
                    expanded = false
                    onToggleExcludeFromAll()
                },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(MR.strings.action_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            onClick = {
                expanded = false
                onDelete()
            },
        )
    }
}
