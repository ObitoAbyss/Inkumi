package eu.kanade.tachiyomi.ui.reader.viewer.novel

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PointF
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.Base64
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.loader.TextPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.NovelTypographyPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.shouldPersistReadingPosition
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.EdgeNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.KindlishNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.LNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.RightAndLeftNavigation
import eu.kanade.tachiyomi.util.system.readerBackgroundColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Spread
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.ReadingProgression
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import tachiyomi.core.common.util.system.logcat
import tachiyomi.presentation.core.components.PullArrowIcon
import tachiyomi.presentation.core.components.PullArrowPill
import tachiyomi.presentation.core.motion.isSystemReducedMotion
import java.lang.ref.WeakReference
import java.util.UUID
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import org.readium.r2.navigator.preferences.Color as ReadiumColor

/**
 * EPUB viewer backed by the Readium Kotlin Toolkit (`EpubNavigatorFragment`).
 *
 * Keeps Inkumi's chrome, theme, typography settings (including live updates and reading-mode
 * switches), built-in & user fonts, custom CSS/JS, native highlights, auto-scroll, TTS, tap zones,
 * TOC sheet, in-book search, seekbar, long-press image viewer (zoom / set cover / save / share),
 * and elastic behind-sheet pull-to-switch-chapter gestures (vertical and horizontal).
 */
