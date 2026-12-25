package tachiyomi.presentation.core.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.pow

/**
 * Reusable global pull-to-switch container with a two-phase ChatGPT-style elastic animation:
 *
 * 1. **Phase 1 (`0% -> 35%` pull):** the content sheet stretches and translates elastically to
 *    open a gap behind it.
 * 2. **Phase 2 (`35% -> 100%` pull):** the [PullArrowPill] emerges from **behind** the content
 *    sheet and grows from small to big. Because the pill sits underneath the content layer in the
 *    `Box` z-order, it never overlaps on top of the content.
 */
@Composable
fun PullToSwitchContainer(
    previousLabel: String?,
    nextLabel: String?,
    releasePreviousLabel: String?,
    releaseNextLabel: String?,
    onTriggerPrevious: () -> Unit,
    onTriggerNext: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentBackgroundColor: Color = MaterialTheme.colorScheme.background,
    topRevealPadding: Dp = 16.dp,
    bottomRevealPadding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val thresholdPx = with(density) { 104.dp.toPx() }
    val maxPullPx = thresholdPx * 1.35f
    val pillClearanceDp = maxOf(topRevealPadding, bottomRevealPadding) + 60.dp
    val maxRevealShiftPx = with(density) { maxOf(104.dp, pillClearanceDp).toPx() }

    // Positive = pulling down at top (previous item); Negative = pulling up at bottom (next item).
    var targetPullPx by remember { mutableFloatStateOf(0f) }
    var reachedThreshold by remember { mutableStateOf(false) }

    val animatedPullPx by animateFloatAsState(
        targetValue = targetPullPx,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "PullToSwitchOffset",
    )

    val rawProgress = (abs(animatedPullPx) / thresholdPx).coerceIn(0f, 1f)
    val isTopPull = animatedPullPx > 2f
    val isBottomPull = animatedPullPx < -2f
    val easedPull = rawProgress.pow(0.82f)
    val revealProgress = ((rawProgress - REVEAL_START_FRACTION) / (1f - REVEAL_START_FRACTION)).coerceIn(0f, 1f)
    val ready = (abs(targetPullPx) / thresholdPx) >= 1f

    LaunchedEffect(ready, enabled) {
        val nowReached = enabled && ready
        if (nowReached && !reachedThreshold) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        reachedThreshold = nowReached
    }

    // Reset immediately if disabled mid-pull or if the pulled side's target disappears.
    LaunchedEffect(enabled, previousLabel, nextLabel) {
        if (!enabled) {
            targetPullPx = 0f
        } else if (targetPullPx > 0f && previousLabel == null) {
            targetPullPx = 0f
        } else if (targetPullPx < 0f && nextLabel == null) {
            targetPullPx = 0f
        }
    }

    val nestedScrollConnection = remember(enabled, previousLabel, nextLabel, thresholdPx, maxPullPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy > 0f && previousLabel != null) {
                    targetPullPx = (targetPullPx + dy * 0.55f).coerceIn(0f, maxPullPx)
                    return Offset(0f, dy)
                }
                if (dy < 0f && nextLabel != null) {
                    targetPullPx = (targetPullPx + dy * 0.55f).coerceIn(-maxPullPx, 0f)
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || source != NestedScrollSource.UserInput || targetPullPx == 0f) {
                    return Offset.Zero
                }
                val dy = available.y
                if (targetPullPx > 0f && dy < 0f) {
                    val newPull = (targetPullPx + dy).coerceAtLeast(0f)
                    val used = newPull - targetPullPx
                    targetPullPx = newPull
                    return Offset(0f, used)
                }
                if (targetPullPx < 0f && dy > 0f) {
                    val newPull = (targetPullPx + dy).coerceAtMost(0f)
                    val used = newPull - targetPullPx
                    targetPullPx = newPull
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!enabled || targetPullPx == 0f) return Velocity.Zero
                val pulled = targetPullPx
                targetPullPx = 0f
                if (pulled >= thresholdPx && previousLabel != null) {
                    onTriggerPrevious()
                } else if (pulled <= -thresholdPx && nextLabel != null) {
                    onTriggerNext()
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color.Transparent)
            .nestedScroll(nestedScrollConnection)
            .pointerInput(enabled, previousLabel, nextLabel, thresholdPx) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val anyPressed = event.changes.any { it.pressed }
                        if (!anyPressed && targetPullPx != 0f) {
                            val pulled = targetPullPx
                            targetPullPx = 0f
                            val cancelled = event.changes.any { it.isConsumed }
                            if (enabled && !cancelled) {
                                if (pulled >= thresholdPx && previousLabel != null) {
                                    onTriggerPrevious()
                                } else if (pulled <= -thresholdPx && nextLabel != null) {
                                    onTriggerNext()
                                }
                            }
                        }
                    }
                }
            },
    ) {
        // Layer 1 (BACK): Vertical PullArrowPill strictly behind the content sheet.
        if (enabled && (isTopPull || isBottomPull) && revealProgress > 0f) {
            val isTop = isTopPull
            val pillReady = rawProgress >= 0.98f || ready
            val label = if (isTop) {
                if (pillReady) releasePreviousLabel ?: previousLabel else previousLabel
            } else {
                if (pillReady) releaseNextLabel ?: nextLabel else nextLabel
            }
            if (label != null) {
                PullArrowPill(
                    label = label,
                    isTop = isTop,
                    progress = revealProgress,
                    ready = pillReady,
                    modifier = Modifier
                        .align(if (isTop) Alignment.TopCenter else Alignment.BottomCenter)
                        .padding(
                            top = if (isTop) topRevealPadding else 0.dp,
                            bottom = if (!isTop) bottomRevealPadding else 0.dp,
                        )
                        .graphicsLayer {
                            alpha = revealProgress
                            val pillScale = 0.52f + revealProgress * 0.48f
                            scaleX = pillScale
                            scaleY = pillScale
                        },
                )
            }
        }

        // Layer 2 (FRONT): Content sheet stretches and slides away to reveal the indicator behind it.
        // Kept transparent so all elements sit on one unified background with zero double-black clipping.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isTopPull || isBottomPull) {
                        val sign = if (isTopPull) 1f else -1f
                        translationY = sign * easedPull * maxRevealShiftPx
                        scaleY = 1f + easedPull * 0.03f
                        transformOrigin = if (isTopPull) {
                            TransformOrigin(0.5f, 0f)
                        } else {
                            TransformOrigin(0.5f, 1f)
                        }
                    }
                },
        ) {
            content()
        }
    }
}

@Composable
fun PullArrowIcon(
    isPrevious: Boolean,
    progress: Float,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val arrowScale by animateFloatAsState(
        targetValue = 0.65f + progress * 0.5f,
        label = "PullIconArrowScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "PullIconBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        label = "PullIconBorder",
    )
    val iconTint by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "PullIconTint",
    )

    Surface(
        modifier = modifier.size(44.dp),
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPrevious) {
                    Icons.AutoMirrored.Outlined.ArrowBack
                } else {
                    Icons.AutoMirrored.Outlined.ArrowForward
                },
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = arrowScale
                        scaleY = arrowScale
                    },
            )
        }
    }
}

@Composable
fun PullArrowPill(
    label: String,
    isTop: Boolean,
    progress: Float,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val arrowScale by animateFloatAsState(
        targetValue = 0.65f + progress * 0.55f,
        label = "PullArrowScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "PullArrowBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        label = "PullArrowBorder",
    )
    val iconTint by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "PullArrowTint",
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isTop) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer {
                        scaleX = arrowScale
                        scaleY = arrowScale
                    },
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (ready) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val REVEAL_START_FRACTION = 0.32f
