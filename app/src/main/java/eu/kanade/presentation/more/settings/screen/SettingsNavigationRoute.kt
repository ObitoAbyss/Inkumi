package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Reorder
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.VerticalAlignCenter
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import eu.kanade.domain.ui.model.NavBarStyle
import eu.kanade.domain.ui.model.NavLabelMode
import eu.kanade.domain.ui.model.NavLabelPosition
import eu.kanade.domain.ui.model.NavTabId
import eu.kanade.domain.ui.model.NavTabPolicy
import eu.kanade.domain.ui.model.NavigationRailAlignment
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceDependency
import eu.kanade.presentation.more.settings.screen.appearance.SettingsNavbarTabsRoute
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.stringResource

@Serializable
data object SettingsNavigationRoute : NavKey, SearchableRoute {
    @Suppress("unused")
    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = KMR.strings.pref_navigation_customization

    @Composable
    override fun getPreferences(): List<Preference> {
        val uiPreferences = remember { globalAppGraph.uiPreferences }
        val backStack = LocalBackStack.current

        remember(uiPreferences) {
            uiPreferences.ensureNavBarMigrated()
        }

        val orderedTabs by uiPreferences.navTabOrderFlow().collectAsState(initial = uiPreferences.getOrderedNavTabs())
        val disabledTabs by uiPreferences.hiddenNavTabsFlow().collectAsState(initial = uiPreferences.getHiddenNavTabs())
        val overflowTabs by uiPreferences.overflowNavTabsFlow().collectAsState(initial = uiPreferences.getOverflowNavTabs())
        val visibleTabs = remember(orderedTabs, disabledTabs, overflowTabs) {
            NavTabPolicy.barTabs(orderedTabs, disabledTabs, overflowTabs)
        }
        val tabsSummary = visibleTabs
            .map { stringResource(it.titleRes) }
            .joinToString(" · ")

        return listOf(
            Preference.PreferenceGroup(
                title = stringResource(SYMR.strings.pref_category_navbar),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        preference = uiPreferences.navBarStyle(),
                        entries = NavBarStyle.entries
                            .associateWith { stringResource(it.titleRes) }
                            .toImmutableMap(),
                        title = stringResource(KMR.strings.pref_navbar_style),
                        icon = Icons.Outlined.Style,
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = uiPreferences.navLabelPosition(),
                        entries = NavLabelPosition.entries
                            .associateWith { stringResource(it.titleRes) }
                            .toImmutableMap(),
                        title = stringResource(KMR.strings.pref_navbar_label_position),
                        icon = Icons.Outlined.ViewCarousel,
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = uiPreferences.navBarLabelMode(),
                        entries = NavLabelMode.entries
                            .associateWith { stringResource(it.titleRes) }
                            .toImmutableMap(),
                        title = stringResource(KMR.strings.pref_navbar_labels),
                        icon = Icons.AutoMirrored.Outlined.Label,
                        onValueChanged = { mode ->
                            uiPreferences.bottomBarLabels().set(mode == NavLabelMode.ALWAYS)
                            true
                        },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.navBarAutoHideOnScroll(),
                        title = stringResource(KMR.strings.pref_navbar_auto_hide_scroll),
                        subtitle = stringResource(KMR.strings.pref_navbar_auto_hide_scroll_summary),
                        dependsOn = PreferenceDependency(uiPreferences.navBarStyle(), NavBarStyle.FLOATING),
                        grayOut = true,
                        icon = Icons.Outlined.VisibilityOff,
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = uiPreferences.navBarStartTab(),
                        entries = visibleTabs
                            .ifEmpty { NavTabId.defaultOrder }
                            .associateWith { stringResource(it.titleRes) }
                            .toImmutableMap(),
                        title = stringResource(KMR.strings.pref_navbar_start_tab),
                        subtitleProvider = { value, entries ->
                            entries[value] ?: stringResource(NavTabPolicy.resolveStartTab(value, visibleTabs).titleRes)
                        },
                        icon = Icons.Outlined.Home,
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(KMR.strings.pref_navbar_customize_tabs),
                        subtitle = tabsSummary,
                        icon = Icons.Outlined.Reorder,
                        onClick = { backStack.add(SettingsNavbarTabsRoute) },
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(KMR.strings.pref_navigation_rail_category),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        preference = uiPreferences.railButtonAlignment(),
                        entries = NavigationRailAlignment.entries
                            .associateWith { stringResource(it.titleRes) }
                            .toImmutableMap(),
                        title = stringResource(KMR.strings.pref_rail_button_alignment),
                        icon = Icons.Outlined.VerticalAlignCenter,
                    ),
                ),
            ),
        )
    }
}
