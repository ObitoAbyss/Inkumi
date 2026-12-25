package eu.kanade.tachiyomi.ui.reader.epub

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.history.interactor.UpsertHistory
import tachiyomi.domain.history.model.HistoryUpdate
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.LocalSource
import tachiyomi.source.local.io.Format
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Date
import kotlin.math.roundToInt

// KMK -->
/**
 * Clean, standalone local EPUB reader powered directly by Readium Kotlin Toolkit 3.4.0.
 *
 * Uses Readium's native `EpubNavigatorFragment` and `EpubPreferences` without legacy WebView
 * shims or `!important` CSS hacks.
 */
@OptIn(ExperimentalReadiumApi::class, FlowPreview::class)
class LocalEpubActivity : BaseActivity() {

    private val getManga: GetManga = Injekt.get()
    private val getChapter: GetChapter = Injekt.get()
    private val updateChapter: UpdateChapter = Injekt.get()
    private val upsertHistory: UpsertHistory = Injekt.get()
    private val sourceManager: SourceManager = Injekt.get()
    private val readerPreferences: ReaderPreferences = Injekt.get()

    private lateinit var epubPrefs: LocalEpubPreferences
    private lateinit var assetRetriever: AssetRetriever
    private lateinit var publicationOpener: PublicationOpener

    private var mangaId: Long = -1L
    private var chapterId: Long = -1L
    private var readStartTime: Long = 0L

    private var publication: Publication? = null
    private var navigatorFragment: EpubNavigatorFragment? = null
    private var positions: List<Locator> = emptyList()
    private var positionsByOrder: List<List<Locator>> = emptyList()
    private var flatToc: List<TocItem> = emptyList()

    private val containerId = View.generateViewId()
    private val fragmentTag by lazy { "$FRAGMENT_TAG_PREFIX$containerId" }

    // Compose UI state
    private var isLoading by mutableStateOf(true)
    private var errorMessage by mutableStateOf<String?>(null)
    private var menuVisible by mutableStateOf(false)
    private var showTocSheet by mutableStateOf(false)
    private var showSettingsSheet by mutableStateOf(false)
    private var bookTitle by mutableStateOf("")
    private var sectionTitle by mutableStateOf("")
    private var currentProgression by mutableFloatStateOf(0f)
    private var currentPageIndex by mutableIntStateOf(1)
    private var totalPages by mutableIntStateOf(1)
    private var currentHref: String = ""

    private var isSeeking = false
    private var lastPersistedProgression = -1f

