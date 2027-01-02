package eu.kanade.tachiyomi.ui.manga

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import eu.kanade.presentation.manga.components.RatioSwitchToPanorama
import eu.kanade.presentation.track.components.TrackLogoIcon
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.lang.chop
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toast
import exh.util.dropBlank
import exh.util.trimOrNull
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.model.CustomMangaInfoLookup
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.track.model.Track
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.isLocal

@Composable
fun EditMangaDialog(
    manga: Manga,
    // KMK -->
    coverRatio: MutableFloatState,
    // KMK <--
    onDismissRequest: () -> Unit,
    onPositiveClick: (
        title: String?,
        author: String?,
        artist: String?,
        thumbnailUrl: String?,
        description: String?,
        tags: List<String>?,
        status: Long?,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    val dismissThresholdPx = with(density) { 110.dp.toPx() }
    val offsetY = remember { Animatable(0f) }

    val getTracks = remember { globalAppGraph.getTracks }
    val trackerManager = remember { globalAppGraph.trackerManager }
    val usePanoramaCover = remember {
        globalAppGraph.uiPreferences.usePanoramaCoverAlways().get() && coverRatio.floatValue <= RatioSwitchToPanorama
    }

    val isLocal = remember(manga.id) { manga.isLocal() }
    val originalTags = remember(manga.id, manga.ogGenre) {
        if (isLocal) emptyList() else manga.ogGenre.orEmpty().dropBlank()
    }

    var title by remember(manga.id) {
        mutableStateOf(
            if (isLocal) {
                manga.title.takeIf { it != manga.url }.orEmpty()
            } else {
                manga.title.takeIf { it != manga.ogTitle }.orEmpty()
            },
        )
    }
    var author by remember(manga.id) {
        mutableStateOf(
            if (isLocal) manga.author.orEmpty() else manga.author.takeIf { it != manga.ogAuthor }.orEmpty(),
        )
    }
    var artist by remember(manga.id) {
        mutableStateOf(
            if (isLocal) manga.artist.orEmpty() else manga.artist.takeIf { it != manga.ogArtist }.orEmpty(),
        )
    }
    val customThumbnailUrl = remember(manga.id) {
        CustomMangaInfoLookup.resolve?.invoke(manga.id)?.thumbnailUrl?.trimOrNull()
    }
    var thumbnailUrl by remember(manga.id) {
        mutableStateOf(
            if (isLocal) {
                manga.thumbnailUrl.orEmpty()
            } else {
                customThumbnailUrl
                    ?: manga.thumbnailUrl.takeIf { it != manga.ogThumbnailUrl }.orEmpty()
            },
        )
    }
    var description by remember(manga.id) {
        mutableStateOf(
            if (isLocal) {
                manga.description.orEmpty()
            } else {
                manga.description.takeIf { it != manga.ogDescription }.orEmpty()
            },
        )
    }
    var statusIndex by remember(manga.id) {
        mutableIntStateOf(
            if (manga.status != manga.ogStatus) {
                statusIndexFromSManga(manga.status.toInt())
            } else {
                0
            },
        )
    }
    var tags by remember(manga.id) { mutableStateOf(manga.genre.orEmpty().dropBlank()) }
    var tagInput by remember { mutableStateOf("") }

    var menuExpanded by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(emptyList<Pair<Track, Tracker>>()) }
    var showTrackerSelectionDialog by remember { mutableStateOf(false) }

    val statusLabels = remember {
        listOf(
            MR.strings.label_default,
            MR.strings.ongoing,
            MR.strings.completed,
            MR.strings.licensed,
            MR.strings.publishing_finished,
            MR.strings.cancelled,
            MR.strings.on_hiatus,
        )
    }

    val titlePlaceholder = remember(manga.id) {
        context.stringResource(SYMR.strings.title_hint, if (isLocal) manga.url else manga.ogTitle)
    }
    val authorPlaceholder = remember(manga.id) {
        context.stringResource(SYMR.strings.author_hint, manga.ogAuthor ?: "")
    }
    val artistPlaceholder = remember(manga.id) {
        context.stringResource(SYMR.strings.artist_hint, manga.ogArtist ?: "")
    }
    val descriptionPlaceholder = remember(manga.id) {
        context.stringResource(
            SYMR.strings.description_hint,
            manga.ogDescription?.takeIf { it.isNotBlank() }?.replace("\n", " ")?.chop(20) ?: "",
        )
    }
    val thumbnailPlaceholder = remember(manga.id) {
        val hints = listOfNotNull(
            manga.ogThumbnailUrl?.let {
                it.chop(40) + if (it.length > 46) "." + it.substringAfterLast(".").chop(6) else ""
            },
            "file:///storage/emulated/0/Pictures/Inkumi/Cover.jpg",
        )
        context.stringResource(SYMR.strings.thumbnail_url_hint, hints.joinToString("\nor\n"))
    }

    val tagsDiffer = remember(tags, originalTags) {
        tags.map { it.lowercase() } != originalTags.map { it.lowercase() }
    }
    val customizedCount = remember(title, author, artist, thumbnailUrl, description, statusIndex, tagsDiffer) {
        listOf(
            title.isNotBlank(),
            author.isNotBlank(),
            artist.isNotBlank(),
            thumbnailUrl.isNotBlank(),
            description.isNotBlank(),
            statusIndex != 0,
            tagsDiffer,
        ).count { it }
    }

    fun appendTagsFromInput() {
        val newEntries = tagInput.split(",")
            .mapNotNull { it.trimOrNull() }
        if (newEntries.isEmpty()) {
            tagInput = ""
            return
        }
        val existingLower = tags.mapTo(mutableSetOf()) { it.lowercase() }
        val toAdd = mutableListOf<String>()
        for (entry in newEntries) {
            if (existingLower.add(entry.lowercase())) {
                toAdd.add(entry)
            }
        }
        if (toAdd.isNotEmpty()) {
            tags = tags + toAdd
        }
        tagInput = ""
    }

    fun resetTagsToOriginal() {
        tags = if (manga.genre.isNullOrEmpty() || isLocal) {
            emptyList()
        } else {
            manga.ogGenre.orEmpty().dropBlank()
        }
    }

    fun resetAllInfo() {
        title = ""
        author = ""
        artist = ""
        thumbnailUrl = ""
        description = ""
        statusIndex = 0
        resetTagsToOriginal()
    }

    suspend fun applyTrackerMetadata(track: Track, tracker: Tracker) {
        try {
            val metadata = tracker.getMangaMetadata(track)
            metadata.title?.takeIf { it.isNotBlank() }?.let { title = it }
            metadata.authors?.takeIf { it.isNotBlank() }?.let { author = it }
            metadata.artists?.takeIf { it.isNotBlank() }?.let { artist = it }
            metadata.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { thumbnailUrl = it }
            metadata.description?.takeIf { it.isNotBlank() }?.let { description = it }
            metadata.tags?.takeIf { it.isNotEmpty() }?.let { incomingTags ->
                runCatching {
                    globalAppGraph.achievementManager.tryUnlockDirect("fill_metadata_tags")
                }
                val existingLower = tags.mapTo(mutableSetOf()) { it.lowercase() }
                val merged = tags.toMutableList()
                for (tag in incomingTags) {
                    val trimmed = tag.trimOrNull() ?: continue
                    if (existingLower.add(trimmed.lowercase())) {
                        merged.add(trimmed)
                    }
                }
                tags = merged
            }
            metadata.status?.let { status ->
                val idx = statusIndexFromSManga(status.toInt())
                if (idx != 0) statusIndex = idx
            }
            if (!metadata.title.isNullOrBlank() || !metadata.description.isNullOrBlank()) {
                runCatching {
                    globalAppGraph.achievementManager.tryUnlockDirect("fill_metadata")
                }
            }
        } catch (e: Throwable) {
            tracker.logcat(LogPriority.ERROR, e)
            context.toast(context.stringResource(MR.strings.track_error, tracker.name, e.message ?: ""))
        }
    }

    fun onAutofillClick() {
        scope.launch {
            val loadedTracks = getTracks.await(manga.id).mapNotNull { track ->
                track to (trackerManager.get(track.trackerId) ?: return@mapNotNull null)
            }
            tracks = loadedTracks
            if (loadedTracks.isEmpty()) {
                context.toast(context.stringResource(SYMR.strings.entry_not_tracked))
                return@launch
            }
            if (loadedTracks.size > 1) {
                showTrackerSelectionDialog = true
                return@launch
            }
            val (track, tracker) = loadedTracks.first()
            applyTrackerMetadata(track, tracker)
        }
    }

    val dragState = rememberDraggableState { delta ->
        scope.launch {
            offsetY.snapTo((offsetY.value + delta).coerceAtLeast(0f))
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 18.dp, vertical = 20.dp)
                    .fillMaxHeight(0.78f)
                    .heightIn(max = 620.dp)
                    .graphicsLayer { translationY = offsetY.value },
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 3.dp,
                shadowElevation = 12.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Drag handle with swipe-down-to-dismiss + tap fallback
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismissRequest,
                            )
                            .draggable(
                                state = dragState,
                                orientation = Orientation.Vertical,
                                onDragStopped = { velocity ->
                                    if (offsetY.value >= dismissThresholdPx || velocity >= 900f) {
                                        scope.launch {
                                            offsetY.animateTo(
                                                targetValue = screenHeightPx,
                                                animationSpec = tween(durationMillis = 180),
                                            )
                                            onDismissRequest()
                                        }
                                    } else {
                                        scope.launch {
                                            offsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMedium,
                                                ),
                                            )
                                        }
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.size(width = 34.dp, height = 3.5.dp),
                            shape = RoundedCornerShape(percent = 50),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                        ) {}
                    }

                    // Compact Hero Header (pinned)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 12.dp, top = 2.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val previewModel: Any = thumbnailUrl.trim().takeIf { it.isNotBlank() } ?: manga
                        val coverModifier = if (usePanoramaCover) {
                            Modifier
                                .size(width = 64.dp, height = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        } else {
                            Modifier
                                .size(width = 34.dp, height = 46.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        }
                        AsyncImage(
                            model = previewModel,
                            contentDescription = stringResource(MR.strings.manga_cover),
                            contentScale = ContentScale.Crop,
                            modifier = coverModifier,
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(
                                text = stringResource(SYMR.strings.action_edit_info),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (customizedCount == 0) {
                                    stringResource(KMR.strings.edit_manga_original_metadata)
                                } else {
                                    stringResource(KMR.strings.edit_manga_customized_count, customizedCount)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (customizedCount == 0) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                            FilledTonalButton(
                                onClick = ::onAutofillClick,
                                shape = RoundedCornerShape(percent = 50),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(KMR.strings.edit_manga_autofill),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = stringResource(MR.strings.action_menu_overflow_description),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(SYMR.strings.reset_tags)) },
                                        leadingIcon = { Icon(Icons.Outlined.RestartAlt, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            resetTagsToOriginal()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(SYMR.strings.reset_info)) },
                                        leadingIcon = { Icon(Icons.Outlined.RestartAlt, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            resetAllInfo()
                                        },
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Scrollable Form Body
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        CompactTonalTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = stringResource(MR.strings.title),
                            placeholder = titlePlaceholder,
                            singleLine = true,
                            onRevert = if (title.isNotEmpty()) ({ title = "" }) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CompactTonalTextField(
                                value = author,
                                onValueChange = { author = it },
                                label = stringResource(MR.strings.author),
                                placeholder = authorPlaceholder,
                                singleLine = true,
                                onRevert = if (author.isNotEmpty()) ({ author = "" }) else null,
                                modifier = Modifier.weight(1f),
                            )
                            CompactTonalTextField(
                                value = artist,
                                onValueChange = { artist = it },
                                label = stringResource(MR.strings.artist),
                                placeholder = artistPlaceholder,
                                singleLine = true,
                                onRevert = if (artist.isNotEmpty()) ({ artist = "" }) else null,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(MR.strings.status),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 18.dp),
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(statusLabels) { index, labelRes ->
                                    val selected = statusIndex == index
                                    Surface(
                                        onClick = { statusIndex = index },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        contentColor = if (selected) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Transparent
                                            },
                                        ),
                                        modifier = Modifier.height(28.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                            Text(
                                                text = stringResource(labelRes),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        CompactTonalTextField(
                            value = description,
                            onValueChange = { description = it },
                            label = stringResource(KMR.strings.edit_manga_description),
                            placeholder = descriptionPlaceholder,
                            singleLine = false,
                            minLines = 2,
                            maxLines = 4,
                            onResetInCaption = if (description.isNotEmpty()) ({ description = "" }) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                        )

                        // Inline Tags Section (no nested card container)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CompactTonalTextField(
                                value = tagInput,
                                onValueChange = { tagInput = it },
                                label = stringResource(KMR.strings.edit_manga_tags_count, tags.size),
                                placeholder = stringResource(SYMR.strings.multi_tags_comma_separated),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { appendTagsFromInput() }),
                                onResetInCaption = if (tagsDiffer) (::resetTagsToOriginal) else null,
                                trailingContent = {
                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                        FilledTonalButton(
                                            onClick = ::appendTagsFromInput,
                                            enabled = tagInput.isNotBlank(),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = stringResource(MR.strings.action_add),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (tags.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    tags.forEach { tag ->
                                        Surface(
                                            onClick = { tags = tags - tag },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.height(26.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 9.dp, end = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = stringResource(MR.strings.action_delete),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            CompactTonalTextField(
                                value = thumbnailUrl,
                                onValueChange = { thumbnailUrl = it },
                                label = stringResource(SYMR.strings.thumbnail_url),
                                placeholder = thumbnailPlaceholder,
                                singleLine = true,
                                onResetInCaption = if (thumbnailUrl.isNotEmpty()) ({ thumbnailUrl = "" }) else null,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            val currentCoverUrl = thumbnailUrl.trimOrNull()
                                ?: customThumbnailUrl
                                ?: manga.thumbnailUrl?.trimOrNull()
                            val originalCoverUrl = manga.ogThumbnailUrl?.trimOrNull()
                            val copyCurrentLabel = stringResource(KMR.strings.edit_manga_copy_current_cover_url)
                            val copyOriginalLabel = stringResource(KMR.strings.edit_manga_copy_original_cover_url)

                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            val url = currentCoverUrl ?: return@FilledTonalButton
                                            context.copyToClipboard(copyCurrentLabel, url)
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                context.toast(KMR.strings.edit_manga_copied_current_cover_url)
                                            }
                                        },
                                        enabled = !currentCoverUrl.isNullOrBlank(),
                                        shape = RoundedCornerShape(percent = 50),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = copyCurrentLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            val url = originalCoverUrl ?: return@FilledTonalButton
                                            context.copyToClipboard(copyOriginalLabel, url)
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                context.toast(KMR.strings.edit_manga_copied_original_cover_url)
                                            }
                                        },
                                        enabled = !originalCoverUrl.isNullOrBlank(),
                                        shape = RoundedCornerShape(percent = 50),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = copyOriginalLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Sticky Bottom Footer
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(
                                onClick = onDismissRequest,
                                shape = RoundedCornerShape(percent = 50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(MR.strings.action_cancel),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            Button(
                                onClick = {
                                    onPositiveClick(
                                        title.ifBlank { null },
                                        author.ifBlank { null },
                                        artist.ifBlank { null },
                                        thumbnailUrl.ifBlank { null },
                                        description.ifBlank { null },
                                        tags.mapNotNull { it.trimOrNull() },
                                        statusSMangaFromIndex(statusIndex),
                                    )
                                    onDismissRequest()
                                },
                                shape = RoundedCornerShape(percent = 50),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp),
                            ) {
                                Text(
                                    text = stringResource(MR.strings.action_save),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTrackerSelectionDialog) {
        TrackerSelectDialog(
            tracks = tracks,
            onDismissRequest = { showTrackerSelectionDialog = false },
            onTrackerSelect = { tracker, track ->
                scope.launch {
                    applyTrackerMetadata(track, tracker)
                }
            },
        )
    }
}

@Composable
private fun CompactTonalTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    onRevert: (() -> Unit)? = null,
    onResetInCaption: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(11.dp)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (focused) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onResetInCaption != null) {
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    TextButton(
                        onClick = onResetInCaption,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(20.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = stringResource(MR.strings.action_reset),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                width = 1.dp,
                color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (singleLine) Modifier.height(36.dp) else Modifier),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (singleLine) Modifier.fillMaxHeight() else Modifier)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { innerTextField ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 10.dp,
                                end = when {
                                    trailingContent != null -> 5.dp
                                    onRevert != null -> 6.dp
                                    else -> 10.dp
                                },
                                top = if (singleLine) 0.dp else 8.dp,
                                bottom = if (singleLine) 0.dp else 8.dp,
                            ),
                        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (value.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = if (singleLine) 1 else 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                        if (onRevert != null) {
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                IconButton(
                                    onClick = onRevert,
                                    modifier = Modifier.size(24.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.RestartAlt,
                                        contentDescription = stringResource(KMR.strings.edit_manga_revert_field),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        if (trailingContent != null) {
                            trailingContent()
                        }
                    }
                },
            )
        }
    }
}

private fun statusIndexFromSManga(status: Int): Int = when (status) {
    SManga.UNKNOWN -> 0
    SManga.ONGOING -> 1
    SManga.COMPLETED -> 2
    SManga.LICENSED -> 3
    SManga.PUBLISHING_FINISHED, 61 -> 4
    SManga.CANCELLED, 62 -> 5
    SManga.ON_HIATUS, 63 -> 6
    else -> 0
}

private fun statusSMangaFromIndex(index: Int): Long? = when (index) {
    1 -> SManga.ONGOING
    2 -> SManga.COMPLETED
    3 -> SManga.LICENSED
    4 -> SManga.PUBLISHING_FINISHED
    5 -> SManga.CANCELLED
    6 -> SManga.ON_HIATUS
    else -> null
}?.toLong()

@Composable
private fun TrackerSelectDialog(
    tracks: List<Pair<Track, Tracker>>,
    onDismissRequest: () -> Unit,
    onTrackerSelect: (
        tracker: Tracker,
        track: Track,
    ) -> Unit,
) {
    AlertDialog(
        modifier = Modifier.fillMaxWidth(),
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
        title = {
            Text(stringResource(SYMR.strings.select_tracker))
        },
        text = {
            FlowRow(
                modifier = Modifier
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                tracks.forEach { (track, tracker) ->
                    TrackLogoIcon(
                        tracker,
                        onClick = {
                            onTrackerSelect(tracker, track)
                            onDismissRequest()
                        },
                    )
                }
            }
        },
    )
}
