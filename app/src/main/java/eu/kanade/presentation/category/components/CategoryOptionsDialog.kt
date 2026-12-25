package eu.kanade.presentation.category.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.TrackStatus
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.service.CategoryTreeHandler
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

// KMK -->
private val INTERVAL_OPTIONS = listOf<Int?>(null, 1, 2, 3, 7, 14, 30)

private val READER_MODE_OPTIONS = listOf(
    null to MR.strings.pref_category_reading_mode,
    ReadingMode.LEFT_TO_RIGHT.name to MR.strings.left_to_right_viewer,
    ReadingMode.RIGHT_TO_LEFT.name to MR.strings.right_to_left_viewer,
    ReadingMode.VERTICAL.name to MR.strings.vertical_viewer,
    ReadingMode.WEBTOON.name to MR.strings.webtoon_viewer,
    ReadingMode.CONTINUOUS_VERTICAL.name to MR.strings.vertical_plus_viewer,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryOptionsDialog(
    category: Category,
    allCategories: List<Category>,
    initialReaderMode: String?,
    onDismissRequest: () -> Unit,
    onSave: (
        parentId: Long,
        trackStatus: Int?,
        updateIntervalDays: Int?,
        readerMode: String?,
        excludeFromAll: Boolean,
    ) -> Unit,
) {
    val descendants = remember(category.id, allCategories) {
        CategoryTreeHandler.descendants(category.id, allCategories)
    }
    val parentCandidates = remember(category.id, allCategories, descendants) {
        allCategories.filter { it.id != category.id && it.id !in descendants && !it.isSystemCategory }
    }

    var parentId by remember(category.id) { mutableStateOf(category.parentId) }
    var trackStatus by remember(category.id) { mutableStateOf(category.trackStatus) }
    var updateInterval by remember(category.id) { mutableStateOf(category.updateInterval) }
    var readerMode by remember(category.id) { mutableStateOf(initialReaderMode) }
    var excludeFromAll by remember(category.id) { mutableStateOf(category.excludeFromAll) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = category.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Parent category (subcategories)
                Text(
                    text = stringResource(KMR.strings.category_parent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = parentId == 0L,
                        onClick = { parentId = 0L },
                        label = { Text(stringResource(KMR.strings.category_parent_none)) },
                    )
                    parentCandidates.forEach { candidate ->
                        FilterChip(
                            selected = parentId == candidate.id,
                            onClick = { parentId = candidate.id },
                            label = {
                                Text(
                                    text = candidate.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }

                if (parentId != 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(KMR.strings.category_exclude_from_all),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = excludeFromAll,
                            onCheckedChange = { excludeFromAll = it },
                        )
                    }
                }

                HorizontalDivider()

                // Smart category (tracker status)
                Text(
                    text = stringResource(KMR.strings.category_smart_status),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = trackStatus == null,
                        onClick = { trackStatus = null },
                        label = { Text(stringResource(KMR.strings.category_smart_none)) },
                    )
                    TrackStatus.entries
                        .filter { it != TrackStatus.OTHER }
                        .forEach { status ->
                            FilterChip(
                                selected = trackStatus == status.int,
                                onClick = { trackStatus = status.int },
                                label = { Text(stringResource(status.res)) },
                            )
                        }
                }

                HorizontalDivider()

                // Per-category update schedule
                Text(
                    text = stringResource(KMR.strings.category_update_interval),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    INTERVAL_OPTIONS.forEach { days ->
                        FilterChip(
                            selected = updateInterval == days,
                            onClick = { updateInterval = days },
                            label = {
                                Text(
                                    text = if (days == null) {
                                        stringResource(KMR.strings.category_update_inherit)
                                    } else {
                                        stringResource(KMR.strings.category_update_every_days, days)
                                    },
                                )
                            },
                        )
                    }
                }

                HorizontalDivider()

                // Per-category reader mode
                Text(
                    text = stringResource(KMR.strings.category_reader_mode),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    READER_MODE_OPTIONS.forEach { (modeKey, labelRes) ->
                        FilterChip(
                            selected = readerMode == modeKey,
                            onClick = { readerMode = modeKey },
                            label = {
                                Text(
                                    text = if (modeKey == null) {
                                        stringResource(KMR.strings.category_reader_default)
                                    } else {
                                        stringResource(labelRes)
                                    },
                                )
                            },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(MR.strings.action_cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(parentId, trackStatus, updateInterval, readerMode, excludeFromAll)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(MR.strings.action_save))
            }
        },
    )
}
// KMK <--
