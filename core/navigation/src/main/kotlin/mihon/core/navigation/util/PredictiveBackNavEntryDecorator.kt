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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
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
    enabled: Boolean = true,
): NavEntryDecorator<T> {
    return remember(currentRoute, enabled) {
        PredictiveBackNavEntryDecorator(
            currentRoute = currentRoute,
            enabled = enabled,
        )
    }
}

private class PredictiveBackNavEntryDecorator<T : Any>(
    private val currentRoute: () -> NavKey?,
    private val enabled: Boolean,
) : NavEntryDecorator<T>(
    decorate = { entry ->
        if (!enabled || entry.metadata.contains(OverlaySheetScene.OverlaySheetKey)) {
            entry.Content()
        } else {
            PredictiveBackEntryContainer(
                entryKey = entry.contentKey,
                currentRoute = currentRoute,
                content = { entry.Content() },
            )
        }
    },
)

@Composable
private fun PredictiveBackEntryContainer(
    entryKey: Any,
    currentRoute: () -> NavKey?,
    content: @Composable () -> Unit,
) {
    val dispatcherOwner = LocalNavigationEventDispatcherOwner.current
    if (dispatcherOwner == null) {
        content()
        return
    }

    val navTransition = LocalNavAnimatedContentScope.current.transition
    val navEventState by dispatcherOwner.navigationEventDispatcher.transitionState.collectAsState()
    val view = LocalView.current
    val density = LocalDensity.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val maxScrimAlpha = if (isDark) MAX_SCRIM_ALPHA_DARK else MAX_SCRIM_ALPHA_LIGHT
    val windowMarginPx = with(density) { WindowMargin.toPx() }
    val closingTranslationYPx = with(density) { ClosingTranslationY.toPx() }
    val maxCornerRadiusPx = remember(view) { displayCornerRadius(view) }

    val inProgressBack = (navEventState as? NavigationEventTransitionState.InProgress)
        ?.takeIf { it.direction == NavigationEventTransitionState.TRANSITIONING_BACK }

    val isLeaving = navTransition.targetState == EnterExitState.PostExit
    val isEnteringBehind = navTransition.targetState == EnterExitState.Visible &&
        navTransition.currentState == EnterExitState.PreEnter
    val route = currentRoute()
    val isCurrentRoute = route != null && (entryKey == route || entryKey == route.toString())

    var initialTouchY by remember(entryKey) { mutableStateOf<Float?>(null) }
    var lastProgress by remember(entryKey) { mutableFloatStateOf(0f) }
    var lastTouchDeltaY by remember(entryKey) { mutableFloatStateOf(0f) }
    var lastSwipeEdge by remember(entryKey) { mutableIntStateOf(NavigationEvent.EDGE_NONE) }
    var hadGesture by remember(entryKey) { mutableStateOf(false) }
    var isCommitting by remember(entryKey) { mutableStateOf(false) }

    val closingTimeProgress = remember(entryKey) { Animatable(0f) }
    val scrimCommitProgress = remember(entryKey) { Animatable(0f) }

    // Capture live gesture values for both leaving card and entering-behind scrim
    if (inProgressBack != null && (isLeaving || isEnteringBehind || isCurrentRoute)) {
        val event = inProgressBack.latestEvent
        if (initialTouchY == null) {
            initialTouchY = event.touchY
        }
        lastProgress = event.progress.coerceIn(0f, 1f)
        lastTouchDeltaY = event.touchY - (initialTouchY ?: event.touchY)
        lastSwipeEdge = event.swipeEdge
        hadGesture = true
        isCommitting = false
    }

    // Trigger commit or cancel once the gesture returns to Idle
    LaunchedEffect(inProgressBack != null, isLeaving, isEnteringBehind) {
        if (inProgressBack == null && hadGesture) {
            if (isLeaving) {
                isCommitting = true
                closingTimeProgress.snapTo(0f)
                closingTimeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = CLOSING_DURATION_MILLIS,
                        easing = LinearEasing,
                    ),
                )
            } else if (isEnteringBehind) {
                isCommitting = true
                scrimCommitProgress.snapTo(0f)
                launch {
                    scrimCommitProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = SCRIM_FADE_DURATION_MILLIS,
                            easing = LinearEasing,
                        ),
                    )
                }
            } else {
                // Gesture cancelled: reset cached values cleanly
                hadGesture = false
                isCommitting = false
                initialTouchY = null
                lastProgress = 0f
                lastTouchDeltaY = 0f
                lastSwipeEdge = NavigationEvent.EDGE_NONE
                closingTimeProgress.snapTo(0f)
                scrimCommitProgress.snapTo(0f)
            }
        } else if (!isLeaving && !isEnteringBehind && inProgressBack == null) {
            hadGesture = false
            isCommitting = false
            initialTouchY = null
            lastProgress = 0f
            lastTouchDeltaY = 0f
            lastSwipeEdge = NavigationEvent.EDGE_NONE
        }
    }

    val isGestureActive = (inProgressBack != null && (isLeaving || isCurrentRoute)) || (isLeaving && isCommitting)
    DisposableEffect(entryKey, isGestureActive) {
        PredictiveBackState.setActive(entryKey, isGestureActive)
        onDispose {
            PredictiveBackState.setActive(entryKey, false)
        }
    }

    val easedProgress = if (hadGesture) GestureEasing.transform(lastProgress) else 0f
    val activeLeavingTransform = isLeaving && hadGesture && (inProgressBack != null || isCommitting)
    val cornerProgress = if (activeLeavingTransform) {
        if (isCommitting) 1f else easedProgress.coerceIn(0f, 1f)
    } else {
        0f
    }
    val cornerRadiusDp = with(density) { (maxCornerRadiusPx * cornerProgress).toDp() }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!activeLeavingTransform) return@graphicsLayer

                    val scale = 1f - (1f - MIN_SCALE) * easedProgress
                    scaleX = scale
                    scaleY = scale

                    val scaledWidth = size.width * scale
                    val centeredLeft = (size.width - scaledWidth) / 2f
                    val targetLeft = when (lastSwipeEdge) {
                        NavigationEvent.EDGE_RIGHT -> easedProgress * windowMarginPx
                        NavigationEvent.EDGE_LEFT -> size.width - easedProgress * windowMarginPx - scaledWidth
                        else -> centeredLeft
                    }
                    translationX = targetLeft - centeredLeft

                    val maxOffsetY = (size.height / 20f - windowMarginPx).coerceAtLeast(0f)
                    val rawRatioY = if (size.height > 0f) {
                        (kotlin.math.abs(lastTouchDeltaY) / size.height).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val fingerEaseY = rawRatioY * rawRatioY
                    val dragY = sign(lastTouchDeltaY) * fingerEaseY * maxOffsetY

                    val commitT = if (isCommitting) closingTimeProgress.value else 0f
                    val commitEased = ClosingEasing.transform(commitT)
                    translationY = dragY + commitEased * closingTranslationYPx

                    alpha = if (isCommitting) {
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

                    if (maxCornerRadiusPx > 0f && cornerRadiusDp.value > 0f) {
                        shape = RoundedCornerShape(cornerRadiusDp)
                        clip = true
                    }
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            content()
        }

        // Underlying scrim fades out as the user drags back or commits the pop
        if (isEnteringBehind && hadGesture) {
            val scrimFactor = if (isCommitting) {
                1f - ScrimEasing.transform(scrimCommitProgress.value)
            } else {
                1f - easedProgress
            }
            val scrimAlpha = (maxScrimAlpha * scrimFactor).coerceIn(0f, 1f)
            if (scrimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = scrimAlpha)),
                )
            }
        }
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
