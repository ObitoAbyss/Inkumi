@file:Suppress("PropertyName")

package eu.kanade.presentation.manga.components

import androidx.annotation.ColorInt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import eu.kanade.presentation.manga.components.MangaCover.Companion.COVER_TEMPLATE_SIZE_BIG
import eu.kanade.presentation.manga.components.MangaCover.Companion.COVER_TEMPLATE_SIZE_MEDIUM
import eu.kanade.presentation.manga.components.MangaCover.Companion.COVER_TEMPLATE_SIZE_NORMAL
import eu.kanade.presentation.manga.components.MangaCover.Size
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.coil.MangaCoverMetadata
import mihon.app.di.globalAppGraph
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.manga.model.MangaCover as DomainMangaCover

enum class MangaCover(val ratio: Float) {
    Square(1f / 1f),
    Book(2f / 3f),

    // KMK -->
    Panorama(3f / 2f),
    // KMK <--
    ;

    enum class Size {
        Normal,
        Medium,
        Big,
    }

    @Composable
    operator fun invoke(
        data: Any?,
        modifier: Modifier = Modifier,
        contentDescription: String = "",
        shape: Shape = MaterialTheme.shapes.extraSmall,
        onClick: (() -> Unit)? = null,
        // KMK -->
        alpha: Float = 1f,
        bgColor: Color? = null,
        @ColorInt tint: Int? = null,
        /** Perform action when cover loaded, specifically generating color map. If the cover doesn't update, it won't be called */
        onCoverLoaded: ((DomainMangaCover, result: AsyncImagePainter.State.Success) -> Unit)? = null,
        size: Size = Size.Normal,
        scale: ContentScale = ContentScale.Crop,
        /** Off draws no spinner while loading, leaving just the skeleton placeholder (Mihon's look). */
        showLoadingSpinner: Boolean = true,
        /**
         * Size the box to the loaded cover's true aspect ratio instead of this template's fixed
         * one, so a cover whose proportions differ from the template is shown whole - borders
         * included - instead of having them cropped away by [scale]. The template ratio still
         * rules until the image decodes. Tap-to-view dialogs load the original uncropped, so
         * without this the preview and the original disagree whenever the ratios differ.
         */
        useImageRatio: Boolean = false,
        // KMK <--
    ) {
        // KMK -->
        // Key on (url, lastModified) when no custom cover exists so Global Search unsaved -> saved
        // ID transitions with the same thumbnailUrl never reset loadState back to Empty.
        val dataKey: Any? = when (data) {
            is Manga -> {
                val url = data.thumbnailUrl
                if (url != null && !globalAppGraph.coverCache.hasCustomCover(data.id)) {
                    url to data.coverLastModified
                } else {
                    Triple(data.id, url, data.coverLastModified)
                }
            }
            is DomainMangaCover -> {
                val url = data.url
                if (url != null && !globalAppGraph.coverCache.hasCustomCover(data.mangaId)) {
                    url to data.lastModified
                } else {
                    Triple(data.mangaId, url, data.lastModified)
                }
            }
            else -> data
        }
        var loadState by remember(dataKey) { mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty) }
        val succeed = loadState is AsyncImagePainter.State.Success
        /** True w/h of the decoded cover once [useImageRatio] has seen it; pre-seeded from cache when available. */
        val initialImageRatio = if (useImageRatio) {
            val cachedRatio = when (data) {
                is DomainMangaCover -> data.ratio
                is Manga -> data.asMangaCover().ratio
                is ImageRequest -> when (val inner = data.data) {
                    is DomainMangaCover -> inner.ratio
                    is Manga -> inner.asMangaCover().ratio
                    else -> null
                }
                else -> null
            }
            cachedRatio?.takeIf { it > 0f }
                ?.coerceIn(DomainMangaCover.MIN_COVER_RATIO, DomainMangaCover.MAX_COVER_RATIO)
        } else {
            null
        }
        var imageRatio by remember(dataKey) { mutableStateOf(initialImageRatio) }
        // KMK <--

