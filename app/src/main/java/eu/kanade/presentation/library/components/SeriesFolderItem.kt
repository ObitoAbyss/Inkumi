package eu.kanade.presentation.library.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import tachiyomi.presentation.core.components.BadgeGroup
import tachiyomi.presentation.core.util.selectedBackground

// KMK -->
@Composable
internal fun SeriesFolderCompactGridItem(
    entry: LibraryDisplayEntry.SeriesFolder,
    isSelected: Boolean,
    showTitle: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onClickContinueReading: (() -> Unit)? = null,
    coverBadgeStart: @Composable RowScope.() -> Unit = {},
    coverBadgeEnd: @Composable RowScope.() -> Unit = {},
) {
    val coverAlpha = if (isSelected) GRID_SELECTED_COVER_ALPHA else 1f

    GridItemSelectable(
        isSelected = isSelected,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        MangaGridCover(
            cover = {
                SeriesFolderCover(
                    coverChoice = entry.coverChoice,
                    coverManga = entry.coverManga,
                    previewCovers = entry.previewCovers,
                    modifier = Modifier.fillMaxWidth(),
                    alpha = coverAlpha,
                    isSelected = isSelected,
                )
            },
            badgesStart = coverBadgeStart,
            badgesEnd = coverBadgeEnd,
            content = {
                if (showTitle) {
                    CoverTextOverlay(
                        title = entry.name,
                        onClickContinueReading = onClickContinueReading,
                    )
                } else if (onClickContinueReading != null) {
                    ContinueReadingButton(
                        size = ContinueReadingButtonSizeLarge,
                        iconSize = ContinueReadingButtonIconSizeLarge,
                        onClick = onClickContinueReading,
                        modifier = Modifier
                            .padding(ContinueReadingButtonGridPadding)
                            .align(Alignment.BottomEnd),
                    )
                }
            },
        )
    }
}

@Composable
internal fun SeriesFolderComfortableGridItem(
    entry: LibraryDisplayEntry.SeriesFolder,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleMaxLines: Int = 2,
    onClickContinueReading: (() -> Unit)? = null,
    coverBadgeStart: @Composable RowScope.() -> Unit = {},
    coverBadgeEnd: @Composable RowScope.() -> Unit = {},
    usePanoramaCover: Boolean = false,
) {
    val coverAlpha = if (isSelected) GRID_SELECTED_COVER_ALPHA else 1f
    val coverVariant = if (usePanoramaCover) MangaCover.Panorama else MangaCover.Book

    GridItemSelectable(
        isSelected = isSelected,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        Column {
            MangaGridCover(
                cover = {
                    SeriesFolderCover(
                        coverChoice = entry.coverChoice,
                        coverManga = entry.coverManga,
                        previewCovers = entry.previewCovers,
                        coverVariant = coverVariant,
                        modifier = Modifier.fillMaxWidth(),
                        alpha = coverAlpha,
                        isSelected = isSelected,
                    )
                },
                badgesStart = coverBadgeStart,
                badgesEnd = coverBadgeEnd,
                content = {
                    if (onClickContinueReading != null) {
                        ContinueReadingButton(
                            size = ContinueReadingButtonSizeLarge,
                            iconSize = ContinueReadingButtonIconSizeLarge,
                            onClick = onClickContinueReading,
                            modifier = Modifier
                                .padding(ContinueReadingButtonGridPadding)
                                .align(Alignment.BottomEnd),
                        )
                    }
                },
            )
            GridItemTitle(
                modifier = Modifier.padding(4.dp),
                title = entry.name,
                style = MaterialTheme.typography.titleSmall,
                minLines = 2,
                maxLines = titleMaxLines,
            )
        }
    }
}

@Composable
internal fun SeriesFolderListItem(
    entry: LibraryDisplayEntry.SeriesFolder,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: @Composable RowScope.() -> Unit = {},
    onClickContinueReading: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .selectedBackground(isSelected)
            .height(56.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            SeriesFolderCover(
                coverChoice = entry.coverChoice,
                coverManga = entry.coverManga,
                previewCovers = entry.previewCovers,
                coverVariant = MangaCover.Square,
                modifier = Modifier.fillMaxHeight(),
                isSelected = isSelected,
                size = MangaCover.Size.Big,
            )
        }
        Text(
            text = entry.name,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
        )
        BadgeGroup(content = badge)
        if (onClickContinueReading != null) {
            ContinueReadingButton(
                size = ContinueReadingButtonSizeSmall,
                iconSize = ContinueReadingButtonIconSizeSmall,
                onClick = onClickContinueReading,
                modifier = Modifier.padding(start = ContinueReadingButtonListSpacing),
            )
        }
    }
}

private val ContinueReadingButtonSizeSmall = 28.dp
private val ContinueReadingButtonSizeLarge = 32.dp
private val ContinueReadingButtonIconSizeSmall = 16.dp
private val ContinueReadingButtonIconSizeLarge = 20.dp
private val ContinueReadingButtonGridPadding = 6.dp
private val ContinueReadingButtonListSpacing = 8.dp
// KMK <--
