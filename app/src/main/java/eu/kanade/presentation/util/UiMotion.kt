package eu.kanade.presentation.util

import androidx.compose.animation.core.Easing
import tachiyomi.presentation.core.motion.InkumiMotion

// KMK -->
/**
 * Shared motion system for UI transitions.
 *
 * Delegates to [InkumiMotion] in `:presentation-core` so existing `:app` callers share the exact
 * same durations and easings as shared components without duplicating constants.
 */
object UiMotion {
    /** Material 3 emphasized easing. */
    val EMPHASIZED: Easing get() = InkumiMotion.EMPHASIZED

    /** Material 3 emphasized decelerate (enter). */
    val EMPHASIZED_DECELERATE: Easing get() = InkumiMotion.EMPHASIZED_DECELERATE

    /** Material 3 emphasized accelerate (exit). */
    val EMPHASIZED_ACCELERATE: Easing get() = InkumiMotion.EMPHASIZED_ACCELERATE

    /** Push enter duration. */
    const val SCREEN_ENTER = InkumiMotion.SCREEN_ENTER

    /** Push/pop exit duration. */
    const val SCREEN_EXIT = InkumiMotion.SCREEN_EXIT

    /** Bottom nav / rail tab switch duration (fade-through). */
    const val TAB_DURATION = InkumiMotion.TAB_DURATION

    /** Sheet navigator fade-in duration. */
    const val SHEET_FADE_IN = InkumiMotion.SHEET_ENTER

    /** Sheet navigator fade-out duration. */
    const val SHEET_FADE_OUT = InkumiMotion.SHEET_EXIT

    /** Bottom bar show/hide duration. */
    const val NAV_BAR_DURATION = InkumiMotion.NAV_BAR_DURATION
}
// KMK <--
