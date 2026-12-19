@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package eu.kanade.tachiyomi.ui.manga

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.chapter.model.toDbChapter
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.text.TextSource
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import eu.kanade.tachiyomi.ui.reader.loader.PageLoaderRegistry
import eu.kanade.tachiyomi.ui.reader.loader.PageLoaderRequest
import eu.kanade.tachiyomi.ui.reader.loader.TextPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import exh.source.isMergedSourceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.getChapterSort
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MergedMangaReference
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.floor
import kotlin.math.max

private const val PREVIEW_CACHE_MAX_BYTES = 24 * 1024 * 1024
private const val MIN_TILE_WIDTH_DP = 96f
private const val DEFAULT_TILE_WIDTH_DP = 156f
private const val WEBTOON_ASPECT_THRESHOLD = 2.0f
private const val MAX_FULL_DECODE_WIDTH_PX = 1080
private const val MAX_THUMB_DECODE_WIDTH_PX = 480
private const val MAX_INSPECT_DECODE_WIDTH_PX = 1600

private data class DecodedPreviewBitmap(
    val bitmap: ImageBitmap,
    val aspectRatio: Float,
    val byteCount: Int,
)

private sealed interface PreviewChapterStatus {
    data object Loading : PreviewChapterStatus
    data object Ready : PreviewChapterStatus
    data object Unsupported : PreviewChapterStatus
    data class Error(val message: String?) : PreviewChapterStatus
}

private class LoadedPreviewChapter(
    val chapter: Chapter,
    val loader: PageLoader,
    val pages: List<ReaderPage>,
)

private data class InspectedPreviewPage(
    val chapter: Chapter,
    val page: ReaderPage,
)

/**
 * Zero-side-effect Kotatsu-style chapter preview screen.
 *
 * Uses the reader's existing [PageLoaderRegistry] so online, downloaded, local archive,
 * local directory, and merged chapters all work identically — while never writing reading
 * history, `lastPageRead`, read status, tracker progress, or Discord RPC state.
 */
