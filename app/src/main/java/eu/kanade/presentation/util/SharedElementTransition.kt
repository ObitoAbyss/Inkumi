package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import mihon.core.navigation.util.PredictiveBackState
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

    var openSeriesId: Long? by mutableStateOf(null)
        private set

    var isSeriesSheetOpen: Boolean by mutableStateOf(false)
        private set

    var groupCategoryId: Long? by mutableStateOf(null)
        private set

    var groupMatchMangaIds: Set<Long> by mutableStateOf(emptySet())
        private set

    fun selectSeries(seriesId: Long) {
        this.seriesId = seriesId
        this.openSeriesId = seriesId
        // Start false so both tile and sheet mount before flipping true on the next frame.
        this.isSeriesSheetOpen = false
        this.groupCategoryId = null
        this.groupMatchMangaIds = emptySet()
    }

    fun markSeriesSheetOpen(open: Boolean) {
        this.isSeriesSheetOpen = open
    }

    /** Called once the floating sheet settles open so manga taps inside use normal hero flight. */
    fun onSeriesOpenSettled() {
        this.seriesId = null
    }

    /** Re-attaches tile and sheet in their open state for 1 frame before flipping closed. */
    fun beginSeriesClose(seriesId: Long) {
        this.seriesId = seriesId
        this.openSeriesId = seriesId
        this.isSeriesSheetOpen = true
    }

    fun selectGroup(categoryId: Long, previewMangaIds: Set<Long>) {
        this.groupCategoryId = categoryId
        this.groupMatchMangaIds = previewMangaIds
        this.seriesId = null
        this.openSeriesId = null
        this.isSeriesSheetOpen = false
    }

    fun clear() {
        seriesId = null
        openSeriesId = null
        isSeriesSheetOpen = false
        groupCategoryId = null
        groupMatchMangaIds = emptySet()
    }
}

/** Shared duration (ms) for hero cover flight and `MainActivity` screen fade so both finish together. */
const val HERO_TRANSITION_DURATION_MS = 270

/** Shared durations (ms) for Series/Group folder open/close flight and fade. */
const val FOLDER_TRANSITION_DURATION_MS = 320
const val FOLDER_FADE_IN_MS = 280
const val FOLDER_FADE_OUT_MS = 240

/** Shared spring for Floating Sheet Series Folder morph and background library scale. */
fun folderSheetSpringFloat() = spring<Float>(
    dampingRatio = 0.86f,
    stiffness = 400f,
)

private val FolderSheetSpringRect = spring<Rect>(
    dampingRatio = 0.86f,
    stiffness = 400f,
)

@OptIn(ExperimentalSharedTransitionApi::class)
internal val FolderSheetBoundsTransform = BoundsTransform { _, _ -> FolderSheetSpringRect }

/** Stable shared-element key for a manga cover transitioning to/from `MangaRoute`. */
fun mangaCoverSharedKey(mangaId: Long): String = "manga-cover-$mangaId"

/** Dedicated shared-element key for the in-window full-screen cover viewer overlay. */
fun mangaCoverFullSharedKey(mangaId: Long): String = "manga-cover-full-$mangaId"

/** Dedicated shared-bounds key for the Floating Sheet Series Folder container morph. */
fun seriesFolderSheetSharedKey(seriesId: Long): String = "series-folder-sheet-$seriesId"

