@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package eu.kanade.tachiyomi.ui.manga

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import eu.kanade.presentation.reader.ChapterPullContainer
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
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource

private const val PREVIEW_CACHE_MAX_BYTES = 24 * 1024 * 1024
private const val MIN_COLUMNS = 1
private const val DEFAULT_COLUMNS = 3
private const val MAX_COLUMNS = 6
private const val WEBTOON_ASPECT_THRESHOLD = 2.0f
private const val MAX_FULL_DECODE_WIDTH_PX = 1080
private const val MAX_THUMB_DECODE_WIDTH_PX = 480
private const val MAX_INSPECT_DECODE_WIDTH_PX = 1600
private const val MAX_DECODE_HEIGHT_PX = 4096

private data class DecodedPreviewBitmap(
    val bitmap: ImageBitmap,
    val aspectRatio: Float,
    val byteCount: Int,
)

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
 * Shows one chapter at a time with pull-up / pull-down growing-arrow transitions to switch to the
 * next or previous chapter. Uses [PageLoaderRegistry] so online, downloaded, local, and merged
 * chapters all work without writing reading history, `lastPageRead`, read status, or trackers.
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
    var isSwitchingChapter by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var manga by remember { mutableStateOf<Manga?>(null) }
    var source by remember { mutableStateOf<Source?>(null) }
    var orderedChapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
    var mergedRefs by remember { mutableStateOf<List<MergedMangaReference>>(emptyList()) }
    var mergedMangaMap by remember { mutableStateOf<Map<Long, Manga>?>(null) }
    var isUnsupportedEntry by remember { mutableStateOf(false) }

    var activeChapter by remember { mutableStateOf<LoadedPreviewChapter?>(null) }
    val aspectRatios = remember { mutableStateMapOf<String, Float>() }

    // User-adjustable equally spaced column slider state (1..6).
    var userAdjustedSlider by remember { mutableStateOf(false) }
    var mangaIsWebtoon by remember { mutableStateOf(false) }
    var webtoonDetected by remember { mutableStateOf(false) }
    var selectedColumns by remember { mutableIntStateOf(DEFAULT_COLUMNS) }

    var inspectedPage by remember { mutableStateOf<InspectedPreviewPage?>(null) }
    var retryToken by remember { mutableIntStateOf(0) }

    val gridState = rememberLazyGridState()
    var lastScrollIndex by remember { mutableIntStateOf(0) }
    var lastScrollOffset by remember { mutableIntStateOf(0) }
    var showBottomPill by remember { mutableStateOf(true) }

    LaunchedEffect(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset) {
        val currIndex = gridState.firstVisibleItemIndex
        val currOffset = gridState.firstVisibleItemScrollOffset
        if (currIndex == 0 && currOffset <= 8) {
            showBottomPill = true
        } else if (currIndex > lastScrollIndex || (currIndex == lastScrollIndex && currOffset > lastScrollOffset + 12)) {
            showBottomPill = false
        } else if (currIndex < lastScrollIndex || (currIndex == lastScrollIndex && currOffset < lastScrollOffset - 12)) {
            showBottomPill = true
        }
        lastScrollIndex = currIndex
        lastScrollOffset = currOffset
    }

    // Recycle active PageLoader when leaving the preview screen.
    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeChapter?.loader?.recycle() }
            activeChapter = null
            bitmapCache.evictAll()
        }
    }

    fun switchToChapter(
        targetChapter: Chapter,
        targetManga: Manga,
        targetSource: Source,
        refs: List<MergedMangaReference>,
        mergedMap: Map<Long, Manga>?,
    ) {
        if (isSwitchingChapter) return
        isSwitchingChapter = true
        errorMessage = null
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
                    isUnsupportedEntry = true
                    return@launch
                }
                if (created.pages.isEmpty()) {
                    runCatching { created.loader.recycle() }
                    errorMessage = context.getString(KMR.strings.chapter_preview_empty.resourceId)
                    return@launch
                }
                val oldLoader = activeChapter?.loader
                aspectRatios.clear()
                webtoonDetected = mangaIsWebtoon
                activeChapter = created
                runCatching { oldLoader?.recycle() }
                gridState.scrollToItem(0)
            } catch (e: Exception) {
                errorMessage = e.message ?: context.getString(KMR.strings.chapter_preview_error.resourceId)
            } finally {
                isSwitchingChapter = false
            }
        }
    }

    LaunchedEffect(mangaId, chapterId, retryToken) {
        isInitializing = true
        errorMessage = null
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
                val rawMangaMode = m.readingMode.toInt() and ReadingMode.MASK
                val effectiveMode = if (rawMangaMode > 0) rawMangaMode else (defaultMode and ReadingMode.MASK)
                val isWebtoon = ReadingMode.isWebtoonType(effectiveMode)
                Triple(Triple(m, src, isWebtoon), Pair(refs, mMap), sorted)
            }
            if (loadedData == null) {
                errorMessage = context.getString(KMR.strings.chapter_preview_error.resourceId)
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
            mangaIsWebtoon = isWebtoon
            if (isWebtoon && !userAdjustedSlider) {
                webtoonDetected = true
            }

            val startChapter = sortedChapters.firstOrNull { it.id == chapterId } ?: sortedChapters.firstOrNull()
            if (startChapter == null) {
                errorMessage = context.getString(KMR.strings.chapter_preview_no_chapters.resourceId)
                return@LaunchedEffect
            }
            switchToChapter(startChapter, m, src, refs, mMap)
        } catch (e: Exception) {
            errorMessage = e.message ?: context.getString(KMR.strings.chapter_preview_error.resourceId)
        } finally {
            isInitializing = false
        }
    }

    val currentIndex by remember {
        derivedStateOf {
            val id = activeChapter?.chapter?.id ?: return@derivedStateOf -1
            orderedChapters.indexOfFirst { it.id == id }
        }
    }
    val previousChapter by remember {
        derivedStateOf {
            if (currentIndex > 0) orderedChapters.getOrNull(currentIndex - 1) else null
        }
    }
    val nextChapter by remember {
        derivedStateOf {
            if (currentIndex >= 0) orderedChapters.getOrNull(currentIndex + 1) else null
        }
    }

    val firstVisiblePageIndex by remember {
        derivedStateOf {
            val key = gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
            key?.takeIf { it.startsWith("page:") }?.substringAfterLast(":")?.toIntOrNull() ?: 0
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = if (!userAdjustedSlider && webtoonDetected) {
            1
        } else {
            selectedColumns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        }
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
                                    text = activeChapter?.chapter?.name
                                        ?: manga?.title
                                        ?: stringResource(KMR.strings.action_preview_chapter),
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = buildString {
                                    manga?.title?.takeIf { it.isNotBlank() }?.let { append(it) }
                                    activeChapter?.pages?.size?.let { count ->
                                        if (isNotEmpty()) append(" · ")
                                        append("$count")
                                    }
                                }
                                if (subtitle.isNotEmpty()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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
                            activeChapter?.let { loaded ->
                                IconButton(
                                    onClick = {
                                        context.startActivity(
                                            ReaderActivity.newIntent(
                                                context = context,
                                                mangaId = mangaId,
                                                chapterId = loaded.chapter.id,
                                                page = firstVisiblePageIndex,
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
                    HorizontalDivider()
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
                    isInitializing || (isSwitchingChapter && activeChapter == null) -> CircularProgressIndicator()
                    isUnsupportedEntry -> Text(
                        text = stringResource(KMR.strings.chapter_preview_not_supported),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                    errorMessage != null && activeChapter == null -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { retryToken++ }) {
                            Text(stringResource(MR.strings.action_retry))
                        }
                    }
                    activeChapter != null -> {
                        val loaded = activeChapter!!
                        ChapterPullContainer(
                            previousLabel = previousChapter?.let {
                                stringResource(KMR.strings.chapter_pull_previous, it.name)
                            },
                            nextLabel = nextChapter?.let {
                                stringResource(KMR.strings.chapter_pull_next, it.name)
                            },
                            releasePreviousLabel = previousChapter?.let {
                                stringResource(KMR.strings.chapter_pull_release, it.name)
                            },
                            releaseNextLabel = nextChapter?.let {
                                stringResource(KMR.strings.chapter_pull_release, it.name)
                            },
                            onTriggerPrevious = {
                                val prev = previousChapter ?: return@ChapterPullContainer
                                val m = manga ?: return@ChapterPullContainer
                                val s = source ?: return@ChapterPullContainer
                                switchToChapter(prev, m, s, mergedRefs, mergedMangaMap)
                            },
                            onTriggerNext = {
                                val nxt = nextChapter ?: return@ChapterPullContainer
                                val m = manga ?: return@ChapterPullContainer
                                val s = source ?: return@ChapterPullContainer
                                switchToChapter(nxt, m, s, mergedRefs, mergedMangaMap)
                            },
                            enabled = !isSwitchingChapter,
                            bottomRevealPadding = if (showBottomPill) 76.dp else 16.dp,
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = if (isSingleColumn) 0.dp else 4.dp,
                                    end = if (isSingleColumn) 0.dp else 4.dp,
                                    top = if (isSingleColumn) 0.dp else 4.dp,
                                    bottom = 88.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(spacingDp),
                                horizontalArrangement = Arrangement.spacedBy(spacingDp),
                            ) {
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
                                        aspectRatio = knownRatio ?: 0.7f,
                                        onAspectRatioKnown = { ratio ->
                                            if (ratio > 0f && aspectRatios[ratioKey] == null) {
                                                aspectRatios[ratioKey] = ratio
                                                if (!userAdjustedSlider && !webtoonDetected &&
                                                    (1f / ratio) > WEBTOON_ASPECT_THRESHOLD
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

                                nextChapter?.let { nxt ->
                                    item(
                                        key = "footer-hint:${nxt.id}",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 20.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(KMR.strings.chapter_pull_next, nxt.name),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isSwitchingChapter) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        // Floating bottom pill (Option A) with equally spaced column slider + prev/next chapter.
                        AnimatedVisibility(
                            visible = showBottomPill && !isUnsupportedEntry,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                tonalElevation = 6.dp,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    IconButton(
                                        onClick = {
                                            val prev = previousChapter ?: return@IconButton
                                            val m = manga ?: return@IconButton
                                            val s = source ?: return@IconButton
                                            switchToChapter(prev, m, s, mergedRefs, mergedMangaMap)
                                        },
                                        enabled = previousChapter != null && !isSwitchingChapter,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronLeft,
                                            contentDescription = previousChapter?.name,
                                        )
                                    }
                                    Text(
                                        text = "$columns×",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(24.dp),
                                    )
                                    Slider(
                                        value = columns,
                                        onValueChange = { newCols ->
                                            userAdjustedSlider = true
                                            selectedColumns = newCols
                                        },
                                        valueRange = MIN_COLUMNS..MAX_COLUMNS,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp),
                                    )
                                    IconButton(
                                        onClick = {
                                            val nxt = nextChapter ?: return@IconButton
                                            val m = manga ?: return@IconButton
                                            val s = source ?: return@IconButton
                                            switchToChapter(nxt, m, s, mergedRefs, mergedMangaMap)
                                        },
                                        enabled = nextChapter != null && !isSwitchingChapter,
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = nextChapter?.name,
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
        while (origW / sampleSize > maxWidthPx * 2 || origH / sampleSize > MAX_DECODE_HEIGHT_PX) {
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
