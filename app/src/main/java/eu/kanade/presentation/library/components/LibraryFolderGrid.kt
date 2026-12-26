package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import eu.kanade.tachiyomi.ui.library.LibraryItem
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover as MangaCoverModel

// KMK -->
/**
 * Home-screen-style library layout: each subcategory of the current category is
 * rendered as a folder tile showing cover previews, while manga and Series Folders
 * not assigned to any subcategory are mixed in alongside the folders.
 */
@Composable
internal fun LibraryFolderGrid(
    folders: List<Pair<Category, List<LibraryItem>>>,
    looseItems: List<LibraryDisplayEntry>,
    columns: Int,
    displayMode: LibraryDisplayMode,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    onClickFolder: (Category) -> Unit,
    onClickManga: (LibraryManga) -> Unit,
    onLongClickManga: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    onClickSeriesFolder: (LibraryDisplayEntry.SeriesFolder) -> Unit = {},
    onLongClickSeriesFolder: (LibraryDisplayEntry.SeriesFolder) -> Unit = {},
) {
    LazyLibraryGrid(
        modifier = Modifier.fillMaxSize(),
        columns = if (displayMode == LibraryDisplayMode.List) 1 else columns,
        contentPadding = contentPadding,
    ) {
        globalSearchItem(searchQuery, onGlobalSearchClicked)

        items(
            items = folders,
            key = { "library_folder_${it.first.id}" },
            contentType = { "library_folder_item" },
        ) { (category, items) ->
            LibraryFolderItem(
                category = category,
                items = items,
                onClick = { onClickFolder(category) },
                isListMode = displayMode == LibraryDisplayMode.List,
            )
        }

        items(
            items = looseItems,
            key = { it.key },
            contentType = { entry ->
                when (entry) {
                    is LibraryDisplayEntry.MangaItem -> "library_folder_loose_item"
                    is LibraryDisplayEntry.SeriesFolder -> "library_folder_series_item"
                }
            },
        ) { entry ->
            when (entry) {
                is LibraryDisplayEntry.MangaItem -> {
                    val libraryItem = entry.item
                    val manga = libraryItem.libraryManga.manga
                    val coverData = remember(manga.id, manga.coverLastModified) {
                        MangaCoverModel(
                            mangaId = manga.id,
                            sourceId = manga.source,
                            isMangaFavorite = manga.favorite,
                            ogUrl = manga.thumbnailUrl,
                            lastModified = manga.coverLastModified,
                        )
                    }
                    val badges: @Composable () -> Unit = {
                        DownloadsBadge(count = libraryItem.downloadCount)
                        UnreadBadge(count = libraryItem.unreadCount)
                    }
                    val continueReading: (() -> Unit)? =
                        if (onClickContinueReading != null && libraryItem.unreadCount > 0) {
                            { onClickContinueReading(libraryItem.libraryManga) }
                        } else {
                            null
                        }
                    when (displayMode) {
                        LibraryDisplayMode.List -> {
                            MangaListItem(
                                isSelected = manga.id in selection,
                                title = manga.title,
                                coverData = coverData,
                                badge = {
                                    badges()
                                    LanguageBadge(
                                        isLocal = libraryItem.isLocal,
                                        sourceLanguage = libraryItem.sourceLanguage,
                                        useLangIcon = libraryItem.useLangIcon,
                                    )
                                    SourceIconBadge(source = libraryItem.source)
                                },
                                onLongClick = { onLongClickManga(libraryItem.libraryManga) },
                                onClick = { onClickManga(libraryItem.libraryManga) },
                                onClickContinueReading = continueReading,
                            )
                        }

                        LibraryDisplayMode.ComfortableGrid,
                        LibraryDisplayMode.ComfortableGridPanorama,
                        -> {
                            MangaComfortableGridItem(
                                isSelected = manga.id in selection,
                                title = manga.title,
                                coverData = coverData,
                                coverBadgeStart = { badges() },
                                coverBadgeEnd = {
                                    LanguageBadge(
                                        isLocal = libraryItem.isLocal,
                                        sourceLanguage = libraryItem.sourceLanguage,
                                        useLangIcon = libraryItem.useLangIcon,
                                    )
                                    SourceIconBadge(source = libraryItem.source)
                                },
                                usePanoramaCover = displayMode == LibraryDisplayMode.ComfortableGridPanorama,
                                onLongClick = { onLongClickManga(libraryItem.libraryManga) },
                                onClick = { onClickManga(libraryItem.libraryManga) },
                                onClickContinueReading = continueReading,
                            )
                        }

                        else -> {
                            MangaCompactGridItem(
                                isSelected = manga.id in selection,
                                title = manga.title.takeIf { displayMode == LibraryDisplayMode.CompactGrid },
                                coverData = coverData,
                                coverBadgeStart = { badges() },
                                coverBadgeEnd = {
                                    LanguageBadge(
                                        isLocal = libraryItem.isLocal,
                                        sourceLanguage = libraryItem.sourceLanguage,
                                        useLangIcon = libraryItem.useLangIcon,
                                    )
                                    SourceIconBadge(source = libraryItem.source)
                                },
                                onLongClick = { onLongClickManga(libraryItem.libraryManga) },
                                onClick = { onClickManga(libraryItem.libraryManga) },
                                onClickContinueReading = continueReading,
                            )
                        }
                    }
                }

                is LibraryDisplayEntry.SeriesFolder -> {
                    val isSelected = entry.memberIds.isNotEmpty() && entry.memberIds.all { it in selection }
                    val badges: @Composable () -> Unit = {
                        DownloadsBadge(count = entry.totalDownloadCount)
                        UnreadBadge(count = entry.totalUnreadCount)
                    }
                    val continueReading: (() -> Unit)? =
                        if (onClickContinueReading != null && entry.continueReadingItem != null) {
                            { onClickContinueReading(entry.continueReadingItem.libraryManga) }
                        } else {
                            null
                        }
                    when (displayMode) {
                        LibraryDisplayMode.List -> {
                            SeriesFolderListItem(
                                entry = entry,
                                isSelected = isSelected,
                                badge = {
                                    SeriesCountBadge(count = entry.memberCount)
                                    badges()
                                },
                                onClick = { onClickSeriesFolder(entry) },
                                onLongClick = { onLongClickSeriesFolder(entry) },
                                onClickContinueReading = continueReading,
                            )
                        }

                        LibraryDisplayMode.ComfortableGrid,
                        LibraryDisplayMode.ComfortableGridPanorama,
                        -> {
                            SeriesFolderComfortableGridItem(
                                entry = entry,
                                isSelected = isSelected,
                                coverBadgeStart = { badges() },
                                coverBadgeEnd = { SeriesCountBadge(count = entry.memberCount) },
                                usePanoramaCover = displayMode == LibraryDisplayMode.ComfortableGridPanorama,
                                onClick = { onClickSeriesFolder(entry) },
                                onLongClick = { onLongClickSeriesFolder(entry) },
                                onClickContinueReading = continueReading,
                            )
                        }

                        else -> {
                            SeriesFolderCompactGridItem(
                                entry = entry,
                                isSelected = isSelected,
                                showTitle = displayMode == LibraryDisplayMode.CompactGrid,
                                coverBadgeStart = { badges() },
                                coverBadgeEnd = { SeriesCountBadge(count = entry.memberCount) },
                                onClick = { onClickSeriesFolder(entry) },
                                onLongClick = { onLongClickSeriesFolder(entry) },
                                onClickContinueReading = continueReading,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryFolderItem(
    category: Category,
    items: List<LibraryItem>,
    onClick: () -> Unit,
    isListMode: Boolean = false,
) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(onClick = onClick)
            .padding(4.dp),
    ) {
        if (isListMode) {
            ListModeFolderTile(category = category, items = items)
        } else {
            GridModeFolderTile(category = category, items = items)
        }
    }
}

@Composable
private fun GridModeFolderTile(
    category: Category,
    items: List<LibraryItem>,
) {
    val previews = remember(items) { items.take(FOLDER_PREVIEW_COUNT) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(MangaCover.Book.ratio)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            previews.chunked(FOLDER_PREVIEW_COLUMNS).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rowItems.forEach { item ->
                        val manga = item.libraryManga.manga
                        val coverData = remember(manga.id, manga.coverLastModified) {
                            MangaCoverModel(
                                mangaId = manga.id,
                                sourceId = manga.source,
                                isMangaFavorite = manga.favorite,
                                ogUrl = manga.thumbnailUrl,
                                lastModified = manga.coverLastModified,
                            )
                        }
                        MangaCover.Square(
                            data = coverData,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.extraSmall,
                        )
                    }
                    repeat(FOLDER_PREVIEW_COLUMNS - rowItems.size) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.33f)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color(0xAA000000),
                    ),
                ),
        )

        Text(
            text = items.size.toString(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                .padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Text(
            text = category.name,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
            style = MaterialTheme.typography.titleSmall.copy(
                color = Color.White,
                shadow = Shadow(
                    color = Color.Black,
                    blurRadius = 4f,
                ),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ListModeFolderTile(category: Category, items: List<LibraryItem>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(LIST_FOLDER_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(LIST_FOLDER_HEIGHT)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            val previews = remember(items) { items.take(FOLDER_PREVIEW_COUNT) }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.82f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                previews.chunked(FOLDER_PREVIEW_COLUMNS).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        rowItems.forEach { item ->
                            MangaCover.Square(
                                data = MangaCoverModel(
                                    mangaId = item.libraryManga.manga.id,
                                    sourceId = item.libraryManga.manga.source,
                                    isMangaFavorite = item.libraryManga.manga.favorite,
                                    ogUrl = item.libraryManga.manga.thumbnailUrl,
                                    lastModified = item.libraryManga.manga.coverLastModified,
                                ),
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.extraSmall,
                            )
                        }
                        repeat(FOLDER_PREVIEW_COLUMNS - rowItems.size) {
                            Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Text(
            text = category.name,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Text(
            text = items.size.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val LIST_FOLDER_HEIGHT = 56.dp
private const val FOLDER_PREVIEW_COLUMNS = 2
private const val FOLDER_PREVIEW_COUNT = FOLDER_PREVIEW_COLUMNS * 2
// KMK <--