@OptIn(ExperimentalSharedTransitionApi::class)
internal val MangaCoverBoundsTransform = BoundsTransform { _, _ ->
    tween(
        durationMillis = HERO_TRANSITION_DURATION_MS,
        easing = InkumiMotion.EMPHASIZED,
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val FolderBoundsTransform = BoundsTransform { _, _ ->
    tween(
        durationMillis = FOLDER_TRANSITION_DURATION_MS,
        easing = FastOutSlowInEasing,
    )
}

/** True while the enclosing root `NavDisplay` enter/exit transition is actively running. */
@Composable
fun rememberIsNavTransitionRunning(): Boolean {
    val transition = (LocalRootNavAnimatedContentScope.current ?: LocalNavAnimatedContentScope.current).transition
    return transition.isRunning || transition.currentState != transition.targetState
}

/**
 * Attaches a rounded-corner, non-bouncy shared-element transition to a manga cover strictly when
 * it matches [ActiveSharedManga] (and [LocalIsActiveTab] for source items), no folder or
 * predictive-back transition is active, and animations are enabled.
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
            if (
                PredictiveBackState.isActive ||
                ActiveSharedFolder.seriesId != null ||
                ActiveSharedFolder.groupCategoryId != null
            ) {
                false
            } else {
                ActiveSharedManga.mangaId == mangaId &&
                    (isDestination || ActiveSharedManga.instanceKey == instanceKey)
            }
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
 * Source-side shared element modifier for the in-window full-screen cover viewer overlay.
 * Kept strictly separate from [mangaCoverSharedElement] via [mangaCoverFullSharedKey].
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.mangaCoverFullSourceSharedElement(
    mangaId: Long,
    isFullCoverVisible: Boolean,
    isActive: Boolean,
): Modifier {
    if (!isActive || mangaId <= 0L) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    if (rememberReducedMotion()) return this
    val shape = MaterialTheme.shapes.extraSmall
    return with(sharedTransitionScope) {
        this@mangaCoverFullSourceSharedElement.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(key = mangaCoverFullSharedKey(mangaId)),
            visible = !isFullCoverVisible,
            boundsTransform = MangaCoverBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}

/**
 * Morphs the Floating Sheet Series Folder container between the library folder tile and the
 * centered floating sheet using unscaled bounds and circular corner interpolation (`11.dp` → `24.dp`).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.seriesFolderSheetSharedBounds(
    seriesId: Long?,
    isSheet: Boolean = false,
): Modifier {
    if (seriesId == null) return this
    val isActive by remember(seriesId) {
        derivedStateOf { ActiveSharedFolder.seriesId == seriesId }
    }
    if (!isActive) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    if (rememberReducedMotion()) return this
    val animatedCornerDp by animateDpAsState(
        targetValue = if (ActiveSharedFolder.isSeriesSheetOpen) 24.dp else 11.dp,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 400f),
        label = "series_folder_sheet_corner",
    )
    val isVisible = if (isSheet) ActiveSharedFolder.isSeriesSheetOpen else !ActiveSharedFolder.isSeriesSheetOpen
    return with(sharedTransitionScope) {
        this@seriesFolderSheetSharedBounds.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(key = seriesFolderSheetSharedKey(seriesId)),
            visible = isVisible,
            boundsTransform = FolderSheetBoundsTransform,
            zIndexInOverlay = 1f,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(animatedCornerDp)),
        )
    }
}

/**
 * Attaches a Series Folder open/close hero cover transition strictly for the active folder in
 * [ActiveSharedFolder], flying at `zIndexInOverlay = 2f` above the expanding floating sheet.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.seriesFolderSharedElement(
    seriesId: Long?,
    mangaId: Long? = null,
    isCustomCover: Boolean = false,
    isDestination: Boolean = false,
): Modifier {
    if (seriesId == null) return this
    if (!isCustomCover && (mangaId == null || mangaId <= 0L)) return this
    val isActive by remember(seriesId) {
        derivedStateOf { ActiveSharedFolder.seriesId == seriesId }
    }
    if (!isActive) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    if (rememberReducedMotion()) return this
    val shape = MaterialTheme.shapes.extraSmall
    val key = if (isCustomCover) {
        "series-folder-$seriesId-custom"
    } else {
        "series-folder-$seriesId-manga-$mangaId"
    }
    val isVisible = if (isDestination) {
        ActiveSharedFolder.isSeriesSheetOpen
    } else {
        !ActiveSharedFolder.isSeriesSheetOpen
    }
    return with(sharedTransitionScope) {
        this@seriesFolderSharedElement.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(key = key),
            visible = isVisible,
            boundsTransform = FolderSheetBoundsTransform,
            zIndexInOverlay = 2f,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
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
            boundsTransform = FolderBoundsTransform,
            clipInOverlayDuringTransition = OverlayClip(shape),
        )
    }
}
