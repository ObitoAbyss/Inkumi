package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.util.plus

@Composable
internal fun LibraryList(
    items: List<LibraryDisplayEntry>,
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
) {
    FastScrollLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding + PaddingValues(vertical = 8.dp),
    ) {
        item {
            if (!searchQuery.isNullOrEmpty()) {
                GlobalSearchItem(
                    modifier = Modifier.fillMaxWidth(),
                    searchQuery = searchQuery,
                    onClick = onGlobalSearchClicked,
                )
            }
        }

        items(
            items = items,
            // KMK -->
            key = { it.key },
            contentType = {
                when (it) {
                    is LibraryDisplayEntry.MangaItem -> "library_list_item"
                    is LibraryDisplayEntry.SeriesFolder -> "library_list_series_folder"
                }
            },
            // KMK <--
        ) { entry ->
            when (entry) {
                is LibraryDisplayEntry.MangaItem -> {
                    val libraryItem = entry.item
                    val manga = libraryItem.libraryManga.manga
                    MangaListItem(
                        isSelected = manga.id in selection,
                        title = manga.title,
                        coverData = MangaCover(
                            mangaId = manga.id,
                            sourceId = manga.source,
                            isMangaFavorite = manga.favorite,
                            ogUrl = manga.thumbnailUrl,
                            lastModified = manga.coverLastModified,
                        ),
                        badge = {
                            // KMK -->
                            if (entry.seriesName != null) {
                                SeriesTagBadge(seriesName = entry.seriesName)
                            }
                            // KMK <--
                            DownloadsBadge(count = libraryItem.downloadCount)
                            UnreadBadge(count = libraryItem.unreadCount)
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
                    )
                }
                // KMK -->
                is LibraryDisplayEntry.SeriesFolder -> {
                    val allSelected = entry.memberIds.isNotEmpty() && entry.memberIds.all { it in selection }
                    val continueItem = entry.continueReadingItem
                    SeriesFolderListItem(
                        entry = entry,
                        isSelected = allSelected,
                        badge = {
                            SeriesCountBadge(count = entry.memberCount)
                            DownloadsBadge(count = entry.totalDownloadCount)
                            UnreadBadge(count = entry.totalUnreadCount)
                        },
                        onLongClick = { onLongClickFolder(entry) },
                        onClick = { onClickFolder(entry) },
                        onClickContinueReading = if (onClickContinueReading != null && continueItem != null) {
                            { onClickContinueReading(continueItem.libraryManga) }
                        } else {
                            null
                        },
                    )
                }
                // KMK <--
            }
        }
    }
}
