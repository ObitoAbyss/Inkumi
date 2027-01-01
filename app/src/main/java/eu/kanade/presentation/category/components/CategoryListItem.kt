package eu.kanade.presentation.category.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.BidiFormatter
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
 * Material 3 Expressive category management card (Aligned Rail — Concept A):
 * - Isolated drag handle left rail (never triggers long-press-to-select)
 * - Strictly aligned center column: tappable name (Rename) + tabular count subtitle (zero pills)
 * - Vertically aligned icon-only right rail (Create Sub / Duplicate, Hide, Expand chevron)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReorderableCollectionItemScope.CategoryListItem(
    category: Category,
    onRename: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onDelete: () -> Unit,
    onHide: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleExcludeFromAll: (() -> Unit)? = null,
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
    @Suppress("UNUSED_PARAMETER") onClickTrackStatus: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onClickUpdateInterval: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") onClickReaderMode: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") readerModeFlag: Int? = null,
    isDefault: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onToggleDefault: (() -> Unit)? = null,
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

    val titleCountText = pluralStringResource(KMR.plurals.series_title_count, mangaCount, mangaCount)
    val subtitleText = if (isTopLevel && subcategoryCount > 0) {
        val subsText = stringResource(
            if (subcategoryCount == 1) KMR.strings.category_manager_sub_one else KMR.strings.category_manager_sub_many,
            subcategoryCount,
        )
        "$titleCountText · $subsText"
    } else {
        titleCountText
    }
    val hiddenAlpha = if (category.hidden) 0.55f else 1f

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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = if (showDragHandle || selected != null) 4.dp else 14.dp,
                                end = 6.dp,
                                top = 8.dp,
                                bottom = 8.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left rail: isolated drag handle (NEVER wrapped in long-press-to-select) or selection checkbox.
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
                        } else if (selected != null && onToggleSelection != null) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onToggleSelection() },
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .size(32.dp),
                            )
                        }

                        // Center body: tapping body opens Options/Details; long-press enters select mode.
                        // Tapping the name text directly opens Rename (when not in select mode).
                        Column(
                            modifier = Modifier
                                .weight(1f)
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
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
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
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .alpha(hiddenAlpha)
                                        .then(
                                            if (onToggleSelection == null) {
                                                Modifier.clickable(onClick = onRename)
                                            } else {
                                                Modifier
                                            },
                                        ),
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
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.alpha(hiddenAlpha),
                            )
                        }

                        // Right rail: vertically aligned icon-only shortcuts + expand chevron (no 3-dots menu).
                        if (selected == null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (isTopLevel) {
                                    if (onCreateSubcategory != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            onClick = onCreateSubcategory,
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.CreateNewFolder,
                                                    contentDescription = stringResource(KMR.strings.action_create_subcategory),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.size(32.dp))
                                    }
                                } else {
                                    if (onDuplicateSubcategory != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            onClick = onDuplicateSubcategory,
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.ContentCopy,
                                                    contentDescription = stringResource(KMR.strings.action_duplicate_subcategory),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.size(32.dp))
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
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
                                    modifier = Modifier.size(32.dp),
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

                                if (isTopLevel && expanded != null && onToggleExpand != null) {
                                    IconButton(
                                        onClick = onToggleExpand,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            contentDescription = stringResource(
                                                if (expanded) KMR.strings.category_set_collapse else KMR.strings.category_set_expand,
                                            ),
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