@Composable
fun ChapterPreviewScreen(
    mangaId: Long,
    chapterId: Long,
) {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()

    val bitmapCache = remember {
        object : LruCache<String, DecodedPreviewBitmap>(PREVIEW_CACHE_MAX_BYTES) {
            override fun sizeOf(key: String, value: DecodedPreviewBitmap): Int = value.byteCount
        }
    }

    var isInitializing by remember { mutableStateOf(true) }
    var initError by remember { mutableStateOf<String?>(null) }
    var manga by remember { mutableStateOf<Manga?>(null) }
    var source by remember { mutableStateOf<Source?>(null) }
    var orderedChapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    var mergedRefs by remember { mutableStateOf<List<MergedMangaReference>>(emptyList()) }
    var mergedMangaMap by remember { mutableStateOf<Map<Long, Manga>?>(null) }
    var isUnsupportedEntry by remember { mutableStateOf(false) }

    val loadedChapters = remember { mutableStateListOf<LoadedPreviewChapter>() }
    val chapterStatuses = remember { mutableStateMapOf<Long, PreviewChapterStatus>() }
    val loadersByChapterId = remember { mutableMapOf<Long, PageLoader>() }
    val aspectRatios = remember { mutableStateMapOf<String, Float>() }

    // User-adjustable thumbnail width slider state.
    var userAdjustedSlider by remember { mutableStateOf(false) }
    var webtoonDetected by remember { mutableStateOf(false) }
    var tileWidthDp by remember { mutableFloatStateOf(DEFAULT_TILE_WIDTH_DP) }

    var inspectedPage by remember { mutableStateOf<InspectedPreviewPage?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }

    // Always recycle every created PageLoader when leaving the preview screen.
    DisposableEffect(Unit) {
        onDispose {
            loadersByChapterId.values.forEach { loader ->
                runCatching { loader.recycle() }
            }
            loadersByChapterId.clear()
            bitmapCache.evictAll()
        }
    }

    fun loadChapterIntoPreview(
        targetChapter: Chapter,
        prepend: Boolean,
        targetManga: Manga,
        targetSource: Source,
        refs: List<MergedMangaReference>,
        mergedMap: Map<Long, Manga>?,
    ) {
        if (loadersByChapterId.containsKey(targetChapter.id) ||
            chapterStatuses[targetChapter.id] == PreviewChapterStatus.Loading
        ) {
            return
        }
        chapterStatuses[targetChapter.id] = PreviewChapterStatus.Loading
        scope.launch {
            try {
                val created = withContext(Dispatchers.IO) {
                    val readerChapter = ReaderChapter(targetChapter.toDbChapter())
                    val loader = PageLoaderRegistry.create(
                        PageLoaderRequest(
                            context = context,
                            chapter = readerChapter,
                            manga = targetManga,
                            source = targetSource,
                            sourceManager = globalAppGraph.sourceManager,
                            downloadManager = globalAppGraph.downloadManager,
                            downloadProvider = globalAppGraph.downloadProvider,
                            readerPrefs = globalAppGraph.readerPreferences,
                            mergedReferences = refs,
                            mergedManga = mergedMap,
                        ),
                    )
                    if (loader is TextPageLoader) {
                        loader.recycle()
                        return@withContext null
                    }
                    val pages = loader.getPages().onEach { it.chapter = readerChapter }
                    LoadedPreviewChapter(targetChapter, loader, pages)
                }
                if (created == null) {
                    chapterStatuses[targetChapter.id] = PreviewChapterStatus.Unsupported
                    isUnsupportedEntry = true
                    return@launch
                }
                loadersByChapterId[targetChapter.id] = created.loader
                if (created.pages.isEmpty()) {
                    chapterStatuses[targetChapter.id] = PreviewChapterStatus.Error(
                        context.getString(KMR.strings.chapter_preview_empty.resourceId),
                    )
                } else {
                    if (prepend) {
                        loadedChapters.add(0, created)
                    } else {
                        loadedChapters.add(created)
                    }
                    chapterStatuses[targetChapter.id] = PreviewChapterStatus.Ready
                }
            } catch (e: Exception) {
                chapterStatuses[targetChapter.id] = PreviewChapterStatus.Error(e.message)
            }
        }
    }

    LaunchedEffect(mangaId, chapterId, retryToken) {
        isInitializing = true
        initError = null
        isUnsupportedEntry = false
        try {
            val loadedData = withContext(Dispatchers.IO) {
                val m = globalAppGraph.getManga.await(mangaId) ?: return@withContext null
                val src = globalAppGraph.sourceManager.getOrStub(m.source)
                val isMerged = isMergedSourceId(m.source)
                val refs = if (isMerged) globalAppGraph.getMergedReferencesById.await(m.id) else emptyList()
                val mMap = if (isMerged) {
                    globalAppGraph.getMergedMangaById.await(m.id).associateBy { it.id }
                } else {
                    null
                }
                val rawChapters = if (isMerged) {
                    globalAppGraph.getMergedChaptersByMangaId.await(m.id, applyFilter = true)
                } else {
                    globalAppGraph.getChaptersByMangaId.await(m.id)
                }
                val sorted = rawChapters.sortedWith(getChapterSort(m, sortDescending = false))
                val defaultMode = globalAppGraph.readerPreferences.defaultReadingMode().get()
                val effectiveMode = if (m.readingMode > 0L) m.readingMode.toInt() else defaultMode
                val isWebtoon = ReadingMode.isWebtoonType(effectiveMode)
                Triple(Triple(m, src, isWebtoon), Pair(refs, mMap), sorted)
            }
            if (loadedData == null) {
                initError = context.getString(KMR.strings.chapter_preview_error.resourceId)
                return@LaunchedEffect
            }
            val (mangaInfo, mergeInfo, sortedChapters) = loadedData
            val (m, src, isWebtoon) = mangaInfo
            val (refs, mMap) = mergeInfo

            manga = m
            source = src
            orderedChapters = sortedChapters
            mergedRefs = refs
            mergedMangaMap = mMap

            if (m.isLightNovel || src is TextSource) {
                isUnsupportedEntry = true
                return@LaunchedEffect
            }
            if (isWebtoon && !userAdjustedSlider) {
                webtoonDetected = true
            }

            val startChapter = sortedChapters.firstOrNull { it.id == chapterId } ?: sortedChapters.firstOrNull()
            if (startChapter == null) {
                initError = context.getString(KMR.strings.chapter_preview_no_chapters.resourceId)
                return@LaunchedEffect
            }
            loadChapterIntoPreview(startChapter, prepend = false, m, src, refs, mMap)
        } catch (e: Exception) {
            initError = e.message ?: context.getString(KMR.strings.chapter_preview_error.resourceId)
        } finally {
            isInitializing = false
        }
    }

    val firstLoadedIndex by remember {
        derivedStateOf {
            val firstId = loadedChapters.firstOrNull()?.chapter?.id ?: return@derivedStateOf -1
            orderedChapters.indexOfFirst { it.id == firstId }
        }
    }
    val lastLoadedIndex by remember {
        derivedStateOf {
            val lastId = loadedChapters.lastOrNull()?.chapter?.id ?: return@derivedStateOf -1
            orderedChapters.indexOfFirst { it.id == lastId }
        }
    }
    val previousChapter by remember {
        derivedStateOf {
            if (firstLoadedIndex > 0) orderedChapters.getOrNull(firstLoadedIndex - 1) else null
        }
    }
    val nextChapter by remember {
        derivedStateOf {
            if (lastLoadedIndex >= 0) orderedChapters.getOrNull(lastLoadedIndex + 1) else null
        }
    }

    val gridState = rememberLazyGridState()

    // Determine currently visible chapter and page for the header & "Open in reader" button.
    val visibleChapterInfo by remember {
        derivedStateOf {
            val firstVisibleKey = gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
            if (firstVisibleKey != null && firstVisibleKey.startsWith("page:")) {
                val parts = firstVisibleKey.split(":")
                val cId = parts.getOrNull(1)?.toLongOrNull()
                val pIdx = parts.getOrNull(2)?.toIntOrNull() ?: 0
                val chap = loadedChapters.firstOrNull { it.chapter.id == cId }?.chapter
                if (chap != null) return@derivedStateOf chap to pIdx
            }
            if (firstVisibleKey != null && firstVisibleKey.startsWith("header:")) {
                val cId = firstVisibleKey.removePrefix("header:").toLongOrNull()
                val chap = loadedChapters.firstOrNull { it.chapter.id == cId }?.chapter
                if (chap != null) return@derivedStateOf chap to 0
            }
            val fallback = loadedChapters.firstOrNull()?.chapter
            if (fallback != null) fallback to 0 else null
        }
    }

    // Automatically append next chapter when scrolling close to the end.
    val shouldLoadNext by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(shouldLoadNext, nextChapter?.id) {
        val nxt = nextChapter ?: return@LaunchedEffect
        val m = manga ?: return@LaunchedEffect
        val s = source ?: return@LaunchedEffect
        if (shouldLoadNext && chapterStatuses[nxt.id] == null) {
            loadChapterIntoPreview(nxt, prepend = false, m, s, mergedRefs, mergedMangaMap)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxWidthDp = maxWidth.value.coerceAtLeast(MIN_TILE_WIDTH_DP)
        val effectiveTileWidthDp = if (!userAdjustedSlider && webtoonDetected) {
            maxWidthDp
        } else {
            tileWidthDp.coerceIn(MIN_TILE_WIDTH_DP, maxWidthDp)
        }
        val columns = max(1, floor(maxWidthDp / effectiveTileWidthDp).toInt())
        val isSingleColumn = columns == 1
        val isSeamlessWebtoon = isSingleColumn && (webtoonDetected || !userAdjustedSlider)
        val spacingDp = if (isSingleColumn) 0.dp else 4.dp
        val decodeMaxWidthPx = if (isSingleColumn) MAX_FULL_DECODE_WIDTH_PX else MAX_THUMB_DECODE_WIDTH_PX

        Scaffold(
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = visibleChapterInfo?.first?.name
                                        ?: manga?.title
                                        ?: stringResource(KMR.strings.action_preview_chapter),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = manga?.title.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { backStack.removeLastOrNull() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = stringResource(MR.strings.action_cancel),
                                )
                            }
                        },
                        actions = {
                            visibleChapterInfo?.let { (chap, pageIdx) ->
                                IconButton(
                                    onClick = {
                                        context.startActivity(
                                            ReaderActivity.newIntent(
                                                context = context,
                                                mangaId = mangaId,
                                                chapterId = chap.id,
                                                page = pageIdx,
                                            ),
                                        )
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                                        contentDescription = stringResource(KMR.strings.chapter_preview_open_reader),
                                    )
                                }
                            }
                        },
                    )
                    if (!isUnsupportedEntry && loadedChapters.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(KMR.strings.chapter_preview_columns, columns),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(48.dp),
                            )
                            Slider(
                                value = effectiveTileWidthDp,
                                onValueChange = { newValue ->
                                    userAdjustedSlider = true
                                    tileWidthDp = newValue
                                },
                                valueRange = MIN_TILE_WIDTH_DP..maxWidthDp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp),
                            )
                        }
                        HorizontalDivider()
                    }
                }
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isInitializing -> CircularProgressIndicator()
                    isUnsupportedEntry -> Text(
                        text = stringResource(KMR.strings.chapter_preview_not_supported),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                    initError != null -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = initError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { retryToken++ }) {
                            Text(stringResource(MR.strings.action_retry))
                        }
                    }
                    loadedChapters.isEmpty() -> {
                        val firstStatus = chapterStatuses.values.firstOrNull()
                        if (firstStatus is PreviewChapterStatus.Error) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Text(
                                    text = firstStatus.message ?: stringResource(KMR.strings.chapter_preview_error),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                TextButton(onClick = { retryToken++ }) {
                                    Text(stringResource(MR.strings.action_retry))
                                }
                            }
                        } else {
                            CircularProgressIndicator()
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                horizontal = if (isSingleColumn) 0.dp else 4.dp,
                                vertical = if (isSingleColumn) 0.dp else 4.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacingDp),
                            horizontalArrangement = Arrangement.spacedBy(spacingDp),
                        ) {
                            previousChapter?.let { prev ->
                                item(
                                    key = "prev:${prev.id}",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    val prevStatus = chapterStatuses[prev.id]
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (prevStatus) {
                                            PreviewChapterStatus.Loading -> CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            else -> TextButton(
                                                onClick = {
                                                    val m = manga ?: return@TextButton
                                                    val s = source ?: return@TextButton
                                                    loadChapterIntoPreview(
                                                        prev,
                                                        prepend = true,
                                                        m,
                                                        s,
                                                        mergedRefs,
                                                        mergedMangaMap,
                                                    )
                                                },
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.KeyboardArrowUp,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(
                                                        KMR.strings.chapter_preview_load_previous,
                                                        prev.name,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            loadedChapters.forEach { loaded ->
                                item(
                                    key = "header:${loaded.chapter.id}",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = loaded.chapter.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "${loaded.pages.size}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                items(
                                    count = loaded.pages.size,
                                    key = { index -> "page:${loaded.chapter.id}:$index" },
                                ) { index ->
                                    val page = loaded.pages[index]
                                    val ratioKey = "${loaded.chapter.id}:${page.index}"
                                    val knownRatio = aspectRatios[ratioKey]
                                    PreviewPageTile(
                                        chapterId = loaded.chapter.id,
                                        page = page,
                                        loader = loaded.loader,
                                        bitmapCache = bitmapCache,
                                        isSingleColumn = isSingleColumn,
                                        showPageBadge = !isSeamlessWebtoon,
                                        maxDecodeWidthPx = decodeMaxWidthPx,
                                        aspectRatio = knownRatio ?: if (isSingleColumn) 0.7f else 0.7f,
                                        onAspectRatioKnown = { ratio ->
                                            if (ratio > 0f && aspectRatios[ratioKey] == null) {
                                                aspectRatios[ratioKey] = ratio
                                                // Auto-switch to seamless 1-col webtoon mode when tall strips appear.
                                                if (!userAdjustedSlider && !webtoonDetected &&
                                                    index < 3 && (1f / ratio) > WEBTOON_ASPECT_THRESHOLD
                                                ) {
                                                    webtoonDetected = true
                                                }
                                            }
                                        },
                                        onClick = {
                                            inspectedPage = InspectedPreviewPage(loaded.chapter, page)
                                        },
                                    )
                                }
                            }

                            nextChapter?.let { nxt ->
                                item(
                                    key = "next:${nxt.id}",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    val nxtStatus = chapterStatuses[nxt.id]
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (nxtStatus) {
                                            PreviewChapterStatus.Loading -> CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            is PreviewChapterStatus.Error -> TextButton(
                                                onClick = {
                                                    val m = manga ?: return@TextButton
                                                    val s = source ?: return@TextButton
                                                    chapterStatuses.remove(nxt.id)
                                                    loadChapterIntoPreview(
                                                        nxt,
                                                        prepend = false,
                                                        m,
                                                        s,
                                                        mergedRefs,
                                                        mergedMangaMap,
                                                    )
                                                },
                                            ) {
                                                Text(stringResource(MR.strings.action_retry))
                                            }
                                            else -> TextButton(
                                                onClick = {
                                                    val m = manga ?: return@TextButton
                                                    val s = source ?: return@TextButton
                                                    loadChapterIntoPreview(
                                                        nxt,
                                                        prepend = false,
                                                        m,
                                                        s,
                                                        mergedRefs,
                                                        mergedMangaMap,
                                                    )
                                                },
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        KMR.strings.chapter_preview_load_next,
                                                        nxt.name,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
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
    }

    // Tap-to-inspect overlay prevents accidental launches into ReaderActivity (which would update history).
    AnimatedVisibility(
        visible = inspectedPage != null,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        inspectedPage?.let { inspected ->
            PreviewInspectOverlay(
                chapter = inspected.chapter,
                page = inspected.page,
                onDismiss = { inspectedPage = null },
                onOpenInReader = {
                    inspectedPage = null
                    context.startActivity(
                        ReaderActivity.newIntent(
                            context = context,
                            mangaId = mangaId,
                            chapterId = inspected.chapter.id,
                            page = inspected.page.index,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun PreviewPageTile(
    chapterId: Long,
    page: ReaderPage,
    loader: PageLoader,
    bitmapCache: LruCache<String, DecodedPreviewBitmap>,
    isSingleColumn: Boolean,
    showPageBadge: Boolean,
    maxDecodeWidthPx: Int,
    aspectRatio: Float,
    onAspectRatioKnown: (Float) -> Unit,
    onClick: () -> Unit,
) {
    val pageStatus by page.statusFlow.collectAsState()
    val cacheKey = "$chapterId:${page.index}:${if (isSingleColumn) "full" else "thumb"}"
    var decoded by remember(cacheKey) { mutableStateOf(bitmapCache.get(cacheKey)) }
    var decodeFailed by remember(cacheKey) { mutableStateOf(false) }

    // Trigger lazy loading only while this tile is composed; scrolling away cancels queued work.
    LaunchedEffect(page, loader) {
        if (page.status != Page.State.Ready && page.status !is Page.State.Error) {
            loader.loadPage(page)
        }
    }

    LaunchedEffect(pageStatus, cacheKey) {
        if (pageStatus == Page.State.Ready && decoded == null) {
            decodeFailed = false
            val result = withContext(Dispatchers.IO) {
                decodePreviewBitmap(page, maxDecodeWidthPx)
            }
            if (result != null) {
                bitmapCache.put(cacheKey, result)
                decoded = result
                onAspectRatioKnown(result.aspectRatio)
            } else {
                decodeFailed = true
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(
                aspectRatio.coerceIn(if (isSingleColumn) 0.08f else 0.35f, 3f),
            )
            .background(
                if (isSingleColumn) Color.Black else MaterialTheme.colorScheme.surfaceContainerLow,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val currentBitmap = decoded?.bitmap
        when {
            currentBitmap != null -> Image(
                bitmap = currentBitmap,
                contentDescription = stringResource(KMR.strings.chapter_preview_page_label, page.number),
                contentScale = if (isSingleColumn) ContentScale.FillWidth else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            pageStatus is Page.State.Error || decodeFailed -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                IconButton(
                    onClick = {
                        decodeFailed = false
                        loader.retryPage(page)
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(MR.strings.action_retry),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            else -> CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
            )
        }

        if (showPageBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = page.number.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun PreviewInspectOverlay(
    chapter: Chapter,
    page: ReaderPage,
    onDismiss: () -> Unit,
    onOpenInReader: () -> Unit,
) {
    var image by remember(page) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(page) { mutableStateOf(false) }

    LaunchedEffect(page) {
        if (page.status == Page.State.Ready) {
            val decoded = withContext(Dispatchers.IO) {
                decodePreviewBitmap(page, MAX_INSPECT_DECODE_WIDTH_PX)
            }
            image = decoded?.bitmap
            failed = decoded == null
        } else {
            failed = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .clickable(onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(MR.strings.action_cancel),
                    tint = Color.White,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chapter.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(KMR.strings.chapter_preview_page_label, page.number),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 64.dp),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = image
            when {
                bmp != null -> Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                failed -> Text(
                    text = stringResource(KMR.strings.chapter_preview_error),
                    color = Color.White.copy(alpha = 0.75f),
                )
                else -> CircularProgressIndicator(color = Color.White)
            }
        }

        Button(
            onClick = onOpenInReader,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(KMR.strings.chapter_preview_open_page, page.number))
        }
    }
}

private fun decodePreviewBitmap(page: ReaderPage, maxWidthPx: Int): DecodedPreviewBitmap? {
    val openStream = page.stream ?: return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream().use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / sampleSize > maxWidthPx * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        }
        val bmp = openStream().use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null
        DecodedPreviewBitmap(
            bitmap = bmp.asImageBitmap(),
            aspectRatio = origW.toFloat() / origH.toFloat(),
            byteCount = bmp.allocationByteCount,
        )
    } catch (_: Exception) {
        null
    }
}
