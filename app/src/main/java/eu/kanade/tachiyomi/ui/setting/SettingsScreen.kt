package eu.kanade.tachiyomi.ui.setting

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GetApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.LocalPreferenceItemPosition
import eu.kanade.presentation.more.settings.PreferenceItemPosition
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import eu.kanade.presentation.more.settings.screen.SettingsAchievementsRoute
import eu.kanade.presentation.more.settings.screen.SettingsAdvancedRoute
import eu.kanade.presentation.more.settings.screen.SettingsAppearanceRoute
import eu.kanade.presentation.more.settings.screen.SettingsBookReadingRoute
import eu.kanade.presentation.more.settings.screen.SettingsBrowseRoute
import eu.kanade.presentation.more.settings.screen.SettingsConnectionRoute
import eu.kanade.presentation.more.settings.screen.SettingsDataRoute
import eu.kanade.presentation.more.settings.screen.SettingsDownloadRoute
import eu.kanade.presentation.more.settings.screen.SettingsEhRoute
import eu.kanade.presentation.more.settings.screen.SettingsLibraryRoute
import eu.kanade.presentation.more.settings.screen.SettingsMangadexRoute
import eu.kanade.presentation.more.settings.screen.SettingsNavigationRoute
import eu.kanade.presentation.more.settings.screen.SettingsReaderRoute
import eu.kanade.presentation.more.settings.screen.SettingsSecurityRoute
import eu.kanade.presentation.more.settings.screen.SettingsTrackingRoute
import eu.kanade.presentation.more.settings.screen.about.getVersionName
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import exh.assets.EhAssets
import exh.assets.ehassets.EhLogo
import exh.assets.ehassets.MangadexLogo
import mihon.core.navigation.AboutRoute
import mihon.core.navigation.SettingsRoute
import mihon.core.navigation.SettingsSearchRoute
import mihon.core.navigation.domain.SettingsDestination
import mihon.core.navigation.util.LocalBackStack
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.rememberDefaultTopBarScrollBehavior
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

// KMK --> Replaces the Voyager-era nested Navigator wrapper: with Navigation 3 the settings
// screens live on the main back stack, and the TwoPaneSettingsScene renders this screen as
// the list pane next to whichever settings route is on top on tablets.
fun NavBackStack<NavKey>.addSettingsRoute(settingsRoute: SettingsRoute, isTabletUi: Boolean) {
    val route = when (settingsRoute.settingsDestination) {
        SettingsDestination.About -> AboutRoute
        SettingsDestination.DataAndStorage -> SettingsDataRoute
        SettingsDestination.Tracking -> SettingsTrackingRoute
        null if isTabletUi -> SettingsAppearanceRoute
        null -> null
    }

    if (route != null) {
        if (isTabletUi) {
            add(SettingsRoute())
        }
        add(route)
    } else {
        add(SettingsRoute())
    }
}

// KMK <-- A settings row that is a whole sub-hub keeps its own back-press handling, so route
// navigation between them goes through the same throttle the old nested navigator had.
private fun NavBackStack<NavKey>.navigate(route: NavKey, twoPane: Boolean) {
    if (!twoPane) {
        if (any { it == route }) return
        add(route)
        return
    }

    // KMK --> Two-pane: the row always becomes the detail pane, so everything above the hub is
    // dropped first. Replacing only the top entry left the previous category - and whatever
    // sub-screen was open above it - stranded in the stack; the duplicate guard then saw the route
    // it was returning to and returned without navigating, which is why a section could not be
    // reopened after visiting a sub-menu without leaving settings entirely (issue #74). Popping to
    // the hub also resets a section's own sub-navigation when another section is chosen, which is
    // what tapping a different row means.
    val hubIndex = indexOfLast { it is SettingsRoute }
    if (hubIndex >= 0 && size > hubIndex + 1) {
        subList(hubIndex + 1, size).clear()
    }
    if (lastOrNull() != route) {
        add(route)
    }
    // KMK <--
}

