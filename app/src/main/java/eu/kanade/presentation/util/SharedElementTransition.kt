package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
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

/** Current entry's depth in the root Navigation 3 back stack. */
val LocalBackStackDepth = compositionLocalOf { 0 }

/** Whether shared-element cover transitions are enabled in Appearance settings. */
val LocalSharedElementEnabled = compositionLocalOf { true }

/**
 * Tracks a stack of manga covers participating in shared-element transitions to/from nested
 * `MangaRoute` entries (e.g., Library/Folder -> M1 -> M2 -> M3). Backed by Compose snapshot
 * state so calling [select] immediately before pushing `MangaRoute` invalidates the tapped card
 * on the exact same frame (zero 1-frame lag).
 *
 * Only the single matching source item and destination cover for [top] attach
 * `.sharedElement(...)`, keeping lookahead tracking at 1 active pair per frame and preventing
 * duplicate-key collisions across nested screens, History, Updates, Browse, and Global Search.
 */
object ActiveSharedManga {
    class Entry(
        val depth: Int,
        val mangaId: Long,
        val instanceKey: String?,
        val coverData: MangaCover?,
    )

    private val stack = mutableStateListOf<Entry>()

    val top: Entry?
        get() = stack.lastOrNull()

    val mangaId: Long?
        get() = top?.mangaId

    val instanceKey: String?
        get() = top?.instanceKey

    val coverData: MangaCover?
        get() = top?.coverData

    fun entryFor(depth: Int, mangaId: Long): Entry? =
        stack.lastOrNull { it.depth == depth && it.mangaId == mangaId }

    fun select(
        mangaId: Long,
        instanceKey: String? = null,
        coverData: MangaCover? = null,
        destinationDepth: Int = 1,
    ) {
        if (mangaId <= 0L) {
            stack.removeAll { it.depth >= destinationDepth }
            return
        }
        stack.removeAll { it.depth >= destinationDepth }
        stack.add(
            Entry(
                depth = destinationDepth,
                mangaId = mangaId,
                instanceKey = instanceKey,
                coverData = coverData,
            ),
        )
    }

    /** Removes [entry] by object identity so a delayed dispose never wipes a newer replacement. */
    fun popEntry(entry: Entry) {
        val index = stack.indexOfFirst { it === entry }
        if (index >= 0) {
            stack.removeAt(index)
        }
    }

    fun popFor(depth: Int) {
        stack.removeAll { it.depth >= depth }
    }

    fun syncWithBackStack(backStackSize: Int) {
        stack.removeAll { it.depth >= backStackSize }
    }

    /** Prunes only entries strictly above [backStackSize] so a currently-popping screen can finish exiting. */
    fun pruneAbove(backStackSize: Int) {
        stack.removeAll { it.depth > backStackSize }
    }

    fun clear() {
        stack.clear()
    }
}

/**
 * Tracks the single Series Folder or Subcategory/Group Folder currently opening or closing.
 * Series folder open/close animations are driven directly by a unified `Animatable(0f..1f)`
 * in `LibraryTab` / `SeriesFolderContent`; [tileCoordinates] holds attached folder tile
 * references without writing snapshot state on scroll frames.
 */
object ActiveSharedFolder {
    var seriesId: Long? by mutableStateOf(null)
        private set

    var openSeriesId: Long? by mutableStateOf(null)
        private set

    var groupCategoryId: Long? by mutableStateOf(null)
        private set

    var groupMatchMangaIds: Set<Long> by mutableStateOf(emptySet())
        private set

    var sourceTileBounds: Rect? by mutableStateOf(null)
        private set

    var isOverlayReady: Boolean by mutableStateOf(false)
        private set

    private val tileCoordinates = HashMap<Long, LayoutCoordinates>()

    fun registerTileCoordinates(seriesId: Long, coords: LayoutCoordinates) {
        tileCoordinates[seriesId] = coords
    }

    fun unregisterTileCoordinates(seriesId: Long, coords: LayoutCoordinates) {
        if (tileCoordinates[seriesId] === coords) {
            tileCoordinates.remove(seriesId)
        }
    }

    private fun captureTileBounds(seriesId: Long): Rect? =
        tileCoordinates[seriesId]?.takeIf { it.isAttached }?.boundsInRoot()

