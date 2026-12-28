package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.util.ActiveSharedManga
import eu.kanade.presentation.util.groupFolderSharedElement
import eu.kanade.presentation.util.seriesFolderSharedElement
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import exh.util.isLewd
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.motion.rememberReducedMotion
import tachiyomi.presentation.core.util.plus

@Composable
internal fun LibraryList(
    items: List<LibraryDisplayEntry>,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    onClickSeriesFolder: (Long) -> Unit = {},
    onLongClickSeriesFolder: (Long) -> Unit = {},
    enableSharedElement: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    seriesFolderSharedId: Long? = null,
    seriesFolderCustomCover: Boolean = false,
    seriesFolderMatchMangaIds: Set<Long> = emptySet(),
    groupFolderSharedId: Long? = null,
    groupFolderMatchMangaIds: Set<Long> = emptySet(),
    folderCardModifier: ((index: Int, mangaId: Long) -> Modifier)? = null,
    fillMaxHeight: Boolean = true,
) {
    val isSearching = !searchQuery.isNullOrBlank()
    val reducedMotion = rememberReducedMotion()
    FastScrollLazyColumn(
        modifier = if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth().wrapContentHeight(),
        state = listState,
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

        itemsIndexed(
            items = items,
            key = { _, entry -> entry.key },
            contentType = { _, entry ->
                when (entry) {
                    is LibraryDisplayEntry.MangaItem -> "library_list_item"
                    is LibraryDisplayEntry.SeriesFolder -> "library_series_folder_list_item"
                }
            },
        ) { index, entry ->
            val itemModifier = if (reducedMotion) {
                Modifier
            } else {
                Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
            }
            when (entry) {
                is LibraryDisplayEntry.MangaItem -> {
                    val libraryItem = entry.item
                    val manga = libraryItem.libraryManga.manga
                    // Keyed on coverLastModified too: it is what every cover change bumps, and it is part
                    // of the Coil cache key, so keying on the id alone pins the previously cached cover.
                    val coverData = remember(manga.id, manga.coverLastModified) {
                        MangaCover(
                            mangaId = manga.id,
                            sourceId = manga.source,
                            isMangaFavorite = manga.favorite,
                            ogUrl = manga.thumbnailUrl,
                            lastModified = manga.coverLastModified,
                        )
                    }
                    val instanceKey = "library-list-${manga.id}"
                    val folderCoverModifier = when {
                        seriesFolderSharedId != null && manga.id in seriesFolderMatchMangaIds ->
                            Modifier.seriesFolderSharedElement(
                                seriesId = seriesFolderSharedId,
                                mangaId = manga.id,
                                isDestination = true,
                            )
                        groupFolderSharedId != null && manga.id in groupFolderMatchMangaIds ->
                            Modifier.groupFolderSharedElement(categoryId = groupFolderSharedId, mangaId = manga.id)
                        else -> Modifier
                    }
                    val animatedItemModifier = itemModifier.then(
                        folderCardModifier?.invoke(index, manga.id) ?: Modifier,
                    )
                    MangaListItem(
                        isSelected = manga.id in selection,
                        title = manga.title,
                        isLewd = manga.isLewd(),
                        coverData = coverData,
                        sharedElementMangaId = manga.id.takeIf { enableSharedElement && folderCoverModifier === Modifier },
                        sharedElementInstanceKey = instanceKey.takeIf { enableSharedElement && folderCoverModifier === Modifier },
                        coverSharedModifier = folderCoverModifier,
                        badge = {
                            if (isSearching && entry.seriesName != null) {
                                SeriesTagBadge(seriesName = entry.seriesName)
                            }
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
                        onClick = {
                            if (selection.isEmpty() && enableSharedElement) {
                                ActiveSharedManga.select(manga.id, instanceKey, coverData = coverData)
                            }
                            onClick(libraryItem.libraryManga)
                        },
                        onClickContinueReading = if (onClickContinueReading != null && libraryItem.unreadCount > 0) {
                            { onClickContinueReading(libraryItem.libraryManga) }
                        } else {
                            null
                        },
                        modifier = animatedItemModifier,
                    )
                }

                is LibraryDisplayEntry.SeriesFolder -> {
                    val isSelected = entry.memberIds.isNotEmpty() && entry.memberIds.all { it in selection }
                    SeriesFolderListItem(
                        entry = entry,
                        isSelected = isSelected,
                        badge = {
                            SeriesCountBadge(count = entry.memberCount)
                            DownloadsBadge(count = entry.totalDownloadCount)
                            UnreadBadge(count = entry.totalUnreadCount)
                        },
                        onClick = { onClickSeriesFolder(entry.seriesId) },
                        onLongClick = { onLongClickSeriesFolder(entry.seriesId) },
                        onClickContinueReading = if (onClickContinueReading != null && entry.continueReadingItem != null) {
                            { onClickContinueReading(entry.continueReadingItem.libraryManga) }
                        } else {
                            null
                        },
                        modifier = itemModifier,
                    )
                }
            }
        }
    }
}
