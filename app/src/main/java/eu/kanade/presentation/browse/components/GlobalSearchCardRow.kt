package eu.kanade.presentation.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.library.components.CommonMangaItemDefaults
import eu.kanade.presentation.library.components.MangaComfortableGridItem
import eu.kanade.presentation.manga.components.RatioSwitchToPanorama
import eu.kanade.presentation.util.ActiveSharedManga
import eu.kanade.presentation.util.formatChapterNumber
import exh.util.isLewd
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.Badge
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun GlobalSearchCardRow(
    titles: List<Manga>,
    getManga: @Composable (Manga) -> State<Manga>,
    onClick: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
    // KMK -->
    selection: List<Manga>,
    latestChapters: Map<Long, Double> = emptyMap(),
    // KMK <--
    keyPrefix: String = "global",
) {
    if (titles.isEmpty()) {
        EmptyResultItem()
        return
    }

    val panoramaCover = globalAppGraph.uiPreferences.usePanoramaCoverFlow().collectAsState().value
    val backStack = LocalBackStack.current
    LazyRow(
        contentPadding = PaddingValues(MaterialTheme.padding.small),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        itemsIndexed(
            items = titles,
            key = { index, item -> "$keyPrefix-$index-${item.id}-${item.url}" },
            contentType = { _, _ -> "global_search_card" },
        ) { _, it ->
            val title by getManga(it)
            val cover = title.asMangaCover()
            val instanceKey = "$keyPrefix-${title.source}-${title.id}".takeIf { title.id > 0L }
            MangaItem(
                title = title.title,
                cover = cover,
                isFavorite = title.favorite,
                isLewd = title.isLewd(),
                onClick = {
                    if (selection.isEmpty() && instanceKey != null) {
                        ActiveSharedManga.select(
                            title.id,
                            instanceKey,
                            coverData = cover,
                            destinationDepth = backStack.size,
                        )
                    }
                    onClick(title)
                },
                onLongClick = { onLongClick(title) },
                // KMK -->
                isSelected = selection.fastAny { selected -> selected.id == title.id },
                usePanoramaCover = panoramaCover,
                latestChapter = latestChapters[it.id],
                // KMK <--
                sharedElementMangaId = title.id.takeIf { instanceKey != null },
                sharedElementInstanceKey = instanceKey,
            )
        }
    }
}

@Composable
internal fun MangaItem(
    title: String,
    cover: MangaCover,
    isFavorite: Boolean,
    isLewd: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    // KMK -->
    isSelected: Boolean = false,
    usePanoramaCover: Boolean? = null,
    latestChapter: Double? = null,
    // KMK <--
    sharedElementMangaId: Long? = null,
    sharedElementInstanceKey: String? = null,
) {
    // KMK -->
    val panoramaCover = usePanoramaCover ?: globalAppGraph.uiPreferences.usePanoramaCoverFlow().collectAsState().value
    val initialRatio = remember(cover.mangaId, cover.url, cover.lastModified) {
        cover.ratio?.takeIf { it > 0f }?.let { 1f / it } ?: 1f
    }
    val coverRatio = remember(cover.mangaId, cover.url, cover.lastModified) {
        mutableFloatStateOf(initialRatio)
    }
    val guardedCoverRatio = remember(coverRatio, cover.mangaId) {
        object : MutableFloatState {
            override var floatValue: Float
                get() = coverRatio.floatValue
                set(value) {
                    if (ActiveSharedManga.mangaId != cover.mangaId) {
                        coverRatio.floatValue = value
                    }
                }

            override fun component1(): Float = floatValue

            override fun component2(): (Float) -> Unit = { floatValue = it }
        }
    }
    // KMK <--
    Box(
        modifier = Modifier.width(
            // KMK -->
            if (panoramaCover && coverRatio.floatValue <= RatioSwitchToPanorama) 205.dp else 96.dp,
            // KMK <--
        ),
    ) {
        MangaComfortableGridItem(
            title = title,
            isLewd = isLewd,
            titleMaxLines = 3,
            coverData = cover,
            sharedElementMangaId = sharedElementMangaId,
            sharedElementInstanceKey = sharedElementInstanceKey,
            coverBadgeStart = {
                InLibraryBadge(enabled = isFavorite)
            },
            // KMK -->
            coverBadgeEnd = if (latestChapter != null) {
                {
                    Badge(
                        text = stringResource(
                            MR.strings.migrationListScreen_latestChapterLabel,
                            formatChapterNumber(latestChapter),
                        ),
                    )
                }
            } else {
                null
            },
            // KMK <--
            // KMK -->
            isSelected = isSelected,
            coverRatio = guardedCoverRatio,
            usePanoramaCover = panoramaCover,
            fitToPanoramaCover = true,
            // KMK <--
            coverAlpha = if (isFavorite) CommonMangaItemDefaults.BrowseFavoriteCoverAlpha else 1f,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
}

@Composable
internal fun EmptyResultItem() {
    Text(
        text = stringResource(MR.strings.no_results_found),
        modifier = Modifier
            .padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.small,
            ),
    )
}
