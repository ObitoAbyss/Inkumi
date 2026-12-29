package eu.kanade.presentation.manga.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.updatePadding
import ca.mpreg.webgpuviewer.renderer.Image
import ca.mpreg.webgpuviewer.renderer.Image.Companion.invoke
import ca.mpreg.webgpuviewer.renderer.WebGpuRenderer
import ca.mpreg.webgpuviewer.viewer.ImagePage
import ca.mpreg.webgpuviewer.viewer.ImageViewer
import ca.mpreg.webgpuviewer.viewer.ImageViewerState
import coil3.asDrawable
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.size.Size
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.manga.EditCoverAction
import eu.kanade.presentation.util.HERO_TRANSITION_DURATION_MS
import eu.kanade.presentation.util.LocalSharedTransitionScope
import eu.kanade.presentation.util.MangaCoverBoundsTransform
import eu.kanade.presentation.util.mangaCoverFullSharedKey
import eu.kanade.tachiyomi.data.coil.NewImageDecoder
import eu.kanade.tachiyomi.data.coil.newDecoder
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.rememberPinnedTopBarScrollBehavior
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.motion.InkumiMotion
import tachiyomi.presentation.core.motion.rememberReducedMotion
import tachiyomi.presentation.core.util.clickableNoIndication
import tachiyomi.presentation.core.util.collectAsState
import java.util.concurrent.atomic.AtomicReference
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

class FullCoverOverlayState(
    val manga: Manga,
    val isCustomCover: Boolean,
    val snackbarHostState: SnackbarHostState,
    val hazeState: HazeState?,
    val backgroundColor: Color,
    val colorScheme: ColorScheme,
    val initialCoverRatio: Float?,
    val onShareClick: () -> Unit,
    val onSaveClick: () -> Unit,
    val onEditClick: ((EditCoverAction) -> Unit)?,
    val onDismissRequest: () -> Unit,
)

/**
 * Coordinates the in-window full-screen cover overlay hosted inside `MainActivity`'s
 * `SharedTransitionLayout`, keeping it edge-to-edge above `NavDisplay` and zero-cost when closed.
 */
class FullCoverOverlayController {
    var current: FullCoverOverlayState? by mutableStateOf(null)
        private set

    var activeMangaId: Long? by mutableStateOf(null)
        private set

    var isVisible: Boolean by mutableStateOf(false)
        private set

    fun show(state: FullCoverOverlayState) {
        current = state
        activeMangaId = state.manga.id
        isVisible = true
    }

    fun update(state: FullCoverOverlayState) {
        if (current?.manga?.id == state.manga.id) {
            current = state
        }
    }

    fun dismiss() {
        isVisible = false
    }

    internal fun clearAfterExit() {
        if (!isVisible) {
            current = null
            activeMangaId = null
        }
    }

    fun forceClearIfMatches(mangaId: Long) {
        if (activeMangaId == mangaId) {
            isVisible = false
            current = null
            activeMangaId = null
        }
    }
}

val LocalFullCoverOverlayController = compositionLocalOf<FullCoverOverlayController?> { null }

