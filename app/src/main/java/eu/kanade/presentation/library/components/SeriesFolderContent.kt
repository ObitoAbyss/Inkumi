package eu.kanade.presentation.library.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.presentation.util.seriesFolderSheetSharedBounds
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import eu.kanade.tachiyomi.ui.library.SeriesFolderPolicy
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.app.di.globalAppGraph
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.util.LocalCensorEnabled
import tachiyomi.presentation.core.util.collectAsState
import java.io.File
import kotlin.math.ceil
import kotlin.time.Duration.Companion.seconds

/**
 * Hosts the Floating Sheet Series Folder above `LibraryToolbar` and `HomeScreen`'s bottom
 * navigation bar while remaining inside `HomeRoute` (so `MangaRoute` always renders on top).
 */
class SeriesFolderOverlayController {
    var content: (@Composable () -> Unit)? by mutableStateOf(null)
}

val LocalSeriesFolderOverlayController = compositionLocalOf<SeriesFolderOverlayController?> { null }

/**
 * Overlaid Floating Sheet drill-in displaying the titles inside a single
 * [LibraryDisplayEntry.SeriesFolder] in custom reading order while keeping the underlying
 * Library grid permanently mounted.
 */
@Composable
fun SeriesFolderContent(
    folder: LibraryDisplayEntry.SeriesFolder,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    getDisplayMode: () -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    onClickManga: (LibraryManga) -> Unit,
    onLongClickManga: (LibraryManga) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onRefresh: () -> Boolean,
    onAddTitles: () -> Unit,
    onReorder: () -> Unit = {},
    onRename: () -> Unit = {},
    onChangeCover: () -> Unit = {},
    onUpdateSeries: () -> Unit = {},
    onDownloadUnread: () -> Unit = {},
    onDisband: () -> Unit = {},
    onClose: () -> Unit = {},
    onHeroTargetsPlaced: () -> Unit = {},
    folderOpenProgress: () -> Float = { 1f },
    reducedMotion: Boolean = false,
    scrollPositionStore: LibraryScrollPositionStore = rememberLibraryScrollPositionStore(),
) {
    val censorEnabled by globalAppGraph.uiPreferences.censorLewdManga().collectAsState()
    val shouldCensor = censorEnabled && folder.isLewd
    val displayTitle = if (shouldCensor) stringResource(KMR.strings.censored_title) else folder.name
    val displayMode by getDisplayMode()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val maxSheetHeight = (configuration.screenHeightDp * 0.84f).dp
    val columns by remember(isLandscape) { getColumnsForOrientation(isLandscape) }

    val entries = remember(folder.members) {
        folder.members.map { LibraryDisplayEntry.MangaItem(item = it) }
    }
    val effectiveCols = if (columns > 0) {
        columns
    } else {
        ((configuration.screenWidthDp - 36) / 128).coerceAtLeast(2)
    }
    val targetSheetHeight = remember(entries.size, effectiveCols, displayMode, configuration.screenWidthDp, maxSheetHeight) {
        if (entries.isEmpty()) {
            260.dp
        } else {
            val rows = ceil(entries.size / effectiveCols.toFloat()).toInt().coerceIn(1, 3)
            val contentWidthDp = (configuration.screenWidthDp - 36f - 4f * (effectiveCols - 1)).coerceAtLeast(180f)
            val cellWidthDp = contentWidthDp / effectiveCols
            val rowHeightDp = when (displayMode) {
                LibraryDisplayMode.List -> 60f
                LibraryDisplayMode.ComfortableGridPanorama -> cellWidthDp * (2f / 3f) + 46f
                LibraryDisplayMode.ComfortableGrid -> cellWidthDp * 1.5f + 46f
                LibraryDisplayMode.CompactGrid,
                LibraryDisplayMode.CoverOnlyGrid,
                LibraryDisplayMode.StaggeredGrid,
                -> cellWidthDp * 1.5f + 8f
            }
            (108f + rows * rowHeightDp).dp
        }.coerceIn(220.dp, maxSheetHeight)
    }

    var isRefreshing by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val innerPadding = remember { PaddingValues(bottom = 8.dp) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetColor = if (isDark) Color(0xFF121216) else MaterialTheme.colorScheme.surfaceContainerLow
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.13f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val dragHandleColor = if (isDark) {
        Color.White.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    }
    val context = LocalContext.current
    val customCoverRequest = remember(folder.coverChoice) {
        when (val choice = folder.coverChoice) {
            is SeriesFolderPolicy.CoverChoice.CustomFile ->
                ImageRequest.Builder(context)
                    .data(File(choice.path))
                    .memoryCacheKey("series_cover_${choice.seriesId}_${choice.updatedAt}")
                    .diskCacheKey("series_cover_${choice.seriesId}_${choice.updatedAt}")
                    .build()
            is SeriesFolderPolicy.CoverChoice.CustomUrl ->
                ImageRequest.Builder(context)
                    .data(choice.url)
                    .memoryCacheKey(
                        "series_cover_url_${choice.seriesId}_${choice.updatedAt}_${choice.url.hashCode()}",
                    )
                    .diskCacheKey("series_cover_url_${choice.seriesId}_${choice.url.hashCode()}")
                    .build()
            else -> null
        }
    }
    val isCustomCover = customCoverRequest != null
    val matchMangaIds = remember(folder.coverChoice, folder.coverManga, folder.previewCovers) {
        when (folder.coverChoice) {
            is SeriesFolderPolicy.CoverChoice.CustomFile,
            is SeriesFolderPolicy.CoverChoice.CustomUrl,
            -> emptySet()
            is SeriesFolderPolicy.CoverChoice.MemberManga -> {
                val picked = folder.coverManga?.mangaId
                if (picked != null) {
                    setOf(picked)
                } else {
                    folder.previewCovers.take(4).map { it.first.mangaId }.toSet()
                }
            }
            is SeriesFolderPolicy.CoverChoice.Collage ->
                folder.previewCovers.take(4).map { it.first.mangaId }.toSet()
        }
    }
    val maxFanOffsetPx = with(LocalDensity.current) { (-24.dp).toPx() }
    val heroCount = matchMangaIds.size
    var placedHeroIds by remember(folder.seriesId, matchMangaIds) { mutableStateOf(emptySet<Long>()) }
    var emptyHeroNotified by remember(folder.seriesId, matchMangaIds) { mutableStateOf(false) }
    val folderCardModifier: ((Int, Long) -> Modifier)? = if (reducedMotion) {
        null
    } else {
        remember(folder.seriesId, matchMangaIds, heroCount, maxFanOffsetPx, folderOpenProgress) {
            { index, mangaId ->
                if (mangaId in matchMangaIds) {
                    Modifier.onPlaced {
                        if (mangaId !in placedHeroIds) {
                            placedHeroIds = placedHeroIds + mangaId
                        }
                    }
                } else {
                    val staggerIndex = (index - heroCount).coerceAtLeast(0).coerceAtMost(8)
                    val staggerOffset = staggerIndex * 0.015f
                    Modifier.graphicsLayer {
                        val rawProgress = folderOpenProgress()
                        val p = ((rawProgress - staggerOffset) / (1f - staggerOffset).coerceAtLeast(0.01f))
                            .coerceIn(0f, 1f)
                        alpha = p
                        val scale = 0.78f + 0.22f * p
                        scaleX = scale
                        scaleY = scale
                        translationY = (1f - p) * maxFanOffsetPx
                    }
                }
            }
        }
    }
    LaunchedEffect(folder.seriesId, placedHeroIds.size, matchMangaIds.size) {
        if (matchMangaIds.isNotEmpty() && placedHeroIds.size >= matchMangaIds.size) {
            onHeroTargetsPlaced()
        }
    }
    val countLabel = pluralStringResource(
        KMR.plurals.series_title_count,
        folder.memberCount,
        folder.memberCount,
    )

    CompositionLocalProvider(LocalCensorEnabled provides censorEnabled) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(targetSheetHeight)
                    .pointerInput(Unit) {
                        detectTapGestures {}
                    }
                    .onPlaced {
                        if (matchMangaIds.isEmpty() && !emptyHeroNotified) {
                            emptyHeroNotified = true
                            onHeroTargetsPlaced()
                        }
                    },
            ) {
                // Layer 1: Background surface morph only so LazyVerticalGrid is never squeezed.
                Surface(
                    modifier = Modifier
                        .matchParentSize()
                        .seriesFolderSheetSharedBounds(
                            seriesId = folder.seriesId,
                            isSheet = true,
                        ),
                    shape = RoundedCornerShape(24.dp),
                    color = sheetColor,
                    border = BorderStroke(1.dp, borderColor),
                    shadowElevation = 16.dp,
                ) {}

                // Layer 2: Full-width foreground content at deterministic dimensions.
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top drag pill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = folderOpenProgress().coerceIn(0f, 1f) }
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp),
                            shape = CircleShape,
                            color = dragHandleColor,
                        ) {}
                    }

                    // Compact header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = folderOpenProgress().coerceIn(0f, 1f) }
                            .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (customCoverRequest != null) {
                            AsyncImage(
                                model = customCoverRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 32.dp, height = 48.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .then(if (shouldCensor) Modifier.blur(16.dp) else Modifier),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (shouldCensor) Modifier.blur(4.dp) else Modifier,
                            )
                            Text(
                                text = countLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onAddTitles) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                    contentDescription = stringResource(KMR.strings.action_add_titles_to_series),
                                )
                            }
                            IconButton(
                                onClick = onReorder,
                                enabled = folder.memberCount > 1,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapVert,
                                    contentDescription = stringResource(KMR.strings.action_reorder_series),
                                )
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(MR.strings.label_more),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(KMR.strings.action_update_series)) },
                                        onClick = {
                                            menuExpanded = false
                                            onUpdateSeries()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(KMR.strings.action_rename_series)) },
                                        onClick = {
                                            menuExpanded = false
                                            onRename()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(KMR.strings.action_change_series_cover)) },
                                        onClick = {
                                            menuExpanded = false
                                            onChangeCover()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(KMR.strings.action_download_series_unread)) },
                                        enabled = folder.totalUnreadCount > 0L,
                                        onClick = {
                                            menuExpanded = false
                                            onDownloadUnread()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(KMR.strings.action_disband_series)) },
                                        onClick = {
                                            menuExpanded = false
                                            onDisband()
                                        },
                                    )
                                }
                            }
                            IconButton(onClick = onClose) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(MR.strings.action_close),
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                        modifier = Modifier.graphicsLayer { alpha = folderOpenProgress().coerceIn(0f, 1f) },
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        if (entries.isEmpty()) {
                            EmptyScreen(
                                stringRes = KMR.strings.series_empty,
                                modifier = Modifier.padding(innerPadding),
                                actions = persistentListOf(
                                    EmptyScreenAction(
                                        stringRes = KMR.strings.action_add_titles_to_series,
                                        icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                        onClick = onAddTitles,
                                    ),
                                ),
                            )
                        } else {
                            PullRefresh(
                                refreshing = isRefreshing,
                                enabled = selection.isEmpty(),
                                onRefresh = {
                                    val started = onRefresh()
                                    if (!started) return@PullRefresh
                                    scope.launch {
                                        isRefreshing = true
                                        delay(1.seconds)
                                        isRefreshing = false
                                    }
                                },
                            ) {
                                val baseScrollKey = "series-${folder.seriesId}"
                                when (displayMode) {
                                    LibraryDisplayMode.List -> {
                                        val listState = rememberStoredLazyListState(scrollPositionStore, "$baseScrollKey-list")
                                        LibraryList(
                                            items = entries,
                                            contentPadding = innerPadding,
                                            selection = selection,
                                            onClick = onClickManga,
                                            onLongClick = onLongClickManga,
                                            onClickContinueReading = onContinueReadingClicked,
                                            searchQuery = null,
                                            onGlobalSearchClicked = {},
                                            enableSharedElement = true,
                                            listState = listState,
                                            seriesFolderSharedId = folder.seriesId,
                                            seriesFolderCustomCover = isCustomCover,
                                            seriesFolderMatchMangaIds = matchMangaIds,
                                            folderCardModifier = folderCardModifier,
                                        )
                                    }

                                    LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> {
                                        val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-compact")
                                        LibraryCompactGrid(
                                            items = entries,
                                            showTitle = displayMode is LibraryDisplayMode.CompactGrid,
                                            columns = columns,
                                            contentPadding = innerPadding,
                                            selection = selection,
                                            onClick = onClickManga,
                                            onLongClick = onLongClickManga,
                                            onClickContinueReading = onContinueReadingClicked,
                                            searchQuery = null,
                                            onGlobalSearchClicked = {},
                                            enableSharedElement = true,
                                            gridState = gridState,
                                            seriesFolderSharedId = folder.seriesId,
                                            seriesFolderCustomCover = isCustomCover,
                                            seriesFolderMatchMangaIds = matchMangaIds,
                                            folderCardModifier = folderCardModifier,
                                        )
                                    }

                                    LibraryDisplayMode.ComfortableGrid -> {
                                        val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-comf")
                                        LibraryComfortableGrid(
                                            items = entries,
                                            columns = columns,
                                            contentPadding = innerPadding,
                                            selection = selection,
                                            onClick = onClickManga,
                                            onLongClick = onLongClickManga,
                                            onClickContinueReading = onContinueReadingClicked,
                                            searchQuery = null,
                                            onGlobalSearchClicked = {},
                                            enableSharedElement = true,
                                            gridState = gridState,
                                            seriesFolderSharedId = folder.seriesId,
                                            seriesFolderCustomCover = isCustomCover,
                                            seriesFolderMatchMangaIds = matchMangaIds,
                                            folderCardModifier = folderCardModifier,
                                        )
                                    }

                                    LibraryDisplayMode.ComfortableGridPanorama -> {
                                        val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-comf-pano")
                                        LibraryComfortableGrid(
                                            items = entries,
                                            columns = columns,
                                            contentPadding = innerPadding,
                                            selection = selection,
                                            onClick = onClickManga,
                                            onLongClick = onLongClickManga,
                                            onClickContinueReading = onContinueReadingClicked,
                                            searchQuery = null,
                                            onGlobalSearchClicked = {},
                                            usePanoramaCover = true,
                                            enableSharedElement = true,
                                            gridState = gridState,
                                            seriesFolderSharedId = folder.seriesId,
                                            seriesFolderCustomCover = isCustomCover,
                                            seriesFolderMatchMangaIds = matchMangaIds,
                                            folderCardModifier = folderCardModifier,
                                        )
                                    }

                                    LibraryDisplayMode.StaggeredGrid -> {
                                        val gridState = rememberStoredLazyStaggeredGridState(scrollPositionStore, "$baseScrollKey-staggered")
                                        LibraryStaggeredGrid(
                                            items = entries,
                                            columns = columns,
                                            contentPadding = innerPadding,
                                            selection = selection,
                                            onClick = onClickManga,
                                            onLongClick = onLongClickManga,
                                            searchQuery = null,
                                            onGlobalSearchClicked = {},
                                            enableSharedElement = true,
                                            gridState = gridState,
                                            seriesFolderSharedId = folder.seriesId,
                                            seriesFolderCustomCover = isCustomCover,
                                            seriesFolderMatchMangaIds = matchMangaIds,
                                            folderCardModifier = folderCardModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
