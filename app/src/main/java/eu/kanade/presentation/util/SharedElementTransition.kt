package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.presentation.core.motion.InkumiMotion
import tachiyomi.presentation.core.motion.rememberReducedMotion

/**
 * Exposes the app-level [SharedTransitionScope] created in `MainActivity` so source cards and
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

/**
 * True only for the currently selected tab inside `HomeScreen`'s nested `NavDisplay`. Prevents
 * an exiting tab during the 220ms fade-through from holding an active shared-element key.
 */
val LocalIsActiveTab = compositionLocalOf { true }

/**
 * Tracks the single manga cover currently participating in a shared-element transition to/from
 * `MangaRoute`. Backed by Compose snapshot state so calling [select] immediately before pushing
 * `MangaRoute` invalidates the tapped card on the exact same frame (zero 1-frame lag).
 *
 * Only the single matching source item and the destination cover on `MangaScreen` attach
 * `.sharedElement(...)`, dropping lookahead tracking from ~30+ items per frame down to 1 and
 * preventing duplicate-key collisions across History, Updates, Browse, and Global Search.
 */
object ActiveSharedManga {
    var mangaId: Long? by mutableStateOf(null)
        private set

    var instanceKey: String? by mutableStateOf(null)
        private set

    var coverData: MangaCover? by mutableStateOf(null)
        private set

    fun select(
        mangaId: Long,
        instanceKey: String? = null,
        coverData: MangaCover? = null,
    ) {
        if (mangaId <= 0L) {
            clear()
            return
        }
        this.mangaId = mangaId
        this.instanceKey = instanceKey
        this.coverData = coverData
    }

    fun clear() {
        mangaId = null
        instanceKey = null
        coverData = null
    }
}

/** Stable shared-element key for a manga cover transitioning to/from `MangaRoute`. */
fun mangaCoverSharedKey(mangaId: Long): String = "manga-cover-$mangaId"

@OptIn(ExperimentalSharedTransitionApi::class)
private val MangaCoverBoundsTransform = BoundsTransform { _, _ ->
    tween(
        durationMillis = InkumiMotion.SCREEN_ENTER,
        easing = InkumiMotion.EMPHASIZED,
    )
}

/**
 * Attaches a rounded-corner, non-bouncy shared-element transition to a manga cover strictly when
 * it matches [ActiveSharedManga] (and [LocalIsActiveTab] for source items) and animations are
 * enabled.
 *
 * Pass [isDestination] = `true` on `MangaScreen` / `MangaInfoBox` / `MangaDetailShimmer`.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.mangaCoverSharedElement(
    mangaId: Long?,
    instanceKey: String? = null,
    isDestination: Boolean = false,
): Modifier {
    if (mangaId == null || mangaId <= 0L) return this
    val activeMangaId = ActiveSharedManga.mangaId ?: return this
    if (activeMangaId != mangaId) return this
    if (!isDestination) {
        if (!LocalIsActiveTab.current) return this
        if (ActiveSharedManga.instanceKey != instanceKey) return this
    }
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalRootNavAnimatedContentScope.current ?: LocalNavAnimatedContentScope.current
    if (rememberReducedMotion()) return this
    val shape = MaterialTheme.shapes.extraSmall
    return with(sharedTransitionScope) {
        this@mangaCoverSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = mangaCoverSharedKey(mangaId)),
            animatedVisibilityScope = animatedContentScope,
            boundsTransform = MangaCoverBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
