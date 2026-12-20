package eu.kanade.presentation.reader

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/**
 * Wraps scrollable chapter content and adds a pull-down (previous chapter) and pull-up
 * (next chapter) gesture using a growing-arrow pill indicator (`small -> big` scale).
 */
@Composable
fun ChapterPullContainer(
    previousLabel: String?,
    nextLabel: String?,
    releasePreviousLabel: String?,
    releaseNextLabel: String?,
    onTriggerPrevious: () -> Unit,
    onTriggerNext: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val thresholdPx = with(density) { 96.dp.toPx() }
    val maxPullPx = thresholdPx * 1.4f

    // Positive = pulling down at top (previous chapter); Negative = pulling up at bottom (next chapter).
    var rawPullPx by remember { mutableFloatStateOf(0f) }
    var reachedThreshold by remember { mutableStateOf(false) }

    val progress = (kotlin.math.abs(rawPullPx) / thresholdPx).coerceIn(0f, 1f)
    val isTopPull = rawPullPx > 4f
    val isBottomPull = rawPullPx < -4f

    LaunchedEffect(progress >= 1f, enabled) {
        val nowReached = enabled && progress >= 1f
        if (nowReached && !reachedThreshold) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        reachedThreshold = nowReached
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
                    rawPullPx = (rawPullPx + dy * 0.55f).coerceIn(0f, maxPullPx)
                    return Offset(0f, dy)
                }
                if (dy < 0f && nextLabel != null) {
                    rawPullPx = (rawPullPx + dy * 0.55f).coerceIn(-maxPullPx, 0f)
                    return Offset(0f, dy)
                }
                return Offset.Zero
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || source != NestedScrollSource.UserInput || rawPullPx == 0f) {
                    return Offset.Zero
                }
                val dy = available.y
                // Consume scroll back toward neutral before forwarding to the inner list.
                if (rawPullPx > 0f && dy < 0f) {
                    val newPull = (rawPullPx + dy).coerceAtLeast(0f)
                    val used = newPull - rawPullPx
                    rawPullPx = newPull
                    return Offset(0f, used)
                }
                if (rawPullPx < 0f && dy > 0f) {
                    val newPull = (rawPullPx + dy).coerceAtMost(0f)
                    val used = newPull - rawPullPx
                    rawPullPx = newPull
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!enabled || rawPullPx == 0f) return Velocity.Zero
                val pulled = rawPullPx
                rawPullPx = 0f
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
            .nestedScroll(nestedScrollConnection),
    ) {
        content()

        if (enabled && (isTopPull || isBottomPull)) {
            val isTop = isTopPull
            val ready = progress >= 1f
            val label = if (isTop) {
                if (ready) releasePreviousLabel ?: previousLabel else previousLabel
            } else {
                if (ready) releaseNextLabel ?: nextLabel else nextLabel
            }
            if (label != null) {
                PullArrowPill(
                    label = label,
                    isTop = isTop,
                    progress = progress,
                    ready = ready,
                    modifier = Modifier
                        .align(if (isTop) Alignment.TopCenter else Alignment.BottomCenter)
                        .padding(
                            top = if (isTop) 16.dp else 0.dp,
                            bottom = if (!isTop) 20.dp else 0.dp,
                        ),
                )
            }
        }
    }
}

@Composable
private fun PullArrowPill(
    label: String,
    isTop: Boolean,
    progress: Float,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val arrowScale by animateFloatAsState(
        targetValue = 0.55f + progress * 0.72f,
        label = "PullArrowScale",
    )
    val bgColor by animateColorAsState(
        targetValue = if (ready) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f)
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
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 6.dp,
        modifier = modifier.graphicsLayer {
            alpha = (progress * 1.4f).coerceIn(0.2f, 1f)
            translationY = if (isTop) progress * 18f else -progress * 18f
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isTop) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = arrowScale
                        scaleY = arrowScale
                    },
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