        val modifierColored = modifier
            .aspectRatio(imageRatio ?: ratio)
            .clip(shape)
            // KMK -->
            .alpha(if (succeed) alpha else 1f)
            // Keep placeholder neutral until decoded so dominantCoverColors never flash solid before the image paints.
            .background(if (succeed) (bgColor ?: CoverPlaceholderColor) else CoverPlaceholderColor)
            // KMK <--
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )

        Box(modifier = modifierColored) {
            AsyncImage(
                model = data,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = scale,
                // KMK -->
                onLoading = { loadState = it },
                onError = { loadState = it },
                onSuccess = { result ->
                    loadState = result
                    val image = result.result.image
                    if (image.width > 0 && image.height > 0) {
                        val resolvedRatio = (image.width.toFloat() / image.height)
                            .coerceIn(DomainMangaCover.MIN_COVER_RATIO, DomainMangaCover.MAX_COVER_RATIO)
                        if (useImageRatio) {
                            imageRatio = resolvedRatio
                        }
                        val mangaId = when (data) {
                            is DomainMangaCover -> data.mangaId
                            is Manga -> data.id
                            is ImageRequest -> when (val inner = data.data) {
                                is DomainMangaCover -> inner.mangaId
                                is Manga -> inner.id
                                else -> 0L
                            }
                            else -> 0L
                        }
                        if (mangaId > 0L) {
                            MangaCoverMetadata.setRatio(mangaId, resolvedRatio)
                        }
                    }
                    if (onCoverLoaded != null) {
                        when (data) {
                            is Manga -> onCoverLoaded(data.asMangaCover(), result)
                            is DomainMangaCover -> onCoverLoaded(data, result)
                        }
                    }
                },
                // KMK <--
            )

            if (loadState is AsyncImagePainter.State.Loading && showLoadingSpinner) {
                CircularProgressIndicator(
                    color = tint?.let { Color(it) } ?: CoverPlaceholderOnBgColor,
                    modifier = Modifier
                        .size(
                            when (size) {
                                Size.Big -> COVER_TEMPLATE_SIZE_BIG
                                Size.Medium -> COVER_TEMPLATE_SIZE_MEDIUM
                                else -> COVER_TEMPLATE_SIZE_NORMAL
                            },
                        )
                        .align(Alignment.Center),
                    strokeWidth = when (size) {
                        Size.Normal -> 3.dp
                        else -> 2.dp
                    },
                )
            }

            if (loadState is AsyncImagePainter.State.Error) {
                Image(
                    imageVector = ImageVector.vectorResource(R.drawable.cover_error_vector),
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .size(
                            when (size) {
                                Size.Big -> COVER_TEMPLATE_SIZE_BIG
                                Size.Medium -> COVER_TEMPLATE_SIZE_MEDIUM
                                else -> COVER_TEMPLATE_SIZE_NORMAL
                            },
                        )
                        .align(Alignment.Center),
                    colorFilter = ColorFilter.tint(
                        tint?.let { Color(it) } ?: CoverPlaceholderOnBgColor,
                    ),
                )
            }
        }
    }

    companion object {
        val COVER_TEMPLATE_SIZE_BIG = 16.dp
        val COVER_TEMPLATE_SIZE_MEDIUM = 24.dp
        val COVER_TEMPLATE_SIZE_NORMAL = 32.dp
    }
}

enum class MangaCoverHide(private val ratio: Float) {
    Square(1f / 1f),
    Book(2f / 3f),
    ;

    @Composable
    operator fun invoke(
        modifier: Modifier = Modifier,
        contentDescription: String = "",
        shape: Shape = MaterialTheme.shapes.extraSmall,
        onClick: (() -> Unit)? = null,
        // KMK -->
        /** background color, which used for loading/error indicator */
        bgColor: Color? = CoverPlaceholderColor,
        /** onBackground color, which used for loading/error indicator */
        @ColorInt tint: Int? = null,
        size: Size = Size.Normal,
    ) {
        val modifierColored = modifier
            .aspectRatio(ratio)
            .clip(shape)
            .background(bgColor ?: CoverPlaceholderColor)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )

        Box(
            modifier = modifierColored,
        ) {
            Image(
                imageVector = ImageVector.vectorResource(R.drawable.ic_baseline_menu_book_24),
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(
                        when (size) {
                            Size.Big -> COVER_TEMPLATE_SIZE_BIG
                            Size.Medium -> COVER_TEMPLATE_SIZE_MEDIUM
                            else -> COVER_TEMPLATE_SIZE_NORMAL
                        },
                    )
                    .align(Alignment.Center),
                colorFilter = ColorFilter.tint(
                    tint?.let { Color(it) } ?: CoverPlaceholderOnBgColor,
                ),
            )
        }
    }
}

internal const val RatioSwitchToPanorama = 0.75f

internal val CoverPlaceholderColor = Color(0x1F888888)
internal val CoverPlaceholderOnBgColor = Color(0x8F888888)
