package eu.kanade.presentation.more.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import kotlinx.coroutines.delay
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import kotlin.time.Duration.Companion.seconds

/**
 * Preference Screen composable which contains a list of [Preference] items
 * @param items [Preference] items which should be displayed on the preference screen. An item can be a single [PreferenceItem] or a group ([Preference.PreferenceGroup])
 * @param modifier [Modifier] to be applied to the preferenceScreen layout
 */
@Composable
fun PreferenceScreen(
    items: List<Preference>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val state = rememberLazyListState()
    val highlightKey = SearchableSettings.highlightKey
    // KMK --> Drop rows that fail their gates, plus groups left empty by that. Without this a
    // fully-gated group still renders its header and trailing spacer, leaving a blank band;
    // it also keeps the screen in step with the search index, which filters via getIndex().
    val visibleItems = items.filterVisible()
    // KMK <--
    if (highlightKey != null) {
        LaunchedEffect(Unit) {
            val i = visibleItems.findHighlightedIndex(highlightKey)
            if (i >= 0) {
                delay(0.5.seconds)
                state.animateScrollToItem(i)
            }
            SearchableSettings.highlightKey = null
        }
    }

    ScrollbarLazyColumn(
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
    ) {
        visibleItems.fastForEachIndexed { i, preference ->
            when (preference) {
                // Create Preference Group
                is Preference.PreferenceGroup -> {
                    val positions = preference.preferenceItems.computeGroupPositions()
                    item {
                        // KMK --> isVisible covers enabled + dependsOn.
                        // Must run inside item{}: this scope is not @Composable so the
                        // composable visibility check runs on each item below.
                        if (!preference.isVisible()) return@item
                        // KMK <--
                        PreferenceGroupHeader(title = preference.title)
                    }
                    itemsIndexed(preference.preferenceItems) { itemIndex, item ->
                        val (position, addGapAfter) = positions[itemIndex]
                        CompositionLocalProvider(LocalPreferenceItemPosition provides position) {
                            Box(
                                modifier = if (addGapAfter) Modifier.padding(bottom = 3.dp) else Modifier,
                            ) {
                                PreferenceItem(
                                    item = item,
                                    highlightKey = highlightKey,
                                )
                            }
                        }
                    }
                    item {
                        if (!preference.isVisible()) return@item
                        if (i < visibleItems.lastIndex) {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                // Create Preference Item
                is Preference.PreferenceItem<*, *> -> item {
                    val isCard = preference !is Preference.PreferenceItem.InfoPreference
                    val isNextStandaloneCard = i < visibleItems.lastIndex &&
                        visibleItems[i + 1] is Preference.PreferenceItem<*, *> &&
                        visibleItems[i + 1] !is Preference.PreferenceItem.InfoPreference
                    CompositionLocalProvider(LocalPreferenceItemPosition provides PreferenceItemPosition.Standalone) {
                        Box(
                            modifier = if (isCard && isNextStandaloneCard) Modifier.padding(bottom = 3.dp) else Modifier,
                        ) {
                            PreferenceItem(
                                item = preference,
                                highlightKey = highlightKey,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun List<Preference.PreferenceItem<*, *>>.computeGroupPositions(): List<Pair<PreferenceItemPosition, Boolean>> {
    return indices.map { idx ->
        val item = this[idx]
        if (item is Preference.PreferenceItem.InfoPreference) {
            PreferenceItemPosition.Standalone to false
        } else {
            val isPrevCard = idx > 0 && this[idx - 1] !is Preference.PreferenceItem.InfoPreference
            val isNextCard = idx < lastIndex && this[idx + 1] !is Preference.PreferenceItem.InfoPreference
            val position = when {
                !isPrevCard && !isNextCard -> PreferenceItemPosition.Single
                !isPrevCard && isNextCard -> PreferenceItemPosition.First
                isPrevCard && isNextCard -> PreferenceItemPosition.Middle
                else -> PreferenceItemPosition.Last
            }
            position to isNextCard
        }
    }
}

private fun List<Preference>.findHighlightedIndex(highlightKey: String): Int {
    return flatMap {
        if (it is Preference.PreferenceGroup) {
            buildList<String?> {
                add(null) // Header
                addAll(it.preferenceItems.map { groupItem -> groupItem.title })
                add(null) // Spacer
            }
        } else {
            listOf(it.title)
        }
    }.indexOfFirst { it == highlightKey }
}
