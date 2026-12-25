package eu.kanade.domain.ui

import androidx.compose.material3.FabPosition
import com.materialkolor.PaletteStyle
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.NavBarStyle
import eu.kanade.domain.ui.model.NavLabelMode
import eu.kanade.domain.ui.model.NavTabId
import eu.kanade.domain.ui.model.NavTabPolicy
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

class UiPreferences(
    preferenceStore: PreferenceStore,
) {

    val themeMode: Preference<ThemeMode> = preferenceStore.getEnum("pref_theme_mode_key", ThemeMode.SYSTEM)

    val appTheme: Preference<AppTheme> = preferenceStore.getEnum(
        "pref_app_theme",
        AppTheme.MONET,
    )

    val themeDarkAmoled: Preference<Boolean> = preferenceStore.getBoolean("pref_theme_dark_amoled_key", false)

    // KMK -->
    val colorTheme: Preference<Int> = preferenceStore.getInt("pref_color_theme", 0xFFDF0090.toInt())

    val customThemeStyle: Preference<PaletteStyle> = preferenceStore.getEnum("pref_custom_theme_style_key", PaletteStyle.Fidelity)

    val themeCoverBased: Preference<Boolean> = preferenceStore.getBoolean("pref_theme_cover_based_key", true)

    val themeCoverBasedStyle: Preference<PaletteStyle> = preferenceStore.getEnum("pref_theme_cover_based_style_key", PaletteStyle.Vibrant)

    val preloadLibraryColor: Preference<Boolean> = preferenceStore.getBoolean("pref_preload_library_color_key", true)
    // KMK <--

    val relativeTime: Preference<Boolean> = preferenceStore.getBoolean("relative_time_v2", true)

    val dateFormat: Preference<String> = preferenceStore.getString("app_date_format", "")

    val tabletUiMode: Preference<TabletUiMode> = preferenceStore.getEnum("tablet_ui_mode", TabletUiMode.AUTOMATIC)

    val imagesInDescription: Preference<Boolean> = preferenceStore.getBoolean("pref_render_images_description", true)

    // SY -->

    val expandFilters: Preference<Boolean> = preferenceStore.getBoolean("eh_expand_filters", false)

    val hideFeedTab: Preference<Boolean> = preferenceStore.getBoolean("hide_latest_tab", false)

    val feedTabInFront: Preference<Boolean> = preferenceStore.getBoolean("latest_tab_position", false)

    // KMK -->
    val expandRelatedMangas: Preference<Boolean> = preferenceStore.getBoolean("expand_related_mangas", true)

    val relatedMangasInOverflow: Preference<Boolean> = preferenceStore.getBoolean("related_mangas_in_overflow", false)

    val showHomeOnRelatedMangas: Preference<Boolean> = preferenceStore.getBoolean("show_home_on_related_mangas", true)

    val readButtonPosition: Preference<String> = preferenceStore.getString("reading_button_position", FabPosition.End.toString())

    val usePanoramaCoverFlow: Preference<Boolean> = preferenceStore.getBoolean("use_panorama_cover_flow", false)

    val usePanoramaCoverAlways: Preference<Boolean> = preferenceStore.getBoolean("use_panorama_cover_grid", true)

    val usePanoramaCoverMangaInfo: Preference<Boolean> = preferenceStore.getBoolean("use_panorama_cover_manga_info", false)

    val topAlignCover: Preference<Boolean> = preferenceStore.getBoolean("top_align_cover", false)
    // KMK <--

    val recommendsInOverflow: Preference<Boolean> = preferenceStore.getBoolean("recommends_in_overflow", false)

    val mergeInOverflow: Preference<Boolean> = preferenceStore.getBoolean("merge_in_overflow", true)

    val legacyPagePreviewsEnabled: Preference<Boolean> =
        preferenceStore.getBoolean("pref_legacy_page_previews_enabled", false)

    val previewsRowCount: Preference<Int> = preferenceStore.getInt("pref_previews_row_count", 0)

    val useNewSourceNavigation: Preference<Boolean> = preferenceStore.getBoolean("use_new_source_navigation", true)

    val bottomBarLabels: Preference<Boolean> = preferenceStore.getBoolean("pref_show_bottom_bar_labels", true)

    val showNavUpdates: Preference<Boolean> = preferenceStore.getBoolean("pref_show_updates_button", true)

    val showNavHistory: Preference<Boolean> = preferenceStore.getBoolean("pref_show_history_button", true)

    // SY <--

    // KMK --> Navigation bar style & customization
    val navBarStyle: Preference<NavBarStyle> = preferenceStore.getEnum("pref_navbar_style", NavBarStyle.DOCKED)

    val navBarLabelMode: Preference<NavLabelMode> = preferenceStore.getEnum("pref_navbar_label_mode", NavLabelMode.ALWAYS)

    val navBarAutoHideOnScroll: Preference<Boolean> = preferenceStore.getBoolean("pref_navbar_auto_hide_scroll", false)

    val headerAutoHideOnScroll: Preference<Boolean> = preferenceStore.getBoolean("pref_header_auto_hide_scroll", false)

    val navBarStartTab: Preference<NavTabId> = preferenceStore.getEnum("pref_nav_start_tab", NavTabId.LIBRARY)

    val navTabOrder: Preference<String> = preferenceStore.getString("pref_nav_tab_order", "")

    val hiddenNavTabs: Preference<String> = preferenceStore.getString("pref_nav_tabs_hidden", "")

    private val navTabsLegacyMigrated: Preference<Boolean> =
        preferenceStore.getBoolean("pref_nav_tabs_legacy_migrated", false)

    /**
     * Migrates SY boolean nav toggles into the unified order/visibility/label preferences once.
     * Idempotent and safe to call from any composition or ScreenModel init.
     */
    fun ensureNavBarMigrated() {
        if (navTabsLegacyMigrated.get()) return
        if (!navBarLabelMode.isSet() && !bottomBarLabels.get()) {
            navBarLabelMode.set(NavLabelMode.SELECTED_ONLY)
        }
        if (!hiddenNavTabs.isSet()) {
            val initialHidden = buildSet {
                if (!showNavUpdates.get()) add(NavTabId.UPDATES)
                if (!showNavHistory.get()) add(NavTabId.HISTORY)
            }
            if (initialHidden.isNotEmpty()) {
                hiddenNavTabs.set(NavTabPolicy.serializeHidden(initialHidden))
            }
        }
        navTabsLegacyMigrated.set(true)
    }

    fun getOrderedNavTabs(): List<NavTabId> {
        ensureNavBarMigrated()
        return NavTabPolicy.parseOrder(navTabOrder.get())
    }

    fun getHiddenNavTabs(): Set<NavTabId> {
        ensureNavBarMigrated()
        return NavTabPolicy.parseHidden(hiddenNavTabs.get())
    }

    fun getVisibleNavTabs(): List<NavTabId> =
        NavTabPolicy.visibleTabs(getOrderedNavTabs(), getHiddenNavTabs())

    fun navTabOrderFlow(): Flow<List<NavTabId>> {
        ensureNavBarMigrated()
        return navTabOrder.changes().map { NavTabPolicy.parseOrder(it) }
    }

    fun hiddenNavTabsFlow(): Flow<Set<NavTabId>> {
        ensureNavBarMigrated()
        return hiddenNavTabs.changes().map { NavTabPolicy.parseHidden(it) }
    }

    fun setNavTabOrder(order: List<NavTabId>) {
        ensureNavBarMigrated()
        navTabOrder.set(NavTabPolicy.serializeOrder(order))
    }

    fun setNavTabVisible(tab: NavTabId, visible: Boolean): Boolean {
        ensureNavBarMigrated()
        val current = getHiddenNavTabs()
        if (!NavTabPolicy.canSetVisible(tab, visible, current)) return false
        val updated = NavTabPolicy.withVisibility(current, tab, visible)
        hiddenNavTabs.set(NavTabPolicy.serializeHidden(updated))
        when (tab) {
            NavTabId.UPDATES -> showNavUpdates.set(visible)
            NavTabId.HISTORY -> showNavHistory.set(visible)
            else -> {}
        }
        return true
    }

    fun setNavBarLabelMode(mode: NavLabelMode) {
        ensureNavBarMigrated()
        navBarLabelMode.set(mode)
        bottomBarLabels.set(mode == NavLabelMode.ALWAYS)
    }

    fun resolveStartNavTab(): NavTabId {
        ensureNavBarMigrated()
        return NavTabPolicy.resolveStartTab(navBarStartTab.get(), getVisibleNavTabs())
    }

    fun resetNavTabsCustomization() {
        ensureNavBarMigrated()
        navTabOrder.delete()
        hiddenNavTabs.delete()
        showNavUpdates.set(true)
        showNavHistory.set(true)
        navBarStartTab.set(NavTabId.LIBRARY)
    }
    // KMK <--

    companion object {
        fun dateFormat(format: String): DateTimeFormatter = when (format) {
            "" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            else -> DateTimeFormatter.ofPattern(format, Locale.getDefault())
        }
    }
}