@Composable
fun MangaCoverDialog(
    manga: Manga,
    isCustomCover: Boolean,
    snackbarHostState: SnackbarHostState,
    onShareClick: () -> Unit,
    onSaveClick: () -> Unit,
    onEditClick: ((EditCoverAction) -> Unit)?,
    onDismissRequest: () -> Unit,
    hazeState: HazeState? = null,
    backgroundColor: Color = Color.Black,
    coverRatio: Float? = null,
) {
    val controller = LocalFullCoverOverlayController.current ?: return
    val colorScheme = MaterialTheme.colorScheme
    val state = FullCoverOverlayState(
        manga = manga,
        isCustomCover = isCustomCover,
        snackbarHostState = snackbarHostState,
        hazeState = hazeState,
        backgroundColor = backgroundColor,
        colorScheme = colorScheme,
        initialCoverRatio = coverRatio,
        onShareClick = onShareClick,
        onSaveClick = onSaveClick,
        onEditClick = onEditClick,
        onDismissRequest = onDismissRequest,
    )
    LaunchedEffect(manga.id) {
        controller.show(state)
    }
    SideEffect {
        controller.update(state)
    }
    DisposableEffect(manga.id) {
        onDispose {
            controller.forceClearIfMatches(manga.id)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun FullCoverOverlayHost(
    controller: FullCoverOverlayController,
    modifier: Modifier = Modifier,
) {
    val state = controller.current ?: return
    val reducedMotion = rememberReducedMotion()
    val transitionState = remember(state.manga.id) { MutableTransitionState(false) }

    LaunchedEffect(controller.isVisible) {
        transitionState.targetState = controller.isVisible
    }

    LaunchedEffect(transitionState.isIdle, transitionState.currentState, controller.isVisible) {
        if (transitionState.isIdle && !transitionState.currentState && !controller.isVisible) {
            state.onDismissRequest()
            controller.clearAfterExit()
        }
    }

    BackHandler(enabled = controller.isVisible) {
        controller.dismiss()
    }

    AnimatedVisibility(
        visibleState = transitionState,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
        modifier = modifier.fillMaxSize(),
    ) {
        FullCoverOverlayContent(
            state = state,
            isOverlayVisible = controller.isVisible,
            overlayTransition = transition,
            reducedMotion = reducedMotion,
            onRequestDismiss = { controller.dismiss() },
            scrimModifier = Modifier.animateEnterExit(
                enter = if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(HERO_TRANSITION_DURATION_MS, easing = InkumiMotion.EMPHASIZED_DECELERATE))
                },
                exit = if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(HERO_TRANSITION_DURATION_MS, easing = InkumiMotion.EMPHASIZED_ACCELERATE))
                },
            ),
            bottomBarModifier = Modifier.animateEnterExit(
                enter = if (reducedMotion) {
                    EnterTransition.None
                } else {
                    fadeIn(
                        tween(
                            durationMillis = InkumiMotion.SHORT_DURATION,
                            delayMillis = HERO_TRANSITION_DURATION_MS / 2,
                            easing = InkumiMotion.EMPHASIZED_DECELERATE,
                        ),
                    ) + slideInVertically(
                        tween(
                            durationMillis = InkumiMotion.SHORT_DURATION,
                            delayMillis = HERO_TRANSITION_DURATION_MS / 2,
                            easing = InkumiMotion.EMPHASIZED_DECELERATE,
                        ),
                    ) { it / 2 }
                },
                exit = if (reducedMotion) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(InkumiMotion.SHEET_EXIT, easing = InkumiMotion.EMPHASIZED_ACCELERATE)) +
                        slideOutVertically(
                            tween(InkumiMotion.SHEET_EXIT, easing = InkumiMotion.EMPHASIZED_ACCELERATE),
                        ) { it / 2 }
                },
            ),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun FullCoverOverlayContent(
    state: FullCoverOverlayState,
    isOverlayVisible: Boolean,
    overlayTransition: Transition<EnterExitState>,
    reducedMotion: Boolean,
    onRequestDismiss: () -> Unit,
    scrimModifier: Modifier = Modifier,
    bottomBarModifier: Modifier = Modifier,
) {
    val manga = state.manga
    val iconColor = contentColorFor(MaterialTheme.colorScheme.secondaryContainer)
    val dropdownBgColor = MaterialTheme.colorScheme.surfaceVariant
    val view = LocalView.current
    val wantsNewRenderer by view.context.appGraph.basePreferences.highQualityRenderer().collectAsState()
    var webGpuAvailable by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        webGpuAvailable = runCatching { WebGpuRenderer.isAvailable }.getOrDefault(false)
    }
    val useNewRenderer = wantsNewRenderer && webGpuAvailable

    val isSettledVisible = isOverlayVisible &&
        overlayTransition.currentState == EnterExitState.Visible &&
        !overlayTransition.isRunning

    var fullResReady by remember(manga.id, manga.coverLastModified) { mutableStateOf(false) }
    val showInteractiveViewer = isSettledVisible && fullResReady
    val viewerAlpha by animateFloatAsState(
        targetValue = if (showInteractiveViewer) 1f else 0f,
        animationSpec = if (reducedMotion) tween(0) else tween(120),
        label = "full_cover_viewer_alpha",
    )

    val hazeModifier = state.hazeState?.let { hazeState ->
        Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = Color.Transparent,
                tint = HazeDefaults.tint(state.backgroundColor),
                blurRadius = 10.dp,
            ),
        )
    } ?: Modifier

    MaterialTheme(colorScheme = state.colorScheme) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Same-window backdrop scrim + blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(scrimModifier)
                .then(hazeModifier)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickableNoIndication(onClick = onRequestDismiss),
        )

        Scaffold(
            topBarScrollBehavior = rememberPinnedTopBarScrollBehavior(),
            snackbarHost = { SnackbarHost(hostState = state.snackbarHostState) },
            containerColor = Color.Transparent,
            bottomBar = {
                Row(
                    modifier = bottomBarModifier
                        .fillMaxWidth()
                        .padding(4.dp)
                        .navigationBarsPadding(),
                ) {
                    ActionsPill {
                        IconButton(onClick = onRequestDismiss) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(MR.strings.action_close),
                                tint = iconColor,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    ActionsPill {
                        AppBarActions(
                            actions = persistentListOf(
                                AppBar.Action(
                                    title = stringResource(MR.strings.action_share),
                                    icon = Icons.Outlined.Share,
                                    onClick = state.onShareClick,
                                    iconTint = iconColor,
                                ),
                                AppBar.Action(
                                    title = stringResource(MR.strings.action_save),
                                    icon = Icons.Outlined.Save,
                                    onClick = state.onSaveClick,
                                    iconTint = iconColor,
                                ),
                            ),
                        )
                        val onEditClick = state.onEditClick
                        if (onEditClick != null && manga.favorite) {
                            Box {
                                var expanded by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = {
                                        if (state.isCustomCover) {
                                            expanded = true
                                        } else {
                                            onEditClick(EditCoverAction.EDIT)
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = stringResource(MR.strings.action_edit_cover),
                                        tint = iconColor,
                                    )
                                }
                                DropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false },
                                    offset = DpOffset(8.dp, 0.dp),
                                    modifier = Modifier.background(dropdownBgColor),
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(text = stringResource(MR.strings.action_edit)) },
                                        onClick = {
                                            onEditClick(EditCoverAction.EDIT)
                                            expanded = false
                                        },
                                        colors = MenuDefaults.itemColors().copy(
                                            textColor = contentColorFor(dropdownBgColor),
                                        ),
                                    )
                                    DropdownMenuItem(
                                        text = { Text(text = stringResource(MR.strings.action_delete)) },
                                        onClick = {
                                            onEditClick(EditCoverAction.DELETE)
                                            expanded = false
                                        },
                                        colors = MenuDefaults.itemColors().copy(
                                            textColor = contentColorFor(dropdownBgColor),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { contentPadding ->
            val sharedTransitionScope = LocalSharedTransitionScope.current
            val heroShape = MaterialTheme.shapes.extraSmall
            val cachedRatio = remember(manga.id, manga.coverLastModified, state.initialCoverRatio) {
                (state.initialCoverRatio ?: manga.asMangaCover().ratio)
                    ?.takeIf { it > 0f }
                    ?.coerceIn(DomainMangaCover.MIN_COVER_RATIO, DomainMangaCover.MAX_COVER_RATIO)
                    ?: DomainMangaCover.DEFAULT_COVER_RATIO
            }
            var heroRatio by remember(manga.id, manga.coverLastModified) { mutableStateOf(cachedRatio) }
            LaunchedEffect(cachedRatio) {
                if (state.initialCoverRatio != null) {
                    heroRatio = cachedRatio
                }
            }
            val sharedElementEnabled = eu.kanade.presentation.util.LocalSharedElementEnabled.current
            val heroSharedModifier = if (sharedTransitionScope != null && sharedElementEnabled && !reducedMotion) {
                with(sharedTransitionScope) {
                    Modifier.sharedElementWithCallerManagedVisibility(
                        sharedContentState = rememberSharedContentState(key = mangaCoverFullSharedKey(manga.id)),
                        visible = isOverlayVisible,
                        boundsTransform = MangaCoverBoundsTransform,
                        clipInOverlayDuringTransition = OverlayClip(heroShape),
                    )
                }
            } else {
                Modifier
            }
            val heroRequest = remember(view.context, manga.id, manga.thumbnailUrl, manga.coverLastModified) {
                ImageRequest.Builder(view.context)
                    .data(manga)
                    .build()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickableNoIndication(onClick = onRequestDismiss),
                contentAlignment = Alignment.Center,
            ) {
                // Stage 1: Lightweight Compose hero AsyncImage kept permanently mounted so closing
                // always flies smoothly back to the detail thumbnail without unmounting.
                AsyncImage(
                    model = heroRequest,
                    contentDescription = stringResource(MR.strings.manga_cover),
                    contentScale = ContentScale.Fit,
                    onSuccess = { result ->
                        val image = result.result.image
                        if (image.width > 0 && image.height > 0 && (state.initialCoverRatio == null || isSettledVisible)) {
                            heroRatio = (image.width.toFloat() / image.height)
                                .coerceIn(DomainMangaCover.MIN_COVER_RATIO, DomainMangaCover.MAX_COVER_RATIO)
                        }
                    },
                    modifier = Modifier
                        .padding(contentPadding)
                        .aspectRatio(heroRatio, matchHeightConstraintsFirst = heroRatio < 1f)
                        .then(heroSharedModifier)
                        .graphicsLayer {
                            alpha = if (showInteractiveViewer && viewerAlpha >= 1f) 0f else 1f
                        },
                )

                // Stage 2: Full-res interactive viewer mounted strictly after enter flight settles,
                // and unmounted immediately on dismiss so SurfaceView never flickers during reverse flight.
                if (isSettledVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = viewerAlpha },
                    ) {
                        if (useNewRenderer) {
                            val coverKey = manga.id to manga.coverLastModified
                            val viewerState = remember(manga.id) { ImageViewerState() }
                            val scope = rememberCoroutineScope()
                            val installedPage = remember(manga.id) { AtomicReference<ImagePage.ImageSingle?>(null) }
                            DisposableEffect(viewerState) {
                                viewerState.fetchPage = { index -> if (index == 0) installedPage.get() else null }
                                onDispose {
                                    viewerState.fetchPage = { null }
                                    installedPage.getAndSet(null)?.cleanup()
                                }
                            }
                            LaunchedEffect(coverKey) {
                                ImageRequest.Builder(view.context)
                                    .data(manga)
                                    .size(Size.ORIGINAL)
                                    .memoryCachePolicy(CachePolicy.DISABLED)
                                    .newDecoder(true)
                                    .target { result ->
                                        scope.launch {
                                            val decoded = result as? NewImageDecoder.DecodeResultImage
                                            if (decoded == null) {
                                                logcat(LogPriority.ERROR) {
                                                    "Cover overlay expected NewImageDecoder pixels, got " +
                                                        "${result::class.java.simpleName} - leaving the viewer empty"
                                                }
                                                return@launch
                                            }
                                            val page = ImagePage.ImageSingle(
                                                Image(
                                                    decoded.res.image,
                                                    decoded.res.width,
                                                    decoded.res.height,
                                                    createMipMaps = true,
                                                    backgroundColor = 0,
                                                ),
                                            )
                                            installedPage.getAndSet(page)?.cleanup()
                                            viewerState.invalidate()
                                            fullResReady = true
                                        }
                                    }
                                    .build()
                                    .let(view.context.imageLoader::enqueue)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(contentPadding),
                            ) {
                                ImageViewer(state = viewerState)
                            }
                        } else {
                            val statusBarPaddingPx = with(LocalDensity.current) { contentPadding.calculateTopPadding().roundToPx() }
                            val bottomPaddingPx = with(LocalDensity.current) { contentPadding.calculateBottomPadding().roundToPx() }
                            AndroidView(
                                factory = {
                                    ReaderPageImageView(it).apply {
                                        onViewClicked = onRequestDismiss
                                        clipToPadding = false
                                        clipChildren = false
                                    }
                                },
                                update = { imageView ->
                                    val request = ImageRequest.Builder(imageView.context)
                                        .data(manga)
                                        .size(Size.ORIGINAL)
                                        .memoryCachePolicy(CachePolicy.DISABLED)
                                        .target { image ->
                                            val drawable = image.asDrawable(imageView.context.resources)
                                            val src = (drawable as? BitmapDrawable)?.bitmap
                                            val config = src?.config?.takeIf { it != Bitmap.Config.HARDWARE } ?: Bitmap.Config.ARGB_8888
                                            val copy = src?.copy(config, false)
                                                ?.toDrawable(imageView.context.resources)
                                                ?: drawable
                                            imageView.setImage(copy, ReaderPageImageView.Config(zoomDuration = 500))
                                            fullResReady = true
                                        }
                                        .build()
                                    imageView.context.imageLoader.enqueue(request)
                                    imageView.updatePadding(top = statusBarPaddingPx, bottom = bottomPaddingPx)
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun ActionsPill(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.95f)),
    ) {
        content()
    }
}
