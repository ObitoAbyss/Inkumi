package eu.kanade.presentation.library.components

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import eu.kanade.core.preference.PreferenceMutableState
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.presentation.util.ActiveSharedFolder
import eu.kanade.presentation.util.LocalSharedElementEnabled
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import eu.kanade.tachiyomi.ui.library.SeriesFolderPolicy
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.app.di.globalAppGraph
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import tachiyomi.presentation.core.util.LocalCensorEnabled
import tachiyomi.presentation.core.util.collectAsState
import java.io.File
import kotlin.math.ceil
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

/**
 * Hosts the Floating Sheet Series Folder above `LibraryToolbar` and `HomeScreen`'s bottom
 * navigation bar while remaining inside `HomeRoute` (so `MangaRoute` always renders on top).
 */
class SeriesFolderOverlayController {
    var content: (@Composable () -> Unit)? by mutableStateOf(null)
}

val LocalSeriesFolderOverlayController = compositionLocalOf<SeriesFolderOverlayController?> { null }

/**
 * Overlaid Floating Sheet drill-in driven by a single unified `Animatable(0f..1f)` timeline
 * across all 3 folder cover modes (Collage, MemberManga, CustomFile/CustomUrl) while keeping
 * the underlying Library grid permanently mounted.
 */
@Composable
fun SeriesFolderContent(
    folder: LibraryDisplayEntry.SeriesFolder,
    selection: Set<Long>,
    contentPadding: PaddingValues,
    getDisplayMode: () -> PreferenceMutableState<LibraryDisplayMode>,
    getColumnsForOrientation: (Boolean) -> PreferenceMutableState<Int>,
    onClickManga: (LibraryManga) -> Unit,
    onLongClickManga: (LibraryManga) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onRefresh: () -> Boolean,
    onAddTitles: () -> Unit,
    onReorder: () -> Unit = {},
    onRename: () -> Unit = {},
    onChangeCover: () -> Unit = {},
    onUpdateSeries: () -> Unit = {},
    onDownloadUnread: () -> Unit = {},
    onDisband: () -> Unit = {},
    onClose: () -> Unit = {},
    openNonce: Int = 0,
    folderOpenProgress: () -> Float = { 1f },
    reducedMotion: Boolean = false,
    isClosing: Boolean = false,
    scrollPositionStore: LibraryScrollPositionStore = rememberLibraryScrollPositionStore(),
) {
    val censorEnabled by globalAppGraph.uiPreferences.censorLewdManga().collectAsState()
    val shouldCensor = censorEnabled && folder.isLewd
    val displayTitle = if (shouldCensor) stringResource(KMR.strings.censored_title) else folder.name
    val displayMode by getDisplayMode()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val maxSheetHeight = (configuration.screenHeightDp * 0.84f).dp
    val columns by remember(isLandscape) { getColumnsForOrientation(isLandscape) }

    val entries = remember(folder.members) {
        folder.members.map { LibraryDisplayEntry.MangaItem(item = it) }
    }
    val effectiveCols = when {
        displayMode == LibraryDisplayMode.List -> 1
        columns > 0 -> columns
        else -> ((configuration.screenWidthDp - 36) / 128).coerceAtLeast(2)
    }
    val targetSheetHeight = remember(entries.size, effectiveCols, displayMode, configuration.screenWidthDp, maxSheetHeight) {
        if (entries.isEmpty()) {
            260.dp
        } else {
            val maxRows = if (displayMode == LibraryDisplayMode.List) 6 else 3
            val rows = ceil(entries.size / effectiveCols.toFloat()).toInt().coerceIn(1, maxRows)
            val contentWidthDp = (configuration.screenWidthDp - 36f - 4f * (effectiveCols - 1)).coerceAtLeast(180f)
            val cellWidthDp = contentWidthDp / effectiveCols
            val rowHeightDp = when (displayMode) {
                LibraryDisplayMode.List -> 60f
                LibraryDisplayMode.ComfortableGridPanorama,
                LibraryDisplayMode.ComfortableGrid,
                LibraryDisplayMode.StaggeredGrid,
                -> cellWidthDp * 1.5f + 46f
                LibraryDisplayMode.CompactGrid,
                LibraryDisplayMode.CoverOnlyGrid,
                -> cellWidthDp * 1.5f + 8f
            }
            (108f + rows * rowHeightDp).dp
        }.coerceIn(220.dp, maxSheetHeight)
    }

    var isRefreshing by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        80.dp
    }
    val expandProgress = remember(folder.seriesId, openNonce) { Animatable(0f) }
    val pullDownOffsetPx = remember(folder.seriesId, openNonce) { Animatable(0f) }
    val expandFraction = expandProgress.value.coerceIn(0f, 1f)
    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val innerHeaderTopPad = lerp(0.dp, statusTopDp, expandFraction)
    val innerBottomPad = 8.dp + lerp(0.dp, navBottomDp, expandFraction)
    val innerPadding = remember(headerHeightDp, innerBottomPad) {
        PaddingValues(top = headerHeightDp, bottom = innerBottomPad)
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetColor = if (isDark) Color(0xFF121216) else MaterialTheme.colorScheme.surfaceContainerLow
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.13f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val dragHandleColor = if (isDark) {
        Color.White.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    }
    val context = LocalContext.current
    val customCoverRequest = remember(folder.coverChoice) {
        when (val choice = folder.coverChoice) {
            is SeriesFolderPolicy.CoverChoice.CustomFile ->
                ImageRequest.Builder(context)
                    .data(File(choice.path))
                    .memoryCacheKey("series_cover_${choice.seriesId}_${choice.updatedAt}")
                    .diskCacheKey("series_cover_${choice.seriesId}_${choice.updatedAt}")
                    .build()
            is SeriesFolderPolicy.CoverChoice.CustomUrl ->
                ImageRequest.Builder(context)
                    .data(choice.url)
                    .memoryCacheKey(
                        "series_cover_url_${choice.seriesId}_${choice.updatedAt}_${choice.url.hashCode()}",
                    )
                    .diskCacheKey("series_cover_url_${choice.seriesId}_${choice.updatedAt}_${choice.url.hashCode()}")
                    .build()
            else -> null
        }
    }
    val heroOrder = remember(folder.coverChoice, folder.coverManga, folder.previewCovers, entries) {
        when (folder.coverChoice) {
            is SeriesFolderPolicy.CoverChoice.CustomFile,
            is SeriesFolderPolicy.CoverChoice.CustomUrl,
            -> emptyList()
            is SeriesFolderPolicy.CoverChoice.MemberManga -> {
                val picked = folder.coverManga?.mangaId
                val memberIds = entries.mapTo(HashSet(entries.size)) { it.item.libraryManga.manga.id }
                if (picked != null && picked in memberIds) {
                    listOf(picked)
                } else {
                    folder.previewCovers.take(4).map { it.first.mangaId }
                }
            }
            is SeriesFolderPolicy.CoverChoice.Collage ->
                folder.previewCovers.take(4).map { it.first.mangaId }
        }
    }
    val heroIndexMap = remember(heroOrder) {
        heroOrder.withIndex().associate { (index, id) -> id to index }
    }
    val cornerRadiusStartPx = with(density) { 4.dp.toPx() }
    val cornerRadiusEndPx = with(density) { 24.dp.toPx() }
    val shadowElevationMaxPx = with(density) { 16.dp.toPx() }
    val cellPadPx = with(density) { 4.dp.toPx() }
    val collageGapPx = with(density) { 1.5.dp.toPx() }
    val borderWidthPx = with(density) { 1.dp.toPx() }

    val sharedElementEnabled = LocalSharedElementEnabled.current
    val useFolderMorph = sharedElementEnabled && !reducedMotion
    val useFadeUp = !sharedElementEnabled && !reducedMotion
    val isListMode = displayMode == LibraryDisplayMode.List
    val hasCustomCover = customCoverRequest != null

    // Plain holders avoid snapshot writes on layout/scroll frames; only sheetMeasured triggers once.
    val sheetBoundsRef = remember(folder.seriesId, openNonce) { arrayOfNulls<Rect>(1) }
    val gridContentCoordsRef = remember(folder.seriesId, openNonce) { arrayOfNulls<LayoutCoordinates>(1) }
    val cardRects = remember(folder.seriesId, openNonce) { HashMap<Long, Rect>() }
    var sheetMeasured by remember(folder.seriesId, openNonce) { mutableStateOf(false) }

    LaunchedEffect(sheetMeasured, useFolderMorph, folder.seriesId, openNonce) {
        if (!useFolderMorph || sheetMeasured) {
            ActiveSharedFolder.markOverlayReady(true)
        }
    }

    val fanAssignments = remember(folder.seriesId, openNonce, heroOrder, entries) {
        val heroCount = heroOrder.size
        buildMap<Long, Pair<Int?, Float>> {
            entries.forEach { entry ->
                val id = entry.item.libraryManga.manga.id
                if (id !in heroIndexMap) {
                    val assignedHeroIndex = when {
                        heroCount >= 2 -> Random.nextInt(heroCount)
                        heroCount == 1 -> 0
                        else -> null
                    }
                    put(id, assignedHeroIndex to (Random.nextFloat() * 0.12f))
                }
            }
        }
    }
    val headerAlpha: () -> Float = remember(folderOpenProgress, useFolderMorph) {
        { if (!useFolderMorph) 1f else ((folderOpenProgress() - 0.35f) / 0.55f).coerceIn(0f, 1f) }
    }
    val chromeAlpha: () -> Float = remember(folderOpenProgress, useFolderMorph) {
        { if (!useFolderMorph) 1f else ((folderOpenProgress() - 0.55f) / 0.45f).coerceIn(0f, 1f) }
    }

    val folderCardModifier: ((Int, Long) -> Modifier)? = if (!useFolderMorph || isListMode || hasCustomCover) {
        null
    } else {
        remember(folder.seriesId, openNonce, heroOrder, heroIndexMap, fanAssignments, folderOpenProgress, displayMode) {
            { _, mangaId ->
                val heroIndex = heroIndexMap[mangaId]
                val isHero = heroIndex != null
                val assignment = if (isHero) null else fanAssignments[mangaId]
                val assignedHeroIndex = assignment?.first
                val staggerOffset = assignment?.second ?: 0f
                Modifier
                    .zIndex(if (isHero) 1f else 0f)
                    // Placed before graphicsLayer so localPositionOf captures the untransformed resting slot.
                    .onPlaced { coords ->
                        val gridCoords = gridContentCoordsRef[0]
                        if (gridCoords != null && gridCoords.isAttached && coords.isAttached) {
                            val topLeft = gridCoords.localPositionOf(coords, Offset.Zero)
                            cardRects[mangaId] = Rect(
                                left = topLeft.x,
                                top = topLeft.y,
                                right = topLeft.x + coords.size.width,
                                bottom = topLeft.y + coords.size.height,
                            )
                        }
                    }
                    .graphicsLayer {
                        val rawP = folderOpenProgress()
                        val cardRect = cardRects[mangaId]
                        val sheetW = gridContentCoordsRef[0]?.size?.width?.toFloat()
                            ?: sheetBoundsRef[0]?.width
                            ?: 0f
                        val sheetH = gridContentCoordsRef[0]?.size?.height?.toFloat()
                            ?: sheetBoundsRef[0]?.height
                            ?: 0f
                        if (isHero) {
                            val src = ActiveSharedFolder.sourceTileBounds
                            if (src != null && cardRect != null && cardRect.width > 0f && cardRect.height > 0f && sheetW > 0f && sheetH > 0f) {
                                val gapX = if (src.width > 0f) collageGapPx * (sheetW / src.width) else 0f
                                val gapY = if (src.height > 0f) collageGapPx * (sheetH / src.height) else 0f
                                val originRect = heroOriginRect(heroIndex, heroOrder.size, sheetW, sheetH, gapX, gapY)
                                val isList = displayMode == LibraryDisplayMode.List
                                val coverW = if (isList) {
                                    cardRect.width
                                } else {
                                    (cardRect.width - cellPadPx * 2f).coerceAtLeast(1f)
                                }
                                val coverH = if (isList) {
                                    cardRect.height
                                } else {
                                    (coverW / MangaCover.Book.ratio).coerceIn(1f, cardRect.height)
                                }
                                transformOrigin = if (isList) TransformOrigin.Center else TransformOrigin(0.5f, 0f)
                                val sx0 = (originRect.width / coverW).coerceAtLeast(0.05f)
                                val sy0 = (originRect.height / coverH).coerceAtLeast(0.05f)
                                scaleX = (sx0 + (1f - sx0) * rawP).coerceAtLeast(0.05f)
                                scaleY = (sy0 + (1f - sy0) * rawP).coerceAtLeast(0.05f)
                                translationX = (1f - rawP) * (originRect.center.x - cardRect.center.x)
                                translationY = if (isList) {
                                    (1f - rawP) * (originRect.center.y - cardRect.center.y)
                                } else {
                                    (1f - rawP) * (originRect.top - (cardRect.top + cellPadPx))
                                }
                                alpha = 1f
                            } else {
                                val s = (0.88f + 0.12f * rawP).coerceAtLeast(0.05f)
                                scaleX = s
                                scaleY = s
                                alpha = 1f
                            }
                        } else {
                            val p = ((rawP - staggerOffset) / (1f - staggerOffset).coerceAtLeast(0.01f))
                                .coerceIn(0f, 1f)
                            if (cardRect != null && sheetW > 0f && sheetH > 0f) {
                                val originCenter = if (assignedHeroIndex != null && heroOrder.isNotEmpty()) {
                                    val src = ActiveSharedFolder.sourceTileBounds
                                    val gapX = if (src != null && src.width > 0f) collageGapPx * (sheetW / src.width) else 0f
                                    val gapY = if (src != null && src.height > 0f) collageGapPx * (sheetH / src.height) else 0f
                                    heroOriginRect(assignedHeroIndex, heroOrder.size, sheetW, sheetH, gapX, gapY).center
                                } else {
                                    Offset(sheetW / 2f, sheetH / 2f)
                                }
                                translationX = (1f - p) * (originCenter.x - cardRect.center.x)
                                translationY = (1f - p) * (originCenter.y - cardRect.center.y)
                            }
                            val s = 0.45f + 0.55f * p
                            scaleX = s
                            scaleY = s
                            alpha = (p * 1.4f).coerceIn(0f, 1f)
                        }
                    }
            }
        }
    }

    val countLabel = pluralStringResource(
        KMR.plurals.series_title_count,
        folder.memberCount,
        folder.memberCount,
    )

    CompositionLocalProvider(LocalCensorEnabled provides censorEnabled) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = if (!useFolderMorph || sheetMeasured) 1f else 0f
                },
            contentAlignment = Alignment.Center,
        ) {
            val fullHeightDp = maxHeight
            val fullHeightPx = with(density) { fullHeightDp.toPx() }
            val targetSheetHeightPx = with(density) { targetSheetHeight.toPx() }
            val expandDistancePx = (fullHeightPx - targetSheetHeightPx).coerceAtLeast(180f)
            val expandThresholdPx = with(density) { 72.dp.toPx() }
            val closeThresholdPx = with(density) { 96.dp.toPx() }
            val flingCloseVelocityPx = 1400f
            val flingSnapVelocityPx = 600f
            val outerHorizontalPad = lerp(10.dp, 0.dp, expandFraction)
            val outerTopPad = lerp(statusTopDp + 12.dp, 0.dp, expandFraction)
            val outerBottomPad = lerp(navBottomDp + 12.dp, 0.dp, expandFraction)
            val currentSheetHeight = lerp(targetSheetHeight, fullHeightDp, expandFraction)
            val currentCornerRadiusEndPx = cornerRadiusEndPx * (1f - expandFraction)
            val dragSpring = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 360f, visibilityThreshold = 0.001f) }

            // Static outer Box records the live target sheet bounds (Floating or FullScreen) in root coordinates.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = outerHorizontalPad,
                        end = outerHorizontalPad,
                        top = outerTopPad,
                        bottom = outerBottomPad,
                    )
                    .height(currentSheetHeight)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            sheetBoundsRef[0] = coords.boundsInRoot()
                            if (!sheetMeasured) {
                                sheetMeasured = true
                            }
                        }
                    },
            ) {
                // Single clipped expanding sheet Surface morphs cleanly from sourceTileBounds -> sheetBounds.
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val rawP = folderOpenProgress()
                            val p = rawP.coerceIn(0f, 1f)
                            val pullPx = pullDownOffsetPx.value
                            val pullScale = 1f - (pullPx / (closeThresholdPx * 6f)).coerceIn(0f, 0.08f)
                            if (useFadeUp) {
                                val liftPx = 28.dp.toPx()
                                val s = ((0.94f + 0.06f * rawP) * pullScale).coerceAtLeast(0.05f)
                                transformOrigin = TransformOrigin.Center
                                scaleX = s
                                scaleY = s
                                translationX = 0f
                                translationY = (1f - rawP) * liftPx + rawP * pullPx
                                alpha = p
                                val safeS = s.coerceAtLeast(0.05f)
                                shape = GenericShape { shapeSize, _ ->
                                    val r = (currentCornerRadiusEndPx / safeS).coerceAtMost(minOf(shapeSize.width, shapeSize.height) / 2f)
                                    addRoundRect(RoundRect(Rect(Offset.Zero, shapeSize), CornerRadius(r, r)))
                                }
                                shadowElevation = shadowElevationMaxPx * p * (1f - expandFraction)
                                clip = true
                            } else if (useFolderMorph) {
                                val src = ActiveSharedFolder.sourceTileBounds
                                val dst = sheetBoundsRef[0]
                                transformOrigin = TransformOrigin.Center
                                if (src != null && dst != null && dst.width > 0f && dst.height > 0f) {
                                    val sx0 = (src.width / dst.width).coerceAtLeast(0.05f)
                                    val sy0 = (src.height / dst.height).coerceAtLeast(0.05f)
                                    val blendedPullScale = 1f + (pullScale - 1f) * p
                                    scaleX = ((sx0 + (1f - sx0) * rawP) * blendedPullScale).coerceAtLeast(0.05f)
                                    scaleY = ((sy0 + (1f - sy0) * rawP) * blendedPullScale).coerceAtLeast(0.05f)
                                    translationX = (1f - rawP) * (src.center.x - dst.center.x)
                                    translationY = (1f - rawP) * (src.center.y - dst.center.y) + rawP * pullPx
                                    alpha = 1f
                                } else {
                                    val s = ((0.85f + 0.15f * rawP) * pullScale).coerceAtLeast(0.05f)
                                    scaleX = s
                                    scaleY = s
                                    translationX = 0f
                                    translationY = rawP * pullPx
                                    alpha = p
                                }
                                val safeScaleX = scaleX.coerceAtLeast(0.05f)
                                val safeScaleY = scaleY.coerceAtLeast(0.05f)
                                val cornerPx = cornerRadiusStartPx + (currentCornerRadiusEndPx - cornerRadiusStartPx) * p
                                shape = GenericShape { shapeSize, _ ->
                                    val rx = (cornerPx / safeScaleX).coerceAtMost(shapeSize.width / 2f)
                                    val ry = (cornerPx / safeScaleY).coerceAtMost(shapeSize.height / 2f)
                                    addRoundRect(RoundRect(Rect(Offset.Zero, shapeSize), CornerRadius(rx, ry)))
                                }
                                shadowElevation = shadowElevationMaxPx * p * (1f - expandFraction)
                                clip = true
                            } else {
                                scaleX = pullScale
                                scaleY = pullScale
                                translationX = 0f
                                translationY = pullPx
                                alpha = 1f
                                val safeS = pullScale.coerceAtLeast(0.05f)
                                shape = GenericShape { shapeSize, _ ->
                                    val r = (currentCornerRadiusEndPx / safeS).coerceAtMost(minOf(shapeSize.width, shapeSize.height) / 2f)
                                    addRoundRect(RoundRect(Rect(Offset.Zero, shapeSize), CornerRadius(r, r)))
                                }
                                shadowElevation = shadowElevationMaxPx * (1f - expandFraction)
                                clip = true
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures {}
                        },
                    shape = RectangleShape,
                    color = sheetColor,
                    border = null,
                    shadowElevation = 0.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                val rawP = folderOpenProgress()
                                val p = rawP.coerceIn(0f, 1f)
                                val borderAlphaFactor = p * (1f - expandFraction)
                                if (borderAlphaFactor > 0.05f) {
                                    val src = ActiveSharedFolder.sourceTileBounds
                                    val dst = sheetBoundsRef[0]
                                    val pullPx = pullDownOffsetPx.value
                                    val pullScale = 1f - (pullPx / (closeThresholdPx * 6f)).coerceIn(0f, 0.08f)
                                    val sx: Float
                                    val sy: Float
                                    val cornerPx: Float
                                    if (useFadeUp) {
                                        val s = ((0.94f + 0.06f * rawP) * pullScale).coerceAtLeast(0.05f)
                                        sx = s
                                        sy = s
                                        cornerPx = currentCornerRadiusEndPx
                                    } else if (useFolderMorph && src != null && dst != null && dst.width > 0f && dst.height > 0f) {
                                        val sx0 = (src.width / dst.width).coerceAtLeast(0.05f)
                                        val sy0 = (src.height / dst.height).coerceAtLeast(0.05f)
                                        val blendedPullScale = 1f + (pullScale - 1f) * p
                                        sx = ((sx0 + (1f - sx0) * rawP) * blendedPullScale).coerceAtLeast(0.05f)
                                        sy = ((sy0 + (1f - sy0) * rawP) * blendedPullScale).coerceAtLeast(0.05f)
                                        cornerPx = cornerRadiusStartPx + (currentCornerRadiusEndPx - cornerRadiusStartPx) * p
                                    } else if (useFolderMorph) {
                                        val s = ((0.85f + 0.15f * rawP) * pullScale).coerceAtLeast(0.05f)
                                        sx = s
                                        sy = s
                                        cornerPx = cornerRadiusStartPx + (currentCornerRadiusEndPx - cornerRadiusStartPx) * p
                                    } else {
                                        sx = pullScale
                                        sy = pullScale
                                        cornerPx = currentCornerRadiusEndPx
                                    }
                                    val avgScale = ((sx + sy) * 0.5f).coerceAtLeast(0.05f)
                                    val strokePx = borderWidthPx / avgScale
                                    val halfStroke = strokePx * 0.5f
                                    val rx = (cornerPx / sx).coerceAtMost(size.width / 2f)
                                    val ry = (cornerPx / sy).coerceAtMost(size.height / 2f)
                                    drawRoundRect(
                                        color = borderColor.copy(alpha = borderColor.alpha * borderAlphaFactor),
                                        topLeft = Offset(halfStroke, halfStroke),
                                        size = Size(
                                            (size.width - strokePx).coerceAtLeast(0f),
                                            (size.height - strokePx).coerceAtLeast(0f),
                                        ),
                                        cornerRadius = CornerRadius(rx, ry),
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            },
                    ) {
                        // Grid fills the full sheet so hero cards can fly to all 4 quadrants without viewport clipping.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onPlaced { coords ->
                                    if (coords.isAttached) {
                                        gridContentCoordsRef[0] = coords
                                    }
                                }
                                .graphicsLayer {
                                    if (useFolderMorph && hasCustomCover) {
                                        val p = folderOpenProgress().coerceIn(0f, 1f)
                                        alpha = ((p - 0.35f) / 0.50f).coerceIn(0f, 1f)
                                        val s = 0.94f + 0.06f * p
                                        scaleX = s
                                        scaleY = s
                                    } else if (useFolderMorph && isListMode) {
                                        val p = folderOpenProgress().coerceIn(0f, 1f)
                                        alpha = ((p - 0.30f) / 0.65f).coerceIn(0f, 1f)
                                    }
                                },
                        ) {
                            if (entries.isEmpty()) {
                                EmptyScreen(
                                    stringRes = KMR.strings.series_empty,
                                    modifier = Modifier.padding(innerPadding),
                                    actions = persistentListOf(
                                        EmptyScreenAction(
                                            stringRes = KMR.strings.action_add_titles_to_series,
                                            icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                            onClick = onAddTitles,
                                        ),
                                    ),
                                )
                            } else {
                                PullRefresh(
                                    refreshing = isRefreshing,
                                    enabled = selection.isEmpty(),
                                    indicatorPadding = PaddingValues(top = headerHeightDp),
                                    onRefresh = {
                                        val started = onRefresh()
                                        if (!started) return@PullRefresh
                                        scope.launch {
                                            isRefreshing = true
                                            delay(1.seconds)
                                            isRefreshing = false
                                        }
                                    },
                                ) {
                                    val baseScrollKey = "series-${folder.seriesId}"
                                    when (displayMode) {
                                        LibraryDisplayMode.List -> {
                                            val listState = rememberStoredLazyListState(scrollPositionStore, "$baseScrollKey-list")
                                            LibraryList(
                                                items = entries,
                                                contentPadding = innerPadding,
                                                selection = selection,
                                                onClick = onClickManga,
                                                onLongClick = onLongClickManga,
                                                onClickContinueReading = onContinueReadingClicked,
                                                searchQuery = null,
                                                onGlobalSearchClicked = {},
                                                enableSharedElement = true,
                                                listState = listState,
                                                folderCardModifier = null,
                                            )
                                        }

                                        LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> {
                                            val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-compact")
                                            LibraryCompactGrid(
                                                items = entries,
                                                showTitle = displayMode is LibraryDisplayMode.CompactGrid,
                                                columns = columns,
                                                contentPadding = innerPadding,
                                                selection = selection,
                                                onClick = onClickManga,
                                                onLongClick = onLongClickManga,
                                                onClickContinueReading = onContinueReadingClicked,
                                                searchQuery = null,
                                                onGlobalSearchClicked = {},
                                                enableSharedElement = true,
                                                gridState = gridState,
                                                folderCardModifier = folderCardModifier,
                                                chromeAlpha = chromeAlpha.takeIf { useFolderMorph },
                                            )
                                        }

                                        LibraryDisplayMode.ComfortableGrid -> {
                                            val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-comf")
                                            LibraryComfortableGrid(
                                                items = entries,
                                                columns = columns,
                                                contentPadding = innerPadding,
                                                selection = selection,
                                                onClick = onClickManga,
                                                onLongClick = onLongClickManga,
                                                onClickContinueReading = onContinueReadingClicked,
                                                searchQuery = null,
                                                onGlobalSearchClicked = {},
                                                enableSharedElement = true,
                                                gridState = gridState,
                                                folderCardModifier = folderCardModifier,
                                                chromeAlpha = chromeAlpha.takeIf { useFolderMorph },
                                            )
                                        }

                                        LibraryDisplayMode.ComfortableGridPanorama -> {
                                            val gridState = rememberStoredLazyGridState(scrollPositionStore, "$baseScrollKey-comf-pano")
                                            LibraryComfortableGrid(
                                                items = entries,
                                                columns = columns,
                                                contentPadding = innerPadding,
                                                selection = selection,
                                                onClick = onClickManga,
                                                onLongClick = onLongClickManga,
                                                onClickContinueReading = onContinueReadingClicked,
                                                searchQuery = null,
                                                onGlobalSearchClicked = {},
                                                usePanoramaCover = true,
                                                enableSharedElement = true,
                                                gridState = gridState,
                                                folderCardModifier = folderCardModifier,
                                                chromeAlpha = chromeAlpha.takeIf { useFolderMorph },
                                            )
                                        }

                                        LibraryDisplayMode.StaggeredGrid -> {
                                            val gridState = rememberStoredLazyStaggeredGridState(scrollPositionStore, "$baseScrollKey-staggered")
                                            LibraryStaggeredGrid(
                                                items = entries,
                                                columns = columns,
                                                contentPadding = innerPadding,
                                                selection = selection,
                                                onClick = onClickManga,
                                                onLongClick = onLongClickManga,
                                                searchQuery = null,
                                                onGlobalSearchClicked = {},
                                                enableSharedElement = true,
                                                gridState = gridState,
                                                folderCardModifier = folderCardModifier,
                                                chromeAlpha = chromeAlpha.takeIf { useFolderMorph },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact header overlay fades in strictly after the sheet clears the tile size.
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .zIndex(2f)
                                .onSizeChanged { size ->
                                    if (size.height > 0 && size.height != headerHeightPx) {
                                        headerHeightPx = size.height
                                    }
                                }
                                .graphicsLayer { alpha = headerAlpha() }
                                .background(sheetColor)
                                .padding(top = innerHeaderTopPad)
                                .pointerInput(folder.seriesId, openNonce, expandDistancePx, reducedMotion) {
                                    val velocityTracker = VelocityTracker()
                                    var startedExpanded = false
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            velocityTracker.resetTracking()
                                            startedExpanded = expandProgress.value > 0.5f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            velocityTracker.addPointerInputChange(change)
                                            val ef = expandProgress.value
                                            val pull = pullDownOffsetPx.value
                                            if (dragAmount < 0f && pull > 0f) {
                                                val nextPull = (pull + dragAmount).coerceAtLeast(0f)
                                                val leftover = pull + dragAmount
                                                scope.launch {
                                                    pullDownOffsetPx.snapTo(nextPull)
                                                    if (leftover < 0f) {
                                                        val deltaEf = -leftover / expandDistancePx
                                                        expandProgress.snapTo((ef + deltaEf).coerceIn(0f, 1f))
                                                    }
                                                }
                                            } else if (ef > 0f || (dragAmount < 0f && pull <= 0f)) {
                                                val deltaEf = -dragAmount / expandDistancePx
                                                val nextEf = ef + deltaEf
                                                scope.launch {
                                                    if (nextEf < 0f) {
                                                        expandProgress.snapTo(0f)
                                                        pullDownOffsetPx.snapTo((-nextEf * expandDistancePx).coerceAtLeast(0f))
                                                    } else {
                                                        expandProgress.snapTo(nextEf.coerceIn(0f, 1f))
                                                    }
                                                }
                                            } else {
                                                scope.launch {
                                                    pullDownOffsetPx.snapTo((pull + dragAmount).coerceAtLeast(0f))
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            val vy = velocityTracker.calculateVelocity().y
                                            val ef = expandProgress.value
                                            val pull = pullDownOffsetPx.value
                                            val expandThresholdFraction = (expandThresholdPx / expandDistancePx).coerceIn(0.05f, 0.5f)
                                            val fastDownClose = startedExpanded && vy > flingCloseVelocityPx
                                            val pullClose = !startedExpanded && (
                                                pull > closeThresholdPx ||
                                                    (pull > with(density) { 24.dp.toPx() } && vy > 800f)
                                                )
                                            when {
                                                fastDownClose || pullClose -> onClose()
                                                startedExpanded -> {
                                                    val target = if (ef < 1f - expandThresholdFraction || vy > flingSnapVelocityPx) 0f else 1f
                                                    scope.launch {
                                                        if (reducedMotion) {
                                                            expandProgress.snapTo(target)
                                                            pullDownOffsetPx.snapTo(0f)
                                                        } else {
                                                            launch { expandProgress.animateTo(target, dragSpring) }
                                                            launch { pullDownOffsetPx.animateTo(0f, dragSpring) }
                                                        }
                                                    }
                                                }
                                                else -> {
                                                    val target = if (ef > expandThresholdFraction || (ef > 0.05f && vy < -flingSnapVelocityPx)) 1f else 0f
                                                    scope.launch {
                                                        if (reducedMotion) {
                                                            expandProgress.snapTo(target)
                                                            pullDownOffsetPx.snapTo(0f)
                                                        } else {
                                                            launch { expandProgress.animateTo(target, dragSpring) }
                                                            launch { pullDownOffsetPx.animateTo(0f, dragSpring) }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            val target = if (startedExpanded) 1f else 0f
                                            scope.launch {
                                                if (reducedMotion) {
                                                    expandProgress.snapTo(target)
                                                    pullDownOffsetPx.snapTo(0f)
                                                } else {
                                                    launch { expandProgress.animateTo(target, dragSpring) }
                                                    launch { pullDownOffsetPx.animateTo(0f, dragSpring) }
                                                }
                                            }
                                        },
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp),
                                    shape = CircleShape,
                                    color = dragHandleColor,
                                ) {}
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (customCoverRequest != null) {
                                    AsyncImage(
                                        model = customCoverRequest,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 32.dp, height = 48.dp)
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .then(if (shouldCensor) Modifier.blur(16.dp) else Modifier),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (shouldCensor) Modifier.blur(4.dp) else Modifier,
                                    )
                                    Text(
                                        text = countLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onAddTitles) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.PlaylistAdd,
                                            contentDescription = stringResource(KMR.strings.action_add_titles_to_series),
                                        )
                                    }
                                    IconButton(
                                        onClick = onReorder,
                                        enabled = folder.memberCount > 1,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.SwapVert,
                                            contentDescription = stringResource(KMR.strings.action_reorder_series),
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(
                                                imageVector = Icons.Outlined.MoreVert,
                                                contentDescription = stringResource(MR.strings.label_more),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(KMR.strings.action_update_series)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onUpdateSeries()
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(KMR.strings.action_rename_series)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onRename()
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(KMR.strings.action_change_series_cover)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onChangeCover()
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(KMR.strings.action_download_series_unread)) },
                                                enabled = folder.totalUnreadCount > 0L,
                                                onClick = {
                                                    menuExpanded = false
                                                    onDownloadUnread()
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(KMR.strings.action_disband_series)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onDisband()
                                                },
                                            )
                                        }
                                    }
                                    IconButton(onClick = onClose) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = stringResource(MR.strings.action_close),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                            )
                        }

                        // Custom-cover overlay matches sourceTileBounds aspect ratio at p=0 and crossfades out smoothly.
                        if (useFolderMorph && customCoverRequest != null) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(3f)
                                    .graphicsLayer {
                                        val p = folderOpenProgress().coerceIn(0f, 1f)
                                        alpha = if (p <= 0.25f) 1f else ((0.68f - p) / 0.43f).coerceIn(0f, 1f)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val src = ActiveSharedFolder.sourceTileBounds
                                val dstW = with(density) { maxWidth.toPx() }
                                val dstH = with(density) { maxHeight.toPx() }
                                val fallbackRatio = if (isListMode) MangaCover.Square.ratio else MangaCover.Book.ratio
                                val targetRatio = if (src != null && src.height > 0f) {
                                    (src.width / src.height).coerceIn(0.2f, 5f)
                                } else {
                                    fallbackRatio
                                }
                                val coverH = if (dstW > 0f) dstW / targetRatio else dstH
                                val coverHDp = with(density) { coverH.toDp() }
                                val scaleYComp = if (coverH > 0f && dstH > 0f) dstH / coverH else 1f
                                AsyncImage(
                                    model = customCoverRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .requiredSize(width = maxWidth, height = coverHDp)
                                        .graphicsLayer { scaleY = scaleYComp }
                                        .then(if (shouldCensor) Modifier.blur(16.dp) else Modifier),
                                )
                            }
                        } else if (useFolderMorph && isListMode) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(3f)
                                    .graphicsLayer {
                                        val p = folderOpenProgress().coerceIn(0f, 1f)
                                        alpha = if (p <= 0.25f) 1f else ((0.70f - p) / 0.45f).coerceIn(0f, 1f)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                val src = ActiveSharedFolder.sourceTileBounds
                                val dstW = with(density) { maxWidth.toPx() }
                                val dstH = with(density) { maxHeight.toPx() }
                                val targetRatio = if (src != null && src.height > 0f) {
                                    (src.width / src.height).coerceIn(0.2f, 5f)
                                } else {
                                    MangaCover.Square.ratio
                                }
                                val coverH = if (dstW > 0f) dstW / targetRatio else dstH
                                val coverHDp = with(density) { coverH.toDp() }
                                val scaleYComp = if (coverH > 0f && dstH > 0f) dstH / coverH else 1f
                                SeriesFolderCover(
                                    coverChoice = folder.coverChoice,
                                    coverManga = folder.coverManga,
                                    previewCovers = folder.previewCovers,
                                    coverVariant = MangaCover.Square,
                                    shouldCensor = shouldCensor,
                                    shape = RectangleShape,
                                    sharedSeriesId = null,
                                    modifier = Modifier
                                        .requiredSize(width = maxWidth, height = coverHDp)
                                        .graphicsLayer { scaleY = scaleYComp },
                                )
                            }
                        }

                        if (isClosing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(10f)
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                            }
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun heroOriginRect(
    heroIndex: Int,
    heroCount: Int,
    sheetWidth: Float,
    sheetHeight: Float,
    gapX: Float = 0f,
    gapY: Float = 0f,
): Rect = when {
    heroCount <= 1 -> Rect(0f, 0f, sheetWidth, sheetHeight)
    heroCount == 2 -> {
        val midX = sheetWidth / 2f
        val halfGapX = gapX * 0.5f
        if (heroIndex == 0) {
            Rect(0f, 0f, (midX - halfGapX).coerceAtLeast(0f), sheetHeight)
        } else {
            Rect((midX + halfGapX).coerceAtMost(sheetWidth), 0f, sheetWidth, sheetHeight)
        }
    }
    else -> {
        val midX = sheetWidth / 2f
        val midY = sheetHeight / 2f
        val halfGapX = gapX * 0.5f
        val halfGapY = gapY * 0.5f
        when (heroIndex) {
            0 -> Rect(0f, 0f, (midX - halfGapX).coerceAtLeast(0f), (midY - halfGapY).coerceAtLeast(0f))
            1 -> Rect((midX + halfGapX).coerceAtMost(sheetWidth), 0f, sheetWidth, (midY - halfGapY).coerceAtLeast(0f))
            2 -> Rect(0f, (midY + halfGapY).coerceAtMost(sheetHeight), (midX - halfGapX).coerceAtLeast(0f), sheetHeight)
            else -> Rect((midX + halfGapX).coerceAtMost(sheetWidth), (midY + halfGapY).coerceAtMost(sheetHeight), sheetWidth, sheetHeight)
        }
    }
}
