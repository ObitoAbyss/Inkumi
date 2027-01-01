package eu.kanade.presentation.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tachiyomi.presentation.core.components.PullToSwitchContainer
import tachiyomi.presentation.core.components.PullArrowPill as CorePullArrowPill

/**
 * Reader wrapper around the global [PullToSwitchContainer] (pill strictly behind the content sheet,
 * elastic stretch first, then growing arrow reveal).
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
    contentBackgroundColor: Color = MaterialTheme.colorScheme.background,
    topRevealPadding: Dp = 16.dp,
    bottomRevealPadding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    PullToSwitchContainer(
        previousLabel = previousLabel,
        nextLabel = nextLabel,
        releasePreviousLabel = releasePreviousLabel,
        releaseNextLabel = releaseNextLabel,
        onTriggerPrevious = onTriggerPrevious,
        onTriggerNext = onTriggerNext,
        modifier = modifier,
        enabled = enabled,
        contentBackgroundColor = contentBackgroundColor,
        topRevealPadding = topRevealPadding,
        bottomRevealPadding = bottomRevealPadding,
        content = content,
    )
}

@Composable
fun PullArrowPill(
    label: String,
    isTop: Boolean,
    progress: Float,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    CorePullArrowPill(
        label = label,
        isTop = isTop,
        progress = progress,
        ready = ready,
        modifier = modifier,
    )
}