@OptIn(ExperimentalReadiumApi::class, FlowPreview::class)
internal class ReadiumEpubViewer(
    private val activity: ReaderActivity,
    private val epubUri: Uri,
    override val chapterLoader: TextPageLoader?,
    private val readerPrefs: ReaderPreferences,
    private val novelPrefs: NovelTypographyPreferences,
) : BookViewer {

    private val containerId = View.generateViewId()
    private val fragmentTag = "${FRAGMENT_TAG_PREFIX}$containerId"

    private val density = activity.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
    private val pullThresholdPx = 104f * density
    private val pullMaxPx = pullThresholdPx * 1.35f
    private val pullMaxRevealShiftPx = 112f * density

    private var pullStartX = 0f
    private var pullStartY = 0f
    private var pullAxis: PullAxis = PullAxis.NONE
    private var pullReachedThreshold = false
    private var pullOffsetPx by mutableFloatStateOf(0f)
    private var pullAxisState by mutableStateOf(PullAxis.NONE)
    private var pullAnimator: ValueAnimator? = null
    private var isUserTouching = false
    private var lastTouchEndMs = 0L
    private var sentCancelToChildren = false

    private enum class PullAxis {
        NONE,
        VERTICAL,
        HORIZONTAL,
    }

    private fun updatePullVisuals(offsetPx: Float, axis: PullAxis) {
        pullOffsetPx = offsetPx
        pullAxisState = axis
        val progress = (abs(offsetPx) / pullThresholdPx).coerceIn(0f, 1f)
        val eased = progress.pow(0.82f)
        val isPositive = offsetPx > 2f
        val isNegative = offsetPx < -2f

        if ((isPositive || isNegative) && axis != PullAxis.NONE) {
            val sign = if (isPositive) 1f else -1f
            // Pure GPU-composited translation (no full-screen scaleX/scaleY resampling).
            if (axis == PullAxis.VERTICAL) {
                fragmentContainer.translationX = 0f
                fragmentContainer.translationY = sign * eased * pullMaxRevealShiftPx
            } else {
                fragmentContainer.translationY = 0f
                fragmentContainer.translationX = sign * eased * pullMaxRevealShiftPx
            }
            fragmentContainer.scaleX = 1f
            fragmentContainer.scaleY = 1f
        } else {
            fragmentContainer.translationX = 0f
            fragmentContainer.translationY = 0f
            fragmentContainer.scaleX = 1f
            fragmentContainer.scaleY = 1f
        }

        val nowReached = progress >= 1f
        if (nowReached && !pullReachedThreshold) {
            rootContainer.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        pullReachedThreshold = nowReached
    }

    private fun releasePull() {
        val pulled = pullOffsetPx
        val axis = pullAxis
        pullAxis = PullAxis.NONE
        if (axis != PullAxis.NONE) {
            if (pulled >= pullThresholdPx && hasPreviousSection) {
                previousSection()
            } else if (pulled <= -pullThresholdPx && hasNextSection) {
                nextSection()
            }
        }
        pullAnimator?.cancel()
        if (abs(pulled) < 1f || activity.isSystemReducedMotion()) {
            updatePullVisuals(0f, PullAxis.NONE)
            return
        }
        val releaseAxis = if (axis == PullAxis.NONE) pullAxisState else axis
        pullAnimator = ValueAnimator.ofFloat(pulled, 0f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                updatePullVisuals(v, if (abs(v) < 1f) PullAxis.NONE else releaseAxis)
            }
            start()
        }
    }

    private fun isAtTopEdge(webView: WebView?): Boolean {
        return if (webView != null) {
            !webView.canScrollVertically(-1)
        } else {
            scrollFraction <= 0.015f
        }
    }

    private fun isAtBottomEdge(webView: WebView?): Boolean {
        return if (webView != null) {
            !webView.canScrollVertically(1)
        } else {
            false
        }
    }

    private val rootContainer = object : FrameLayout(activity) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isUserTouching = true
                    isSeeking = false
                    sentCancelToChildren = false
                    pullAnimator?.cancel()
                    pullStartX = ev.x
                    pullStartY = ev.y
                    pullAxis = PullAxis.NONE
                }
                MotionEvent.ACTION_MOVE -> {
                    if (publication != null) {
                        val dx = ev.x - pullStartX
                        val dy = ev.y - pullStartY
                        val absDx = abs(dx)
                        val absDy = abs(dy)
                        val activeWebView = getOrFindActiveWebView()

                        // In continuous scroll mode, detect real vertical overscroll at WebView edges
                        // AND require strong horizontal dominance for chapter pulls so diagonal
                        // vertical flicks never accidentally switch chapters.
                        if (pullAxis == PullAxis.NONE) {
                            val verticalDominant = absDy > touchSlop && absDy > absDx * 1.5f
                            val horizontalDominant = absDx > touchSlop && absDx > absDy * 1.5f

                            if (isVertical && verticalDominant) {
                                val canPullPrev = isAtTopEdge(activeWebView) && dy > 0f && hasPreviousSection
                                val canPullNext = isAtBottomEdge(activeWebView) && dy < 0f && hasNextSection
                                if (canPullPrev || canPullNext) {
                                    pullAxis = PullAxis.VERTICAL
                                    pullStartY = ev.y
                                }
                            } else if (isVertical && horizontalDominant) {
                                val canPullPrev = dx > 0f && hasPreviousSection
                                val canPullNext = dx < 0f && hasNextSection
                                if (canPullPrev || canPullNext) {
                                    pullAxis = PullAxis.HORIZONTAL
                                    pullStartX = ev.x
                                }
                            }
                        }

                        when (pullAxis) {
                            PullAxis.VERTICAL -> {
                                val curDy = (ev.y - pullStartY) * 0.55f
                                val clamped = when {
                                    curDy > 0f && isAtTopEdge(activeWebView) && hasPreviousSection ->
                                        curDy.coerceIn(0f, pullMaxPx)
                                    curDy < 0f && isAtBottomEdge(activeWebView) && hasNextSection ->
                                        curDy.coerceIn(-pullMaxPx, 0f)
                                    else -> 0f
                                }
                                updatePullVisuals(clamped, PullAxis.VERTICAL)
                                // Cancel child WebView scroll/overscroll once before consuming vertical pull
                                // so Readium and fragmentContainer never bounce against each other.
                                if (abs(clamped) > 2f) {
                                    if (!sentCancelToChildren) {
                                        sentCancelToChildren = true
                                        val cancel = MotionEvent.obtain(ev).apply {
                                            action = MotionEvent.ACTION_CANCEL
                                        }
                                        super.dispatchTouchEvent(cancel)
                                        cancel.recycle()
                                    }
                                    return true
                                }
                            }
                            PullAxis.HORIZONTAL -> {
                                val curDx = (ev.x - pullStartX) * 0.55f
                                val clamped = when {
                                    curDx > 0f && hasPreviousSection -> curDx.coerceIn(0f, pullMaxPx)
                                    curDx < 0f && hasNextSection -> curDx.coerceIn(-pullMaxPx, 0f)
                                    else -> 0f
                                }
                                updatePullVisuals(clamped, PullAxis.HORIZONTAL)
                                // Cancel child press/selection state once before consuming horizontal pull.
                                if (abs(clamped) > 2f) {
                                    if (!sentCancelToChildren) {
                                        sentCancelToChildren = true
                                        val cancel = MotionEvent.obtain(ev).apply {
                                            action = MotionEvent.ACTION_CANCEL
                                        }
                                        super.dispatchTouchEvent(cancel)
                                        cancel.recycle()
                                    }
                                    return true
                                }
                            }
                            PullAxis.NONE -> Unit
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (isUserTouching) {
                        lastTouchEndMs = SystemClock.uptimeMillis()
                    }
                    isUserTouching = false
                    val consumedPull = pullAxis != PullAxis.NONE && sentCancelToChildren
                    sentCancelToChildren = false
                    if (pullAxis != PullAxis.NONE || abs(pullOffsetPx) > 1f) {
                        releasePull()
                        if (consumedPull) return true
                    }
                }
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    // Layer 1 (BACK): Pull pill sits strictly underneath/behind fragmentContainer, using Inkumi's theme.
    private val pullPillOverlay = ComposeView(activity).apply {
        layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            TachiyomiTheme {
                val offset = pullOffsetPx
                val axis = pullAxisState
                val rawProgress = (abs(offset) / pullThresholdPx).coerceIn(0f, 1f)
                val revealProgress = ((rawProgress - 0.32f) / 0.68f).coerceIn(0f, 1f)
                val isPositive = offset > 2f
                val isNegative = offset < -2f
                if (axis != PullAxis.NONE && (isPositive || isNegative) && revealProgress > 0f) {
                    val ready = rawProgress >= 0.98f
                    val alignment = when {
                        axis == PullAxis.VERTICAL && isPositive -> Alignment.TopCenter
                        axis == PullAxis.VERTICAL && isNegative -> Alignment.BottomCenter
                        axis == PullAxis.HORIZONTAL && isPositive -> Alignment.CenterStart
                        else -> Alignment.CenterEnd
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        val commonModifier = Modifier
                            .align(alignment)
                            .padding(
                                top = if (axis == PullAxis.VERTICAL && isPositive) 24.dp else 0.dp,
                                bottom = if (axis == PullAxis.VERTICAL && isNegative) 24.dp else 0.dp,
                                start = if (axis == PullAxis.HORIZONTAL && isPositive) 16.dp else 0.dp,
                                end = if (axis == PullAxis.HORIZONTAL && isNegative) 16.dp else 0.dp,
                            )
                            .graphicsLayer {
                                alpha = revealProgress
                                val pillScale = 0.52f + revealProgress * 0.48f
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                        if (axis == PullAxis.VERTICAL) {
                            val pub = publication
                            val idx = pub?.let { currentReadingOrderIndex(it) } ?: -1
                            val targetTitle = if (isPositive) {
                                pub?.readingOrder?.getOrNull(idx - 1)?.title?.takeIf { it.isNotBlank() }
                                    ?: "Previous chapter"
                            } else {
                                pub?.readingOrder?.getOrNull(idx + 1)?.title?.takeIf { it.isNotBlank() }
                                    ?: "Next chapter"
                            }
                            val label = if (ready) "Release: $targetTitle" else "Pull: $targetTitle"
                            PullArrowPill(
                                label = label,
                                isTop = isPositive,
                                progress = revealProgress,
                                ready = ready,
                                modifier = commonModifier,
                            )
                        } else {
                            PullArrowIcon(
                                isPrevious = isPositive,
                                progress = revealProgress,
                                ready = ready,
                                modifier = commonModifier,
                            )
                        }
                    }
                }
            }
        }
    }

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
        rootContainer.addView(pullPillOverlay)
        rootContainer.addView(fragmentContainer)
        rootContainer.addView(loadingSpinner)
        rootContainer.addView(errorLabel)
        updateRootBackground()
    }

    private var chapters: ViewerChapters? = null
    private var publication: Publication? = null
    private var positionsByReadingOrder: List<List<Locator>> = emptyList()
    private var navigator: EpubNavigatorFragment? = null
    private var attachedPageMode: NovelPageLayout.PageMode = novelPrefs.pageMode
    private var openJob: Job? = null
    private var locatorJob: Job? = null
    private var prefsJob: Job? = null
    private var extraPrefsJob: Job? = null
    private var autoScrollJob: Job? = null
    private var autoScrollTickJob: Job? = null
    private var ttsJob: Job? = null
    private var currentLocator: Locator? = null
    private var lastInjectedDocument: String? = null
    private var lastCustomJsDocument: String? = null
    private var speakAfterTurn = false
    private var ttsBlankAutoSkipUsed = false
    private var activeWebViewRef: WeakReference<WebView>? = null
    private var isSeeking = false
    private var lastScrollSyncAtMs = 0L
    private var isDestroyed = false

    private val fragmentViewCallbacks = object : FragmentManager.FragmentLifecycleCallbacks() {
        override fun onFragmentViewCreated(
            fm: FragmentManager,
            f: Fragment,
            v: View,
            savedInstanceState: Bundle?,
        ) {
            if (isDestroyed) return
            val nav = navigator ?: return
            if (f === nav || isDescendantFragment(f, nav)) {
                v.post { if (!isDestroyed) hookActiveWebViewLongPress() }
            }
        }
    }

    private fun isDescendantFragment(fragment: Fragment, root: Fragment): Boolean {
        var parent = fragment.parentFragment
        while (parent != null) {
            if (parent === root) return true
            parent = parent.parentFragment
        }
        return false
    }

    private val decorationListener = object : DecorableNavigator.Listener {
        override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
            if (event.group != HIGHLIGHT_GROUP) return false
            val page = currentReaderPage ?: return false
            val chapterUrl = page.chapter.chapter.url
            val highlight = novelPrefs.highlights(chapterUrl).firstOrNull { it.id == event.decoration.id }
                ?: return false
            activity.runOnUiThread {
                if (isDestroyed || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                AlertDialog.Builder(activity)
                    .setTitle(highlight.quote.take(80))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("Remove") { _, _ ->
                        removeHighlight(highlight.id, page)
                    }
                    .show()
            }
            return true
        }
    }

    // Long-press reply handler for linked illustrations (`SRC_IMAGE_ANCHOR_TYPE`), matching Hyoukan.
    private val focusNodeReply = Handler(Looper.getMainLooper()) { message ->
        message.data?.getString("src")?.let(::openImageViewer)
        true
    }

    private fun openImageViewer(imageUrl: String): Boolean {
        if (imageUrl.isBlank()) return false
        activity.viewModel.openNovelImageDialog(imageUrl)
        return true
    }

    private fun getOrFindActiveWebView(): WebView? {
        val cached = activeWebViewRef?.get()
        if (cached != null && cached.isAttachedToWindow && cached.visibility == View.VISIBLE && cached.width > 0) {
            return cached
        }
        return findActiveWebView().also { activeWebViewRef = it?.let(::WeakReference) }
    }

    private fun findActiveWebView(): WebView? {
        val candidates = mutableListOf<WebView>()
        collectWebViews(fragmentContainer, candidates)
        if (candidates.isEmpty()) return null
        val centerX = fragmentContainer.width / 2
        return candidates.minByOrNull { wv ->
            val loc = IntArray(2)
            wv.getLocationOnScreen(loc)
            val wvCenterX = loc[0] + wv.width / 2
            abs(wvCenterX - centerX)
        } ?: candidates.firstOrNull()
    }

    private fun collectWebViews(view: View, out: MutableList<WebView>) {
        if (view is WebView && view.visibility == View.VISIBLE && view.width > 0) {
            out += view
            return
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectWebViews(view.getChildAt(i), out)
            }
        }
    }

    private fun hookActiveWebViewLongPress() {
        val wv = findActiveWebView() ?: return
        activeWebViewRef = WeakReference(wv)
        if (wv.getTag(TAG_LONG_PRESS_HOOKED) != true) {
            wv.setTag(TAG_LONG_PRESS_HOOKED, true)
            wv.setOnLongClickListener {
                val hit = wv.hitTestResult
                when (hit.type) {
                    WebView.HitTestResult.IMAGE_TYPE -> hit.extra?.let(::openImageViewer) ?: false
                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                        wv.requestFocusNodeHref(Message.obtain(focusNodeReply))
                        true
                    }
                    else -> false
                }
            }
        }
        if (wv.getTag(TAG_SCROLL_HOOKED) != true) {
            wv.setTag(TAG_SCROLL_HOOKED, true)
            // Use an additive ViewTreeObserver listener so we never overwrite Readium's own
            // internal WebView.OnScrollChangeListener.
            val scrollListener = ViewTreeObserver.OnScrollChangedListener {
                if (isDestroyed || !isVertical || isSeeking) return@OnScrollChangedListener
                val now = SystemClock.uptimeMillis()
                if (now - lastScrollSyncAtMs < 48L) return@OnScrollChangedListener
                lastScrollSyncAtMs = now
                val totalHeight = (wv.contentHeight * webViewScale(wv)).toInt()
                val scrollable = (totalHeight - wv.height).coerceAtLeast(0)
                if (scrollable <= 0) return@OnScrollChangedListener
                val docFrac = (wv.scrollY.toFloat() / scrollable.toFloat()).coerceIn(0f, 1f)
                scrollFraction = docFrac
                updateLiveBookProgress(docFrac)
            }
            wv.viewTreeObserver.addOnScrollChangedListener(scrollListener)
            wv.addOnAttachStateChangeListener(
                object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) = Unit
                    override fun onViewDetachedFromWindow(v: View) {
                        val vto = v.viewTreeObserver
                        if (vto.isAlive) {
                            vto.removeOnScrollChangedListener(scrollListener)
                        }
                        v.setTag(TAG_SCROLL_HOOKED, null)
                        v.removeOnAttachStateChangeListener(this)
                    }
                },
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun webViewScale(webView: WebView): Float = webView.scale

    private fun updateLiveBookProgress(docFraction: Float) {
        val pub = publication ?: return
        if (positionsByReadingOrder.isEmpty()) return
        val idx = currentReadingOrderIndex(pub)
        if (idx !in positionsByReadingOrder.indices) return
        val totalPositions = positionsByReadingOrder.sumOf { it.size }.coerceAtLeast(1)
        var priorPositions = 0
        for (i in 0 until idx) {
            priorPositions += positionsByReadingOrder[i].size
        }
        val sectionSize = positionsByReadingOrder[idx].size
        val currentPos = priorPositions + docFraction * sectionSize
        bookProgressPercent = ((currentPos / totalPositions) * 100.0).roundToInt().coerceIn(0, 100)
    }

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
            val normalizedHref = normalizeHref(href)
            return pages.firstOrNull { page ->
                val url = page.textPage?.url ?: return@firstOrNull false
                val normalizedUrl = normalizeHref(url)
                normalizedUrl == normalizedHref ||
                    normalizedHref.endsWith("/$normalizedUrl") ||
                    normalizedUrl.endsWith("/$normalizedHref") ||
                    normalizedHref.endsWith(normalizedUrl) ||
                    normalizedUrl.endsWith(normalizedHref)
            } ?: pages.firstOrNull()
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
                    runCatching { asset.close() }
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

            val positions = withContext(Dispatchers.IO) {
                runCatching { pub.positionsByReadingOrder() }
                    .getOrDefault(emptyList())
            }
            if (isDestroyed) {
                pub.close()
                return@launch
            }

            publication = pub
            positionsByReadingOrder = positions
            attachNavigator(pub, chapters, initialLocatorOverride = null)
        }
    }

    private fun attachNavigator(
        pub: Publication,
        chapters: ViewerChapters,
        initialLocatorOverride: Locator?,
    ) {
        attachedPageMode = novelPrefs.pageMode
        val initialLocator = initialLocatorOverride ?: loadSavedLocator(chapters.currChapter.chapter.url)
        val fragmentConfig = EpubNavigatorFragment.Configuration().apply {
            servedAssets += "novel-fonts/.*"
            disablePageTurnsWhileScrolling = true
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
        removeStaleNavigatorFragments(fm)
        fm.unregisterFragmentLifecycleCallbacks(fragmentViewCallbacks)
        fm.registerFragmentLifecycleCallbacks(fragmentViewCallbacks, true)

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
        activeWebViewRef = null
        lastInjectedDocument = null
        lastCustomJsDocument = null
        if (loadingSpinner.visibility == View.VISIBLE) {
            if (activity.isSystemReducedMotion()) {
                loadingSpinner.visibility = View.GONE
            } else {
                loadingSpinner.animate()
                    .alpha(0f)
                    .setDuration(150L)
                    .withEndAction {
                        loadingSpinner.visibility = View.GONE
                        loadingSpinner.alpha = 1f
                    }
                    .start()
            }
        }

        if (nav == null) {
            showError("Could not initialize EPUB navigator")
            return
        }

        nav.addDecorationListener(HIGHLIGHT_GROUP, decorationListener)
        nav.addInputListener(
            object : InputListener {
                override fun onTap(event: TapEvent): Boolean {
                    handleTap(event.point)
                    // Return false so Readium does not swallow internal links or footnotes.
                    return false
                }
            },
        )

        observeLocator(nav, chapters)
        observePreferences(nav, chapters)
        observeExtraFeatures(nav, chapters)
    }

    private fun observeLocator(nav: EpubNavigatorFragment, chapters: ViewerChapters) {
        locatorJob?.cancel()
        locatorJob = activity.lifecycleScope.launch {
            nav.currentLocator.collectLatest { locator ->
                currentLocator = locator
                val href = locator.href.toString()
                val docChanged = href != currentDocument
                if (docChanged) {
                    isSeeking = false
                }
                currentDocument = href
                currentSectionName = locator.title?.takeIf { it.isNotBlank() }
                    ?: publication?.readingOrder?.firstOrNull {
                        normalizeHref(it.href.toString()) == normalizeHref(href)
                    }?.title?.takeIf { it.isNotBlank() }
                    ?: href.substringAfterLast('/')
                val docProg = locator.locations.progression
                if (docProg != null && !isSeeking) {
                    scrollFraction = docProg.toFloat().coerceIn(0f, 1f)
                }
                val totalProg = locator.locations.totalProgression
                if (totalProg != null && !isSeeking) {
                    bookProgressPercent = (totalProg * 100.0).roundToInt().coerceIn(0, 100)
                }
                updateChapterPage(locator)
                if (shouldPersistReadingPosition(activity.viewModel.incognitoMode)) {
                    saveLocator(chapters.currChapter.chapter.url, locator)
                }
                currentReaderPage?.let { activity.onPageSelected(it) }
                hookActiveWebViewLongPress()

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

    private fun observePreferences(nav: EpubNavigatorFragment, chapters: ViewerChapters) {
        prefsJob?.cancel()
        prefsJob = activity.lifecycleScope.launch {
            // Note: `novelPrefs.changes()` already drops initial synthetic emissions, so do NOT
            // add another `.drop(1)` on it or the user's first real edit will be swallowed.
            merge(
                novelPrefs.changes(),
                novelPrefs.pageModePref.changes().drop(1),
                novelPrefs.ignorePublisherCss.changes().drop(1),
                readerPrefs.readerTheme().changes().drop(1),
            )
                .debounce(100)
                .collectLatest {
                    typography = effectiveTypography()
                    updateRootBackground()
                    val pub = publication
                    val newMode = novelPrefs.pageMode
                    if (pub != null && newMode != attachedPageMode) {
                        // Readium 3.4.0 does not reliably flip scroll <-> paged/double live on
                        // cached WebViews/ViewPagers, so re-attach cleanly at the current locator.
                        attachNavigator(pub, chapters, initialLocatorOverride = currentLocator)
                        return@collectLatest
                    }
                    nav.submitPreferences(buildReadiumPreferences())
                    currentDocument?.let { href ->
                        delay(120L)
                        applyExtraCssAndFeatures(nav, chapters.currChapter.chapter.url, href)
                    }
                }
        }
    }

    private fun observeExtraFeatures(nav: EpubNavigatorFragment, chapters: ViewerChapters) {
        extraPrefsJob?.cancel()
        extraPrefsJob = activity.lifecycleScope.launch {
            launch {
                merge(
                    novelPrefs.showImages.changes().drop(1),
                    novelPrefs.customCssEnabled.changes().drop(1),
                    novelPrefs.customCss.changes().drop(1),
                    novelPrefs.highlightsEnabled.changes().drop(1),
                )
                    .debounce(100)
                    .collectLatest {
                        currentDocument?.let { href ->
                            applyExtraCssAndFeatures(nav, chapters.currChapter.chapter.url, href)
                        }
                    }
            }
            launch {
                merge(
                    novelPrefs.customJsEnabled.changes().drop(1),
                    novelPrefs.customJs.changes().drop(1),
                )
                    .debounce(100)
                    .collectLatest {
                        lastCustomJsDocument = null
                        currentDocument?.let { href ->
                            applyExtraCssAndFeatures(nav, chapters.currChapter.chapter.url, href)
                        }
                    }
            }
        }

        autoScrollJob?.cancel()
        autoScrollJob = activity.lifecycleScope.launch {
            merge(
                novelPrefs.autoScrollEnabled.changes(),
                novelPrefs.autoScrollSpeedDp.changes(),
                novelPrefs.pageModePref.changes(),
            ).collectLatest {
                restartAutoScrollTicker(nav)
            }
        }

        ttsJob?.cancel()
        ttsJob = activity.lifecycleScope.launch {
            launch {
                novelPrefs.ttsEnabled.changes().collectLatest { enabled ->
                    if (enabled) {
                        ttsBlankAutoSkipUsed = false
                        speakCurrentDocument(nav)
                    } else {
                        speakAfterTurn = false
                        ttsBlankAutoSkipUsed = false
                        tts.stop()
                    }
                }
            }
            launch {
                novelPrefs.ttsRate.changes().drop(1).collectLatest {
                    if (novelPrefs.ttsEnabled.get() && !tts.active) {
                        speakCurrentDocument(nav)
                    }
                }
            }
        }
    }

    private fun applyExtraCssAndFeatures(
        nav: EpubNavigatorFragment,
        chapterUrl: String,
        href: String,
    ) {
        val extraCss = buildExtraCss()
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
            applyHighlights(nav, chapterUrl)

            if (novelPrefs.customJsEnabled.get() && lastCustomJsDocument != href) {
                val js = novelPrefs.customJs.get()
                if (js.isNotBlank()) {
                    lastCustomJsDocument = href
                    runCatching { nav.evaluateJavascript(js) }
                }
            }
        }
    }

    private suspend fun applyHighlights(nav: EpubNavigatorFragment, chapterUrl: String) {
        if (!novelPrefs.highlightsEnabled.get()) {
            runCatching { nav.applyDecorations(emptyList(), HIGHLIGHT_GROUP) }
            return
        }
        val base = currentLocator ?: return
        val activeHref = normalizeHref(base.href.toString())
        val saved = novelPrefs.highlights(chapterUrl).filter { h ->
            h.href.isNotEmpty() && normalizeHref(h.href) == activeHref
        }
        if (saved.isEmpty()) {
            runCatching { nav.applyDecorations(emptyList(), HIGHLIGHT_GROUP) }
            return
        }
        val decorations = saved.map { h ->
            val tint = runCatching {
                Color.parseColor(NovelHighlights.COLORS.getOrElse(h.color) { NovelHighlights.COLORS[0] })
            }.getOrDefault(Color.YELLOW)
            val locator = base.copy(
                text = Locator.Text(
                    before = h.prefix.takeIf { it.isNotEmpty() },
                    highlight = h.quote,
                    after = h.suffix.takeIf { it.isNotEmpty() },
                ),
            )
            Decoration(
                id = h.id,
                locator = locator,
                style = Decoration.Style.Highlight(tint = tint, isActive = false),
            )
        }
        runCatching { nav.applyDecorations(decorations, HIGHLIGHT_GROUP) }
    }

    override fun addHighlight(selection: NovelHighlights.Selection, color: Int, page: ReaderPage) {
        val chapterUrl = page.chapter.chapter.url
        val highlight = NovelHighlights.Highlight(
            id = UUID.randomUUID().toString(),
            color = color.coerceIn(0, NovelHighlights.COLORS.lastIndex),
            quote = selection.quote.take(NovelHighlights.MAX_QUOTE_CHARS),
            prefix = selection.prefix.takeLast(NovelHighlights.MAX_CONTEXT_CHARS),
            suffix = selection.suffix.take(NovelHighlights.MAX_CONTEXT_CHARS),
            createdAt = System.currentTimeMillis(),
            href = currentDocument.orEmpty(),
        )
        novelPrefs.setHighlights(chapterUrl, novelPrefs.highlights(chapterUrl) + highlight)
        navigator?.let { nav ->
            activity.lifecycleScope.launch { applyHighlights(nav, chapterUrl) }
        }
    }

    override fun removeHighlight(id: String, page: ReaderPage) {
        val chapterUrl = page.chapter.chapter.url
        novelPrefs.setHighlights(chapterUrl, novelPrefs.highlights(chapterUrl).filterNot { it.id == id })
        navigator?.let { nav ->
            activity.lifecycleScope.launch { applyHighlights(nav, chapterUrl) }
        }
    }

    private fun restartAutoScrollTicker(nav: EpubNavigatorFragment) {
        autoScrollTickJob?.cancel()
        val enabled = novelPrefs.autoScrollEnabled.get() &&
            novelPrefs.pageMode == NovelPageLayout.PageMode.CONTINUOUS
        if (!enabled) return
        val pxPerSec = novelPrefs.autoScrollSpeedDp.get() * density
        val stepPx = (pxPerSec / 30f).coerceAtLeast(0.5f)
        autoScrollTickJob = activity.lifecycleScope.launch {
            while (isActive && !isDestroyed) {
                delay(33L)
                if (isUserTouching || SystemClock.uptimeMillis() - lastTouchEndMs < AUTO_SCROLL_TOUCH_COOLDOWN_MS) {
                    continue
                }
                val wv = getOrFindActiveWebView()
                if (wv != null && !wv.canScrollVertically(1)) {
                    // Brief pause so the reader can finish the last line before advancing or stopping.
                    delay(1000L)
                    if (!isActive || isDestroyed || isUserTouching || !novelPrefs.autoScrollEnabled.get()) {
                        continue
                    }
                    val currentWv = getOrFindActiveWebView()
                    if (currentWv != null && !currentWv.canScrollVertically(1)) {
                        if (hasNextSection) {
                            nextSection()
                            delay(400L)
                        } else {
                            novelPrefs.autoScrollEnabled.set(false)
                            break
                        }
                    }
                    continue
                }
                runCatching { nav.evaluateJavascript("window.scrollBy(0, $stepPx);") }
            }
        }
    }

    private fun buildExtraCss(): String = buildString {
        // Keep only non-layout-breaking rules here; core typography, fonts, colors, and horizontal
        // margins are handled natively by Readium's EpubPreferences / Configuration.
        val t = effectiveTypography().sanitized()
        if (novelPrefs.smoothText.get()) {
            appendLine("body { -webkit-font-smoothing: antialiased; text-rendering: optimizeLegibility; }")
        }
        if (t.boldText == true) {
            appendLine("body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small { font-weight: bold !important; }")
        }
        if (t.italicText == true) {
            appendLine("body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small { font-style: italic !important; }")
        }
        if (t.textShadow == true || t.textOutline == true) {
            val shadow = buildList {
                if (t.textShadow == true) add("0.04em 0.04em 0.07em")
                if (t.textOutline == true) add("0 0 0.04em currentColor")
            }.joinToString(", ")
            appendLine("body, p, div, span, li, td, th, blockquote, dd, dt, section, article, figcaption, small { text-shadow: $shadow !important; }")
        }
        if (t.marginTop > 0f || t.marginBottom > 0f) {
            val topPct = (t.marginTop * 100f).coerceIn(0f, 30f)
            val bottomPct = (t.marginBottom * 100f).coerceIn(0f, 30f)
            appendLine("body { padding-top: $topPct% !important; padding-bottom: $bottomPct% !important; }")
        }

        // Hide illustrations toggle
        if (!novelPrefs.showImages.get()) {
            appendLine("img, svg:has(> image), video { display: none; }")
        }

        // Reader's custom CSS (last so user rules always win)
        if (novelPrefs.customCssEnabled.get()) {
            val custom = novelPrefs.customCss.get()
            if (custom.isNotBlank()) appendLine(custom)
        }
    }

    private fun speakCurrentDocument(nav: EpubNavigatorFragment) {
        activity.lifecycleScope.launch {
            var isComplete = false
            for (attempt in 0 until TTS_READY_MAX_RETRIES) {
                val readyRaw = runCatching {
                    nav.evaluateJavascript("document.readyState === 'complete'")
                }.getOrNull()
                if (readyRaw?.trim() == "true") {
                    isComplete = true
                    break
                }
                if (!isActive || isDestroyed || !novelPrefs.ttsEnabled.get()) return@launch
                delay(TTS_READY_RETRY_DELAY_MS)
            }
            if (!isComplete || !isActive || isDestroyed || !novelPrefs.ttsEnabled.get()) return@launch

            val raw = runCatching {
                nav.evaluateJavascript("(document.body && document.body.innerText) || ''")
            }.getOrNull()
            val text = NovelScrollBridge.string(raw) ?: return@launch
            if (text.isBlank()) {
                if (hasNextSection && !ttsBlankAutoSkipUsed) {
                    ttsBlankAutoSkipUsed = true
                    speakAfterTurn = true
                    nextSection()
                }
                return@launch
            }
            ttsBlankAutoSkipUsed = false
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
        val indent = when (t.paragraphIndent) {
            true -> t.paragraphIndentLengthEm.toDouble().coerceIn(0.0, 3.0)
            false -> 0.0
            null -> null
        }
        // Only lock ReadiumCSS to publisher defaults when user explicitly chose Follow Publisher CSS
        // (and did not check Ignore Publisher CSS). Otherwise Inkumi's typography controls apply.
        val usePublisherStyles = novelPrefs.followPublisherCss.get() && !novelPrefs.ignorePublisherCss.get()

        return EpubPreferences(
            backgroundColor = bgInt?.let { ReadiumColor(it) },
            textColor = fgInt?.let { ReadiumColor(it) },
            theme = when {
                isDark -> Theme.DARK
                t.backgroundColor?.equals("#f4ecd8", ignoreCase = true) == true -> Theme.SEPIA
                else -> Theme.LIGHT
            },
            scroll = (mode == NovelPageLayout.PageMode.CONTINUOUS),
            columnCount = when (mode) {
                NovelPageLayout.PageMode.DOUBLE -> ColumnCount.TWO
                NovelPageLayout.PageMode.PAGED,
                NovelPageLayout.PageMode.CONTINUOUS,
                -> ColumnCount.ONE
            },
            spread = if (mode == NovelPageLayout.PageMode.DOUBLE) Spread.ALWAYS else Spread.NEVER,
            fontFamily = family,
            fontSize = scale,
            lineHeight = t.lineSpacing.toDouble().coerceIn(1.0, 2.5),
            paragraphSpacing = t.paragraphSpacing.toDouble().coerceIn(0.0, 2.0),
            paragraphIndent = indent,
            letterSpacing = t.fontSpacing.toDouble().coerceIn(0.0, 0.5),
            wordSpacing = t.wordSpacing.toDouble().coerceIn(0.0, 1.0),
            pageMargins = marginScale,
            textAlign = t.justified?.let { if (it) TextAlign.JUSTIFY else TextAlign.LEFT },
            hyphens = t.hyphenation,
            verticalText = t.verticalWriting,
            publisherStyles = usePublisherStyles,
        )
    }

    override suspend fun readImageBytes(imageUrl: String): ByteArray? = withContext(Dispatchers.IO) {
        if (imageUrl.startsWith("data:", ignoreCase = true)) {
            val payload = imageUrl.substringAfter(',', "").trim()
            val header = imageUrl.substringBefore(',').removePrefix("data:").lowercase()
            if (payload.isEmpty() || !header.endsWith(";base64")) return@withContext null
            return@withContext runCatching { Base64.decode(payload, Base64.DEFAULT) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
        }
        val pub = publication ?: return@withContext null
        val target = normalizeHref(imageUrl)
        val link = (pub.resources + pub.readingOrder).firstOrNull { candidate ->
            val h = normalizeHref(candidate.href.toString())
            h == target || target.endsWith("/$h") || h.endsWith("/$target") || target.endsWith(h)
        } ?: return@withContext null
        val resource = pub.get(link) ?: return@withContext null
        try {
            resource.read().getOrElse { null }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { resource.close() }
        }
    }

    private fun toggleMenuSafe() {
        activity.runOnUiThread { activity.toggleMenu() }
    }

    private fun isPublicationRtl(): Boolean =
        publication?.metadata?.readingProgression == ReadingProgression.RTL ||
            effectiveTypography().verticalWriting == true

    private fun handleTap(point: PointF) {
        val w = rootContainer.width.takeIf { it > 0 }
            ?: activity.resources.displayMetrics.widthPixels.takeIf { it > 0 }
            ?: return
        val h = rootContainer.height.takeIf { it > 0 }
            ?: activity.resources.displayMetrics.heightPixels.takeIf { it > 0 }
            ?: return
        val relX = (point.x / w).coerceIn(0f, 1f)
        val relY = (point.y / h).coerceIn(0f, 1f)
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
        val isRtl = isPublicationRtl()
        val navigatorPolicy: ViewerNavigation = when (navMode) {
            0 -> {
                if (relX in 0.25f..0.75f && relY in 0.25f..0.75f) {
                    toggleMenuSafe()
                } else {
                    val invertH = invertMode == ReaderPreferences.TappingInvertMode.HORIZONTAL ||
                        invertMode == ReaderPreferences.TappingInvertMode.BOTH
                    val invertV = invertMode == ReaderPreferences.TappingInvertMode.VERTICAL ||
                        invertMode == ReaderPreferences.TappingInvertMode.BOTH
                    val effX = if (invertH != isRtl) 1f - relX else relX
                    val effY = if (invertV) 1f - relY else relY
                    if (effY < 0.25f || effX < 0.25f) {
                        moveBackward()
                    } else {
                        moveForward()
                    }
                }
                return
            }
            1 -> LNavigation()
            2 -> KindlishNavigation()
            3 -> EdgeNavigation()
            4 -> RightAndLeftNavigation()
            5 -> {
                toggleMenuSafe()
                return
            }
            else -> LNavigation()
        }
        navigatorPolicy.invertMode = invertMode
        val pos = PointF(relX, relY)
        when (navigatorPolicy.getAction(pos)) {
            ViewerNavigation.NavigationRegion.MENU -> toggleMenuSafe()
            ViewerNavigation.NavigationRegion.NEXT -> moveForward()
            ViewerNavigation.NavigationRegion.PREV -> moveBackward()
            ViewerNavigation.NavigationRegion.RIGHT -> if (isRtl) moveBackward() else moveForward()
            ViewerNavigation.NavigationRegion.LEFT -> if (isRtl) moveForward() else moveBackward()
        }
    }

    override fun moveToPage(page: ReaderPage) {
        val targetUrl = page.textPage?.url ?: return
        jumpTo(targetUrl, null)
    }

    override fun moveForward() {
        val nav = navigator ?: return
        val animated = !novelPrefs.pageTurnAnimation.isNone && !activity.isSystemReducedMotion()
        activity.lifecycleScope.launch {
            nav.goForward(animated = animated)
        }
    }

    override fun moveBackward() {
        val nav = navigator ?: return
        val animated = !novelPrefs.pageTurnAnimation.isNone && !activity.isSystemReducedMotion()
        activity.lifecycleScope.launch {
            nav.goBackward(animated = animated)
        }
    }

    override fun nextSection() {
        val pub = publication ?: return
        val nav = navigator ?: return
        val nextIdx = currentReadingOrderIndex(pub) + 1
        val link = pub.readingOrder.getOrNull(nextIdx) ?: return
        val locator = pub.locatorFromLink(link) ?: return
        activity.lifecycleScope.launch {
            nav.go(locator, animated = false)
        }
    }

    override fun previousSection() {
        val pub = publication ?: return
        val nav = navigator ?: return
        val prevIdx = currentReadingOrderIndex(pub) - 1
        if (prevIdx < 0) return
        val link = pub.readingOrder.getOrNull(prevIdx) ?: return
        val locator = pub.locatorFromLink(link) ?: return
        activity.lifecycleScope.launch {
            nav.go(locator, animated = false)
        }
    }

    override fun jumpTo(document: String, fragment: String?) {
        val pub = publication ?: return
        val nav = navigator ?: return
        val normalized = normalizeHref(document)
        val link: Link = pub.readingOrder.firstOrNull {
            val href = normalizeHref(it.href.toString())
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
            val normalized = normalizeHref(targetUrl)
            pub.readingOrder.firstOrNull {
                val href = normalizeHref(it.href.toString())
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
        isSeeking = true
        val clamped = fraction.coerceIn(0f, 1f)
        scrollFraction = clamped
        updateLiveBookProgress(clamped)
    }

    override fun seekFractionEnd() {
        val clamped = scrollFraction.coerceIn(0f, 1f)
        isSeeking = false
        val current = currentLocator ?: return
        val nav = navigator ?: return
        val target = current.copy(
            locations = current.locations.copy(
                progression = clamped.toDouble(),
            ),
        )
        activity.lifecycleScope.launch {
            nav.go(target, animated = false)
        }
    }

    override fun handleKeyEvent(event: KeyEvent): Boolean {
        val menuVisible = activity.viewModel.state.value.menuVisible
        val isUp = event.action == KeyEvent.ACTION_UP
        return when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (!readerPrefs.readWithVolumeKeys().get() || menuVisible) return false
                if (isUp) {
                    if (readerPrefs.readWithVolumeKeysInverted().get()) moveBackward() else moveForward()
                }
                true
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (!readerPrefs.readWithVolumeKeys().get() || menuVisible) return false
                if (isUp) {
                    if (readerPrefs.readWithVolumeKeysInverted().get()) moveForward() else moveBackward()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (menuVisible) return false
                if (isUp) {
                    if (isPublicationRtl()) moveBackward() else moveForward()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (menuVisible) return false
                if (isUp) {
                    if (isPublicationRtl()) moveForward() else moveBackward()
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_PAGE_DOWN,
            -> {
                if (menuVisible) return false
                if (isUp) moveForward()
                true
            }
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_PAGE_UP,
            -> {
                if (menuVisible) return false
                if (isUp) moveBackward()
                true
            }
            KeyEvent.KEYCODE_MENU -> {
                if (isUp) toggleMenuSafe()
                true
            }
            else -> false
        }
    }

    override fun handleGenericMotionEvent(event: MotionEvent): Boolean = false

    override fun destroy() {
        isDestroyed = true
        pullAnimator?.cancel()
        openJob?.cancel()
        locatorJob?.cancel()
        prefsJob?.cancel()
        extraPrefsJob?.cancel()
        autoScrollJob?.cancel()
        autoScrollTickJob?.cancel()
        ttsJob?.cancel()
        runCatching { navigator?.removeDecorationListener(decorationListener) }
        runCatching { tts.shutdown() }
        runCatching {
            val fm = activity.supportFragmentManager
            fm.unregisterFragmentLifecycleCallbacks(fragmentViewCallbacks)
            val frag = fm.findFragmentByTag(fragmentTag)
            if (frag != null) {
                val tx = fm.beginTransaction().remove(frag)
                if (!fm.isStateSaved) {
                    tx.commitNowAllowingStateLoss()
                } else {
                    tx.commitAllowingStateLoss()
                }
            }
        }
        navigator = null
        activeWebViewRef = null
        positionsByReadingOrder = emptyList()
        runCatching { publication?.close() }
        publication = null
    }

    private fun removeStaleNavigatorFragments(fm: FragmentManager) {
        val stale = fm.fragments.filter { it.tag?.startsWith(FRAGMENT_TAG_PREFIX) == true }
        if (stale.isEmpty()) return
        runCatching {
            val tx = fm.beginTransaction()
            stale.forEach { tx.remove(it) }
            if (!fm.isStateSaved) {
                tx.commitNowAllowingStateLoss()
            } else {
                tx.commitAllowingStateLoss()
            }
        }
    }

    private fun updateChapterPage(locator: Locator) {
        val pub = publication ?: run {
            chapterPage = null
            return
        }
        val sectionIdx = currentReadingOrderIndex(pub)
        val sectionPositions = positionsByReadingOrder.getOrNull(sectionIdx)
        if (!sectionPositions.isNullOrEmpty()) {
            val total = sectionPositions.size
            val pos = locator.locations.position
            val matchIdx = if (pos != null) {
                sectionPositions.indexOfFirst { it.locations.position == pos }
            } else {
                -1
            }
            val current = when {
                matchIdx >= 0 -> matchIdx + 1
                locator.locations.progression != null -> {
                    val prog = locator.locations.progression!!.coerceIn(0.0, 1.0)
                    ((prog * (total - 1)).roundToInt() + 1).coerceIn(1, total)
                }
                else -> 1
            }
            chapterPage = NovelChapterPage(current, total)
        } else {
            chapterPage = null
        }
    }

    private fun normalizeHref(raw: String): String {
        val decoded = runCatching { Uri.decode(raw) }.getOrDefault(raw)
        return decoded
            .substringBefore('#')
            .substringBefore('?')
            .trimStart('/')
    }

    private fun currentReadingOrderIndex(pub: Publication): Int {
        val href = currentLocator?.href?.toString() ?: return -1
        val normalized = normalizeHref(href)
        return pub.readingOrder.indexOfFirst {
            normalizeHref(it.href.toString()) == normalized
        }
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
        private const val FRAGMENT_TAG_PREFIX = "readium_epub_navigator_"
        private const val HIGHLIGHT_GROUP = "inkumi_highlights"
        private const val TAG_LONG_PRESS_HOOKED = 0x4B4D4B01
        private const val TAG_SCROLL_HOOKED = 0x4B4D4B02
        private const val AUTO_SCROLL_TOUCH_COOLDOWN_MS = 1200L
        private const val TTS_READY_MAX_RETRIES = 6
        private const val TTS_READY_RETRY_DELAY_MS = 150L
    }
}