    private val rootView by lazy { FrameLayout(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        mangaId = intent.getLongExtra(EXTRA_MANGA_ID, -1L)
        chapterId = intent.getLongExtra(EXTRA_CHAPTER_ID, -1L)
        if (mangaId == -1L || chapterId == -1L) {
            finish()
            return
        }

        readStartTime = System.currentTimeMillis()
        epubPrefs = LocalEpubPreferences(this)
        val httpClient = DefaultHttpClient()
        assetRetriever = AssetRetriever(contentResolver, httpClient)
        publicationOpener = PublicationOpener(
            publicationParser = DefaultPublicationParser(this, httpClient, assetRetriever, pdfFactory = null),
        )

        val fragmentContainer = FragmentContainerView(this).apply {
            id = containerId
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        val composeOverlay = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setContent {
                TachiyomiTheme {
                    LocalEpubOverlay()
                }
            }
        }
        rootView.addView(fragmentContainer)
        rootView.addView(composeOverlay)
        setContentView(rootView)

        updateSystemBars(visible = menuVisible)
        applyBackgroundChrome(epubPrefs.settings.value.chromeBgColor())

        epubPrefs.settings
            .drop(1)
            .debounce(80)
            .onEach { settings ->
                applyBackgroundChrome(settings.chromeBgColor())
                navigatorFragment?.submitPreferences(settings.toReadiumPreferences())
            }
            .launchIn(lifecycleScope)

        openLocalEpub()
    }

    private fun openLocalEpub() {
        isLoading = true
        errorMessage = null

        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val manga = getManga.await(mangaId) ?: return@withContext null to "Manga not found"
                val chapter = getChapter.await(chapterId) ?: return@withContext null to "Chapter not found"
                val source = sourceManager.get(manga.source) as? LocalSource
                    ?: return@withContext null to "Not a local source"
                val format = runCatching { source.getFormat(chapter.toSChapter()) }.getOrNull()
                if (format !is Format.Epub) {
                    return@withContext null to "File is not a local EPUB"
                }

                val epubUri = format.file.uri
                val absUrl = AbsoluteUrl(epubUri.toString())
                    ?: return@withContext null to "Invalid EPUB URI"

                val asset = assetRetriever.retrieve(absUrl).getOrElse { error ->
                    logcat(LogPriority.ERROR) { "LocalEpub: retrieve failed: ${error.message}" }
                    return@withContext null to error.message
                }
                val pub = publicationOpener.open(asset, allowUserInteraction = false).getOrElse { error ->
                    logcat(LogPriority.ERROR) { "LocalEpub: open failed: ${error.message}" }
                    runCatching { asset.close() }
                    return@withContext null to error.message
                }
                val allPositions = runCatching { pub.positions() }.getOrDefault(emptyList())
                val byOrder = runCatching { pub.positionsByReadingOrder() }.getOrDefault(emptyList())
                Triple(manga.title, pub, Triple(allPositions, byOrder, chapter.name)) to null
            }

            val payload = loaded.first
            if (payload == null) {
                isLoading = false
                errorMessage = loaded.second ?: "Could not open EPUB"
                return@launch
            }
            if (isFinishing || isDestroyed) {
                payload.second.close()
                return@launch
            }

            val (title, pub, meta) = payload
            val (allPos, byOrder, chapterName) = meta
            publication = pub
            positions = allPos
            positionsByOrder = byOrder
            totalPages = allPos.size.coerceAtLeast(1)
            bookTitle = pub.metadata.title?.takeIf { it.isNotBlank() } ?: title
            sectionTitle = chapterName
            flatToc = flattenToc(pub.tableOfContents)

            attachNavigator(pub)
            isLoading = false
        }
    }

    private fun attachNavigator(pub: Publication) {
        val fm = supportFragmentManager
        removeStaleNavigatorFragments(fm)

        val initialLocator = epubPrefs.loadLocatorJson(mangaId, chapterId)
            ?.let { raw -> runCatching { Locator.fromJSON(JSONObject(raw)) }.getOrNull() }

        val factory = EpubNavigatorFactory(pub)
        fm.fragmentFactory = factory.createFragmentFactory(
            initialLocator = initialLocator,
            initialPreferences = epubPrefs.settings.value.toReadiumPreferences(),
            listener = object : EpubNavigatorFragment.Listener {
                override fun onExternalLinkActivated(url: AbsoluteUrl) {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url.toString())))
                    }
                }
            },
        )

        fm.beginTransaction()
            .replace(containerId, EpubNavigatorFragment::class.java, Bundle(), fragmentTag)
            .commitNowAllowingStateLoss()

        val nav = fm.findFragmentByTag(fragmentTag) as? EpubNavigatorFragment ?: return
        navigatorFragment = nav

        // Single-source tap handling: avoids double-firing page turns or menu toggles.
        nav.addInputListener(
            object : InputListener {
                override fun onTap(event: TapEvent): Boolean {
                    val width = rootView.width.takeIf { it > 0 } ?: return false
                    val relX = (event.point.x / width).coerceIn(0f, 1f)
                    val isScroll = epubPrefs.settings.value.scroll
                    when {
                        relX in 0.28f..0.72f -> {
                            toggleMenu()
                            return true
                        }
                        isScroll -> {
                            // Keep side taps toggling menu cleanly in scroll mode instead of jarring jumps.
                            toggleMenu()
                            return true
                        }
                        relX < 0.28f -> {
                            moveBackward()
                            return true
                        }
                        else -> {
                            moveForward()
                            return true
                        }
                    }
                }
            },
        )

        nav.currentLocator
            .onEach { locator ->
                currentHref = locator.href.toString()
                locator.title?.takeIf { it.isNotBlank() }?.let { sectionTitle = it }
                val totalProg = (locator.locations.totalProgression ?: 0.0).toFloat().coerceIn(0f, 1f)
                if (!isSeeking) {
                    currentProgression = totalProg
                }
                val pos = locator.locations.position
                    ?: ((totalProg * totalPages).roundToInt()).coerceIn(1, totalPages)
                currentPageIndex = pos.coerceIn(1, totalPages)

                persistProgress(locator, totalProg)
            }
            .launchIn(lifecycleScope)
    }

    private fun persistProgress(locator: Locator, totalProg: Float) {
        val json = runCatching { locator.toJSON().toString() }.getOrNull() ?: return
        epubPrefs.saveLocatorJson(mangaId, chapterId, json)

        if (kotlin.math.abs(totalProg - lastPersistedProgression) < 0.01f && totalProg < 0.98f) {
            return
        }
        lastPersistedProgression = totalProg
        val pageRead = (totalProg * totalPages).roundToInt().coerceIn(0, totalPages)
        val finished = totalProg >= 0.98f
        lifecycleScope.launchIO {
            updateChapter.await(
                ChapterUpdate(
                    id = chapterId,
                    read = if (finished) true else null,
                    lastPageRead = pageRead.toLong(),
                ),
            )
            upsertHistory.await(
                HistoryUpdate(
                    chapterId = chapterId,
                    readAt = Date(),
                    sessionReadDuration = (System.currentTimeMillis() - readStartTime).coerceAtLeast(0L),
                ),
            )
        }
    }

    private fun toggleMenu() {
        val next = !menuVisible
        menuVisible = next
        updateSystemBars(visible = next)
    }

    private fun updateSystemBars(visible: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applyBackgroundChrome(colorInt: Int) {
        rootView.setBackgroundColor(colorInt)
        window.decorView.setBackgroundColor(colorInt)
        val isLight = android.graphics.Color.luminance(colorInt) > 0.5f
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = isLight
        controller.isAppearanceLightNavigationBars = isLight
    }

    private fun moveForward() {
        val nav = navigatorFragment ?: return
        lifecycleScope.launch { nav.goForward(animated = false) }
    }

    private fun moveBackward() {
        val nav = navigatorFragment ?: return
        lifecycleScope.launch { nav.goBackward(animated = false) }
    }

    private fun jumpSection(delta: Int) {
        val pub = publication ?: return
        val nav = navigatorFragment ?: return
        val order = pub.readingOrder
        if (order.isEmpty()) return
        val normalizedCurr = currentHref.substringBefore('#').trimStart('/')
        val currIndex = order.indexOfFirst {
            it.href.toString().substringBefore('#').trimStart('/') == normalizedCurr
        }.coerceAtLeast(0)
        val targetIndex = (currIndex + delta).coerceIn(0, order.lastIndex)
        if (targetIndex == currIndex) return
        val locator = pub.locatorFromLink(order[targetIndex]) ?: return
        lifecycleScope.launch { nav.go(locator, animated = false) }
    }

    private fun seekToFraction(fraction: Float) {
        val nav = navigatorFragment ?: return
        val clamped = fraction.coerceIn(0f, 1f)
        val target = if (positions.isNotEmpty()) {
            val idx = ((clamped * positions.lastIndex).roundToInt()).coerceIn(0, positions.lastIndex)
            positions[idx]
        } else {
            return
        }
        lifecycleScope.launch { nav.go(target, animated = false) }
    }

    private fun navigateToToc(item: TocItem) {
        val pub = publication ?: return
        val nav = navigatorFragment ?: return
        val locator = pub.locatorFromLink(item.link) ?: return
        showTocSheet = false
        lifecycleScope.launch { nav.go(locator, animated = false) }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val volumeKeysEnabled = readerPreferences.readWithVolumeKeys.get()
        if (volumeKeysEnabled && !menuVisible && event.action == KeyEvent.ACTION_DOWN) {
            val inverted = readerPreferences.readWithVolumeKeysInverted.get()
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (inverted) moveForward() else moveBackward()
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (inverted) moveBackward() else moveForward()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun removeStaleNavigatorFragments(fm: FragmentManager) {
        val stale = fm.fragments.filter { it.tag?.startsWith(FRAGMENT_TAG_PREFIX) == true }
        if (stale.isEmpty()) return
        val tx = fm.beginTransaction()
        stale.forEach { tx.remove(it) }
        if (!fm.isStateSaved) {
            tx.commitNowAllowingStateLoss()
        } else {
            runCatching { tx.commitAllowingStateLoss() }
        }
    }

    override fun onDestroy() {
        removeStaleNavigatorFragments(supportFragmentManager)
        navigatorFragment = null
        publication?.close()
        publication = null
        super.onDestroy()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun LocalEpubOverlay() {
        val settings by epubPrefs.settings.collectAsState()
        val chromeColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f)

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(KMR.strings.epub_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                errorMessage != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(KMR.strings.epub_open_error),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = ::finish) {
                            Text(text = stringResource(tachiyomi.i18n.MR.strings.action_close))
                        }
                    }
                }
            }

            // Top bar
            AnimatedVisibility(
                visible = menuVisible && !isLoading && errorMessage == null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Surface(
                    color = chromeColor,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = ::finish) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = null,
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = bookTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (sectionTitle.isNotBlank()) {
                                Text(
                                    text = sectionTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { showTocSheet = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                                contentDescription = stringResource(KMR.strings.epub_toc),
                            )
                        }
                    }
                }
            }

            // Bottom bar
            AnimatedVisibility(
                visible = menuVisible && !isLoading && errorMessage == null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Surface(
                    color = chromeColor,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { jumpSection(-1) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = stringResource(KMR.strings.epub_prev_section),
                                )
                            }
                            Slider(
                                value = currentProgression,
                                onValueChange = {
                                    isSeeking = true
                                    currentProgression = it
                                },
                                onValueChangeFinished = {
                                    val target = currentProgression
                                    isSeeking = false
                                    seekToFraction(target)
                                },
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { jumpSection(1) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = stringResource(KMR.strings.epub_next_section),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    KMR.strings.epub_page_progress,
                                    currentPageIndex,
                                    totalPages,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                            IconButton(onClick = { showSettingsSheet = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(KMR.strings.epub_settings),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showTocSheet) {
            ModalBottomSheet(
                onDismissRequest = { showTocSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                Text(
                    text = stringResource(KMR.strings.epub_toc),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                HorizontalDivider()
                if (flatToc.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(KMR.strings.epub_toc_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                    ) {
                        items(flatToc) { item ->
                            val isActive = item.link.href.toString().substringBefore('#').trimStart('/') ==
                                currentHref.substringBefore('#').trimStart('/')
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navigateToToc(item) }
                                    .padding(
                                        start = (20 + item.depth * 16).dp,
                                        end = 20.dp,
                                        top = 12.dp,
                                        bottom = 12.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = item.link.title ?: item.link.href.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (showSettingsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                EpubSettingsSheetContent(
                    settings = settings,
                    onUpdate = epubPrefs::update,
                )
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun EpubSettingsSheetContent(
        settings: LocalEpubSettings,
        onUpdate: ((LocalEpubSettings) -> LocalEpubSettings) -> Unit,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(KMR.strings.epub_settings),
                style = MaterialTheme.typography.titleMedium,
            )

            // Reading mode
            Text(text = stringResource(KMR.strings.epub_reading_mode), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.scroll,
                    onClick = { onUpdate { it.copy(scroll = true) } },
                    label = { Text(stringResource(KMR.strings.epub_mode_scroll)) },
                )
                FilterChip(
                    selected = !settings.scroll,
                    onClick = { onUpdate { it.copy(scroll = false) } },
                    label = { Text(stringResource(KMR.strings.epub_mode_paged)) },
                )
            }

            if (!settings.scroll) {
                Text(text = stringResource(KMR.strings.epub_columns), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0 to stringResource(KMR.strings.epub_columns_auto),
                        1 to "1",
                        2 to "2",
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = settings.columnCount == value,
                            onClick = { onUpdate { it.copy(columnCount = value) } },
                            label = { Text(label) },
                        )
                    }
                }
            }

            // Theme
            Text(text = stringResource(KMR.strings.epub_theme), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    EpubTheme.LIGHT to KMR.strings.epub_theme_light,
                    EpubTheme.SEPIA to KMR.strings.epub_theme_sepia,
                    EpubTheme.DARK to KMR.strings.epub_theme_dark,
                    EpubTheme.AMOLED to KMR.strings.epub_theme_amoled,
                ).forEach { (theme, labelRes) ->
                    FilterChip(
                        selected = settings.theme == theme,
                        onClick = { onUpdate { it.copy(theme = theme) } },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            // Font family
            Text(text = stringResource(KMR.strings.epub_font_family), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    EpubFontOption.PUBLISHER to KMR.strings.epub_font_default,
                    EpubFontOption.SERIF to KMR.strings.epub_font_serif,
                    EpubFontOption.SANS_SERIF to KMR.strings.epub_font_sans,
                    EpubFontOption.LITERATA to KMR.strings.epub_font_literata,
                    EpubFontOption.ATKINSON to KMR.strings.epub_font_atkinson,
                    EpubFontOption.OPEN_DYSLEXIC to KMR.strings.epub_font_dyslexic,
                ).forEach { (font, labelRes) ->
                    FilterChip(
                        selected = settings.font == font,
                        onClick = { onUpdate { it.copy(font = font) } },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            // Font size
            LabeledSlider(
                label = stringResource(KMR.strings.epub_font_size),
                valueLabel = "${(settings.fontSize * 100).roundToInt()}%",
                value = settings.fontSize.toFloat(),
                range = 0.7f..2.2f,
                onValueChange = { v -> onUpdate { it.copy(fontSize = v.toDouble()) } },
            )

            // Line height
            LabeledSlider(
                label = stringResource(KMR.strings.epub_line_height),
                valueLabel = String.format("%.1f", settings.lineHeight),
                value = settings.lineHeight.toFloat(),
                range = 1.0f..2.4f,
                onValueChange = { v -> onUpdate { it.copy(lineHeight = v.toDouble()) } },
            )

            // Margins
            LabeledSlider(
                label = stringResource(KMR.strings.epub_page_margins),
                valueLabel = String.format("%.2f", settings.pageMargins),
                value = settings.pageMargins.toFloat(),
                range = 0.5f..2.5f,
                onValueChange = { v -> onUpdate { it.copy(pageMargins = v.toDouble()) } },
            )

            // Text alignment
            Text(text = stringResource(KMR.strings.epub_text_align), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    EpubAlignOption.START to KMR.strings.epub_align_start,
                    EpubAlignOption.JUSTIFY to KMR.strings.epub_align_justify,
                    EpubAlignOption.LEFT to KMR.strings.epub_align_left,
                ).forEach { (align, labelRes) ->
                    FilterChip(
                        selected = settings.textAlign == align,
                        onClick = { onUpdate { it.copy(textAlign = align) } },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            // Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = stringResource(KMR.strings.epub_hyphens), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = settings.hyphens,
                    onCheckedChange = { checked -> onUpdate { it.copy(hyphens = checked) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.epub_publisher_styles),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(
                    checked = settings.publisherStyles,
                    onCheckedChange = { checked -> onUpdate { it.copy(publisherStyles = checked) } },
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    @Composable
    private fun LabeledSlider(
        label: String,
        valueLabel: String,
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        onValueChange: (Float) -> Unit,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
            )
        }
    }

    private data class TocItem(val link: Link, val depth: Int)

    private fun flattenToc(links: List<Link>, depth: Int = 0): List<TocItem> = buildList {
        links.forEach { link ->
            add(TocItem(link, depth))
            if (link.children.isNotEmpty()) {
                addAll(flattenToc(link.children, depth + 1))
            }
        }
    }

    companion object {
        private const val EXTRA_MANGA_ID = "manga_id"
        private const val EXTRA_CHAPTER_ID = "chapter_id"
        private const val FRAGMENT_TAG_PREFIX = "readium_local_epub_"

        fun newIntent(context: Context, mangaId: Long, chapterId: Long): Intent =
            Intent(context, LocalEpubActivity::class.java).apply {
                putExtra(EXTRA_MANGA_ID, mangaId)
                putExtra(EXTRA_CHAPTER_ID, chapterId)
            }
    }
}
// KMK <--
