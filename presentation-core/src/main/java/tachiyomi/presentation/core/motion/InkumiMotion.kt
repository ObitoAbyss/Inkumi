package tachiyomi.presentation.core.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Shared motion tokens and helpers for Inkumi UI transitions.
 *
 * Centralizes durations, easings, springs, and reduced-motion-aware transition builders so
 * `:presentation-core` and `:app` stay visually consistent without duplicating magic numbers.
 */
object InkumiMotion {
    /** Material 3 emphasized easing (general UI movement). */
    val EMPHASIZED: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Material 3 emphasized decelerate (entering elements). */
    val EMPHASIZED_DECELERATE: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Material 3 emphasized accelerate (exiting elements). */
    val EMPHASIZED_ACCELERATE: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Quick micro-interaction duration (state swaps, icon morphs). */
    const val MICRO_DURATION = 150

    /** Short transition duration (search bar, toolbar, dialog dim). */
    const val SHORT_DURATION = 180

    /** Bottom nav / rail tab switch duration (fade-through). */
    const val TAB_DURATION = 220

    /** Bottom bar / reader chrome show/hide duration. */
    const val NAV_BAR_DURATION = 220

    /** Reader bars slide duration. */
    const val READER_BAR_SLIDE = 200

    /** Reader bars fade duration. */
    const val READER_BAR_FADE = 150

    /** Bottom sheet / modal enter duration. */
    const val SHEET_ENTER = 260

    /** Bottom sheet / modal exit duration (snappier than enter). */
    const val SHEET_EXIT = 180

    /** Screen push enter duration. */
    const val SCREEN_ENTER = 300

    /** Screen push/pop exit duration. */
    const val SCREEN_EXIT = 250

