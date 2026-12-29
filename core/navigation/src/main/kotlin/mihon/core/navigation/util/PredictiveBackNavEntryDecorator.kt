package mihon.core.navigation.util

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

/**
 * Tracks whether a predictive-back gesture or its commit animation is currently active so
 * shared-element cover transitions suppress themselves and let the whole screen shrink cleanly.
 */
object PredictiveBackState {
    private val activeOwners = mutableSetOf<Any>()

    var isActive: Boolean by mutableStateOf(false)
        private set

    internal fun setActive(owner: Any, active: Boolean) {
        val changed = if (active) activeOwners.add(owner) else activeOwners.remove(owner)
        if (changed) {
            isActive = activeOwners.isNotEmpty()
        }
    }
}

private const val MIN_SCALE = 0.85f
private const val SCRIM_FADE_DURATION_MILLIS = 233
private const val MAX_SCRIM_ALPHA_DARK = 0.8f
private const val MAX_SCRIM_ALPHA_LIGHT = 0.2f
private const val CLOSING_DURATION_MILLIS = 250
private const val CLOSING_FADE_START_MILLIS = 25
private const val CLOSING_FADE_END_MILLIS = 125
private val ClosingTranslationY = 115.dp
private val WindowMargin = 8.dp
private val FallbackCornerRadius = 24.dp
private const val SETTLE_DURATION_MILLIS = 1000
private val GestureEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
private val ClosingEasing = Easing { 1f - (1f - it).pow(3.4f) }
private val ScrimEasing = Easing { (cos((it + 1) * PI) / 2 + 0.5).toFloat() }

/**
 * Holds the Nav3 `AnimatedContent` transition open without altering screen alphas so
 * [PredictiveBackNavEntryDecorator] drives the Launcher3-style scale, shift, corner radius,
 * scrim, and commit fade directly in `graphicsLayer`.
 */
fun predictiveBackPop(): ContentTransform =
    fadeIn(tween(SETTLE_DURATION_MILLIS), initialAlpha = 1f) togetherWith
        fadeOut(tween(SETTLE_DURATION_MILLIS), targetAlpha = 1f)

@Composable
fun <T : Any> rememberPredictiveBackNavEntryDecorator(
    currentRoute: () -> NavKey?,
    enabled: () -> Boolean = { true },
    isHeroRoute: (NavKey?) -> Boolean = { false },
): NavEntryDecorator<T> {
    val latestCurrentRoute by rememberUpdatedState(currentRoute)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestIsHeroRoute by rememberUpdatedState(isHeroRoute)
    return remember {
        PredictiveBackNavEntryDecorator(
            currentRoute = { latestCurrentRoute() },
            enabled = { latestEnabled() },
            isHeroRoute = { latestIsHeroRoute(it) },
        )
    }
}

private class GestureMotion {
    var progress by mutableFloatStateOf(0f)
    var commit by mutableFloatStateOf(0f)
    var scrimCommit by mutableFloatStateOf(0f)
    var swipeEdge by mutableIntStateOf(NavigationEvent.EDGE_NONE)
    var initialTouchY by mutableStateOf<Float?>(null)
    var deltaY by mutableFloatStateOf(0f)
    var startRoute by mutableStateOf<NavKey?>(null)
    var engaged by mutableStateOf(false)
    var closing by mutableStateOf(false)
    var ending: Job? = null

    fun reset() {
        progress = 0f
        commit = 0f
        scrimCommit = 0f
        swipeEdge = NavigationEvent.EDGE_NONE
        initialTouchY = null
        deltaY = 0f
        startRoute = null
        engaged = false
        closing = false
    }
}

private class PredictiveBackNavEntryDecorator<T : Any>(
    private val currentRoute: () -> NavKey?,
    private val enabled: () -> Boolean,
    private val isHeroRoute: (NavKey?) -> Boolean,
) : NavEntryDecorator<T>(
    decorate = { entry ->
        if (entry.metadata.contains(OverlaySheetScene.OverlaySheetKey)) {
            entry.Content()
        } else {
            PredictiveBackEntryContainer(
                entryKey = entry.contentKey,
                isHeroEntry = entry.metadata.contains(SharedElementHeroKey),
                currentRoute = currentRoute,
                enabled = enabled,
                isHeroRoute = isHeroRoute,
                content = { entry.Content() },
            )
        }
    },
)