@Composable
fun SettingsScreen() {
    val backStack = LocalBackStack.current
    val isTabletUi = isTabletUi()

    val containerColor = if (isTabletUi) getPalerSurface() else MaterialTheme.colorScheme.surface
    val topBarState = rememberTopAppBarState()

    Scaffold(
        topBarScrollBehavior = rememberDefaultTopBarScrollBehavior(topBarState),
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.label_settings),
                navigateUp = {
                    // KMK --> On tablet the hub is the two-pane list pane, and its arrow means
                    // "leave settings": pop the hub entry together with everything above it.
                    // Detail screens can navigate deeper (Connections -> Discord RPC), so the
                    // detail need not sit directly above the hub. The old unconditional
                    // double-pop assumed it did, and opening a sub-menu left the previous detail
                    // stranded on top with no list entry beside it, collapsing the two-pane
                    // scene to the phone layout.
                    // KMK <--
                    if (isTabletUi) {
                        val hubIndex = backStack.indexOfLast { it is SettingsRoute }
                        if (hubIndex >= 0) {
                            backStack.subList(hubIndex, backStack.size).clear()
                        } else {
                            backStack.removeLastOrNull()
                        }
                    } else {
                        backStack.removeLastOrNull()
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        containerColor = containerColor,
        content = { contentPadding ->
            val state = rememberLazyListState()
            val layoutDirection = LocalLayoutDirection.current
            // SY -->
            val visibleSections = sections.mapNotNull { section ->
                val enabledItems = section.items.filter {
                    it.route !is SearchableSettings || (it.route as SearchableSettings).isEnabled()
                }
                if (enabledItems.isEmpty()) null else section.copy(items = enabledItems)
            }
            // SY <--
            val selectedRoute = if (isTabletUi) backStack.lastOrNull() else null
            val selectedScrollIndex = remember(selectedRoute, visibleSections) {
                if (selectedRoute == null) {
                    null
                } else {
                    var slot = 1 // Slot 0 is the search bar
                    var found: Int? = null
                    for (section in visibleSections) {
                        slot += 1 // Section header
                        val itemOffset = section.items.indexOfFirst { it.route == selectedRoute }
                        if (itemOffset >= 0) {
                            found = slot + itemOffset
                            break
                        }
                        slot += section.items.size
                    }
                    found
                }
            }
            if (selectedScrollIndex != null) {
                LaunchedEffect(Unit) {
                    state.animateScrollToItem(selectedScrollIndex)
                    if (selectedScrollIndex > 2) {
                        // Lift scroll
                        topBarState.contentOffset = topBarState.heightOffsetLimit
                    }
                }
            }

            LazyColumn(
                state = state,
                contentPadding = PaddingValues(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                    end = contentPadding.calculateEndPadding(layoutDirection),
                    bottom = contentPadding.calculateBottomPadding() + 24.dp,
                ),
            ) {
                // KMK --> Search is the fastest way into a deep settings tree; keeping it only in
                // the app bar made it look like a generic action. A full-width row above the
                // sections is the shape every settings app uses, and it opens the same screen.
                item(key = "settings-search") {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = { backStack.navigate(SettingsSearchRoute, isTabletUi) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(MR.strings.action_search_settings),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
                // KMK <--
                visibleSections.forEachIndexed { sectionIndex, section ->
                    item(key = "section-header-${section.titleRes.resourceId}") {
                        PreferenceGroupHeader(title = stringResource(section.titleRes))
                    }
                    itemsIndexed(
                        items = section.items,
                        key = { _, item -> item.route.hashCode() },
                    ) { index, item ->
                        val selected = selectedRoute == item.route
                        val position = when {
                            section.items.size == 1 -> PreferenceItemPosition.Single
                            index == 0 -> PreferenceItemPosition.First
                            index == section.items.lastIndex -> PreferenceItemPosition.Last
                            else -> PreferenceItemPosition.Middle
                        }
                        val (baseIconBg, baseIconFg) = section.tone.colors()
                        val cardContainer = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        val titleColor = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val subtitleColor = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val iconContainer = if (selected && section.tone == SectionTone.Secondary) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            baseIconBg
                        }
                        val iconContent = if (selected && section.tone == SectionTone.Secondary) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            baseIconFg
                        }
                        val chevronTint = if (selected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        CompositionLocalProvider(LocalPreferenceItemPosition provides position) {
                            Box(
                                modifier = if (index < section.items.lastIndex) {
                                    Modifier.padding(bottom = 3.dp)
                                } else {
                                    Modifier
                                },
                            ) {
                                TextPreferenceWidget(
                                    title = stringResource(item.titleRes),
                                    subtitle = item.formatSubtitle(),
                                    icon = item.icon,
                                    containerColor = cardContainer,
                                    contentColor = titleColor,
                                    subtitleColor = subtitleColor,
                                    iconContainerColor = iconContainer,
                                    iconContentColor = iconContent,
                                    widget = {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = chevronTint,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    onPreferenceClick = { backStack.navigate(item.route, isTabletUi) },
                                )
                            }
                        }
                    }
                    if (sectionIndex < visibleSections.lastIndex) {
                        item(key = "section-spacer-${section.titleRes.resourceId}") {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        },
    )
}

// KMK --> Upstream keeps this private inside their SettingsScreen; ours is shared with the
// settings-search path so both panes agree on the list color.
@Composable
internal fun getPalerSurface(): Color {
    val surface = MaterialTheme.colorScheme.surface
    val dark = isSystemInDarkTheme()
    return remember(surface, dark) {
        val arr = FloatArray(3)
        ColorUtils.colorToHSL(surface.toArgb(), arr)
        arr[2] = if (dark) {
            arr[2] - 0.05f
        } else {
            arr[2] + 0.02f
        }.coerceIn(0f, 1f)
        Color.hsl(arr[0], arr[1], arr[2])
    }
}
// KMK <--

private enum class SectionTone {
    Primary,
    Secondary,
    Tertiary,
}

@Composable
private fun SectionTone.colors(): Pair<Color, Color> = when (this) {
    SectionTone.Primary ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    SectionTone.Secondary ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    SectionTone.Tertiary ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
}

private data class SettingsSection(
    val titleRes: StringResource,
    val tone: SectionTone,
    val items: List<Item>,
)

private data class Item(
    val titleRes: StringResource,
    val subtitleRes: StringResource,
    val formatSubtitle: @Composable () -> String = { stringResource(subtitleRes) },
    val icon: ImageVector,
    val route: NavKey,
)

private val sections = listOf(
    SettingsSection(
        titleRes = KMR.strings.settings_section_look_and_feel,
        tone = SectionTone.Primary,
        items = listOf(
            Item(
                titleRes = MR.strings.pref_category_appearance,
                subtitleRes = MR.strings.pref_appearance_summary,
                icon = Icons.Outlined.Palette,
                route = SettingsAppearanceRoute,
            ),
            Item(
                titleRes = KMR.strings.pref_navigation_customization,
                subtitleRes = KMR.strings.pref_navigation_customization_summary,
                icon = Icons.Outlined.ViewCarousel,
                route = SettingsNavigationRoute,
            ),
            Item(
                titleRes = KMR.strings.label_achievements,
                subtitleRes = KMR.strings.achievements_unlocked_count,
                formatSubtitle = {
                    val prefs = mihon.app.di.globalAppGraph.achievementPreferences
                    val unlockedIds by prefs.unlockedAchievements().collectAsState()
                    val unlocked = remember(unlockedIds) {
                        if (unlockedIds.isBlank()) {
                            0
                        } else {
                            unlockedIds.split(",")
                                .map { it.trim() }
                                .filter { it.isNotBlank() }
                                .toSet()
                                .count {
                                    tachiyomi.domain.achievement.model.Achievements.forId(it)?.countsTowardsProgress == true
                                }
                        }
                    }
                    val total = tachiyomi.domain.achievement.model.Achievements.countable.size
                    stringResource(KMR.strings.achievements_unlocked_count, unlocked, total)
                },
                icon = Icons.Outlined.EmojiEvents,
                route = SettingsAchievementsRoute,
            ),
        ),
    ),
    SettingsSection(
        titleRes = KMR.strings.settings_section_reading,
        tone = SectionTone.Primary,
        items = listOf(
            Item(
                titleRes = MR.strings.pref_category_reader,
                subtitleRes = MR.strings.pref_reader_summary,
                icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                route = SettingsReaderRoute,
            ),
            Item(
                titleRes = KMR.strings.pref_category_book_reading,
                subtitleRes = KMR.strings.pref_book_reading_summary,
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                route = SettingsBookReadingRoute,
            ),
        ),
    ),
    SettingsSection(
        titleRes = KMR.strings.settings_section_library_discovery,
        tone = SectionTone.Secondary,
        items = listOf(
            Item(
                titleRes = MR.strings.pref_category_library,
                subtitleRes = MR.strings.pref_library_summary,
                icon = Icons.Outlined.CollectionsBookmark,
                route = SettingsLibraryRoute,
            ),
            Item(
                titleRes = MR.strings.pref_category_downloads,
                subtitleRes = MR.strings.pref_downloads_summary,
                icon = Icons.Outlined.GetApp,
                route = SettingsDownloadRoute,
            ),
            Item(
                titleRes = MR.strings.browse,
                subtitleRes = MR.strings.pref_browse_summary,
                icon = Icons.Outlined.Explore,
                route = SettingsBrowseRoute,
            ),
        ),
    ),
    SettingsSection(
        titleRes = KMR.strings.settings_section_sync_integrations,
        tone = SectionTone.Tertiary,
        items = listOf(
            Item(
                titleRes = MR.strings.pref_category_tracking,
                subtitleRes = MR.strings.pref_tracking_summary,
                icon = Icons.Outlined.Sync,
                route = SettingsTrackingRoute,
            ),
            Item(
                titleRes = KMR.strings.pref_category_connections,
                subtitleRes = KMR.strings.pref_connections_summary,
                icon = Icons.Outlined.Link,
                route = SettingsConnectionRoute,
            ),
            // SY -->
            Item(
                titleRes = SYMR.strings.pref_category_eh,
                subtitleRes = SYMR.strings.pref_ehentai_summary,
                icon = EhAssets.EhLogo,
                route = SettingsEhRoute,
            ),
            Item(
                titleRes = SYMR.strings.pref_category_mangadex,
                subtitleRes = SYMR.strings.pref_mangadex_summary,
                icon = EhAssets.MangadexLogo,
                route = SettingsMangadexRoute,
            ),
            // SY <--
        ),
    ),
    SettingsSection(
        titleRes = KMR.strings.settings_section_system_data,
        tone = SectionTone.Secondary,
        items = listOf(
            Item(
                titleRes = MR.strings.label_data_storage,
                subtitleRes = MR.strings.pref_backup_summary,
                icon = Icons.Outlined.Storage,
                route = SettingsDataRoute,
            ),
            Item(
                titleRes = MR.strings.pref_category_security,
                subtitleRes = MR.strings.pref_security_summary,
                icon = Icons.Outlined.Security,
                route = SettingsSecurityRoute,
            ),
            Item(
                titleRes = MR.strings.pref_category_advanced,
                subtitleRes = MR.strings.pref_advanced_summary,
                icon = Icons.Outlined.Tune,
                route = SettingsAdvancedRoute,
            ),
            Item(
                titleRes = MR.strings.pref_category_about,
                subtitleRes = StringResource(0),
                formatSubtitle = {
                    "${stringResource(MR.strings.app_name)} ${getVersionName(withBuildDate = false)}"
                },
                icon = Icons.Outlined.Info,
                route = AboutRoute,
            ),
        ),
    ),
)
// KMK <--