    /** Subtle spring for small icon pops (e.g., favorite/bookmark state feedback). */
    fun <T> microBounceSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.6f,
        stiffness = Spring.StiffnessMedium,
    )

    /** Gentle settle spring for list/grid placement and layout transitions. */
    fun <T> gentleSpring(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** Returns a tween spec, or instant [snap] when [reducedMotion] is enabled. */
    fun <T> tweenOrSnap(
        durationMillis: Int,
        easing: Easing = EMPHASIZED,
        delayMillis: Int = 0,
        reducedMotion: Boolean = false,
    ): FiniteAnimationSpec<T> = if (reducedMotion || durationMillis <= 0) {
        snap()
    } else {
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = easing)
    }

    /** Returns a float tween spec honoring [reducedMotion]. */
    fun floatSpec(
        durationMillis: Int,
        easing: Easing = EMPHASIZED,
        reducedMotion: Boolean = false,
    ): FiniteAnimationSpec<Float> = tweenOrSnap(durationMillis, easing, reducedMotion = reducedMotion)

    /** Returns an [IntOffset] tween spec honoring [reducedMotion]. */
    fun offsetSpec(
        durationMillis: Int,
        easing: Easing = EMPHASIZED,
        reducedMotion: Boolean = false,
    ): FiniteAnimationSpec<IntOffset> = tweenOrSnap(durationMillis, easing, reducedMotion = reducedMotion)

    /** Returns an [IntSize] tween spec honoring [reducedMotion]. */
    fun sizeSpec(
        durationMillis: Int,
        easing: Easing = EMPHASIZED,
        reducedMotion: Boolean = false,
    ): FiniteAnimationSpec<IntSize> = tweenOrSnap(durationMillis, easing, reducedMotion = reducedMotion)

    /** Standard enter transition for top status banners. */
    fun bannerEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        EnterTransition.None
    } else {
        expandVertically(
            animationSpec = tween(SHORT_DURATION, easing = EMPHASIZED_DECELERATE),
            expandFrom = Alignment.Top,
        ) + fadeIn(tween(SHORT_DURATION, easing = EMPHASIZED_DECELERATE))
    }

    /** Standard exit transition for top status banners. */
    fun bannerExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        ExitTransition.None
    } else {
        shrinkVertically(
            animationSpec = tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE))
    }

    /** Standard enter transition for bottom action bars / selection menus. */
    fun bottomBarEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        EnterTransition.None
    } else {
        expandVertically(
            animationSpec = tween(NAV_BAR_DURATION, easing = EMPHASIZED_DECELERATE),
            expandFrom = Alignment.Bottom,
        ) + fadeIn(tween(MICRO_DURATION, easing = EMPHASIZED_DECELERATE))
    }

    /** Standard exit transition for bottom action bars / selection menus. */
    fun bottomBarExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        ExitTransition.None
    } else {
        shrinkVertically(
            animationSpec = tween(SHEET_EXIT, easing = EMPHASIZED_ACCELERATE),
            shrinkTowards = Alignment.Bottom,
        ) + fadeOut(tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE))
    }

    /** Standard enter transition for floating action buttons. */
    fun fabEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        EnterTransition.None
    } else {
        scaleIn(
            animationSpec = tween(SHORT_DURATION, easing = EMPHASIZED_DECELERATE),
            initialScale = 0.85f,
        ) + fadeIn(tween(MICRO_DURATION, easing = EMPHASIZED_DECELERATE))
    }

    /** Standard exit transition for floating action buttons. */
    fun fabExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        ExitTransition.None
    } else {
        scaleOut(
            animationSpec = tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE),
            targetScale = 0.85f,
        ) + fadeOut(tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE))
    }

    /** Standard enter transition for expandable sections. */
    fun sectionExpand(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        EnterTransition.None
    } else {
        expandVertically(
            animationSpec = tween(SHORT_DURATION, easing = EMPHASIZED_DECELERATE),
            expandFrom = Alignment.Top,
        ) + fadeIn(tween(MICRO_DURATION, easing = EMPHASIZED_DECELERATE))
    }

    /** Standard exit transition for expandable sections. */
    fun sectionCollapse(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        ExitTransition.None
    } else {
        shrinkVertically(
            animationSpec = tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE))
    }

    /** Slide-in helper for floating navigation bars. */
    fun floatingBarEnter(reducedMotion: Boolean): EnterTransition = if (reducedMotion) {
        EnterTransition.None
    } else {
        slideInVertically(tween(NAV_BAR_DURATION, easing = EMPHASIZED_DECELERATE)) { it } +
            fadeIn(tween(MICRO_DURATION, easing = EMPHASIZED_DECELERATE))
    }

    /** Slide-out helper for floating navigation bars. */
    fun floatingBarExit(reducedMotion: Boolean): ExitTransition = if (reducedMotion) {
        ExitTransition.None
    } else {
        slideOutVertically(tween(SHEET_EXIT, easing = EMPHASIZED_ACCELERATE)) { it } +
            fadeOut(tween(MICRO_DURATION, easing = EMPHASIZED_ACCELERATE))
    }

    /** Plain tween helper for callers needing a typed [TweenSpec]. */
    fun <T> emphasizedTween(durationMillis: Int): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EMPHASIZED)
}

/**
 * True when decorative UI motion should be skipped or minimized (e.g., Android system
 * animator duration scale is `0f`, or reader e-ink mode is active).
 */
val LocalReducedMotion = compositionLocalOf { false }

/** Reads Android's system `ANIMATOR_DURATION_SCALE` safely, defaulting to `1f`. */
fun Context.systemAnimatorDurationScale(): Float = runCatching {
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
}.getOrDefault(1f)

/** True when Android's system animations are disabled (`ANIMATOR_DURATION_SCALE == 0f`). */
fun Context.isSystemReducedMotion(): Boolean = systemAnimatorDurationScale() <= 0f

/** True when either [LocalReducedMotion] or the current context's system scale asks for reduced motion. */
@Composable
fun rememberReducedMotion(): Boolean =
    LocalReducedMotion.current || LocalContext.current.isSystemReducedMotion()
