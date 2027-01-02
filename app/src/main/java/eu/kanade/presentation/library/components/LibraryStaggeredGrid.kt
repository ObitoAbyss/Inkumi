package eu.kanade.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.manga.components.CoverPlaceholderColor
import eu.kanade.presentation.util.ActiveSharedManga
import eu.kanade.presentation.util.groupFolderSharedElement
import eu.kanade.presentation.util.mangaCoverSharedElement
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import eu.kanade.tachiyomi.ui.library.LibraryItem
import exh.util.isLewd
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.motion.rememberReducedMotion
import tachiyomi.presentation.core.util.LocalCensorEnabled
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.presentation.core.util.selectedBackground
import tachiyomi.domain.manga.model.MangaCover as MangaCoverModel

// KMK -->
internal object LibraryStaggeredGridDefaults {
    val HORIZONTAL_SPACER = 4.dp
    val VERTICAL_SPACER = 4.dp

    const val MIN_COVER_RATIO = tachiyomi.domain.manga.model.MangaCover.MIN_COVER_RATIO
    const val MAX_COVER_RATIO = tachiyomi.domain.manga.model.MangaCover.MAX_COVER_RATIO
    const val DEFAULT_COVER_RATIO = tachiyomi.domain.manga.model.MangaCover.DEFAULT_COVER_RATIO
}

/**
 * Masonry-style library layout: covers keep their intrinsic aspect ratios so
 * cells have varying heights.
 */