    fun selectSeries(seriesId: Long) {
        val switchingFolder = this.openSeriesId != seriesId
        this.seriesId = seriesId
        this.openSeriesId = seriesId
        if (switchingFolder) {
            this.isOverlayReady = false
        }
        this.sourceTileBounds = captureTileBounds(seriesId)
        this.groupCategoryId = null
        this.groupMatchMangaIds = emptySet()
    }

    fun markOverlayReady(ready: Boolean) {
        this.isOverlayReady = ready
    }

    /** Called once the floating sheet settles open so manga taps inside use normal hero flight. */
    fun onSeriesOpenSettled() {
        this.seriesId = null
    }

    /** Marks the series folder as actively closing without overwriting bounds captured at 1.0f scale. */
    fun beginSeriesClose(seriesId: Long) {
        this.seriesId = seriesId
        this.openSeriesId = seriesId
        if (this.sourceTileBounds == null) {
            this.sourceTileBounds = captureTileBounds(seriesId)
        }
    }

    fun selectGroup(categoryId: Long, previewMangaIds: Set<Long>) {
        this.groupCategoryId = categoryId
        this.groupMatchMangaIds = previewMangaIds
        this.seriesId = null
        this.openSeriesId = null
        this.isOverlayReady = false
        this.sourceTileBounds = null
    }

    fun clear() {
        seriesId = null
        openSeriesId = null
        isOverlayReady = false
        sourceTileBounds = null
        groupCategoryId = null
        groupMatchMangaIds = emptySet()
    }
}

/** Shared duration (ms) for hero cover flight and `MainActivity` screen fade so both finish together. */
const val HERO_TRANSITION_DURATION_MS = 380

/** Shared durations (ms) for Series/Group folder open/close flight and fade. */
const val FOLDER_TRANSITION_DURATION_MS = 440
const val FOLDER_FADE_IN_MS = 340
const val FOLDER_FADE_OUT_MS = 280

/** Spring for Floating Sheet Series Folder open animation (relaxed, slightly bouncy settle). */
fun folderOpenSpringFloat() = spring<Float>(
    dampingRatio = 0.84f,
    stiffness = 240f,
    visibilityThreshold = 0.001f,
)

/** Spring for Floating Sheet Series Folder close animation (crisper, calm tuck-back). */
fun folderCloseSpringFloat() = spring<Float>(
    dampingRatio = 0.90f,
    stiffness = 310f,
    visibilityThreshold = 0.001f,
)

/** Stable shared-element key for a manga cover transitioning to/from `MangaRoute` at [depth]. */
fun mangaCoverSharedKey(mangaId: Long, depth: Int): String = "manga-cover-$mangaId-$depth"

/** Dedicated shared-element key for the in-window full-screen cover viewer overlay. */
fun mangaCoverFullSharedKey(mangaId: Long): String = "manga-cover-full-$mangaId"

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
    if (!LocalSharedElementEnabled.current) return this
    val currentDepth = LocalBackStackDepth.current
    val activeEntry by remember(mangaId, instanceKey, isDestination, currentDepth) {
        derivedStateOf {
            if (
                PredictiveBackState.isActive ||
                ActiveSharedFolder.seriesId != null ||
                ActiveSharedFolder.groupCategoryId != null
            ) {
                null
            } else {
                val top = ActiveSharedManga.top
                if (
                    top != null &&
                    top.mangaId == mangaId &&
                    (if (isDestination) top.depth == currentDepth else top.instanceKey == instanceKey)
                ) {
                    top
                } else {
                    null
                }
            }
        }
    }
    val entry = activeEntry ?: return this
    if (!isDestination && !LocalIsActiveTab.current) return this
    val sharedTransitionScope = LocalSharedTransitionScope.current ?: return this
    val animatedContentScope = LocalRootNavAnimatedContentScope.current ?: LocalNavAnimatedContentScope.current
    if (rememberReducedMotion()) return this
    val shape = MaterialTheme.shapes.extraSmall
    return with(sharedTransitionScope) {
        this@mangaCoverSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = mangaCoverSharedKey(mangaId, entry.depth)),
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
    if (!LocalSharedElementEnabled.current) return this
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
