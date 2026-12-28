package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.animation.ValueAnimator
import android.graphics.PointF
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.annotation.ColorInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.WebtoonLayoutManager
import eu.kanade.presentation.reader.PullArrowPill
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ChapterTransition
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.viewer.JoystickScrollHelper
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.NavigationRegion
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Implementation of a [Viewer] to display pages with a [RecyclerView].
 */
class WebtoonViewer(
    val activity: ReaderActivity,
    val isContinuous: Boolean = true,
    private val tapByPage: Boolean = false,
    // KMK -->
    @param:ColorInt private val seedColor: Int? = null,
    private val readerPreferences: ReaderPreferences = globalAppGraph.readerPreferences,
    // KMK <--
) : Viewer {

    val downloadManager: DownloadManager by lazy { globalAppGraph.downloadManager }

    private val scope = MainScope()

    /**
     * Recycler view used by this viewer.
     */
    val recycler = WebtoonRecyclerView(activity)

    /**
     * Frame containing the recycler view.
     */
    private val frame = WebtoonFrame(activity)

    /**
     * Distance to scroll when the user taps on one side of the recycler view.
     */
    private val scrollDistance = activity.resources.displayMetrics.heightPixels * 3 / 4

    /**
     * Layout manager of the recycler view.
     */
    private val layoutManager = WebtoonLayoutManager(activity, scrollDistance)

    /**
     * Configuration used by this viewer, like allow taps, or crop image borders.
     */
    val config = WebtoonConfig(scope)

    // KMK -->
    /** Accumulates fractional stick deltas so slow tilts are not truncated by [RecyclerView.scrollBy]. */
    private var joystickScrollRemainder = 0f
    private val joystickScroll = JoystickScrollHelper(
        scrollByPx = { dy ->
            joystickScrollRemainder += dy
            val step = joystickScrollRemainder.toInt()
            if (step != 0) {
                joystickScrollRemainder -= step
                recycler.scrollBy(0, step)
            }
        },
        maxSpeedPxPerSec = ::controllerMaxSpeedPxPerSec,
        isEnabled = { !activity.viewModel.state.value.menuVisible },
    )
    // KMK <--

    /**
     * Adapter of the recycler view.
     */
    private val adapter = WebtoonAdapter(
        this,
        // KMK -->
        seedColor = seedColor,
        // KMK <--
    )

    /**
     * Currently active item. It can be a chapter page or a chapter transition.
     */
    /* [EXH] private */
    var currentPage: Any? = null

    private val threshold: Int =
        // KMK -->
        readerPreferences
            // KMK <--
            .readerHideThreshold()
            .get()
            .threshold

    init {
        recycler.setItemViewCacheSize(RECYCLER_VIEW_CACHE_SIZE)
        recycler.isVisible = false // Don't let the recycler layout yet
        recycler.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        recycler.isFocusable = false
        recycler.itemAnimator = null
        recycler.layoutManager = layoutManager
        recycler.adapter = adapter
        recycler.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    onScrolled()

                    if ((dy > threshold || dy < -threshold) && activity.viewModel.state.value.menuVisible) {
                        activity.hideMenu()
                    }

                    if (dy < 0) {
                        val firstIndex = layoutManager.findFirstVisibleItemPosition()
                        val firstItem = adapter.items.getOrNull(firstIndex)
                        if (firstItem is ChapterTransition.Prev && firstItem.to != null) {
                            activity.requestPreloadChapter(firstItem.to)
                        }
                    }

                    val lastIndex = layoutManager.findLastEndVisibleItemPosition()
                    val lastItem = adapter.items.getOrNull(lastIndex)
                    if (lastItem is ChapterTransition.Next && lastItem.to == null) {
                        activity.showMenu()
                    }
                }
            },
        )
        recycler.tapListener = { event ->
            val viewPosition = IntArray(2)
            recycler.getLocationOnScreen(viewPosition)
            val viewPositionRelativeToWindow = IntArray(2)
            recycler.getLocationInWindow(viewPositionRelativeToWindow)
            val pos = PointF(
                (event.rawX - viewPosition[0] + viewPositionRelativeToWindow[0]) / recycler.width,
                (event.rawY - viewPosition[1] + viewPositionRelativeToWindow[1]) / recycler.originalHeight,
            )
            when (config.navigator.getAction(pos)) {
                NavigationRegion.MENU -> activity.toggleMenu()
                NavigationRegion.NEXT, NavigationRegion.RIGHT -> scrollDown()
                NavigationRegion.PREV, NavigationRegion.LEFT -> scrollUp()
            }
        }
        recycler.longTapListener = f@{ event ->
            if (activity.viewModel.state.value.menuVisible || config.longTapEnabled) {
                val child = recycler.findChildViewUnder(event.x, event.y)
                if (child != null) {
                    val position = recycler.getChildAdapterPosition(child)
                    val item = adapter.items.getOrNull(position)
                    if (item is ReaderPage) {
                        activity.onPageLongTap(item)
                        return@f true
                    }
                }
            }
            false
        }

        config.imagePropertyChangedListener = {
            refreshAdapter()
        }

        config.themeChangedListener = {
            ActivityCompat.recreate(activity)
        }

        config.doubleTapZoomChangedListener = {
            frame.doubleTapZoom = it
        }

        // KMK -->
        config.pinchToZoomChangedListener = {
            frame.pinchToZoom = it
        }

        config.webtoonScaleTypeChangedListener = f@{ scaleType ->
            if (!isContinuous && !readerPreferences.longStripGapSmartScale().get()) return@f

            recycler.post {
                recycler.doOnLayout doOnLayout@{
                    val currentWidth = recycler.width
                    val currentHeight = recycler.originalHeight
                    if (currentWidth <= 0 || currentHeight <= 0) return@doOnLayout

                    if (scaleType == ReaderPreferences.WebtoonScaleType.FIT) {
                        recycler.scaleTo(1f)
                        return@doOnLayout
                    }

                    val desiredRatio = scaleType.ratio
                    val screenRatio = currentWidth.toFloat() / currentHeight
                    val desiredWidth = currentHeight * desiredRatio
                    val desiredScale = desiredWidth / currentWidth

                    if (screenRatio > desiredRatio) {
                        recycler.scaleTo(desiredScale)
                    } else {
                        recycler.scaleTo(1f)
                    }
                }
            }
        }
        // KMK <--

        config.zoomPropertyChangedListener = {
            frame.zoomOutDisabled = it
        }

        config.navigationModeChangedListener = {
            val showOnStart = config.navigationOverlayOnStart || config.forceNavigationOverlay
            config.forceNavigationOverlay = false
            activity.binding.navigationOverlay.setNavigation(config.navigator, showOnStart)
        }

        recycler.doubleTapAnimDuration = config.doubleTapAnimDuration
        readerPreferences.doubleTapAnimSpeed().changes()
            .onEach { recycler.doubleTapAnimDuration = it }
            .launchIn(scope)

        frame.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        frame.addView(recycler)
        setupPullToSwitchChapter()
    }

    // KMK --> Optional pull-up / pull-down growing arrow chapter switch (disabled by default).
    internal var pullToSwitchEnabled: Boolean = readerPreferences.pullToSwitchChapter().get()
        private set
    private val pullRawPx = MutableStateFlow(0f)
    private var pullLastY = 0f
    private var pullDownY = 0f
    private var pullActive = false
    private var pullHapticFired = false
    private var pullAnimator: ValueAnimator? = null
    private var pullOverlay: ComposeView? = null
    private var lastCurrChapterUrl: String? = null

    private fun setupPullToSwitchChapter() {
        val density = activity.resources.displayMetrics.density
        val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
        val thresholdPx = 96f * density
        val maxPullPx = thresholdPx * 1.4f
        val maxShiftPx = 108f * density

        val overlay = ComposeView(activity).apply {
            visibility = View.GONE
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val raw by pullRawPx.collectAsState()
                val progress = (abs(raw) / thresholdPx).coerceIn(0f, 1f)
                val revealProgress = ((progress - 0.32f) / 0.68f).coerceIn(0f, 1f)
                val isTop = raw > 4f
                val isBottom = raw < -4f
                if ((!isTop && !isBottom) || revealProgress <= 0f) return@setContent
                val chapters = activity.viewModel.state.value.viewerChapters
                val targetName = if (isTop) {
                    chapters?.prevChapter?.chapter?.name
                } else {
                    chapters?.nextChapter?.chapter?.name
                } ?: return@setContent
                val ready = progress >= 1f
                val label = when {
                    ready -> stringResource(KMR.strings.chapter_pull_release, targetName)
                    isTop -> stringResource(KMR.strings.chapter_pull_previous, targetName)
                    else -> stringResource(KMR.strings.chapter_pull_next, targetName)
                }
                TachiyomiTheme {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PullArrowPill(
                            label = label,
                            isTop = isTop,
                            progress = revealProgress,
                            ready = ready,
                            modifier = Modifier
                                .align(if (isTop) Alignment.TopCenter else Alignment.BottomCenter)
                                .padding(
                                    top = if (isTop) 24.dp else 0.dp,
                                    bottom = if (!isTop) 28.dp else 0.dp,
                                )
                                .graphicsLayer {
                                    alpha = revealProgress
                                    val pillScale = 0.52f + revealProgress * 0.48f
                                    scaleX = pillScale
                                    scaleY = pillScale
                                },
                        )
                    }
                }
            }
        }
        pullOverlay = overlay
        // Place strictly behind `recycler` (index 0) so the pill peeks out as the page stretches.
        frame.addView(overlay, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        fun updatePullVisuals(raw: Float) {
            pullRawPx.value = raw
            val progress = (abs(raw) / thresholdPx).coerceIn(0f, 1f)
            val eased = progress.pow(0.82f)
            if (abs(raw) > 2f) {
                if (overlay.visibility != View.VISIBLE) overlay.visibility = View.VISIBLE
                val isTop = raw > 0f
                // Pure GPU-composited translation (no full-screen scaleY resampling on manga bitmaps).
                recycler.translationY = (if (isTop) 1f else -1f) * eased * maxShiftPx
                recycler.scaleY = 1f
            } else {
                if (overlay.visibility != View.GONE) overlay.visibility = View.GONE
                recycler.translationY = 0f
                recycler.scaleY = 1f
            }
        }

        fun releasePull() {
            val pulled = pullRawPx.value
            pullActive = false
            pullHapticFired = false
            if (pulled >= thresholdPx) {
                activity.lifecycleScope.launch { activity.viewModel.loadPreviousChapter() }
            } else if (pulled <= -thresholdPx) {
                activity.lifecycleScope.launch { activity.viewModel.loadNextChapter() }
            }
            pullAnimator?.cancel()
            if (abs(pulled) < 1f || activity.animatorDurationScale <= 0f) {
                updatePullVisuals(0f)
                return
            }
            pullAnimator = ValueAnimator.ofFloat(pulled, 0f).apply {
                duration = 220L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    updatePullVisuals(anim.animatedValue as Float)
                }
                start()
            }
        }

        readerPreferences.pullToSwitchChapter()
            .changes()
            .drop(1)
            .onEach { enabled ->
                pullToSwitchEnabled = enabled
                if (!enabled) {
                    pullAnimator?.cancel()
                    pullActive = false
                    pullHapticFired = false
                    updatePullVisuals(0f)
                }
                activity.viewModel.state.value.viewerChapters?.let {
                    adapter.setChapters(it, config.alwaysShowChapterTransition)
                }
            }
            .launchIn(scope)

        recycler.addOnItemTouchListener(
            object : RecyclerView.SimpleOnItemTouchListener() {
                private fun updatePullDelta(rv: RecyclerView, dy: Float) {
                    val chapters = activity.viewModel.state.value.viewerChapters
                    val itemCount = adapter.itemCount
                    val nearTop = itemCount > 0 && layoutManager.findFirstVisibleItemPosition() <= 0
                    val nearBottom = itemCount > 0 && layoutManager.findLastVisibleItemPosition() >= itemCount - 1
                    val atTop = nearTop && !rv.canScrollVertically(-1)
                    val atBottom = nearBottom && !rv.canScrollVertically(1)
                    val current = pullRawPx.value
                    val nextPull = when {
                        atTop && dy > 0f && chapters?.prevChapter != null ->
                            (current + dy * 0.55f).coerceIn(0f, maxPullPx)
                        atBottom && dy < 0f && chapters?.nextChapter != null ->
                            (current + dy * 0.55f).coerceIn(-maxPullPx, 0f)
                        current > 0f && dy < 0f ->
                            (current + dy).coerceAtLeast(0f)
                        current < 0f && dy > 0f ->
                            (current + dy).coerceAtMost(0f)
                        else -> current
                    }
                    if (nextPull != current) {
                        updatePullVisuals(nextPull)
                        if (abs(nextPull) <= 2f) {
                            // User reversed all the way back to 0: release pull cleanly so scrolling resumes.
                            pullActive = false
                            pullHapticFired = false
                        } else {
                            val reached = abs(nextPull) >= thresholdPx
                            if (reached && !pullHapticFired) {
                                rv.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            pullHapticFired = reached
                        }
                    }
                }

                override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                    // Fast path: zero allocations, zero pref reads, zero scroll queries when disabled.
                    if (!pullToSwitchEnabled) return false
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            pullAnimator?.cancel()
                            pullDownY = e.y
                            pullLastY = e.y
                            pullActive = false
                            pullHapticFired = false
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (pullActive) {
                                val dy = e.y - pullLastY
                                pullLastY = e.y
                                updatePullDelta(rv, dy)
                                return true
                            }
                            // Measure from anchor so slow drags accumulate past slop instead of resetting.
                            val totalDy = e.y - pullDownY
                            if (abs(totalDy) < touchSlop * 0.25f) return false
                            val itemCount = adapter.itemCount
                            if (itemCount == 0) return false
                            val firstVisible = layoutManager.findFirstVisibleItemPosition()
                            val lastVisible = layoutManager.findLastVisibleItemPosition()
                            val nearTop = firstVisible <= 0
                            val nearBottom = lastVisible >= itemCount - 1
                            // Skip canScrollVertically() entirely mid-chapter.
                            if (!nearTop && !nearBottom) return false
                            val chapters = activity.viewModel.state.value.viewerChapters
                            val canPullPrev = nearTop && !rv.canScrollVertically(-1) &&
                                totalDy > 0f && chapters?.prevChapter != null
                            val canPullNext = nearBottom && !rv.canScrollVertically(1) &&
                                totalDy < 0f && chapters?.nextChapter != null
                            if (!canPullPrev && !canPullNext) {
                                // Reset anchor when scrolling normally into the chapter.
                                pullDownY = e.y
                                pullLastY = e.y
                                return false
                            }
                            pullActive = true
                            pullLastY = e.y
                            updatePullDelta(rv, totalDy)
                            return true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (pullActive || abs(pullRawPx.value) > 1f) {
                                if (e.actionMasked == MotionEvent.ACTION_UP) {
                                    releasePull()
                                } else {
                                    pullAnimator?.cancel()
                                    pullActive = false
                                    pullHapticFired = false
                                    updatePullVisuals(0f)
                                }
                                return true
                            }
                        }
                    }
                    return false
                }

                override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
                    if (!pullToSwitchEnabled) return
                    when (e.actionMasked) {
                        MotionEvent.ACTION_MOVE -> {
                            val dy = e.y - pullLastY
                            pullLastY = e.y
                            updatePullDelta(rv, dy)
                        }
                        MotionEvent.ACTION_UP -> {
                            releasePull()
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            pullAnimator?.cancel()
                            pullActive = false
                            pullHapticFired = false
                            updatePullVisuals(0f)
                        }
                    }
                }
            },
        )
    }
    // KMK <--

    private fun checkAllowPreload(page: ReaderPage?): Boolean {
        // Page is transition page - preload allowed
        page ?: return true

        // Initial opening - preload allowed
        currentPage ?: return true

        val nextItem = adapter.items.getOrNull(adapter.items.size - 1)
        val nextChapter = (nextItem as? ChapterTransition.Next)?.to ?: (nextItem as? ReaderPage)?.chapter

        // Allow preload for
        // 1. Going between pages of same chapter
        // 2. Next chapter page
        return when (page.chapter) {
            (currentPage as? ReaderPage)?.chapter -> true
            nextChapter -> true
            else -> false
        }
    }

    /**
     * Returns the view this viewer uses.
     */
    override fun getView(): View {
        return frame
    }

    /**
     * Destroys this viewer. Called when leaving the reader or swapping viewers.
     */
    override fun destroy() {
        // KMK -->
        pullAnimator?.cancel()
        pullOverlay = null
        joystickScroll.stop()
        joystickScrollRemainder = 0f
        // KMK <--
        super.destroy()
        scope.cancel()
    }

    /**
     * Called from the RecyclerView listener when a [page] is marked as active. It notifies the
     * activity of the change and requests the preload of the next chapter if this is the last page.
     */
    private fun onPageSelected(page: ReaderPage, allowPreload: Boolean) {
        val pages = page.chapter.pages ?: return
        logcat { "onPageSelected: ${page.number}/${pages.size}" }
        activity.onPageSelected(page)

        // Preload next chapter once we're within the last 5 pages of the current chapter
        val inPreloadRange = pages.size - page.number < 5
        if (inPreloadRange && allowPreload && page.chapter == adapter.currentChapter) {
            logcat { "Request preload next chapter because we're at page ${page.number} of ${pages.size}" }
            val nextItem = adapter.items.getOrNull(adapter.items.size - 1)
            val transitionChapter = (nextItem as? ChapterTransition.Next)?.to ?: (nextItem as?ReaderPage)?.chapter
            if (transitionChapter != null) {
                logcat { "Requesting to preload chapter ${transitionChapter.chapter.chapter_number}" }
                activity.requestPreloadChapter(transitionChapter)
            }
        }
    }

    /**
     * Called from the RecyclerView listener when a [transition] is marked as active. It request the
     * preload of the destination chapter of the transition.
     */
    private fun onTransitionSelected(transition: ChapterTransition) {
        logcat { "onTransitionSelected: $transition" }
        val toChapter = transition.to
        if (toChapter != null) {
            logcat { "Request preload destination chapter because we're on the transition" }
            activity.requestPreloadChapter(toChapter)
        }
    }

    /**
     * Tells this viewer to set the given [chapters] as active.
     */
    override fun setChapters(chapters: ViewerChapters) {
        val currUrl = chapters.currChapter.chapter.url
        val chapterChanged = lastCurrChapterUrl != null && lastCurrChapterUrl != currUrl
        lastCurrChapterUrl = currUrl
        val forceTransition = config.alwaysShowChapterTransition || currentPage is ChapterTransition
        adapter.setChapters(chapters, forceTransition)

        if (recycler.isGone || (pullToSwitchEnabled && chapterChanged)) {
            logcat { "Recycler first layout" }
            val pages = chapters.currChapter.pages ?: return
            moveToPage(pages[chapters.currChapter.requestedPage.coerceIn(0, pages.lastIndex)])
            recycler.isVisible = true
        }
    }

    /**
     * Tells this viewer to move to the given [page].
     */
    override fun moveToPage(page: ReaderPage) {
        val position = adapter.items.indexOf(page)
        if (position != -1) {
            layoutManager.scrollToPositionWithOffset(position, 0)
            if (layoutManager.findLastEndVisibleItemPosition() == -1) {
                onScrolled(pos = position)
            }
        } else {
            logcat { "Page $page not found in adapter" }
        }
    }

    fun onScrolled(pos: Int? = null) {
        // A page too tall for the decoder was replaced by its segments after this viewer built its
        // item list, so the position below has to be resolved against the rebuilt one.
        val reconciled = syncPageList()
        // An explicit position is an index into the list the rebuild just replaced, so it only
        // survives when nothing changed.
        val position = if (reconciled || pos == null) layoutManager.findLastEndVisibleItemPosition() else pos
        val item = adapter.items.getOrNull(position)
        val allowPreload = checkAllowPreload(item as? ReaderPage)
        if (item != null && currentPage != item) {
            currentPage = item
            when (item) {
                is ReaderPage -> onPageSelected(item, allowPreload)
                is ChapterTransition -> onTransitionSelected(item)
            }
        }
    }

    /**
     * Rebuilds the item list if the chapter's page list was replaced underneath us.
     * Returns true when it changed, so an explicit position can be discarded.
     */
    private fun syncPageList(): Boolean {
        val chapter = adapter.currentChapter ?: return false
        if (!adapter.syncPageList(chapter)) return false
        return true
    }

    /**
     * Rebuilds the item list when a newly loaded chapter page list is published underneath us.
     * Posted rather than called inline, because the caller is a holder mid-decode and the rebuild
     * rebinds holders - including the one that asked.
     */
    internal fun onPageReady(page: ReaderPage) {
        val chapter = adapter.currentChapter ?: return
        // A page of an adjacent chapter finishing its load says nothing about this chapter's list,
        // and it is not the current chapter the adapter would rebuild from either.
        if (page.chapter !== chapter) return
        if (chapter.pageListVersion == adapter.currentPageListVersion) return
        recycler.post { onScrolled() }
    }

    /**
     * Scrolls up by [scrollDistance].
     */
    private fun scrollUp() {
        if (!isContinuous && config.tapByPage) {
            val currentPage = currentPage
            if (currentPage is ReaderPage) {
                val position = adapter.items.indexOf(currentPage)
                val prevItem = adapter.items.getOrNull(position - 1)
                if (prevItem is ReaderPage) {
                    if (config.usePageTransitions) {
                        recycler.smoothScrollToPosition(position - 1)
                    } else {
                        recycler.scrollToPosition(position - 1)
                    }
                    return
                }
            }
        }
        if (config.usePageTransitions) {
            recycler.smoothScrollBy(0, -scrollDistance)
        } else {
            recycler.scrollBy(0, -scrollDistance)
        }
    }

    /**
     * Scrolls one screen over a period of time
     */
    fun linearScroll(duration: Duration) {
        recycler.smoothScrollBy(
            0,
            activity.resources.displayMetrics.heightPixels,
            LinearInterpolator(),
            duration.inWholeMilliseconds.toInt(),
        )
    }

    override val isVertical: Boolean = true

    override fun moveToNext() {
        if (readerPreferences.smoothAutoScroll().get()) {
            linearScroll(readerPreferences.autoscrollInterval().get().toDouble().seconds)
        } else {
            scrollDown()
        }
    }

    override val currentReaderPage: ReaderPage?
        get() = currentPage as? ReaderPage

    /**
     * Scrolls down by [scrollDistance].
     */
    /* [EXH] private */
    fun scrollDown() {
        // SY -->
        if (!isContinuous && config.tapByPage) {
            val currentPage = currentPage
            if (currentPage is ReaderPage) {
                val position = adapter.items.indexOf(currentPage)
                val nextItem = adapter.items.getOrNull(position + 1)
                if (nextItem is ReaderPage) {
                    if (config.usePageTransitions) {
                        recycler.smoothScrollToPosition(position + 1)
                    } else {
                        recycler.scrollToPosition(position + 1)
                    }
                    return
                }
            }
        }
        scrollDownBy()
    }

    private fun scrollDownBy() {
        // SY <--
        if (config.usePageTransitions) {
            recycler.smoothScrollBy(0, scrollDistance)
        } else {
            recycler.scrollBy(0, scrollDistance)
        }
    }

    /**
     * Called from the containing activity when a key [event] is received. It should return true
     * if the event was handled, false otherwise.
     */
    override fun handleKeyEvent(event: KeyEvent): Boolean {
        val isUp = event.action == KeyEvent.ACTION_UP

        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (!config.volumeKeysEnabled || activity.viewModel.state.value.menuVisible) {
                    return false
                } else if (isUp) {
                    if (!config.volumeKeysInverted) scrollDown() else scrollUp()
                }
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (!config.volumeKeysEnabled || activity.viewModel.state.value.menuVisible) {
                    return false
                } else if (isUp) {
                    if (!config.volumeKeysInverted) scrollUp() else scrollDown()
                }
            }
            KeyEvent.KEYCODE_MENU -> if (isUp) activity.toggleMenu()

            // KMK --> Stick-emulated / held D-pad: continuous scroll. Page keys stay discrete.
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            -> {
                if (activity.viewModel.state.value.menuVisible) {
                    joystickScroll.stop()
                    return false
                }
                return joystickScroll.onDpadKeyEvent(event)
            }

            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_PAGE_UP,
            -> {
                if (activity.viewModel.state.value.menuVisible) return false
                if (isUp) scrollUp()
            }

            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_PAGE_DOWN,
            -> {
                if (activity.viewModel.state.value.menuVisible) return false
                if (isUp) scrollDown()
            }
            // KMK <--
            else -> return false
        }
        return true
    }

    /**
     * Called from the containing activity when a generic motion [event] is received. It should
     * return true if the event was handled, false otherwise.
     */
    override fun handleGenericMotionEvent(event: MotionEvent): Boolean {
        // KMK -->
        return joystickScroll.onGenericMotionEvent(event)
        // KMK <--
    }

    // KMK -->
    private fun controllerMaxSpeedPxPerSec(): Float {
        val speed = readerPreferences.controllerScrollSpeed().get()
            .coerceIn(
                ReaderPreferences.CONTROLLER_SCROLL_SPEED_MIN,
                ReaderPreferences.CONTROLLER_SCROLL_SPEED_MAX,
            )
        val viewport = activity.resources.displayMetrics.heightPixels.toFloat()
        return speed * viewport / ReaderPreferences.CONTROLLER_SCROLL_SPEED_DEFAULT
    }
    // KMK <--

    /**
     * Notifies adapter of changes around the current page to trigger a relayout in the recycler.
     * Used when an image configuration is changed.
     */
    private fun refreshAdapter() {
        val position = layoutManager.findLastEndVisibleItemPosition()
        adapter.refresh()
        val start = max(0, position - 3)
        val end = min(position + 3, adapter.itemCount - 1)
        if (end >= start) {
            adapter.notifyItemRangeChanged(start, end - start + 1)
        }
    }
}

// Double the cache size to reduce rebinds/recycles incurred by the extra layout space on scroll direction changes
private const val RECYCLER_VIEW_CACHE_SIZE = 4
