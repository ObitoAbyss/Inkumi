package eu.kanade.tachiyomi.ui.reader.viewer.novel

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PointF
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.loader.TextPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.NovelTypographyPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.shouldPersistReadingPosition
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.DisabledNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.EdgeNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.KindlishNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.LNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.RightAndLeftNavigation
import eu.kanade.tachiyomi.util.system.readerBackgroundColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import tachiyomi.core.common.util.system.logcat
import kotlin.math.roundToInt
import org.readium.r2.navigator.preferences.Color as ReadiumColor

/**
 * EPUB viewer backed by the Readium Kotlin Toolkit (`EpubNavigatorFragment`).
 *
 * Keeps Inkumi's own chrome, theme, typography settings, built-in & user fonts, custom CSS/JS,
 * highlights, auto-scroll, TTS, tap zones, TOC sheet, in-book search, seekbar, and progress
 * overlay — while delegating fast random-access archive streaming, layout, pagination, and
 * continuous scrolling to Readium.
 */
@OptIn(ExperimentalReadiumApi::class)
internal class ReadiumEpubViewer(
    private val activity: ReaderActivity,
    private val epubUri: Uri,
    override val chapterLoader: TextPageLoader?,
    private val readerPrefs: ReaderPreferences,
    private val novelPrefs: NovelTypographyPreferences,
) : BookViewer {

    private val containerId = View.generateViewId()
    private val fragmentTag = "readium_epub_navigator_$containerId"

    private val rootContainer = FrameLayout(activity)
    private val fragmentContainer = FragmentContainerView(activity).apply {
        id = containerId
        layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
    }
    private val loadingSpinner = ProgressBar(activity).apply {
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        )
    }
    private val errorLabel = TextView(activity).apply {
        visibility = View.GONE
        gravity = Gravity.CENTER
        setPadding(48, 48, 48, 48)
        setTextColor(Color.WHITE)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        )
    }

    init {
        rootContainer.addView(fragmentContainer)
        rootContainer.addView(loadingSpinner)
        rootContainer.addView(errorLabel)
        updateRootBackground()
    }

    private var chapters: ViewerChapters? = null
    private var publication: Publication? = null
    private var navigator: EpubNavigatorFragment? = null
    private var openJob: Job? = null
    private var locatorJob: Job? = null
    private var prefsJob: Job? = null
    private var extraPrefsJob: Job? = null
    private var autoScrollJob: Job? = null
    private var ttsJob: Job? = null
    private var currentLocator: Locator? = null
    private var lastInjectedDocument: String? = null
    private var lastCustomJsDocument: String? = null
    private var speakAfterTurn = false
    private var isDestroyed = false

    private val userFontCssCache = mutableMapOf<String, String>()

    private val tts: NovelTts by lazy {
        NovelTts(
            context = activity,
            main = { r -> rootContainer.post(r) },
            onDocumentEnd = {
                if (isDestroyed || !novelPrefs.ttsEnabled.get()) return@NovelTts
                if (hasNextSection) {
                    speakAfterTurn = true
                    nextSection()
                } else {
                    novelPrefs.ttsEnabled.set(false)
                }
            },
        )
    }

    private val httpClient by lazy { DefaultHttpClient() }
    private val assetRetriever by lazy { AssetRetriever(activity.contentResolver, httpClient) }
    private val publicationOpener by lazy {
        PublicationOpener(
            publicationParser = DefaultPublicationParser(
                context = activity.applicationContext,
                httpClient = httpClient,
                assetRetriever = assetRetriever,
                pdfFactory = null,
            ),
        )
    }

    override val isVertical: Boolean
        get() = novelPrefs.pageMode == NovelPageLayout.PageMode.CONTINUOUS

    override val currentReaderPage: ReaderPage?
        get() {
            val pages = chapters?.currChapter?.pages ?: return null
            val href = currentDocument ?: return pages.firstOrNull()
            return pages.firstOrNull { it.textPage?.url == href || href.endsWith(it.textPage?.url ?: "\u0000") }
                ?: pages.firstOrNull()
        }

    override var currentDocument: String? = null
        private set

    override var currentSectionName: String? by mutableStateOf(null)
        private set

    override var bookProgressPercent by mutableStateOf<Int?>(null)
        private set

    override var scrollFraction by mutableStateOf(0f)
        private set

    override var chapterPage by mutableStateOf<NovelChapterPage?>(null)
        private set

    override var typography by mutableStateOf(effectiveTypography())
        private set

    override val hasNextSection: Boolean
        get() {
            val pub = publication ?: return false
            val idx = currentReadingOrderIndex(pub)
            return idx >= 0 && idx < pub.readingOrder.lastIndex
        }

    override val hasPreviousSection: Boolean
        get() {
            val pub = publication ?: return false
            val idx = currentReadingOrderIndex(pub)
            return idx > 0
        }

    override fun getView(): View = rootContainer

    override fun setChapters(chapters: ViewerChapters) {
        val chapterChanged = this.chapters?.currChapter?.chapter?.url != chapters.currChapter.chapter.url
        this.chapters = chapters
        if (publication == null && openJob?.isActive != true) {
            openPublication(chapters)
        } else if (chapterChanged && publication != null) {
            restoreSavedLocator(chapters)
        }
    }

    private fun openPublication(chapters: ViewerChapters) {
        loadingSpinner.visibility = View.VISIBLE
        errorLabel.visibility = View.GONE

        openJob = activity.lifecycleScope.launch {
            val urlString = epubUri.toString()
            val absUrl = AbsoluteUrl(urlString)
            if (absUrl == null) {
                showError("Invalid EPUB URI: $urlString")
                return@launch
            }

            val opened = withContext(Dispatchers.IO) {
                val asset = assetRetriever.retrieve(absUrl).getOrElse { error ->
                    logcat(LogPriority.ERROR) { "Readium: retrieve failed for $urlString: ${error.message}" }
                    return@withContext null to error.message
                }
                val pub = publicationOpener.open(asset, allowUserInteraction = false).getOrElse { error ->
                    logcat(LogPriority.ERROR) { "Readium: open failed for $urlString: ${error.message}" }
                    return@withContext null to error.message
                }
                pub to null
            }

            if (isDestroyed) {
                opened.first?.close()
                return@launch
            }

            val pub = opened.first
            if (pub == null) {
                showError(opened.second ?: "Failed to open EPUB")
                return@launch
            }

            publication = pub
            attachNavigator(pub, chapters)
        }
    }

    private fun attachNavigator(pub: Publication, chapters: ViewerChapters) {
        val initialLocator = loadSavedLocator(chapters.currChapter.chapter.url)
        val fragmentConfig = EpubNavigatorFragment.Configuration().apply {
            servedAssets += "novel-fonts/.*"
            NovelBuiltinFonts.all.forEach { family ->
                addFontFamilyDeclaration(FontFamily(family.name)) {
                    addFontFace {
                        addSource(family.asset, preload = false)
                        setFontStyle(FontStyle.NORMAL)
                    }
                }
            }
        }
        val factory = EpubNavigatorFactory(pub)
        val initialPrefs = buildReadiumPreferences()

        val fm = activity.supportFragmentManager
        fm.fragmentFactory = factory.createFragmentFactory(
            initialLocator = initialLocator,
            initialPreferences = initialPrefs,
            listener = object : EpubNavigatorFragment.Listener {
                override fun onExternalLinkActivated(url: AbsoluteUrl) {
                    runCatching {
                        activity.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())),
                        )
                    }
                }
            },
            configuration = fragmentConfig,
        )

        fm.beginTransaction()
            .replace(containerId, EpubNavigatorFragment::class.java, Bundle(), fragmentTag)
            .commitNowAllowingStateLoss()

        val nav = fm.findFragmentByTag(fragmentTag) as? EpubNavigatorFragment
        navigator = nav
        loadingSpinner.visibility = View.GONE

        if (nav == null) {
            showError("Could not initialize EPUB navigator")
            return
        }

        nav.addInputListener(
            object : InputListener {
                override fun onTap(event: TapEvent): Boolean {
                    handleTap(event.point)
                    return true
                }
            },
        )

        observeLocator(nav, chapters)
        observePreferences(nav)
        observeExtraFeatures(nav, chapters)
    }

    private fun observeLocator(nav: EpubNavigatorFragment, chapters: ViewerChapters) {
        locatorJob?.cancel()
        locatorJob = activity.lifecycleScope.launch {
            nav.currentLocator.collectLatest { locator ->
                currentLocator = locator
                val href = locator.href.toString()
                val docChanged = href != currentDocument
                currentDocument = href
                currentSectionName = locator.title?.takeIf { it.isNotBlank() }
                    ?: publication?.readingOrder?.firstOrNull {
                        it.href.toString() == href
                    }?.title?.takeIf { it.isNotBlank() }
                    ?: href.substringAfterLast('/')
                val docProg = locator.locations.progression
                if (docProg != null) {
                    scrollFraction = docProg.toFloat().coerceIn(0f, 1f)
                }
                val totalProg = locator.locations.totalProgression
                if (totalProg != null) {
                    bookProgressPercent = (totalProg * 100.0).roundToInt().coerceIn(0, 100)
                }
                if (shouldPersistReadingPosition(activity.viewModel.incognitoMode)) {
                    saveLocator(chapters.currChapter.chapter.url, locator)
                }
                currentReaderPage?.let { activity.onPageSelected(it) }

                if (docChanged || lastInjectedDocument != href) {
                    lastInjectedDocument = href
                    applyExtraCssAndFeatures(nav, chapters.currChapter.chapter.url, href)
                    if (speakAfterTurn && novelPrefs.ttsEnabled.get()) {
                        speakAfterTurn = false
                        speakCurrentDocument(nav)
                    }
                }
            }
        }
    }

    private fun observePreferences(nav: EpubNavigatorFragment) {
        prefsJob?.cancel()
        prefsJob = activity.lifecycleScope.launch {
            merge(
                novelPrefs.changes(),
                novelPrefs.pageModePref.changes(),
                novelPrefs.ignorePublisherCss.changes(),
                readerPrefs.readerTheme().changes(),
            ).collectLatest {
                typography = effectiveTypography()
                updateRootBackground()
                nav.submitPreferences(buildReadiumPreferences())
                val chapterUrl = chapters?.currChapter?.chapter?.url
                val href = currentDocument
                if (chapterUrl != null && href != null) {
                    applyExtraCssAndFeatures(nav, chapterUrl, href)
                }
            }
        }
    }

    private fun observeExtraFeatures(nav: EpubNavigatorFragment, chapters: ViewerChapters) {
        extraPrefsJob?.cancel()
        extraPrefsJob = activity.lifecycleScope.launch {
            merge(
                novelPrefs.showImages.changes().drop(1),
                novelPrefs.customCssEnabled.changes().drop(1),
                novelPrefs.customCss.changes().drop(1),
                novelPrefs.highlightsEnabled.changes().drop(1),
            ).collectLatest {
                currentDocument?.let { href ->
                    applyExtraCssAndFeatures(nav, chapters.currChapter.chapter.url, href)
                }
            }
        }

        autoScrollJob?.cancel()
        autoScrollJob = activity.lifecycleScope.launch {
            merge(
                novelPrefs.autoScrollEnabled.changes(),
                novelPrefs.autoScrollSpeedDp.changes(),
            ).collectLatest {
                syncAutoScroll(nav)
            }
        }

        ttsJob?.cancel()
        ttsJob = activity.lifecycleScope.launch {
            merge(
                novelPrefs.ttsEnabled.changes(),
                novelPrefs.ttsRate.changes(),
            ).collectLatest {
                if (novelPrefs.ttsEnabled.get()) {
                    speakCurrentDocument(nav)
                } else {
                    speakAfterTurn = false
                    tts.stop()
                }
            }
        }
    }

    /**
     * Injects Inkumi's extra CSS rules (bold/italic overrides, text shadow/outline, force dark
     * neutralizer, hide images, link accent, user-imported font `@font-face`, custom CSS),
     * plus custom JS (once per document), highlights, and auto-scroll engine.
     */
    private fun applyExtraCssAndFeatures(
        nav: EpubNavigatorFragment,
        chapterUrl: String,
        href: String,
    ) {
        val t = effectiveTypography().sanitized()
        val extraCss = buildExtraCss(t)
        val script = buildString {
            appendLine("(function(){")
            appendLine("  var old = document.getElementById('kmk-readium-extra');")
            appendLine("  if (old && old.parentNode) old.parentNode.removeChild(old);")
            if (extraCss.isNotBlank()) {
                appendLine("  var s = document.createElement('style');")
                appendLine("  s.id = 'kmk-readium-extra';")
                appendLine("  s.textContent = ${NovelScrollBridge.quoteForJs(extraCss)};")
                appendLine("  if (document.head) document.head.appendChild(s);")
            }
            appendLine("})();")
        }

        activity.lifecycleScope.launch {
            runCatching { nav.evaluateJavascript(script) }

            // Auto-scroll engine (continuous mode only)
            if (novelPrefs.pageMode == NovelPageLayout.PageMode.CONTINUOUS) {
                runCatching { nav.evaluateJavascript(NovelAutoScroll.ENGINE_SCRIPT) }
                syncAutoScroll(nav)
            }

            // Stored highlights
            if (novelPrefs.highlightsEnabled.get()) {
                val saved = novelPrefs.highlights(chapterUrl)
                if (saved.isNotEmpty()) {
                    runCatching { nav.evaluateJavascript(NovelHighlights.ENGINE_SCRIPT) }
                    runCatching {
                        nav.evaluateJavascript(NovelHighlights.applyScript(NovelHighlights.encode(saved)))
                    }
                }
            }

            // User custom JS (runs once per document load)
            if (novelPrefs.customJsEnabled.get() && lastCustomJsDocument != href) {
                val js = novelPrefs.customJs.get()
                if (js.isNotBlank()) {
                    lastCustomJsDocument = href
                    runCatching { nav.evaluateJavascript(js) }
                }
            }
        }
    }

    private fun buildExtraCss(t: NovelTypography): String = buildString {
        // User-imported font (@font-face)
        if (t.fontFamily.startsWith(NovelFonts.PREFIX)) {
            val css = userFontCssCache.getOrPut(t.fontFamily) {
                NovelFonts.load(activity, t.fontFamily)?.let { NovelFonts.faceCss(t.fontFamily, it) }.orEmpty()
            }
            if (css.isNotBlank()) {
                appendLine(css)
                val quoted = "\"${t.fontFamily.replace("\"", "")}\""
                appendLine("html, body, p, div, span, li, td, th, blockquote { font-family: $quoted !important; }")
            }
        }

        // Bold / italic overrides
        t.boldText?.let {
            appendLine(
                "body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small " +
                    "{ font-weight: ${if (it) 700 else 400} !important; }",
            )
        }
        t.italicText?.let {
            appendLine(
                "body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small " +
                    "{ font-style: ${if (it) "italic" else "normal"} !important; }",
            )
        }
        t.textShadow?.let {
            appendLine(
                "body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small " +
                    "{ text-shadow: ${if (it) "0.04em 0.04em 0.07em" else "none"} !important; }",
            )
        }
        t.textOutline?.let {
            appendLine(
                "body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small " +
                    "{ -webkit-text-stroke: ${if (it) "0.3px currentColor" else "0 currentColor"} !important; }",
            )
        }

        // Force dark neutralizer (keep images/SVGs un-inverted)
        if (t.forceDark == true) {
            appendLine(
                "*:not(html):not(body):not(img):not(svg):not(video):not(picture):not(source) " +
                    "{ background-color: transparent !important; }",
            )
            t.effectiveFontColor?.let { fg ->
                appendLine("h1, h2, h3, h4, h5, h6, p, div, span, li { color: $fg !important; }")
            }
            // Harmonious readable link color on dark canvas
            appendLine("a, a:link, a:visited { color: #ffab66 !important; }")
        }

        // Hide illustrations toggle
        if (!novelPrefs.showImages.get()) {
            appendLine("img, svg:has(> image), video { display: none !important; }")
        }

        // Reader's custom CSS (last so it always wins)
        if (novelPrefs.customCssEnabled.get()) {
            val custom = novelPrefs.customCss.get()
            if (custom.isNotBlank()) appendLine(custom)
        }
    }

    private fun syncAutoScroll(nav: EpubNavigatorFragment) {
        val enabled = novelPrefs.autoScrollEnabled.get() &&
            novelPrefs.pageMode == NovelPageLayout.PageMode.CONTINUOUS
        val pxPerSecond = novelPrefs.autoScrollSpeedDp.get() * activity.resources.displayMetrics.density
        activity.lifecycleScope.launch {
            if (enabled) {
                runCatching { nav.evaluateJavascript(NovelAutoScroll.startScript(pxPerSecond)) }
            } else {
                runCatching { nav.evaluateJavascript(NovelAutoScroll.STOP_SCRIPT) }
            }
        }
    }

    private fun speakCurrentDocument(nav: EpubNavigatorFragment) {
        activity.lifecycleScope.launch {
            val raw = runCatching {
                nav.evaluateJavascript("(document.body && document.body.innerText) || ''")
            }.getOrNull()
            val text = NovelScrollBridge.string(raw) ?: return@launch
            if (text.isBlank()) {
                if (hasNextSection) {
                    speakAfterTurn = true
                    nextSection()
                }
                return@launch
            }
            tts.start(text, novelPrefs.ttsRate.get())
        }
    }

    private fun effectiveTypography(): NovelTypography {
        val raw = runCatching { novelPrefs.typography() }.getOrDefault(NovelTypography.DEFAULT)
        if (raw.backgroundColor != null) return raw
        val fromTheme = NovelReaderTheme.backgroundHex(
            activity.readerBackgroundColor(readerPrefs.readerTheme().get()),
        ) ?: return raw
        return raw.copy(backgroundColor = fromTheme)
    }

    private fun updateRootBackground() {
        val bgHex = effectiveTypography().effectiveBackgroundColor
        val colorInt = bgHex?.let { runCatching { Color.parseColor(it) }.getOrNull() }
            ?: activity.readerBackgroundColor(readerPrefs.readerTheme().get())
        rootContainer.setBackgroundColor(colorInt)
        errorLabel.setTextColor(
            if (isDarkColor(colorInt)) Color.WHITE else Color.BLACK,
        )
    }

    private fun buildReadiumPreferences(): EpubPreferences {
        val t = effectiveTypography().sanitized()
        val mode = novelPrefs.pageMode
        val bgInt = t.effectiveBackgroundColor?.let { runCatching { Color.parseColor(it) }.getOrNull() }
        val fgInt = t.effectiveFontColor?.let { runCatching { Color.parseColor(it) }.getOrNull() }
        val isDark = t.forceDark == true || (bgInt != null && isDarkColor(bgInt))

        val family = t.fontFamily.trim().takeIf { it.isNotBlank() }?.let { raw ->
            when {
                raw.equals("serif", ignoreCase = true) -> FontFamily.SERIF
                raw.equals("sans-serif", ignoreCase = true) -> FontFamily.SANS_SERIF
                raw.equals("monospace", ignoreCase = true) -> FontFamily.MONOSPACE
                raw.equals("cursive", ignoreCase = true) -> FontFamily.CURSIVE
                raw.startsWith(NovelBuiltinFonts.PREFIX) -> FontFamily(raw.removePrefix(NovelBuiltinFonts.PREFIX))
                else -> FontFamily(raw.substringAfter('/'))
            }
        }

        val scale = (t.effectiveFontSizePt / 14f).toDouble().coerceIn(0.5, 4.0)
        val marginScale = ((t.marginLeft + t.marginRight) * 5.0).coerceIn(0.5, 4.0)

        return EpubPreferences(
            backgroundColor = bgInt?.let { ReadiumColor(it) },
            textColor = fgInt?.let { ReadiumColor(it) },
            theme = when {
                isDark -> Theme.DARK
                t.backgroundColor?.equals("#f4ecd8", ignoreCase = true) == true -> Theme.SEPIA
                else -> Theme.LIGHT
            },
            scroll = (mode == NovelPageLayout.PageMode.CONTINUOUS),
            columnCount = if (mode == NovelPageLayout.PageMode.DOUBLE) ColumnCount.TWO else ColumnCount.AUTO,
            fontFamily = family,
            fontSize = scale,
            lineHeight = t.lineSpacing.toDouble().coerceIn(1.0, 2.5),
            paragraphSpacing = t.paragraphSpacing.toDouble().coerceIn(0.0, 2.0),
            letterSpacing = t.fontSpacing.toDouble().coerceIn(0.0, 0.5),
            wordSpacing = t.wordSpacing.toDouble().coerceIn(0.0, 1.0),
            pageMargins = marginScale,
            textAlign = t.justified?.let { if (it) TextAlign.JUSTIFY else TextAlign.LEFT },
            hyphens = t.hyphenation,
            verticalText = t.verticalWriting,
            publisherStyles = !novelPrefs.ignorePublisherCss.get(),
        )
    }

    private fun handleTap(point: PointF) {
        val w = rootContainer.width.takeIf { it > 0 } ?: return
        val h = rootContainer.height.takeIf { it > 0 } ?: return
        val isContinuous = novelPrefs.pageMode == NovelPageLayout.PageMode.CONTINUOUS
        val navMode = if (isContinuous) {
            readerPrefs.navigationModeWebtoon().get()
        } else {
            readerPrefs.navigationModePager().get()
        }
        val invertMode = if (isContinuous) {
            readerPrefs.webtoonNavInverted().get()
        } else {
            readerPrefs.pagerNavInverted().get()
        }
        val navigatorPolicy: ViewerNavigation = when (navMode) {
            0 -> {
                val relX = point.x / w
                val relY = point.y / h
                if (relX in 0.3f..0.7f && relY in 0.3f..0.7f) {
                    activity.toggleMenu()
                } else if (relY < 0.3f || relX < 0.3f) {
                    previousSection()
                } else {
                    nextSection()
                }
                return
            }
            1 -> LNavigation()
            2 -> KindlishNavigation()
            3 -> EdgeNavigation()
            4 -> RightAndLeftNavigation()
            5 -> DisabledNavigation()
            else -> LNavigation()
        }
        navigatorPolicy.invertMode = invertMode
        val pos = PointF(point.x / w, point.y / h)
        when (navigatorPolicy.getAction(pos)) {
            ViewerNavigation.NavigationRegion.MENU -> activity.toggleMenu()
            ViewerNavigation.NavigationRegion.NEXT,
            ViewerNavigation.NavigationRegion.RIGHT,
            -> nextSection()
            ViewerNavigation.NavigationRegion.PREV,
            ViewerNavigation.NavigationRegion.LEFT,
            -> previousSection()
        }
    }

    override fun moveToPage(page: ReaderPage) {
        val targetUrl = page.textPage?.url ?: return
        jumpTo(targetUrl, null)
    }

    override fun moveForward() = nextSection()

    override fun moveBackward() = previousSection()

    override fun nextSection() {
        val nav = navigator ?: return
        activity.lifecycleScope.launch {
            nav.goForward(animated = false)
        }
    }

    override fun previousSection() {
        val nav = navigator ?: return
        activity.lifecycleScope.launch {
            nav.goBackward(animated = false)
        }
    }

    override fun jumpTo(document: String, fragment: String?) {
        val pub = publication ?: return
        val nav = navigator ?: return
        val normalized = document.removePrefix("/")
        val link: Link = pub.readingOrder.firstOrNull {
            val href = it.href.toString().removePrefix("/")
            href == normalized || href.endsWith(normalized) || normalized.endsWith(href)
        } ?: return

        val baseLocator = pub.locatorFromLink(link) ?: return
        val locator = if (!fragment.isNullOrBlank()) {
            baseLocator.copy(
                locations = baseLocator.locations.copy(
                    fragments = listOf(fragment),
                ),
            )
        } else {
            baseLocator
        }
        activity.lifecycleScope.launch {
            nav.go(locator, animated = false)
        }
    }

    override fun jumpToFraction(documentIndex: Int, fraction: Float) {
        val pub = publication ?: return
        val nav = navigator ?: return
        val targetUrl = chapters?.currChapter?.pages?.getOrNull(documentIndex)?.textPage?.url
        val link: Link = if (targetUrl != null) {
            val normalized = targetUrl.removePrefix("/")
            pub.readingOrder.firstOrNull {
                val href = it.href.toString().removePrefix("/")
                href == normalized || href.endsWith(normalized) || normalized.endsWith(href)
            }
        } else {
            null
        } ?: pub.readingOrder.getOrNull(documentIndex) ?: return

        val baseLocator = pub.locatorFromLink(link) ?: return
        val target = baseLocator.copy(
            locations = baseLocator.locations.copy(
                progression = fraction.toDouble().coerceIn(0.0, 1.0),
            ),
        )
        activity.lifecycleScope.launch {
            nav.go(target, animated = false)
        }
    }

    override fun seekFraction(fraction: Float) {
        scrollFraction = fraction.coerceIn(0f, 1f)
    }

    override fun seekFractionEnd() {
        val current = currentLocator ?: return
        val nav = navigator ?: return
        val target = current.copy(
            locations = current.locations.copy(
                progression = scrollFraction.toDouble().coerceIn(0.0, 1.0),
            ),
        )
        activity.lifecycleScope.launch {
            nav.go(target, animated = false)
        }
    }

    override fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                nextSection()
                true
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                previousSection()
                true
            }
            else -> false
        }
    }

    override fun handleGenericMotionEvent(event: MotionEvent): Boolean = false

    override fun destroy() {
        isDestroyed = true
        openJob?.cancel()
        locatorJob?.cancel()
        prefsJob?.cancel()
        extraPrefsJob?.cancel()
        autoScrollJob?.cancel()
        ttsJob?.cancel()
        runCatching { tts.shutdown() }
        runCatching {
            val fm = activity.supportFragmentManager
            fm.findFragmentByTag(fragmentTag)?.let { frag ->
                if (!fm.isStateSaved) {
                    fm.beginTransaction().remove(frag).commitNowAllowingStateLoss()
                }
            }
        }
        navigator = null
        runCatching { publication?.close() }
        publication = null
    }

    private fun currentReadingOrderIndex(pub: Publication): Int {
        val href = currentLocator?.href?.toString() ?: return -1
        return pub.readingOrder.indexOfFirst { it.href.toString() == href }
    }

    private fun locatorPrefs() = activity.getSharedPreferences(LOCATOR_PREFS, Context.MODE_PRIVATE)

    private fun saveLocator(chapterUrl: String, locator: Locator) {
        runCatching {
            locatorPrefs().edit().putString(chapterUrl, locator.toJSON().toString()).apply()
        }
    }

    private fun loadSavedLocator(chapterUrl: String): Locator? {
        return runCatching {
            val raw = locatorPrefs().getString(chapterUrl, null) ?: return null
            Locator.fromJSON(org.json.JSONObject(raw))
        }.getOrNull()
    }

    private fun restoreSavedLocator(chapters: ViewerChapters) {
        val nav = navigator ?: return
        val saved = loadSavedLocator(chapters.currChapter.chapter.url) ?: return
        activity.lifecycleScope.launch {
            nav.go(saved, animated = false)
        }
    }

    private fun showError(message: String) {
        loadingSpinner.visibility = View.GONE
        errorLabel.text = message
        errorLabel.visibility = View.VISIBLE
    }

    private fun isDarkColor(color: Int): Boolean {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return luminance < 0.5
    }

    companion object {
        private const val LOCATOR_PREFS = "readium_epub_locators"
    }
}
