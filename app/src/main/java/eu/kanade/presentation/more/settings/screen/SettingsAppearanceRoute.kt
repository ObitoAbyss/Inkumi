package eu.kanade.presentation.more.settings.screen

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMerge
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.CropPortrait
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Panorama
import androidx.compose.material.icons.outlined.Recommend
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.ViewHeadline
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.navigation3.runtime.NavKey
import com.materialkolor.PaletteStyle
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AnimationSpeed
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.StatsCoverStyle
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceDependency
import eu.kanade.presentation.more.settings.screen.appearance.AppCustomThemeColorPickerRoute
import eu.kanade.presentation.more.settings.screen.appearance.AppCustomThemeColorPickerScreen
import eu.kanade.presentation.more.settings.screen.appearance.AppLanguageScreen
import eu.kanade.presentation.more.settings.widget.AppThemeModePreferenceWidget
import eu.kanade.presentation.more.settings.widget.AppThemePreferenceWidget
import eu.kanade.tachiyomi.util.view.appMotionDurationScale
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.AppLanguageRoute
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.time.LocalDate

@Serializable
data object SettingsAppearanceRoute : NavKey, SearchableRoute {
    @Suppress("unused")
    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_appearance

    @Composable
    override fun getPreferences(): List<Preference> {
        val uiPreferences = remember { globalAppGraph.uiPreferences }

        return listOf(
            getThemeGroup(uiPreferences = uiPreferences),
            // KMK -->
            getMangaInfoThemeGroup(uiPreferences = uiPreferences),
            // KMK <--
            getDisplayGroup(uiPreferences = uiPreferences),
        )
    }

    @Composable
    private fun getThemeGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val backStack = LocalBackStack.current

        val themeModePref = uiPreferences.themeMode()
        val themeMode by themeModePref.collectAsState()

        val appThemePref = uiPreferences.appTheme()
        val appTheme by appThemePref.collectAsState()

