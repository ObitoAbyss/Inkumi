package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
 * Exposes the `AnimatedContent` [AnimatedVisibilityScope] for Series Folder and Subcategory/Group
 * Folder open/close transitions so folder cover flights never collide with `MangaRoute` transitions.
 */
val LocalFolderAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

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

/**
 * Tracks the single Series Folder or Subcategory/Group Folder currently opening or closing so
 * only that folder tile and its matching member cards attach shared-element modifiers.
 */
object ActiveSharedFolder {
    var seriesId: Long? by mutableStateOf(null)
        private set

    var groupCategoryId: Long? by mutableStateOf(null)
        private set

    var groupMatchMangaIds: Set<Long> by mutableStateOf(emptySet())
        private set

    fun selectSeries(seriesId: Long) {
        this.seriesId = seriesId
        this.groupCategoryId = null
        this.groupMatchMangaIds = emptySet()
    }

    fun selectGroup(categoryId: Long, previewMangaIds: Set<Long>) {
        this.groupCategoryId = categoryId
        this.groupMatchMangaIds = previewMangaIds
        this.seriesId = null
    }

    fun clear() {
        seriesId = null
        groupCategoryId = null
        groupMatchMangaIds = emptySet()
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
    val isActive by remember(mangaId, instanceKey, isDestination) {
        derivedStateOf {
            ActiveSharedManga.mangaId == mangaId &&
                (isDestination || ActiveSharedManga.instanceKey == instanceKey)
        }
    }
    if (!isActive) return this
    if (!isDestination && !LocalIsActiveTab.current) return this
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

/**
 * Attaches a Series Folder open/close shared transition strictly for the active folder in
 * [ActiveSharedFolder]. Uses `.sharedBounds(...)` for custom covers (morphing into the first card)
 * and `.sharedElement(...)` for collage thumbnails and picked member covers.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.seriesFolderSharedElement(
    seriesId: Long?,
    mangaId: Long? = null,
    isCustomCover: Boolean = false,
): Modifier {
    if (seriesId == null) return this
    if (!isCustomCover && (mangaId == null || mangaId <= 0L)) return this
    val isActive by remember(seriesId) {
        derivedStateOf { ActiveSharedFolder.seriesId == seriesId }
    }
    if (!isActive) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalFolderAnimatedVisibilityScope.current ?: return this
    if (rememberReducedMotion()) return this
    val shape = MaterialTheme.shapes.extraSmall
    val key = if (isCustomCover) {
        "series-folder-$seriesId-custom"
    } else {
        "series-folder-$seriesId-manga-$mangaId"
    }
    return with(sharedTransitionScope) {
        if (isCustomCover) {
            this@seriesFolderSharedElement.sharedBounds(
                sharedContentState = rememberSharedContentState(key = key),
                animatedVisibilityScope = animatedContentScope,
                boundsTransform = MangaCoverBoundsTransform,
                clipInOverlayDuringTransition = OverlayClip(shape),
            )
        } else {
            this@seriesFolderSharedElement.sharedElement(
                sharedContentState = rememberSharedContentState(key = key),
                animatedVisibilityScope = animatedContentScope,
                boundsTransform = MangaCoverBoundsTransform,
                clipInOverlayDuringTransition = OverlayClip(shape),
            )
        }
    }
}

/**
 * Attaches a Subcategory/Group Folder 2×2 collage open/close shared element transition strictly
 * for the active folder in [ActiveSharedFolder].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.groupFolderSharedElement(
    categoryId: Long?,
    mangaId: Long?,
): Modifier {
    if (categoryId == null || mangaId == null || mangaId <= 0L) return this
    val isActive by remember(categoryId) {
        derivedStateOf { ActiveSharedFolder.groupCategoryId == categoryId }
    }
    if (!isActive) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalFolderAnimatedVisibilityScope.current ?: return this
    if (rememberReducedMotion()) return this
    val shape = MaterialTheme.shapes.extraSmall
    return with(sharedTransitionScope) {
        this@groupFolderSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = "group-folder-$categoryId-manga-$mangaId"),
            animatedVisibilityScope = animatedContentScope,
            boundsTransform = MangaCoverBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
