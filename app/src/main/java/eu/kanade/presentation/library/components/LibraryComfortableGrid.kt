package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import eu.kanade.presentation.util.ActiveSharedManga
import eu.kanade.presentation.util.groupFolderSharedElement
import eu.kanade.presentation.util.seriesFolderSharedElement
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import exh.util.isLewd
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.presentation.core.motion.rememberReducedMotion

@Composable
internal fun LibraryComfortableGrid(
    items: List<LibraryDisplayEntry>,
    columns: Int,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    onClickContinueReading: ((LibraryManga) -> Unit)?,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    // KMK -->
    usePanoramaCover: Boolean = false,
    // KMK <--
    onClickSeriesFolder: (Long) -> Unit = {},
    onLongClickSeriesFolder: (Long) -> Unit = {},
    enableSharedElement: Boolean = false,
    gridState: LazyGridState = rememberLazyGridState(),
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
    LazyLibraryGrid(
        modifier = if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth().wrapContentHeight(),
        columns = columns,
        contentPadding = contentPadding,
        state = gridState,
    ) {
        globalSearchItem(searchQuery, onGlobalSearchClicked)

        itemsIndexed(
            items = items,
            key = { _, entry -> entry.key },
            contentType = { _, entry ->
                when (entry) {
                    is LibraryDisplayEntry.MangaItem -> "library_comfortable_grid_item"
                    is LibraryDisplayEntry.SeriesFolder -> "library_series_folder_comfortable_item"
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
                    // coverLastModified is the signal every cover change bumps, and it is part of the Coil
                    // cache key. Keyed on the id alone, an edited cover left the key unchanged and the
                    // memory cache kept serving the old one until the process restarted.
                    val coverData = remember(manga.id, manga.coverLastModified) {
                        MangaCover(
                            mangaId = manga.id,
                            sourceId = manga.source,
                            isMangaFavorite = manga.favorite,
                            ogUrl = manga.thumbnailUrl,
                            lastModified = manga.coverLastModified,
                        )
                    }
                    val instanceKey = "library-comf-${manga.id}"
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
                    MangaComfortableGridItem(
                        isSelected = manga.id in selection,
                        title = manga.title,
                        isLewd = manga.isLewd(),
                        coverData = coverData,
                        sharedElementMangaId = manga.id.takeIf { enableSharedElement && folderCoverModifier === Modifier },
                        sharedElementInstanceKey = instanceKey.takeIf { enableSharedElement && folderCoverModifier === Modifier },
                        coverSharedModifier = folderCoverModifier,
                        coverBadgeStart = {
                            DownloadsBadge(count = libraryItem.downloadCount)
                            UnreadBadge(count = libraryItem.unreadCount)
                        },
                        coverBadgeEnd = {
                            if (isSearching && entry.seriesName != null) {
                                SeriesTagBadge(seriesName = entry.seriesName)
                            }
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
                        // KMK -->
                        usePanoramaCover = usePanoramaCover,
                        // KMK <--
                        modifier = animatedItemModifier,
                    )
                }

                is LibraryDisplayEntry.SeriesFolder -> {
                    val isSelected = entry.memberIds.isNotEmpty() && entry.memberIds.all { it in selection }
                    SeriesFolderComfortableGridItem(
                        entry = entry,
                        isSelected = isSelected,
                        coverBadgeStart = {
                            DownloadsBadge(count = entry.totalDownloadCount)
                            UnreadBadge(count = entry.totalUnreadCount)
                        },
                        coverBadgeEnd = {
                            SeriesCountBadge(count = entry.memberCount)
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