        val amoledPref = uiPreferences.themeDarkAmoled()
        val amoled by amoledPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_theme),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_app_theme),
                ) {
                    Column {
                        AppThemeModePreferenceWidget(
                            value = themeMode,
                            onItemClick = {
                                themeModePref.set(it)
                                setAppCompatDelegateThemeMode(it)
                            },
                        )

                        AppThemePreferenceWidget(
                            value = appTheme,
                            amoled = amoled,
                            onItemClick = { appThemePref.set(it) },
                        )
                    }
                },
                // KMK -->
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.pref_custom_color),
                    subtitle = stringResource(KMR.strings.custom_color_description),
                    icon = Icons.Outlined.Colorize,
                    dependsOn = PreferenceDependency(appThemePref, expected = AppTheme.CUSTOM),
                    onClick = { backStack.add(AppCustomThemeColorPickerRoute) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.customThemeStyle(),
                    entries = PaletteStyle.entries
                        .associateWith {
                            when (it) {
                                PaletteStyle.TonalSpot ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_tonalspot)
                                PaletteStyle.Neutral ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_neutral)
                                PaletteStyle.Vibrant ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_vibrant)
                                PaletteStyle.Expressive ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_expressive)
                                PaletteStyle.Rainbow ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_rainbow)
                                PaletteStyle.FruitSalad ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_fruitsalad)
                                PaletteStyle.Monochrome ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_monochrome)
                                PaletteStyle.Fidelity ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_fidelity)
                                PaletteStyle.Content ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_content)
                            }
                        }
                        .toImmutableMap(),
                    title = stringResource(KMR.strings.pref_custom_theme_style),
                    icon = Icons.Outlined.Palette,
                    dependsOn = PreferenceDependency(appThemePref, expected = AppTheme.CUSTOM),
                ),
                // KMK <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = amoledPref,
                    title = stringResource(MR.strings.pref_dark_theme_pure_black),
                    dependsOn = PreferenceDependency(themeModePref, expected = ThemeMode.LIGHT, invert = true),
                    icon = Icons.Outlined.Contrast,
                ),
            ),
        )
    }

    // KMK -->
    @Composable
    private fun getMangaInfoThemeGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val legacyPreviewsEnabled by uiPreferences.legacyPagePreviewsEnabled().collectAsState()
        val previewsRowCount by uiPreferences.previewsRowCount().collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_manga_info),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.themeCoverBased(),
                    title = stringResource(KMR.strings.pref_theme_cover_based),
                    icon = Icons.Outlined.ColorLens,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.themeCoverBasedStyle(),
                    entries = PaletteStyle.entries
                        .associateWith {
                            when (it) {
                                PaletteStyle.TonalSpot ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_tonalspot)
                                PaletteStyle.Neutral ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_neutral)
                                PaletteStyle.Vibrant ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_vibrant)
                                PaletteStyle.Expressive ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_expressive)
                                PaletteStyle.Rainbow ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_rainbow)
                                PaletteStyle.FruitSalad ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_fruitsalad)
                                PaletteStyle.Monochrome ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_monochrome)
                                PaletteStyle.Fidelity ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_fidelity)
                                PaletteStyle.Content ->
                                    stringResource(KMR.strings.pref_theme_cover_based_style_content)
                            }
                        }
                        .toImmutableMap(),
                    title = stringResource(KMR.strings.pref_theme_cover_based_style),
                    icon = Icons.Outlined.Style,
                    dependsOn = PreferenceDependency(uiPreferences.themeCoverBased()),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.usePanoramaCoverMangaInfo(),
                    title = stringResource(KMR.strings.pref_panorama_cover),
                    subtitle = stringResource(KMR.strings.pref_panorama_cover_summary),
                    icon = Icons.Outlined.Panorama,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.topAlignCover(),
                    title = stringResource(KMR.strings.pref_top_align_cover),
                    subtitle = stringResource(KMR.strings.pref_top_align_cover_summary),
                    icon = Icons.Outlined.VerticalAlignTop,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.mangaInfoCoverLoadingSpinner(),
                    title = stringResource(KMR.strings.pref_manga_info_cover_loading_spinner),
                    subtitle = stringResource(KMR.strings.pref_manga_info_cover_loading_spinner_summary),
                    icon = Icons.Outlined.HourglassTop,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.collapseDescriptionByDefault(),
                    title = stringResource(KMR.strings.pref_collapse_description_by_default),
                    subtitle = stringResource(KMR.strings.pref_collapse_description_by_default_summary),
                    icon = Icons.Outlined.UnfoldLess,
                ),
                // SY -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.recommendsInOverflow(),
                    title = stringResource(SYMR.strings.put_recommends_in_overflow),
                    subtitle = stringResource(SYMR.strings.put_recommends_in_overflow_summary),
                    icon = Icons.Outlined.Recommend,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.mergeInOverflow(),
                    title = stringResource(SYMR.strings.put_merge_in_overflow),
                    subtitle = stringResource(SYMR.strings.put_merge_in_overflow_summary),
                    icon = Icons.AutoMirrored.Outlined.CallMerge,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.legacyPagePreviewsEnabled(),
                    title = stringResource(KMR.strings.pref_legacy_page_previews),
                    subtitle = stringResource(KMR.strings.pref_legacy_page_previews_summary),
                    onValueChanged = { enabled ->
                        if (enabled && uiPreferences.previewsRowCount().get() <= 0) {
                            uiPreferences.previewsRowCount().set(4)
                        }
                        true
                    },
                    icon = Icons.Outlined.GridView,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = previewsRowCount,
                    valueRange = 1..10,
                    title = stringResource(SYMR.strings.pref_previews_row_count),
                    enabled = legacyPreviewsEnabled,
                    valueString = pluralStringResource(
                        SYMR.plurals.row_count,
                        previewsRowCount.coerceAtLeast(1),
                        previewsRowCount.coerceAtLeast(1),
                    ),
                    onValueChanged = { uiPreferences.previewsRowCount().set(it) },
                    icon = Icons.Outlined.ViewColumn,
                ),
                // SY <--
            ),
        )
    }
    // KMK <--

    @Composable
    private fun getDisplayGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val backStack = LocalBackStack.current

        val now = remember { LocalDate.now() }

        val dateFormat by uiPreferences.dateFormat().collectAsState()
        val formattedNow = remember(dateFormat) {
            UiPreferences.dateFormat(dateFormat).format(now)
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = persistentListOf(
                // KMK -->
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.pref_app_identity),
                    subtitle = stringResource(KMR.strings.pref_app_identity_summary),
                    icon = Icons.Outlined.Badge,
                    onClick = { backStack.add(SettingsAppIdentityRoute) },
                ),
                // KMK <--
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_app_language),
                    icon = Icons.Outlined.Translate,
                    onClick = { backStack.add(AppLanguageRoute) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_manage_notifications),
                    icon = Icons.Outlined.Notifications,
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.tabletUiMode(),
                    entries = TabletUiMode.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_tablet_ui_mode),
                    icon = Icons.Outlined.Devices,
                    onValueChanged = {
                        (context as? Activity)?.let { activity ->
                            activity.window.decorView.post { ActivityCompat.recreate(activity) }
                        }
                        true
                    },
                ),
                // INKUMI -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.headerAutoHideOnScroll(),
                    title = stringResource(KMR.strings.pref_header_auto_hide_scroll),
                    subtitle = stringResource(KMR.strings.pref_header_auto_hide_scroll_summary),
                    icon = Icons.Outlined.ViewHeadline,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.predictiveBackAnimation(),
                    title = stringResource(KMR.strings.pref_predictive_back_animation),
                    subtitle = stringResource(KMR.strings.pref_predictive_back_animation_summary),
                    icon = Icons.Outlined.Gesture,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.animationSpeed(),
                    entries = AnimationSpeed.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(KMR.strings.pref_animation_speed),
                    icon = Icons.Outlined.Speed,
                    onValueChanged = {
                        appMotionDurationScale.scaleFactor = it.scaleFactor
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.sharedElementAnimations(),
                    title = stringResource(KMR.strings.pref_shared_element_animations),
                    subtitle = stringResource(KMR.strings.pref_shared_element_animations_summary),
                    icon = Icons.Outlined.AutoAwesome,
                ),
                // INKUMI <--
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.dateFormat(),
                    entries = DateFormats
                        .associateWith {
                            val formattedDate = UiPreferences.dateFormat(it).format(now)
                            "${it.ifEmpty { stringResource(MR.strings.label_default) }} ($formattedDate)"
                        }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_date_format),
                    icon = Icons.Outlined.CalendarToday,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.statsScreenCoverStyle(),
                    entries = StatsCoverStyle.entries
                        .associateWith {
                            when (it) {
                                StatsCoverStyle.SQUARE -> stringResource(MR.strings.pref_stats_cover_square)
                                StatsCoverStyle.BOOK -> stringResource(MR.strings.pref_stats_cover_book)
                            }
                        }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_stats_cover_style),
                    icon = Icons.Outlined.CropPortrait,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.relativeTime(),
                    title = stringResource(MR.strings.pref_relative_format),
                    subtitle = stringResource(
                        MR.strings.pref_relative_format_summary,
                        stringResource(MR.strings.relative_time_today),
                        formattedNow,
                    ),
                    icon = Icons.Outlined.Schedule,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.imagesInDescription(),
                    title = stringResource(MR.strings.pref_display_images_description),
                    icon = Icons.Outlined.Image,
                ),
                // KMK -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.censorLewdManga(),
                    title = stringResource(KMR.strings.pref_censor_lewd_manga),
                    subtitle = stringResource(KMR.strings.pref_censor_lewd_manga_summary),
                    icon = Icons.Outlined.VisibilityOff,
                ),
                // KMK <--
            ),
        )
    }
}

private val DateFormats = listOf(
    "", // Default
    "MM/dd/yy",
    "dd/MM/yy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "MMM dd, yyyy",
)