@Composable
private fun PredictiveBackEntryContainer(
    entryKey: Any,
    isHeroEntry: Boolean,
    currentRoute: () -> NavKey?,
    enabled: () -> Boolean,
    isHeroRoute: (NavKey?) -> Boolean,
    content: @Composable () -> Unit,
) {
    val isEnabled = enabled()
    val dispatcherOwner = LocalNavigationEventDispatcherOwner.current
    val navTransition = LocalNavAnimatedContentScope.current.transition
    val closing = navTransition.targetState == EnterExitState.PostExit
    val entering = navTransition.currentState == EnterExitState.PreEnter &&
        navTransition.targetState == EnterExitState.Visible
    val isTransitionSettled = navTransition.currentState == navTransition.targetState

    val currentRouteState by rememberUpdatedState(currentRoute)
    val isHeroRouteState by rememberUpdatedState(isHeroRoute)
    val isClosingState by rememberUpdatedState(closing)
    val isEnteringState by rememberUpdatedState(entering)
    val isTransitionSettledState by rememberUpdatedState(isTransitionSettled)
    val motion = remember(entryKey) { GestureMotion() }

    LaunchedEffect(motion, dispatcherOwner, isEnabled) {
        if (!isEnabled || dispatcherOwner == null) {
            motion.ending?.cancel()
            motion.ending = null
            motion.reset()
            return@LaunchedEffect
        }
        val gestures: StateFlow<NavigationEventTransitionState> =
            dispatcherOwner.navigationEventDispatcher.transitionState
        gestures.collect { eventState ->
            val back = (eventState as? NavigationEventTransitionState.InProgress)
                ?.takeIf { it.direction == NavigationEventTransitionState.TRANSITIONING_BACK }
            if (back != null) {
                motion.ending?.cancel()
                motion.ending = null
                val event = back.latestEvent
                if (!motion.engaged) {
                    if (!isClosingState && !isEnteringState) return@collect
                    val activeRoute = currentRouteState()
                    if (isHeroEntry || isHeroRouteState(activeRoute)) return@collect
                    motion.engaged = true
                    motion.closing = isClosingState
                    motion.startRoute = activeRoute
                    motion.commit = 0f
                    motion.scrimCommit = 0f
                    motion.initialTouchY = event.touchY
                }
                motion.progress = event.progress.coerceIn(0f, 1f)
                motion.swipeEdge = event.swipeEdge
                motion.deltaY = event.touchY - (motion.initialTouchY ?: event.touchY)
            } else if (motion.engaged) {
                val committed = currentRouteState() != motion.startRoute
                motion.ending?.cancel()
                motion.ending = launch {
                    if (committed) {
                        val scrimJob = launch {
                            val scrimAnim = Animatable(motion.scrimCommit)
                            scrimAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = SCRIM_FADE_DURATION_MILLIS,
                                    easing = LinearEasing,
                                ),
                            ) {
                                motion.scrimCommit = value
                            }
                        }
                        val commitAnim = launch {
                            val anim = Animatable(motion.commit)
                            anim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = CLOSING_DURATION_MILLIS,
                                    easing = LinearEasing,
                                ),
                            ) {
                                motion.commit = value
                            }
                        }
                        scrimJob.join()
                        commitAnim.join()
                        if (!motion.closing) {
                            motion.reset()
                        }
                    } else {
                        // Cancelled gesture: smoothly settle back to 0f, stopping early once Nav3 settles.
                        val duration = (motion.progress * SETTLE_DURATION_MILLIS).toInt()
                        if (duration > 0 && !isTransitionSettledState) {
                            val settleAnim = Animatable(motion.progress)
                            val settleJob = launch {
                                settleAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(
                                        durationMillis = duration,
                                        easing = LinearEasing,
                                    ),
                                ) {
                                    motion.progress = value
                                }
                            }
                            val watcher = launch {
                                snapshotFlow { isTransitionSettledState }.first { it }
                                settleJob.cancel()
                            }
                            settleJob.join()
                            watcher.cancel()
                        }
                        motion.reset()
                    }
                }
            }
        }
    }

    // Track active predictive-back strictly on genuine non-hero closing or entering entries so
    // nested tab gestures or hero route pops never suppress shared-element cover flights.
    val isHeroTransition = isHeroEntry ||
        isHeroRouteState(currentRouteState()) ||
        isHeroRouteState(motion.startRoute)
    val participates = isEnabled && !isHeroTransition && (closing || entering) && motion.engaged && motion.progress > 0.01f
    DisposableEffect(entryKey, participates) {
        PredictiveBackState.setActive(entryKey, participates)
        onDispose {
            PredictiveBackState.setActive(entryKey, false)
        }
    }

    val view = LocalView.current
    val density = LocalDensity.current
    val bgLuminance = MaterialTheme.colorScheme.background.luminance()
    val isDark = bgLuminance < 0.5f
    val isAmoled = isDark && bgLuminance < 0.01f
    val maxScrimAlpha = if (isDark) MAX_SCRIM_ALPHA_DARK else MAX_SCRIM_ALPHA_LIGHT
    val windowMarginPx = with(density) { WindowMargin.toPx() }
    val closingTranslationYPx = with(density) { ClosingTranslationY.toPx() }
    val fallbackCornerRadiusPx = with(density) { FallbackCornerRadius.toPx() }
    val strokeWidthPx = with(density) { 1.dp.toPx() }

    Box(
        propagateMinConstraints = true,
        modifier = Modifier
            .graphicsLayer {
                if (!isEnabled || isHeroTransition || !closing || !motion.engaged) return@graphicsLayer

                val easedProgress = GestureEasing.transform(motion.progress)
                val scale = 1f - (1f - MIN_SCALE) * easedProgress
                scaleX = scale
                scaleY = scale

                val scaledWidth = size.width * scale
                val scaledHeight = size.height * scale
                val centeredLeft = (size.width - scaledWidth) / 2f
                val targetLeft = when (motion.swipeEdge) {
                    NavigationEvent.EDGE_RIGHT -> easedProgress * windowMarginPx
                    NavigationEvent.EDGE_LEFT -> size.width - easedProgress * windowMarginPx - scaledWidth
                    else -> centeredLeft
                }
                translationX = targetLeft - centeredLeft

                val halfHeight = size.height / 2f
                val deltaYRatio = if (halfHeight > 0f) {
                    min(halfHeight, abs(motion.deltaY)) / halfHeight
                } else {
                    0f
                }
                val easedYRatio = 1f - (1f - deltaYRatio).pow(2)
                val maxTranslationY = max(0f, (size.height - scaledHeight) / 2f - windowMarginPx)
                val gestureTranslationY = sign(motion.deltaY) * easedYRatio * maxTranslationY

                val commitT = motion.commit
                val commitEased = ClosingEasing.transform(commitT)
                translationY = gestureTranslationY + commitEased * closingTranslationYPx

                alpha = if (commitT > 0f) {
                    val elapsedMs = commitT * CLOSING_DURATION_MILLIS
                    when {
                        elapsedMs <= CLOSING_FADE_START_MILLIS -> 1f
                        elapsedMs >= CLOSING_FADE_END_MILLIS -> 0f
                        else -> 1f - (elapsedMs - CLOSING_FADE_START_MILLIS) /
                            (CLOSING_FADE_END_MILLIS - CLOSING_FADE_START_MILLIS).toFloat()
                    }
                } else {
                    1f
                }

                // Read corner radius live inside graphicsLayer so pre-inset caches never return 0.
                val radiusPx = displayCornerRadius(view).let { if (it > 0f) it else fallbackCornerRadiusPx }
                val cornerRadius = easedProgress * radiusPx / scale
                shape = RoundedCornerShape(cornerRadius)
                clip = true
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                if (!isEnabled || isHeroTransition || !motion.engaged) return@drawWithContent
                val easedProgress = GestureEasing.transform(motion.progress)
                if (entering) {
                    val scrimFactor = if (motion.commit > 0f || motion.scrimCommit > 0f) {
                        1f - ScrimEasing.transform(motion.scrimCommit)
                    } else {
                        1f - easedProgress
                    }
                    val scrimAlpha = (maxScrimAlpha * scrimFactor).coerceIn(0f, 1f)
                    if (scrimAlpha > 0f) {
                        drawRect(color = Color.Black.copy(alpha = scrimAlpha))
                    }
                } else if (closing && isAmoled && easedProgress > 0.001f) {
                    val scale = 1f - (1f - MIN_SCALE) * easedProgress
                    val radiusPx = displayCornerRadius(view).let { if (it > 0f) it else fallbackCornerRadiusPx }
                    val cornerRadius = easedProgress * radiusPx / scale
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.14f * easedProgress),
                        cornerRadius = CornerRadius(cornerRadius, cornerRadius),
                        style = Stroke(width = strokeWidthPx),
                    )
                }
            },
    ) {
        content()
    }
}

private fun displayCornerRadius(view: View): Float {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0f
    return view.rootWindowInsets
        ?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
        ?.radius
        ?.toFloat()
        ?: 0f
}
