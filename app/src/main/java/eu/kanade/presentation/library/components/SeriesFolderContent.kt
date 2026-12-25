package eu.kanade.presentation.library.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import eu.kanade.tachiyomi.ui.library.LibraryDisplayEntry
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.EmptyScreenAction
import kotlin.time.Duration.Companion.seconds

// KMK -->
/** Displays the titles belonging to an opened custom series folder using the active library layout. */
@Composable
fun SeriesFolderContent(
    entries: List<LibraryDisplayEntry>,
    displayMode: LibraryDisplayMode,
    columns: Int,
    contentPadding: PaddingValues,
    selection: Set<Long>,
    onClickManga: (LibraryManga) -> Unit,
    onLongClickManga: (LibraryManga) -> Unit,
    onContinueReadingClicked: ((LibraryManga) -> Unit)?,
    onRefresh: () -> Boolean,
    onAddTitles: () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }

    val topStartEndPadding = PaddingValues(
        top = contentPadding.calculateTopPadding(),
        start = contentPadding.calculateStartPadding(layoutDirection),
        end = contentPadding.calculateEndPadding(layoutDirection),
    )
    val innerPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(topStartEndPadding),
    ) {
        if (entries.isEmpty()) {
            EmptyScreen(
                stringRes = KMR.strings.series_empty,
                modifier = Modifier.padding(innerPadding),
                actions = persistentListOf(
                    EmptyScreenAction(
                        stringRes = KMR.strings.action_add_titles_to_series,
                        icon = Icons.Outlined.PlaylistAdd,
                        onClick = onAddTitles,
                    ),
                ),
            )
        } else {
            PullRefresh(
                refreshing = isRefreshing,
                enabled = selection.isEmpty(),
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
                when (displayMode) {
                    LibraryDisplayMode.List -> {
                        LibraryList(
                            items = entries,
                            contentPadding = innerPadding,
                            selection = selection,
                            onClick = onClickManga,
                            onLongClick = onLongClickManga,
                            onClickFolder = {},
                            onLongClickFolder = {},
                            onClickContinueReading = onContinueReadingClicked,
                            searchQuery = null,
                            onGlobalSearchClicked = {},
                        )
                    }

                    LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> {
                        LibraryCompactGrid(
                            items = entries,
                            showTitle = displayMode is LibraryDisplayMode.CompactGrid,
                            columns = columns,
                            contentPadding = innerPadding,
                            selection = selection,
                            onClick = onClickManga,
                            onLongClick = onLongClickManga,
                            onClickFolder = {},
                            onLongClickFolder = {},
                            onClickContinueReading = onContinueReadingClicked,
                            searchQuery = null,
                            onGlobalSearchClicked = {},
                        )
                    }

                    LibraryDisplayMode.ComfortableGrid -> {
                        LibraryComfortableGrid(
                            items = entries,
                            columns = columns,
                            contentPadding = innerPadding,
                            selection = selection,
                            onClick = onClickManga,
                            onLongClick = onLongClickManga,
                            onClickFolder = {},
                            onLongClickFolder = {},
                            onClickContinueReading = onContinueReadingClicked,
                            searchQuery = null,
                            onGlobalSearchClicked = {},
                        )
                    }

                    LibraryDisplayMode.ComfortableGridPanorama -> {
                        LibraryComfortableGrid(
                            items = entries,
                            columns = columns,
                            contentPadding = innerPadding,
                            selection = selection,
                            onClick = onClickManga,
                            onLongClick = onLongClickManga,
                            onClickFolder = {},
                            onLongClickFolder = {},
                            onClickContinueReading = onContinueReadingClicked,
                            searchQuery = null,
                            onGlobalSearchClicked = {},
                            usePanoramaCover = true,
                        )
                    }
                }
            }
        }
    }
}
// KMK <--
