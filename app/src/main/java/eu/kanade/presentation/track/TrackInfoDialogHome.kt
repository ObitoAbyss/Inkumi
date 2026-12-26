package eu.kanade.presentation.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.track.components.TrackLogoIcon
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.ui.manga.track.TrackItem
import eu.kanade.tachiyomi.util.lang.toLocalDate
import tachiyomi.domain.track.service.TrackerProgressSync
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.format.DateTimeFormatter

@Composable
fun TrackInfoDialogHome(
    trackItems: List<TrackItem>,
    @Suppress("UNUSED_PARAMETER") seriesTitle: String = "",
    dateFormat: DateTimeFormatter,
    onStatusClick: (TrackItem) -> Unit,
    onChapterClick: (TrackItem) -> Unit,
    onScoreClick: (TrackItem) -> Unit,
    onStartDateEdit: (TrackItem) -> Unit,
    onEndDateEdit: (TrackItem) -> Unit,
    onNewSearch: (TrackItem) -> Unit,
    onOpenInBrowser: (TrackItem) -> Unit,
    onRemoved: (TrackItem) -> Unit,
    @Suppress("UNUSED_PARAMETER") onRemoveAll: (List<TrackItem>) -> Unit = {},
    onCopyLink: (TrackItem) -> Unit,
    onTogglePrivate: (TrackItem) -> Unit,
    @Suppress("UNUSED_PARAMETER") onStepChapter: (Int) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onManageServices: () -> Unit = {},
    errorTrackKeys: Set<Pair<Long, String>> = emptySet(),
    @Suppress("UNUSED_PARAMETER") defaultAniListAccountId: String = "",
    isRefreshing: Boolean = false,
    statusMessage: String? = null,
    onRetryRefresh: (() -> Unit)? = null,
) {
    val domainTracks = remember(trackItems) { trackItems.mapNotNull { it.track } }
    val mismatchKeys = remember(domainTracks) {
        TrackerProgressSync.mismatchedKeys(domainTracks)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .windowInsetsPadding(WindowInsets.systemBars),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        if (isRefreshing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (!statusMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    if (onRetryRefresh != null && !isRefreshing) {
                        TextButton(onClick = onRetryRefresh) {
                            Text(text = stringResource(MR.strings.action_retry))
                        }
                    }
                }
            }
        }

        trackItems.forEach { item ->
            key(item.tracker.id to item.accountId) {
                if (item.track != null) {
                    val itemKey = item.tracker.id to item.accountId
                    val supportsScoring = item.tracker.getScoreList(item.track).isNotEmpty()
                    val supportsReadingDates = item.tracker.supportsReadingDates
                    val supportsPrivate = item.tracker.supportsPrivateTracking
                    val startDate = remember(item.track.startDate, dateFormat) {
                        dateFormat.format(item.track.startDate.toLocalDate())
                    }.takeIf { supportsReadingDates && item.track.startDate != 0L }
                    val endDate = remember(item.track.finishDate, dateFormat) {
                        dateFormat.format(item.track.finishDate.toLocalDate())
                    }.takeIf { supportsReadingDates && item.track.finishDate != 0L }

                    TrackInfoItem(
                        title = item.track.title,
                        tracker = item.tracker,
                        accountLabel = item.accountLabel,
                        status = item.tracker.getStatus(item.track.status),
                        onStatusClick = { onStatusClick(item) },
                        chapters = "${item.track.lastChapterRead.toInt()}".let {
                            val totalChapters = item.track.totalChapters
                            if (totalChapters > 0) "$it / $totalChapters" else it
                        },
                        onChaptersClick = { onChapterClick(item) },
                        score = item.tracker.displayScore(item.track)
                            .takeIf { supportsScoring && item.track.score != 0.0 },
                        onScoreClick = { onScoreClick(item) }
                            .takeIf { supportsScoring },
                        startDate = startDate,
                        onStartDateClick = { onStartDateEdit(item) }
                            .takeIf { supportsReadingDates },
                        endDate = endDate,
                        onEndDateClick = { onEndDateEdit(item) }
                            .takeIf { supportsReadingDates },
                        onNewSearch = { onNewSearch(item) },
                        onOpenInBrowser = { onOpenInBrowser(item) },
                        onRemoved = { onRemoved(item) },
                        onCopyLink = { onCopyLink(item) },
                        private = item.track.private,
                        onTogglePrivate = { onTogglePrivate(item) }
                            .takeIf { supportsPrivate },
                        isMismatched = itemKey in mismatchKeys,
                        hasError = itemKey in errorTrackKeys,
                    )
                } else {
                    TrackInfoItemEmpty(
                        tracker = item.tracker,
                        accountLabel = item.accountLabel,
                        onNewSearch = { onNewSearch(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackInfoItemEmpty(
    tracker: Tracker,
    accountLabel: String? = null,
    onNewSearch: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackLogoIcon(tracker)
        TextButton(
            onClick = onNewSearch,
            modifier = Modifier
                .padding(start = 16.dp)
                .weight(1f),
        ) {
            val label = if (!accountLabel.isNullOrBlank()) {
                "${stringResource(MR.strings.add_tracking)} ($accountLabel)"
            } else {
                stringResource(MR.strings.add_tracking)
            }
            Text(text = label)
        }
    }
}

@PreviewLightDark
@Composable
private fun TrackInfoDialogHomePreviews(
    @PreviewParameter(TrackInfoDialogHomePreviewProvider::class)
    content: @Composable () -> Unit,
) {
    TachiyomiPreviewTheme {
        Surface {
            content()
        }
    }
}
