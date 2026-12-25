package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import eu.kanade.tachiyomi.util.system.animatorDurationScale

/**
 * Exposes the app-level [SharedTransitionScope] created in `MainActivity` so library cards and
 * `MangaInfoBox` can coordinate shared-element cover flights across Navigation 3 destinations.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * Exposes the **root** `NavDisplay`'s [AnimatedVisibilityScope] so screens hosted inside
 * `HomeScreen`'s nested tab `NavDisplay` animate with the root push/pop instead of the inner
 * tab fade.
 */
val LocalRootNavAnimatedContentScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Stable shared-element key for a manga cover transitioning to/from `MangaRoute`. */
fun mangaCoverSharedKey(mangaId: Long): String = "manga-cover-$mangaId"

/**
 * Attaches a rounded-corner shared-element transition to a manga cover when [key] is non-null,
 * a [SharedTransitionScope] is available, and system animations are enabled.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.mangaCoverSharedElement(key: String?): Modifier {
    if (key == null) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalRootNavAnimatedContentScope.current ?: LocalNavAnimatedContentScope.current
    if (LocalContext.current.animatorDurationScale <= 0f) return this
    val shape = MaterialTheme.shapes.extraSmall
    return with(sharedTransitionScope) {
        this@mangaCoverSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedContentScope,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