@Composable
internal fun LibraryStaggeredGrid(
    items: List<LibraryDisplayEntry>,
    columns: Int,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClick: (LibraryManga) -> Unit,
    onLongClick: (LibraryManga) -> Unit,
    searchQuery: String?,
    onGlobalSearchClicked: () -> Unit,
    onClickSeriesFolder: (Long) -> Unit = {},
    onLongClickSeriesFolder: (Long) -> Unit = {},
    enableSharedElement: Boolean = false,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    groupFolderSharedId: Long? = null,
    groupFolderMatchMangaIds: Set<Long> = emptySet(),
    folderCardModifier: ((index: Int, mangaId: Long) -> Modifier)? = null,
    fillMaxHeight: Boolean = true,
    chromeAlpha: (() -> Float)? = null,
) {
    val isSearching = !searchQuery.isNullOrBlank()
    val reducedMotion = rememberReducedMotion()
    val backStack = LocalBackStack.current
    // Hoisted from the item: a remembered-per-composition ratio resets whenever an item is
    // evicted, then jumps to the real value when the cover reloads - reflowing the whole
    // masonry below it, which reads as entries swapping places when scrolling back up.
    val coverRatios = remember { mutableStateMapOf<Long, Float>() }
    LazyVerticalStaggeredGrid(
        columns = if (columns == 0) StaggeredGridCells.Adaptive(128.dp) else StaggeredGridCells.Fixed(columns),
        modifier = if (fillMaxHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth().wrapContentHeight(),
        state = gridState,
        contentPadding = contentPadding,
        verticalItemSpacing = LibraryStaggeredGridDefaults.VERTICAL_SPACER,
        horizontalArrangement = Arrangement.spacedBy(LibraryStaggeredGridDefaults.HORIZONTAL_SPACER),
    ) {
        if (!searchQuery.isNullOrEmpty()) {
            item(
                span = StaggeredGridItemSpan.FullLine,
                contentType = { "library_global_search_item" },
            ) {
                GlobalSearchItem(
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
                    is LibraryDisplayEntry.MangaItem -> "library_staggered_item"
                    is LibraryDisplayEntry.SeriesFolder -> "library_series_folder_staggered_item"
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
                        MangaCoverModel(
                            mangaId = manga.id,
                            sourceId = manga.source,
                            isMangaFavorite = manga.favorite,
                            ogUrl = manga.thumbnailUrl,
                            lastModified = manga.coverLastModified,
                        )
                    }
                    val instanceKey = "library-staggered-${manga.id}"
                    val folderCoverModifier = if (groupFolderSharedId != null && manga.id in groupFolderMatchMangaIds) {
                        Modifier.groupFolderSharedElement(categoryId = groupFolderSharedId, mangaId = manga.id)
                    } else {
                        Modifier
                    }
                    val animatedItemModifier = itemModifier.then(
                        folderCardModifier?.invoke(index, manga.id) ?: Modifier,
                    )
                    LibraryStaggeredGridItem(
                        item = libraryItem,
                        coverData = coverData,
                        coverRatio = coverRatios[libraryItem.id] ?: LibraryStaggeredGridDefaults.DEFAULT_COVER_RATIO,
                        onCoverLoaded = { ratio ->
                            if (coverRatios[libraryItem.id] != ratio) {
                                if (coverRatios.size >= 800 && libraryItem.id !in coverRatios) {
                                    coverRatios.keys.take(coverRatios.size - 600).forEach { coverRatios.remove(it) }
                                }
                                coverRatios[libraryItem.id] = ratio
                            }
                        },
                        isSelected = manga.id in selection,
                        seriesName = entry.seriesName.takeIf { isSearching },
                        onClick = {
                            if (selection.isEmpty() && enableSharedElement) {
                                ActiveSharedManga.select(
                                    manga.id,
                                    instanceKey,
                                    coverData = coverData,
                                    destinationDepth = backStack.size,
                                )
                            }
                            onClick(libraryItem.libraryManga)
                        },
                        onLongClick = { onLongClick(libraryItem.libraryManga) },
                        sharedElementMangaId = manga.id.takeIf { enableSharedElement && folderCoverModifier === Modifier },
                        sharedElementInstanceKey = instanceKey.takeIf { enableSharedElement && folderCoverModifier === Modifier },
                        coverSharedModifier = folderCoverModifier,
                        chromeAlpha = chromeAlpha,
                        modifier = animatedItemModifier,
                    )
                }

                is LibraryDisplayEntry.SeriesFolder -> {
                    val isSelected = entry.memberIds.isNotEmpty() && entry.memberIds.all { it in selection }
                    SeriesFolderStaggeredItem(
                        entry = entry,
                        isSelected = isSelected,
                        onClick = { onClickSeriesFolder(entry.seriesId) },
                        onLongClick = { onLongClickSeriesFolder(entry.seriesId) },
                        modifier = itemModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesFolderStaggeredItem(
    entry: LibraryDisplayEntry.SeriesFolder,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val censorEnabled = LocalCensorEnabled.current
    val shouldCensor = censorEnabled && entry.isLewd
    val displayTitle = if (shouldCensor) stringResource(KMR.strings.censored_title) else entry.name

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .selectedBackground(isSelected)
            .padding(4.dp),
    ) {
        SeriesFolderCover(
            coverChoice = entry.coverChoice,
            coverManga = entry.coverManga,
            previewCovers = entry.previewCovers,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(LibraryStaggeredGridDefaults.DEFAULT_COVER_RATIO),
            alpha = if (isSelected) GRID_SELECTED_COVER_ALPHA else 1f,
            isSelected = isSelected,
            shouldCensor = shouldCensor,
            sharedSeriesId = entry.seriesId,
        )

        Text(
            text = displayTitle,
            modifier = Modifier
                .padding(top = 4.dp)
                .then(if (shouldCensor) Modifier.blur(4.dp) else Modifier),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier.padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeriesCountBadge(count = entry.memberCount)
            DownloadsBadge(count = entry.totalDownloadCount)
            UnreadBadge(count = entry.totalUnreadCount)
        }
    }
}

@Composable
private fun LibraryStaggeredGridItem(
    item: LibraryItem,
    coverData: MangaCoverModel,
    coverRatio: Float,
    onCoverLoaded: (Float) -> Unit,
    isSelected: Boolean,
    seriesName: String? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    sharedElementMangaId: Long? = null,
    sharedElementInstanceKey: String? = null,
    coverSharedModifier: Modifier = Modifier,
    chromeAlpha: (() -> Float)? = null,
    modifier: Modifier = Modifier,
) {
    val manga = item.libraryManga.manga
    val censorEnabled = LocalCensorEnabled.current
    val shouldCensor = censorEnabled && manga.isLewd()
    val colorRevision by MangaCoverModel.coverColorRevision.collectFlowAsState()
    val dominantColors = remember(coverData.mangaId, colorRevision) { coverData.dominantCoverColors }
    val preloadLibraryColor by remember { globalAppGraph.uiPreferences.preloadLibraryColor() }.collectAsState()
    val bgColor = dominantColors?.first?.let { Color(it) }.takeIf { preloadLibraryColor && !shouldCensor }
    val chromeModifier = if (chromeAlpha != null) {
        Modifier.graphicsLayer { alpha = chromeAlpha() }
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .selectedBackground(isSelected)
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(coverRatio)
                .then(coverSharedModifier)
                .mangaCoverSharedElement(
                    mangaId = sharedElementMangaId,
                    instanceKey = sharedElementInstanceKey,
                )
                .clip(MaterialTheme.shapes.extraSmall)
                .background(bgColor ?: CoverPlaceholderColor),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = coverData,
                contentDescription = manga.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { state ->
                    val size = state.painter.intrinsicSize
                    if (size.width > 0f && size.height > 0f) {
                        onCoverLoaded(
                            (size.width / size.height)
                                .coerceIn(LibraryStaggeredGridDefaults.MIN_COVER_RATIO, LibraryStaggeredGridDefaults.MAX_COVER_RATIO),
                        )
                    }
                },
            )
        }

        Text(
            text = manga.title,
            modifier = Modifier
                .padding(top = 4.dp)
                .then(chromeModifier),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier
                .padding(top = 2.dp)
                .then(chromeModifier),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (seriesName != null) {
                SeriesTagBadge(seriesName = seriesName)
            }
            DownloadsBadge(count = item.downloadCount)
            UnreadBadge(count = item.unreadCount)
            LanguageBadge(
                isLocal = item.isLocal,
                sourceLanguage = item.sourceLanguage,
                useLangIcon = item.useLangIcon,
            )
            SourceIconBadge(source = item.source)
        }
    }
}
// KMK <--
