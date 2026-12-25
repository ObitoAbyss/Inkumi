package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover

@Composable
internal fun LibraryComfortableGrid(
    items: List<LibraryDisplayEntry>,
    columns: Int,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    // KMK -->
    onClickFolder: (LibraryDisplayEntry.SeriesFolder) -> Unit,
    onLongClickFolder: (LibraryDisplayEntry.SeriesFolder) -> Unit,
    // KMK <--
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    // KMK -->
    usePanoramaCover: Boolean = false,
    // KMK <--
) {
    LazyLibraryGrid(
        modifier = Modifier.fillMaxSize(),
        columns = columns,
        contentPadding = contentPadding,
    ) {
        globalSearchItem(searchQuery, onGlobalSearchClicked)

        items(
            items = items,
            // KMK -->
            key = { it.key },
            contentType = {
                when (it) {
                    is LibraryDisplayEntry.MangaItem -> "library_comfortable_grid_item"
                    is LibraryDisplayEntry.SeriesFolder -> "library_comfortable_grid_series_folder"
                }
            },
            // KMK <--
        ) { entry ->
            when (entry) {
                is LibraryDisplayEntry.MangaItem -> {
                    val libraryItem = entry.item
                    val manga = libraryItem.libraryManga.manga
                    MangaComfortableGridItem(
                        isSelected = manga.id in selection,
                        title = manga.title,
                        coverData = MangaCover(
                            mangaId = manga.id,
                            sourceId = manga.source,
                            isMangaFavorite = manga.favorite,
                            ogUrl = manga.thumbnailUrl,
                            lastModified = manga.coverLastModified,
                        ),
                        coverBadgeStart = {
                            DownloadsBadge(count = libraryItem.downloadCount)
                            UnreadBadge(count = libraryItem.unreadCount)
                        },
                        coverBadgeEnd = {
                            // KMK -->
                            if (entry.seriesName != null) {
                                SeriesTagBadge(seriesName = entry.seriesName)
                            }
                            // KMK <--
                            LanguageBadge(
                                isLocal = libraryItem.isLocal,
                                sourceLanguage = libraryItem.sourceLanguage,
                                // KMK -->
                                useLangIcon = libraryItem.useLangIcon,
                                // KMK <--
                            )
                            // KMK -->
                            SourceIconBadge(source = libraryItem.source)
                            // KMK <--
                        },
                        onLongClick = { onLongClick(libraryItem.libraryManga) },
                        onClick = { onClick(libraryItem.libraryManga) },
                        onClickContinueReading = if (onClickContinueReading != null && libraryItem.unreadCount > 0) {
                            { onClickContinueReading(libraryItem.libraryManga) }
                        } else {
                            null
                        },
                        // KMK -->
                        usePanoramaCover = usePanoramaCover,
                        // KMK <--
                    )
                }
                // KMK -->
                is LibraryDisplayEntry.SeriesFolder -> {
                    val allSelected = entry.memberIds.isNotEmpty() && entry.memberIds.all { it in selection }
                    val continueItem = entry.continueReadingItem
                    SeriesFolderComfortableGridItem(
                        entry = entry,
                        isSelected = allSelected,
                        coverBadgeStart = {
                            DownloadsBadge(count = entry.totalDownloadCount)
                            UnreadBadge(count = entry.totalUnreadCount)
                        },
                        coverBadgeEnd = {
                            SeriesCountBadge(count = entry.memberCount)
                        },
                        onLongClick = { onLongClickFolder(entry) },
                        onClick = { onClickFolder(entry) },
                        onClickContinueReading = if (onClickContinueReading != null && continueItem != null) {
                            { onClickContinueReading(continueItem.libraryManga) }
                        } else {
                            null
                        },
                        usePanoramaCover = usePanoramaCover,
                    )
                }
                // KMK <--
            }
        }
    }
}
