@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package eu.kanade.tachiyomi.ui.manga

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.chapter.model.toDbChapter
import eu.kanade.presentation.reader.ChapterPullContainer
import eu.kanade.presentation.util.LocalSharedElementEnabled
import eu.kanade.presentation.util.MangaCoverBoundsTransform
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
import exh.source.isMergedSourceId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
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
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.motion.rememberReducedMotion

private const val PREVIEW_CACHE_MAX_BYTES = 24 * 1024 * 1024
private const val MIN_COLUMNS = 1
private const val DEFAULT_COLUMNS = 3
private const val MAX_COLUMNS = 6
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
    val placeholderBitmap: ImageBitmap?,
    val aspectRatio: Float,
)

private fun previewPageSharedKey(chapterId: Long, pageIndex: Int): String =
    "chapter_preview_page_${chapterId}_$pageIndex"

/**
 * Zero-side-effect chapter preview screen.
 *
 * Shows one chapter at a time with pull-up / pull-down growing-arrow transitions to switch to the
 * next or previous chapter. Uses [PageLoaderRegistry] so online, downloaded, local, and merged
 * chapters all work without writing reading history, `lastPageRead`, read status, or trackers.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun ChapterPreviewScreen(
    mangaId: Long,
    chapterId: Long,
    onDismiss: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val closePreview: () -> Unit = {
        if (onDismiss != null) onDismiss() else backStack.removeLastOrNull()
    }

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

    // User-adjustable equally spaced column slider state (1..6). Always opens in 3 columns.
    var selectedColumns by remember { mutableIntStateOf(DEFAULT_COLUMNS) }

    var inspectedPage by remember { mutableStateOf<InspectedPreviewPage?>(null) }
    var lastInspectedPage by remember { mutableStateOf<InspectedPreviewPage?>(null) }
    LaunchedEffect(inspectedPage) {
        if (inspectedPage != null) {
            lastInspectedPage = inspectedPage
        }
    }
    val sharedElementEnabled = LocalSharedElementEnabled.current && !rememberReducedMotion()
    val reducedMotion = rememberReducedMotion()
    var retryToken by remember { mutableIntStateOf(0) }

    val gridState = rememberLazyGridState()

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
                Triple(Pair(m, src), Pair(refs, mMap), sorted)
            }
            if (loadedData == null) {
                errorMessage = context.getString(KMR.strings.chapter_preview_error.resourceId)
                return@LaunchedEffect
            }
            val (mangaInfo, mergeInfo, sortedChapters) = loadedData
            val (m, src) = mangaInfo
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

    SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (onDismiss != null) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.56f)
                },
            ),
    ) {
        val columns = selectedColumns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        val isSingleColumn = columns == 1
        val spacingDp = if (isSingleColumn) 0.dp else 4.dp
        val decodeMaxWidthPx = if (isSingleColumn) MAX_FULL_DECODE_WIDTH_PX else MAX_THUMB_DECODE_WIDTH_PX

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Detached floating preview sheet
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 8.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(KMR.strings.chapter_preview_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subtitle = buildString {
                                (activeChapter?.chapter?.name ?: manga?.title)?.takeIf { it.isNotBlank() }?.let {
                                    append(it)
                                }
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
                        IconButton(onClick = closePreview) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(MR.strings.action_close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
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
                                    contentBackgroundColor = Color.Transparent,
                                    bottomRevealPadding = 16.dp,
                                ) {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        state = gridState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = if (isSingleColumn) 0.dp else 4.dp,
                                            end = if (isSingleColumn) 0.dp else 4.dp,
                                            top = if (isSingleColumn) 0.dp else 4.dp,
                                            bottom = 16.dp,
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
                                            val isPageInspected = inspectedPage?.let {
                                                it.chapter.id == loaded.chapter.id && it.page.index == page.index
                                            } == true
                                            val tileShape = RoundedCornerShape(4.dp)
                                            val sharedModifier = if (sharedElementEnabled) {
                                                Modifier.sharedElementWithCallerManagedVisibility(
                                                    sharedContentState = rememberSharedContentState(
                                                        key = previewPageSharedKey(loaded.chapter.id, page.index),
                                                    ),
                                                    visible = !isPageInspected,
                                                    boundsTransform = MangaCoverBoundsTransform,
                                                    clipInOverlayDuringTransition = OverlayClip(tileShape),
                                                )
                                            } else {
                                                Modifier
                                            }
                                            PreviewPageTile(
                                                chapterId = loaded.chapter.id,
                                                page = page,
                                                loader = loaded.loader,
                                                bitmapCache = bitmapCache,
                                                isSingleColumn = isSingleColumn,
                                                showPageBadge = true,
                                                maxDecodeWidthPx = decodeMaxWidthPx,
                                                aspectRatio = knownRatio ?: 0.7f,
                                                imageModifier = sharedModifier,
                                                onAspectRatioKnown = { ratio ->
                                                    if (ratio > 0f && aspectRatios[ratioKey] == null) {
                                                        aspectRatios[ratioKey] = ratio
                                                    }
                                                },
                                                onClick = { cachedBitmap, cachedRatio ->
                                                    inspectedPage = InspectedPreviewPage(
                                                        chapter = loaded.chapter,
                                                        page = page,
                                                        placeholderBitmap = cachedBitmap,
                                                        aspectRatio = cachedRatio,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }

                                if (isSwitchingChapter) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Detached Slider Dock bottom bar outside the floating sheet
            if (!isUnsupportedEntry && activeChapter != null) {
                val loaded = activeChapter!!
                ChapterPreviewBottomBar(
                    columns = columns,
                    previousChapterName = previousChapter?.name,
                    nextChapterName = nextChapter?.name,
                    previousEnabled = previousChapter != null && !isSwitchingChapter,
                    nextEnabled = nextChapter != null && !isSwitchingChapter,
                    onPrevious = {
                        val prev = previousChapter ?: return@ChapterPreviewBottomBar
                        val m = manga ?: return@ChapterPreviewBottomBar
                        val s = source ?: return@ChapterPreviewBottomBar
                        switchToChapter(prev, m, s, mergedRefs, mergedMangaMap)
                    },
                    onNext = {
                        val nxt = nextChapter ?: return@ChapterPreviewBottomBar
                        val m = manga ?: return@ChapterPreviewBottomBar
                        val s = source ?: return@ChapterPreviewBottomBar
                        switchToChapter(nxt, m, s, mergedRefs, mergedMangaMap)
                    },
                    onColumnsChange = { newCols ->
                        selectedColumns = newCols
                    },
                    onRead = {
                        context.startActivity(
                            ReaderActivity.newIntent(
                                context = context,
                                mangaId = mangaId,
                                chapterId = loaded.chapter.id,
                                page = firstVisiblePageIndex,
                            ),
                        )
                    },
                )
            }
        }
    }

    // Tap-to-inspect overlay prevents accidental launches into ReaderActivity (which would update history).
    AnimatedVisibility(
        visible = inspectedPage != null,
        enter = fadeIn(animationSpec = if (reducedMotion) tween(0) else tween(200)),
        exit = fadeOut(animationSpec = if (reducedMotion) tween(0) else tween(220)),
    ) {
        val displayed = inspectedPage ?: lastInspectedPage
        displayed?.let { inspected ->
            PreviewInspectOverlay(
                chapter = inspected.chapter,
                page = inspected.page,
                placeholderBitmap = inspected.placeholderBitmap,
                initialAspectRatio = inspected.aspectRatio,
                isOverlayVisible = inspectedPage != null,
                sharedElementEnabled = sharedElementEnabled,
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
}

@Composable
fun ChapterPreviewBottomBar(
    columns: Int,
    previousChapterName: String?,
    nextChapterName: String?,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onColumnsChange: (Int) -> Unit,
    onRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = previousEnabled,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChevronLeft,
                    contentDescription = previousChapterName,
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
                onValueChange = onColumnsChange,
                valueRange = MIN_COLUMNS..MAX_COLUMNS,
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp),
            )
            IconButton(
                onClick = onNext,
                enabled = nextEnabled,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = nextChapterName,
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Button(
                onClick = onRead,
                shape = RoundedCornerShape(percent = 50),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(KMR.strings.chapter_preview_read),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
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
    imageModifier: Modifier = Modifier,
    onAspectRatioKnown: (Float) -> Unit,
    onClick: (ImageBitmap?, Float) -> Unit,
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
            .background(Color.Transparent)
            .clickable { onClick(decoded?.bitmap, decoded?.aspectRatio ?: aspectRatio) },
        contentAlignment = Alignment.Center,
    ) {
        val currentBitmap = decoded?.bitmap
        when {
            currentBitmap != null -> Image(
                bitmap = currentBitmap,
                contentDescription = stringResource(KMR.strings.chapter_preview_page_label, page.number),
                contentScale = if (isSingleColumn) ContentScale.FillWidth else ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(imageModifier),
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

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SharedTransitionScope.PreviewInspectOverlay(
    chapter: Chapter,
    page: ReaderPage,
    placeholderBitmap: ImageBitmap?,
    initialAspectRatio: Float,
    isOverlayVisible: Boolean,
    sharedElementEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenInReader: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var image by remember(chapter.id, page.index) { mutableStateOf(placeholderBitmap) }
    var imageAspectRatio by remember(chapter.id, page.index) {
        mutableFloatStateOf(initialAspectRatio.takeIf { it > 0f } ?: 0.7f)
    }
    var failed by remember(chapter.id, page.index) { mutableStateOf(false) }

    val scaleAnim = remember(chapter.id, page.index) { Animatable(1f) }
    val offsetXAnim = remember(chapter.id, page.index) { Animatable(0f) }
    val offsetYAnim = remember(chapter.id, page.index) { Animatable(0f) }
    var lastMultiTouchMs by remember(chapter.id, page.index) { mutableLongStateOf(0L) }
    var isDismissing by remember(chapter.id, page.index) { mutableStateOf(false) }

    val requestClose: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            if (scaleAnim.value > 1.01f || offsetXAnim.value != 0f || offsetYAnim.value != 0f) {
                scope.launch {
                    coroutineScope {
                        launch { scaleAnim.animateTo(1f, tween(160)) }
                        launch { offsetXAnim.animateTo(0f, tween(160)) }
                        launch { offsetYAnim.animateTo(0f, tween(160)) }
                    }
                    onDismiss()
                }
            } else {
                onDismiss()
            }
        }
    }

    BackHandler(enabled = isOverlayVisible) {
        requestClose()
    }

    LaunchedEffect(chapter.id, page.index) {
        if (page.status == Page.State.Ready) {
            val decoded = withContext(Dispatchers.IO) {
                decodePreviewBitmap(page, MAX_INSPECT_DECODE_WIDTH_PX)
            }
            if (decoded != null) {
                image = decoded.bitmap
                if (decoded.aspectRatio > 0f) {
                    imageAspectRatio = decoded.aspectRatio
                }
                failed = false
            } else if (image == null) {
                failed = true
            }
        } else if (image == null) {
            failed = true
        }
    }

    val heroShape = RoundedCornerShape(4.dp)
    val sharedModifier = if (sharedElementEnabled) {
        Modifier.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(
                key = previewPageSharedKey(chapter.id, page.index),
            ),
            visible = isOverlayVisible,
            boundsTransform = MangaCoverBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(heroShape),
        )
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 64.dp),
            contentAlignment = Alignment.Center,
        ) {
            val viewportW = constraints.maxWidth.toFloat()
            val viewportH = constraints.maxHeight.toFloat()
            val displayRatio = imageAspectRatio.coerceIn(0.1f, 3f)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(chapter.id, page.index, viewportW, viewportH, displayRatio) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                scope.launch {
                                    if (scaleAnim.value > 1.01f) {
                                        coroutineScope {
                                            launch { scaleAnim.animateTo(1f, tween(220)) }
                                            launch { offsetXAnim.animateTo(0f, tween(220)) }
                                            launch { offsetYAnim.animateTo(0f, tween(220)) }
                                        }
                                    } else {
                                        val targetScale = 2.5f
                                        val center = Offset(viewportW / 2f, viewportH / 2f)
                                        val rawOffset = (center - tapOffset) * (targetScale - 1f)
                                        val clamped = clampPreviewZoomOffset(
                                            offset = rawOffset,
                                            scale = targetScale,
                                            containerWidth = viewportW,
                                            containerHeight = viewportH,
                                            aspectRatio = displayRatio,
                                        )
                                        coroutineScope {
                                            launch { scaleAnim.animateTo(targetScale, tween(220)) }
                                            launch { offsetXAnim.animateTo(clamped.x, tween(220)) }
                                            launch { offsetYAnim.animateTo(clamped.y, tween(220)) }
                                        }
                                    }
                                }
                            },
                            onTap = {
                                val elapsed = SystemClock.uptimeMillis() - lastMultiTouchMs
                                if (scaleAnim.value <= 1.01f && elapsed > 300L) {
                                    requestClose()
                                }
                            },
                        )
                    }
                    .pointerInput(chapter.id, page.index, viewportW, viewportH, displayRatio) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var hadMultiTouch = false
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount > 1) {
                                    hadMultiTouch = true
                                    lastMultiTouchMs = SystemClock.uptimeMillis()
                                }
                                if (hadMultiTouch || scaleAnim.value > 1.01f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        val prevScale = scaleAnim.value
                                        val newScale = (prevScale * zoomChange).coerceIn(1f, 5f)
                                        val scaleFactor = if (prevScale > 0f) newScale / prevScale else 1f
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        val center = Offset(viewportW / 2f, viewportH / 2f)
                                        val currentOffset = Offset(offsetXAnim.value, offsetYAnim.value)
                                        val rawOffset = if (centroid != Offset.Unspecified && prevScale > 0f) {
                                            (currentOffset - (centroid - center)) * scaleFactor +
                                                (centroid - center) + panChange
                                        } else {
                                            currentOffset + panChange
                                        }
                                        val clamped = clampPreviewZoomOffset(
                                            offset = rawOffset,
                                            scale = newScale,
                                            containerWidth = viewportW,
                                            containerHeight = viewportH,
                                            aspectRatio = displayRatio,
                                        )
                                        scope.launch {
                                            scaleAnim.snapTo(newScale)
                                            offsetXAnim.snapTo(clamped.x)
                                            offsetYAnim.snapTo(clamped.y)
                                        }
                                        event.changes.forEach { change ->
                                            if (change.pressed) change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val bmp = image
                when {
                    bmp != null -> Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .aspectRatio(displayRatio, matchHeightConstraintsFirst = displayRatio < 1f)
                            .then(sharedModifier)
                            .graphicsLayer {
                                scaleX = scaleAnim.value
                                scaleY = scaleAnim.value
                                translationX = offsetXAnim.value
                                translationY = offsetYAnim.value
                            },
                    )
                    failed -> Text(
                        text = stringResource(KMR.strings.chapter_preview_error),
                        color = Color.White.copy(alpha = 0.75f),
                    )
                    else -> CircularProgressIndicator(color = Color.White)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = requestClose) {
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

private fun clampPreviewZoomOffset(
    offset: Offset,
    scale: Float,
    containerWidth: Float,
    containerHeight: Float,
    aspectRatio: Float,
): Offset {
    if (scale <= 1f || containerWidth <= 0f || containerHeight <= 0f || aspectRatio <= 0f) {
        return Offset.Zero
    }
    val containerAspect = containerWidth / containerHeight
    val contentWidth: Float
    val contentHeight: Float
    if (aspectRatio > containerAspect) {
        contentWidth = containerWidth
        contentHeight = containerWidth / aspectRatio
    } else {
        contentHeight = containerHeight
        contentWidth = containerHeight * aspectRatio
    }
    val maxX = ((contentWidth * scale - containerWidth) / 2f).coerceAtLeast(0f)
    val maxY = ((contentHeight * scale - containerHeight) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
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
