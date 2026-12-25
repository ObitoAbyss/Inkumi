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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.chapter.model.toDbChapter
import eu.kanade.domain.manga.model.readingMode
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.getChapterSort
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.interactor.GetMergedMangaById
import tachiyomi.domain.manga.interactor.GetMergedReferencesById
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.PullToSwitchContainer
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private const val PREVIEW_CACHE_MAX_BYTES = 24 * 1024 * 1024
private const val MIN_COLUMNS = 1
private const val DEFAULT_COLUMNS = 3
private const val MAX_COLUMNS = 6
private const val WEBTOON_ASPECT_THRESHOLD = 2.0f
private const val MAX_FULL_DECODE_WIDTH_PX = 1080
private const val MAX_THUMB_DECODE_WIDTH_PX = 480
private const val MAX_INSPECT_DECODE_WIDTH_PX = 1600
private const val MAX_DECODE_HEIGHT_PX = 4096

/**
 * Kotatsu-style read-only chapter preview screen.
 * Zero side effects: never writes history, read state, trackers, or lastPageRead.
 */
class ChapterPreviewScreen(
    private val mangaId: Long,
    private val initialChapterId: Long,
) : Screen {

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val getManga = remember { Injekt.get<GetManga>() }
        val getChapters = remember { Injekt.get<GetChaptersByMangaId>() }
        val getMergedRefs = remember { Injekt.get<GetMergedReferencesById>() }
        val getMergedManga = remember { Injekt.get<GetMergedMangaById>() }
        val sourceManager = remember { Injekt.get<SourceManager>() }
        val downloadManager = remember { Injekt.get<DownloadManager>() }
        val downloadProvider = remember { Injekt.get<DownloadProvider>() }
        val readerPreferences = remember { Injekt.get<ReaderPreferences>() }

        var manga by remember { mutableStateOf<Manga?>(null) }
        var chapters by remember { mutableStateOf<List<Chapter>>(emptyList()) }
        var activeChapterId by remember { mutableStateOf(initialChapterId) }
        var loadedState by remember { mutableStateOf<LoadedPreviewChapter?>(null) }
        var loadError by remember { mutableStateOf<String?>(null) }
        var isLoading by remember { mutableStateOf(true) }

        var columns by remember { mutableIntStateOf(DEFAULT_COLUMNS) }
        var userAdjustedSlider by remember { mutableStateOf(false) }
        var webtoonDetected by remember { mutableStateOf(false) }
        var inspectedPage by remember { mutableStateOf<ReaderPage?>(null) }
        val aspectRatios = remember { mutableStateMapOf<String, Float>() }

        val bitmapCache = remember {
            object : LruCache<String, ImageBitmap>(PREVIEW_CACHE_MAX_BYTES) {
                override fun sizeOf(key: String, value: ImageBitmap): Int =
                    value.width * value.height * 4
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                loadedState?.loader?.recycle()
                bitmapCache.evictAll()
            }
        }

        LaunchedEffect(mangaId) {
            val loadedManga = withContext(Dispatchers.IO) { getManga.await(mangaId) }
            manga = loadedManga
            if (loadedManga != null) {
                val sorted = withContext(Dispatchers.IO) {
                    getChapters.await(mangaId)
                        .sortedWith(getChapterSort(loadedManga, sortDescending = false))
                }
                chapters = sorted
                if (sorted.none { it.id == activeChapterId } && sorted.isNotEmpty()) {
                    activeChapterId = sorted.first().id
                }
            } else {
                isLoading = false
            }
        }

        val activeIndex = chapters.indexOfFirst { it.id == activeChapterId }
        val activeChapter = chapters.getOrNull(activeIndex)
        val prevChapter = if (activeIndex > 0) chapters.getOrNull(activeIndex - 1) else null
        val nextChapter = if (activeIndex >= 0 && activeIndex < chapters.lastIndex) {
            chapters.getOrNull(activeIndex + 1)
        } else {
            null
        }

        LaunchedEffect(manga?.id, activeChapterId) {
            val currentManga = manga ?: return@LaunchedEffect
            val targetChapter = chapters.firstOrNull { it.id == activeChapterId } ?: return@LaunchedEffect

            isLoading = true
            loadError = null
            inspectedPage = null
            webtoonDetected = false
            val oldLoader = loadedState?.loader
            loadedState = null
            oldLoader?.recycle()

            val mode = ReadingMode.fromPreference(currentManga.readingMode.toInt())
            val isWebtoonMode = mode == ReadingMode.WEBTOON || mode == ReadingMode.CONTINUOUS_VERTICAL
            if (isWebtoonMode) {
                webtoonDetected = true
            }

            try {
                val result = withContext(Dispatchers.IO) {
                    val source = sourceManager.getOrStub(currentManga.source)
                    val mergedRefs = getMergedRefs.await(currentManga.id)
                    val mergedMap = if (mergedRefs.isNotEmpty()) {
                        getMergedManga.await(currentManga.id).associateBy { it.id }
                    } else {
                        null
                    }
                    val chapterLoader = ChapterLoader(
                        context = context,
                        downloadManager = downloadManager,
                        downloadProvider = downloadProvider,
                        manga = currentManga,
                        source = source,
                        sourceManager = sourceManager,
                        readerPrefs = readerPreferences,
                        mergedReferences = mergedRefs,
                        mergedManga = mergedMap,
                    )
                    val readerChapter = ReaderChapter(targetChapter.toDbChapter())
                    chapterLoader.loadChapter(readerChapter)
                    val pageLoader = readerChapter.pageLoader
                        ?: throw IllegalStateException("No page loader available")
                    val pages = readerChapter.pages.orEmpty()
                    LoadedPreviewChapter(targetChapter, pageLoader, pages)
                }
                loadedState = result
            } catch (e: Throwable) {
                loadError = e.message ?: "Failed to load chapter"
            } finally {
                isLoading = false
            }
        }

        val effectiveColumns = if (!userAdjustedSlider && webtoonDetected) 1 else columns
        val isSingleColumn = effectiveColumns == 1
        val spacingDp = if (isSingleColumn) 0.dp else 4.dp
        val decodeMaxWidthPx = if (isSingleColumn) MAX_FULL_DECODE_WIDTH_PX else MAX_THUMB_DECODE_WIDTH_PX
        val gridState = rememberLazyGridState()

        LaunchedEffect(activeChapterId) {
            gridState.scrollToItem(0)
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = activeChapter?.name ?: stringResource(KMR.strings.action_preview_chapter),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            manga?.title?.let { title ->
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = navigator::pop) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(MR.strings.action_webview_back),
                            )
                        }
                    },
                    actions = {
                        activeChapter?.let { ch ->
                            IconButton(
                                onClick = {
                                    val m = manga ?: return@IconButton
                                    context.startActivity(
                                        ReaderActivity.newIntent(context, m.id, ch.id),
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
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
            ) {
                PullToSwitchContainer(
                    previousLabel = prevChapter?.let { stringResource(KMR.strings.chapter_pull_previous, it.name) },
                    nextLabel = nextChapter?.let { stringResource(KMR.strings.chapter_pull_next, it.name) },
                    releasePreviousLabel = prevChapter?.let { stringResource(KMR.strings.chapter_pull_release, it.name) },
                    releaseNextLabel = nextChapter?.let { stringResource(KMR.strings.chapter_pull_release, it.name) },
                    onTriggerPrevious = { prevChapter?.let { activeChapterId = it.id } },
                    onTriggerNext = { nextChapter?.let { activeChapterId = it.id } },
                    enabled = !isLoading && inspectedPage == null,
                    bottomRevealPadding = 84.dp,
                ) {
                    val loaded = loadedState
                    when {
                        isLoading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        loadError != null -> {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = loadError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        loaded == null || loaded.pages.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(stringResource(KMR.strings.chapter_preview_empty))
                            }
                        }
                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(effectiveColumns),
                                state = gridState,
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
                                        maxDecodeWidthPx = decodeMaxWidthPx,
                                        aspectRatio = knownRatio ?: 0.7f,
                                        onAspectRatioKnown = { ratio ->
                                            if (ratio > 0f && aspectRatios[ratioKey] == null) {
                                                aspectRatios[ratioKey] = ratio
                                                // Only auto-switch to 1-col webtoon from opening pages.
                                                if (index < 3 && !userAdjustedSlider && !webtoonDetected &&
                                                    (1f / ratio) > WEBTOON_ASPECT_THRESHOLD
                                                ) {
                                                    webtoonDetected = true
                                                }
                                            }
                                        },
                                        onClick = { inspectedPage = page },
                                    )
                                }
                                nextChapter?.let { nxt ->
                                    item(
                                        key = "footer:${nxt.id}",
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
                    }
                }

                // Bottom floating column-slider dock
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    tonalElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { prevChapter?.let { activeChapterId = it.id } },
                            enabled = prevChapter != null && !isLoading,
                        ) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = null)
                        }
                        Text(
                            text = stringResource(KMR.strings.chapter_preview_columns, effectiveColumns),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        Slider(
                            value = effectiveColumns,
                            valueRange = MIN_COLUMNS..MAX_COLUMNS,
                            onValueChange = { next ->
                                userAdjustedSlider = true
                                columns = next.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { nextChapter?.let { activeChapterId = it.id } },
                            enabled = nextChapter != null && !isLoading,
                        ) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                        }
                    }
                }

                // Full-page inspect overlay
                AnimatedVisibility(
                    visible = inspectedPage != null && loadedState != null,
                    enter = fadeIn() + slideInVertically { it / 8 },
                    exit = fadeOut() + slideOutVertically { it / 8 },
                ) {
                    val page = inspectedPage ?: return@AnimatedVisibility
                    val loaded = loadedState ?: return@AnimatedVisibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.94f))
                            .clickable { inspectedPage = null },
                    ) {
                        PreviewPageTile(
                            chapterId = loaded.chapter.id,
                            page = page,
                            loader = loaded.loader,
                            bitmapCache = bitmapCache,
                            isSingleColumn = true,
                            maxDecodeWidthPx = MAX_INSPECT_DECODE_WIDTH_PX,
                            aspectRatio = aspectRatios["${loaded.chapter.id}:${page.index}"] ?: 0.7f,
                            onAspectRatioKnown = {},
                            onClick = { inspectedPage = null },
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.Center),
                        )
                        IconButton(
                            onClick = { inspectedPage = null },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null, tint = Color.White)
                        }
                        Button(
                            onClick = {
                                val m = manga ?: return@Button
                                context.startActivity(
                                    ReaderActivity.newIntent(context, m.id, loaded.chapter.id),
                                )
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(16.dp),
                        ) {
                            Text(stringResource(KMR.strings.chapter_preview_open_page, page.number))
                        }
                    }
                }
            }
        }
    }
}

private data class LoadedPreviewChapter(
    val chapter: Chapter,
    val loader: PageLoader,
    val pages: List<ReaderPage>,
)

@Composable
private fun PreviewPageTile(
    chapterId: Long,
    page: ReaderPage,
    loader: PageLoader,
    bitmapCache: LruCache<String, ImageBitmap>,
    isSingleColumn: Boolean,
    maxDecodeWidthPx: Int,
    aspectRatio: Float,
    onAspectRatioKnown: (Float) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cacheKey = "$chapterId:${page.index}:$maxDecodeWidthPx"
    var bitmap by remember(cacheKey) { mutableStateOf(bitmapCache.get(cacheKey)) }
    var failed by remember(cacheKey) { mutableStateOf(false) }

    LaunchedEffect(cacheKey) {
        if (bitmap != null) return@LaunchedEffect
        failed = false
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                if (page.status != Page.State.Ready) {
                    loader.loadPage(page)
                }
                val streamProvider = page.stream ?: return@runCatching null
                val bytes = streamProvider().use { it.readBytes() }
                decodeBoundedBitmap(bytes, maxDecodeWidthPx)
            }.getOrNull()
        }
        if (decoded != null) {
            val img = decoded.asImageBitmap()
            bitmapCache.put(cacheKey, img)
            bitmap = img
            if (decoded.height > 0) {
                onAspectRatioKnown(decoded.width.toFloat() / decoded.height.toFloat())
            }
        } else {
            failed = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio.coerceIn(if (isSingleColumn) 0.08f else 0.35f, 3f))
            .background(Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = stringResource(KMR.strings.chapter_preview_page_label, page.number),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            failed -> {
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = stringResource(KMR.strings.chapter_preview_error),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
            else -> {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
        Surface(
            color = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp),
        ) {
            Text(
                text = page.number.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun decodeBoundedBitmap(bytes: ByteArray, maxWidthPx: Int): android.graphics.Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxWidthPx * 2 ||
        bounds.outHeight / sample > MAX_DECODE_HEIGHT_PX * 2
    ) {
        sample *= 2
    }
    return BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )
}
