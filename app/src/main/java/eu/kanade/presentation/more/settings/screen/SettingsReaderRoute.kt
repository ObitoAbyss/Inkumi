package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BorderHorizontal
import androidx.compose.material.icons.outlined.BorderVertical
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.Cached
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HdrOn
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Pinch
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Rotate90DegreesCcw
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.navigation3.runtime.NavKey
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.reader.settings.WEBGPU_FILTER_PRESET_LIMIT
import eu.kanade.presentation.reader.settings.WebGpuFilterPresetDialog
import eu.kanade.tachiyomi.ui.reader.setting.ReaderBottomButton
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.Companion.zoomWideImagesAllowedList
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.WebtoonScaleType
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.setting.WebGpuFilterPreset
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerConfig
import eu.kanade.tachiyomi.util.system.GLUtil
import eu.kanade.tachiyomi.util.system.hasDisplayCutout
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.text.NumberFormat

@Suppress("unused")
@Serializable
data object SettingsReaderRoute : NavKey, SearchableRoute {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_reader

    @Composable
    override fun getPreferences(): List<Preference> {
        val basePref = remember { globalAppGraph.basePreferences }
        val readerPref = remember { globalAppGraph.readerPreferences }

        return listOf(
            getGeneralGroup(readerPreferences = readerPref),
            getDisplayGroup(readerPreferences = readerPref),
            getEInkGroup(readerPreferences = readerPref),
            getReadingGroup(readerPreferences = readerPref),
            getPagedGroup(readerPreferences = readerPref),
            getWebtoonGroup(readerPreferences = readerPref),
            // SY -->
            getContinuousVerticalGroup(readerPreferences = readerPref),
            // SY <--
            // Mihon -->
            getWebGpuGroup(basePreferences = basePref, readerPreferences = readerPref),
            // Mihon <--
            getNavigationGroup(readerPreferences = readerPref),
            getActionsGroup(readerPreferences = readerPref),
            // SY -->
            getPageDownloadingGroup(readerPreferences = readerPref),
            // SY <--
        )
    }

    @Composable
    private fun getGeneralGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        // SY -->
        val forceHorizontalSeekbar by readerPreferences.forceHorizontalSeekbar().collectAsState()
        // SY <--
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_general),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.defaultReadingMode(),
                    entries = ReadingMode.entries.drop(1)
                        .associate { it.flagValue to stringResource(it.stringRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_viewer_type),
                    icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.doubleTapAnimSpeed(),
                    entries = persistentMapOf(
                        1 to stringResource(MR.strings.double_tap_anim_speed_0),
                        500 to stringResource(MR.strings.double_tap_anim_speed_normal),
                        250 to stringResource(MR.strings.double_tap_anim_speed_fast),
                    ),
                    title = stringResource(MR.strings.pref_double_tap_anim_speed),
                    icon = Icons.Outlined.Speed,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.showReadingMode(),
                    title = stringResource(MR.strings.pref_show_reading_mode),
                    subtitle = stringResource(MR.strings.pref_show_reading_mode_summary),
                    icon = Icons.Outlined.Subtitles,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.showNavigationOverlayOnStart(),
                    title = stringResource(MR.strings.pref_show_navigation_mode),
                    subtitle = stringResource(MR.strings.pref_show_navigation_mode_summary),
                    icon = Icons.Outlined.TouchApp,
                ),
                // KMK -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.smallerTapZone(),
                    title = stringResource(KMR.strings.pref_viewer_nav_smaller_tap_zone),
                    icon = Icons.Outlined.CropFree,
                ),
                // KMK <--
                // SY -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.forceHorizontalSeekbar(),
                    title = stringResource(SYMR.strings.pref_force_horz_seekbar),
                    subtitle = stringResource(SYMR.strings.pref_force_horz_seekbar_summary),
                    icon = Icons.Outlined.LinearScale,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.landscapeVerticalSeekbar(),
                    title = stringResource(SYMR.strings.pref_show_vert_seekbar_landscape),
                    subtitle = stringResource(SYMR.strings.pref_show_vert_seekbar_landscape_summary),
                    enabled = !forceHorizontalSeekbar,
                    icon = Icons.Outlined.ScreenRotation,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.leftVerticalSeekbar(),
                    title = stringResource(SYMR.strings.pref_left_handed_vertical_seekbar),
                    subtitle = stringResource(SYMR.strings.pref_left_handed_vertical_seekbar_summary),
                    enabled = !forceHorizontalSeekbar,
                    icon = Icons.Outlined.SwapHoriz,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.useAutoWebtoon(),
                    title = stringResource(SYMR.strings.auto_webtoon_mode),
                    subtitle = stringResource(SYMR.strings.auto_webtoon_mode_summary),
                    icon = Icons.Outlined.ViewStream,
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = readerPreferences.readerBottomButtons(),
                    entries = ReaderBottomButton.entries
                        .associate { it.value to stringResource(it.stringRes) }
                        .toImmutableMap(),
                    title = stringResource(SYMR.strings.reader_bottom_buttons),
                    subtitle = stringResource(SYMR.strings.reader_bottom_buttons_summary),
                    icon = Icons.Outlined.ViewAgenda,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.archiveReaderMode(),
                    entries = ReaderPreferences.archiveModeTypes
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(SYMR.strings.pref_archive_reader_mode),
                    subtitle = stringResource(SYMR.strings.pref_archive_reader_mode_summary),
                    icon = Icons.Outlined.Archive,
                ),
                // SY <--
            ),
        )
    }

    @Composable
    private fun getDisplayGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val fullscreenPref = readerPreferences.fullscreen()
        val fullscreen by fullscreenPref.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.defaultOrientationType(),
                    entries = ReaderOrientation.entries.drop(1)
                        .associate { it.flagValue to stringResource(it.stringRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_rotation_type),
                    icon = Icons.Outlined.ScreenRotation,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.readerTheme(),
                    entries = persistentMapOf(
                        1 to stringResource(MR.strings.black_background),
                        2 to stringResource(MR.strings.gray_background),
                        0 to stringResource(MR.strings.white_background),
                        3 to stringResource(MR.strings.automatic_background),
                    ),
                    title = stringResource(MR.strings.pref_reader_theme),
                    icon = Icons.Outlined.Palette,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = fullscreenPref,
                    title = stringResource(MR.strings.pref_fullscreen),
                    icon = Icons.Outlined.Fullscreen,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.drawUnderCutout(),
                    title = stringResource(MR.strings.pref_cutout_short),
                    enabled = LocalView.current.hasDisplayCutout() && fullscreen,
                    icon = Icons.Outlined.FitScreen,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.keepScreenOn(),
                    title = stringResource(MR.strings.pref_keep_screen_on),
                    icon = Icons.Outlined.LightMode,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.showPageNumber(),
                    title = stringResource(MR.strings.pref_show_page_number),
                    icon = Icons.Outlined.Numbers,
                ),
            ),
        )
    }

    @Composable
    private fun getEInkGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val flashPageState by readerPreferences.flashOnPageChange().collectAsState()

        val flashMillisPref = readerPreferences.flashDurationMillis()
        val flashMillis by flashMillisPref.collectAsState()

        val flashIntervalPref = readerPreferences.flashPageInterval()
        val flashInterval by flashIntervalPref.collectAsState()

        val flashColorPref = readerPreferences.flashColor()

        return Preference.PreferenceGroup(
            title = stringResource(KMR.strings.pref_category_eink),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.flashOnPageChange(),
                    title = stringResource(MR.strings.pref_flash_page),
                    subtitle = stringResource(MR.strings.pref_flash_page_summ),
                    icon = Icons.Outlined.FlashOn,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = flashMillis / ReaderPreferences.MILLI_CONVERSION,
                    valueRange = 1..15,
                    title = stringResource(MR.strings.pref_flash_duration),
                    valueString = stringResource(MR.strings.pref_flash_duration_summary, flashMillis),
                    enabled = flashPageState,
                    onValueChanged = { flashMillisPref.set(it * ReaderPreferences.MILLI_CONVERSION) },
                    icon = Icons.Outlined.Timer,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = flashInterval,
                    valueRange = 1..10,
                    title = stringResource(MR.strings.pref_flash_page_interval),
                    valueString = pluralStringResource(MR.plurals.pref_pages, flashInterval, flashInterval),
                    enabled = flashPageState,
                    onValueChanged = { flashIntervalPref.set(it) },
                    icon = Icons.Outlined.Repeat,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = flashColorPref,
                    entries = persistentMapOf(
                        ReaderPreferences.FlashColor.BLACK to stringResource(MR.strings.pref_flash_style_black),
                        ReaderPreferences.FlashColor.WHITE to stringResource(MR.strings.pref_flash_style_white),
                        ReaderPreferences.FlashColor.WHITE_BLACK
                            to stringResource(MR.strings.pref_flash_style_white_black),
                    ),
                    title = stringResource(MR.strings.pref_flash_with),
                    enabled = flashPageState,
                    icon = Icons.Outlined.InvertColors,
                ),
            ),
        )
    }

    @Composable
    private fun getReadingGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_reading),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.skipRead(),
                    title = stringResource(MR.strings.pref_skip_read_chapters),
                    icon = Icons.Outlined.FastForward,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.skipFiltered(),
                    title = stringResource(MR.strings.pref_skip_filtered_chapters),
                    icon = Icons.Outlined.FilterList,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.skipDupe(),
                    title = stringResource(MR.strings.pref_skip_dupe_chapters),
                    icon = Icons.Outlined.ContentCopy,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.alwaysShowChapterTransition(),
                    title = stringResource(MR.strings.pref_always_show_chapter_transition),
                    icon = Icons.AutoMirrored.Outlined.CompareArrows,
                ),
                // SY -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.preserveReadingPosition(),
                    title = stringResource(SYMR.strings.preserve_reading_position),
                    icon = Icons.Outlined.Bookmark,
                ),
                // SY <--
            ),
        )
    }

    @Composable
    private fun getPagedGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val navModePref = readerPreferences.navigationModePager()
        val imageScaleTypePref = readerPreferences.imageScaleType()
        val dualPageSplitPref = readerPreferences.dualPageSplitPaged()
        val rotateToFitPref = readerPreferences.dualPageRotateToFit()
        val pageLayoutPref = readerPreferences.pageLayout()

        val navMode by navModePref.collectAsState()
        val imageScaleType by imageScaleTypePref.collectAsState()
        val dualPageSplit by dualPageSplitPref.collectAsState()
        val rotateToFit by rotateToFitPref.collectAsState()
        val pageLayout by pageLayoutPref.collectAsState()

        // KMK -->
        val pagedDisableZoomInPref = readerPreferences.pagedDisableZoomIn()
        val landscapeZoomPref = readerPreferences.landscapeZoom()
        val pagedDisableZoomIn by pagedDisableZoomInPref.collectAsState()
        val landscapeZoom by landscapeZoomPref.collectAsState()
        // KMK <--

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pager_viewer),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = navModePref,
                    entries = ReaderPreferences.TapZones
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_viewer_nav),
                    icon = Icons.Outlined.TouchApp,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.pagerNavInverted(),
                    entries = persistentListOf(
                        ReaderPreferences.TappingInvertMode.NONE,
                        ReaderPreferences.TappingInvertMode.HORIZONTAL,
                        ReaderPreferences.TappingInvertMode.VERTICAL,
                        ReaderPreferences.TappingInvertMode.BOTH,
                    )
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                    enabled = navMode != 5,
                    icon = Icons.Outlined.SwapHoriz,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = imageScaleTypePref,
                    entries = ReaderPreferences.ImageScaleType
                        .mapIndexed { index, it -> index + 1 to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_image_scale_type),
                    icon = Icons.Outlined.AspectRatio,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.zoomStart(),
                    entries = ReaderPreferences.ZoomStart
                        .mapIndexed { index, it -> index + 1 to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_zoom_start),
                    icon = Icons.Outlined.ZoomIn,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.cropBorders(),
                    title = stringResource(MR.strings.pref_crop_borders),
                    icon = Icons.Outlined.Crop,
                ),
                // SY -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.pageTransitionsPager(),
                    title = stringResource(MR.strings.pref_page_transitions),
                    icon = Icons.Outlined.Animation,
                ),
                // SY <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = landscapeZoomPref,
                    title = stringResource(MR.strings.pref_landscape_zoom),
                    // KMK -->
                    enabled = imageScaleType in zoomWideImagesAllowedList,
                    // KMK <--
                    icon = Icons.Outlined.FitScreen,
                ),
                // KMK -->
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.landscapeZoomType(),
                    entries = ReaderPreferences.LandscapeZoomScaleType.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(KMR.strings.pref_landscape_zoom_type),
                    icon = Icons.Outlined.ZoomIn,
                    enabled = landscapeZoom && imageScaleType in zoomWideImagesAllowedList,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = pagedDisableZoomInPref,
                    title = stringResource(KMR.strings.pref_paged_disable_zoom_in),
                    icon = Icons.Outlined.ZoomOut,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.pagedDoubleTapZoomEnabled(),
                    title = stringResource(MR.strings.pref_double_tap_zoom),
                    enabled = !pagedDisableZoomIn,
                    icon = Icons.Outlined.TouchApp,
                ),
                // KMK <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.navigateToPan(),
                    title = stringResource(MR.strings.pref_navigate_pan),
                    enabled = navMode != 5,
                    icon = Icons.Outlined.PanTool,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = dualPageSplitPref,
                    title = stringResource(MR.strings.pref_dual_page_split),
                    onValueChanged = {
                        rotateToFitPref.set(false)
                        true
                    },
                    icon = Icons.Outlined.VerticalSplit,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageInvertPaged(),
                    title = stringResource(MR.strings.pref_dual_page_invert),
                    subtitle = stringResource(MR.strings.pref_dual_page_invert_summary),
                    enabled = dualPageSplit,
                    icon = Icons.Outlined.Flip,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = rotateToFitPref,
                    title = stringResource(MR.strings.pref_page_rotate),
                    onValueChanged = {
                        dualPageSplitPref.set(false)
                        true
                    },
                    icon = Icons.Outlined.Rotate90DegreesCcw,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageRotateToFitInvert(),
                    title = stringResource(MR.strings.pref_page_rotate_invert),
                    enabled = rotateToFit,
                    icon = Icons.Outlined.SwapHoriz,
                ),
                // SY -->
                Preference.PreferenceItem.ListPreference(
                    preference = pageLayoutPref,
                    entries = ReaderPreferences.PageLayouts
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(SYMR.strings.page_layout),
                    subtitle = stringResource(SYMR.strings.automatic_can_still_switch),
                    icon = Icons.Outlined.AutoStories,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.invertDoublePages(),
                    title = stringResource(SYMR.strings.invert_double_pages),
                    enabled = pageLayout != PagerConfig.PageLayout.SINGLE_PAGE,
                    icon = Icons.Outlined.SwapHoriz,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.centerMarginType(),
                    entries = ReaderPreferences.CenterMarginTypes
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(SYMR.strings.center_margin),
                    subtitle = stringResource(
                        KMR.strings.pref_legacy_viewer_only_suffix,
                        stringResource(SYMR.strings.pref_center_margin_summary),
                    ),
                    icon = Icons.Outlined.BorderVertical,
                ),
                // SY <--
            ),
        )
    }

    @Composable
    private fun getWebtoonGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val numberFormat = remember { NumberFormat.getPercentInstance() }

        val navModePref = readerPreferences.navigationModeWebtoon()
        val dualPageSplitPref = readerPreferences.dualPageSplitWebtoon()
        val rotateToFitPref = readerPreferences.dualPageRotateToFitWebtoon()
        val webtoonSidePaddingPref = readerPreferences.webtoonSidePadding()

        val navMode by navModePref.collectAsState()
        val dualPageSplit by dualPageSplitPref.collectAsState()
        val rotateToFit by rotateToFitPref.collectAsState()
        val webtoonSidePadding by webtoonSidePaddingPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.webtoon_viewer),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = navModePref,
                    entries = ReaderPreferences.TapZones
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_viewer_nav),
                    icon = Icons.Outlined.TouchApp,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.webtoonNavInverted(),
                    entries = persistentListOf(
                        ReaderPreferences.TappingInvertMode.NONE,
                        ReaderPreferences.TappingInvertMode.HORIZONTAL,
                        ReaderPreferences.TappingInvertMode.VERTICAL,
                        ReaderPreferences.TappingInvertMode.BOTH,
                    )
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                    enabled = navMode != 5,
                    icon = Icons.Outlined.SwapVert,
                ),
                // KMK -->
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.webtoonScaleType(),
                    entries = WebtoonScaleType.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(KMR.strings.pref_webtoon_scale_type),
                    subtitle = stringResource(KMR.strings.pref_legacy_viewer_only_value),
                    icon = Icons.Outlined.AspectRatio,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.longStripGapSmartScale(),
                    title = stringResource(KMR.strings.pref_smart_scale_long_strip_gap),
                    subtitle = stringResource(KMR.strings.pref_legacy_viewer_only),
                    icon = Icons.Outlined.Height,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.pullToSwitchChapter(),
                    title = stringResource(KMR.strings.pref_pull_to_switch_chapter),
                    subtitle = stringResource(
                        KMR.strings.pref_legacy_viewer_only_suffix,
                        stringResource(KMR.strings.pref_pull_to_switch_chapter_summary),
                    ),
                    icon = Icons.Outlined.SwipeVertical,
                ),
                // KMK <--
                Preference.PreferenceItem.SliderPreference(
                    value = webtoonSidePadding,
                    valueRange = ReaderPreferences.let {
                        it.WEBTOON_PADDING_MIN..it.WEBTOON_PADDING_MAX
                    },
                    title = stringResource(MR.strings.pref_webtoon_side_padding),
                    valueString = numberFormat.format(webtoonSidePadding / 100f),
                    onValueChanged = { webtoonSidePaddingPref.set(it) },
                    icon = Icons.Outlined.BorderHorizontal,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.readerHideThreshold(),
                    entries = persistentMapOf(
                        ReaderPreferences.ReaderHideThreshold.HIGHEST to stringResource(MR.strings.pref_highest),
                        ReaderPreferences.ReaderHideThreshold.HIGH to stringResource(MR.strings.pref_high),
                        ReaderPreferences.ReaderHideThreshold.LOW to stringResource(MR.strings.pref_low),
                        ReaderPreferences.ReaderHideThreshold.LOWEST to stringResource(MR.strings.pref_lowest),
                    ),
                    title = stringResource(MR.strings.pref_hide_threshold),
                    subtitle = stringResource(KMR.strings.pref_legacy_viewer_only_value),
                    icon = Icons.Outlined.VisibilityOff,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.cropBordersWebtoon(),
                    title = stringResource(MR.strings.pref_crop_borders),
                    icon = Icons.Outlined.Crop,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = dualPageSplitPref,
                    title = stringResource(MR.strings.pref_dual_page_split),
                    subtitle = stringResource(KMR.strings.pref_legacy_viewer_only),
                    onValueChanged = {
                        rotateToFitPref.set(false)
                        true
                    },
                    icon = Icons.Outlined.VerticalSplit,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageInvertWebtoon(),
                    title = stringResource(MR.strings.pref_dual_page_invert),
                    subtitle = stringResource(
                        KMR.strings.pref_legacy_viewer_only_suffix,
                        stringResource(MR.strings.pref_dual_page_invert_summary),
                    ),
                    enabled = dualPageSplit,
                    icon = Icons.Outlined.Flip,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = rotateToFitPref,
                    title = stringResource(MR.strings.pref_page_rotate),
                    onValueChanged = {
                        dualPageSplitPref.set(false)
                        true
                    },
                    icon = Icons.Outlined.Rotate90DegreesCcw,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageRotateToFitInvertWebtoon(),
                    title = stringResource(MR.strings.pref_page_rotate_invert),
                    enabled = rotateToFit,
                    icon = Icons.Outlined.SwapHoriz,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webtoonDoubleTapZoomEnabled(),
                    title = stringResource(MR.strings.pref_double_tap_zoom),
                    icon = Icons.Outlined.ZoomIn,
                ),
                // KMK -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webtoonPinchToZoomEnabled(),
                    title = stringResource(KMR.strings.pref_pinch_to_zoom),
                    icon = Icons.Outlined.Pinch,
                ),
                // KMK <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webtoonDisableZoomOut(),
                    title = stringResource(MR.strings.pref_webtoon_disable_zoom_out),
                    icon = Icons.Outlined.ZoomOut,
                ),
                // SY -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.pageTransitionsWebtoon(),
                    title = stringResource(MR.strings.pref_page_transitions),
                    icon = Icons.Outlined.Animation,
                ),
                // SY <--
            ),
        )
    }

    // SY -->
    @Composable
    private fun getContinuousVerticalGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.vertical_plus_viewer),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.continuousVerticalTappingByPage(),
                    title = stringResource(SYMR.strings.tap_scroll_page),
                    subtitle = stringResource(SYMR.strings.tap_scroll_page_summary),
                    icon = Icons.Outlined.TouchApp,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.cropBordersContinuousVertical(),
                    title = stringResource(MR.strings.pref_crop_borders),
                    icon = Icons.Outlined.Crop,
                ),
            ),
        )
    }
    // SY <--

    private fun lutPresetTitle(id: String) = when (id) {
        "grayscale" -> KMR.strings.pref_webgpu_lut_preset_grayscale
        "sepia" -> KMR.strings.pref_webgpu_lut_preset_sepia
        "warm" -> KMR.strings.pref_webgpu_lut_preset_warm
        "cool" -> KMR.strings.pref_webgpu_lut_preset_cool
        "custom" -> KMR.strings.pref_webgpu_lut_preset_custom
        else -> KMR.strings.pref_webgpu_lut_preset_none
    }

    // Mihon -->
    @Composable
    private fun getWebGpuGroup(
        basePreferences: BasePreferences,
        readerPreferences: ReaderPreferences,
    ): Preference.PreferenceGroup {
        val numberFormat = remember { NumberFormat.getPercentInstance() }

        val webgpuPageOffsetPref = readerPreferences.webgpuPageOffset()
        val webgpuPageOffset by webgpuPageOffsetPref.collectAsState()
        val webgpuDarkModePref = readerPreferences.webgpuDarkMode()
        val webgpuDarkMode by webgpuDarkModePref.collectAsState()
        val darkModeTolerancePref = readerPreferences.webgpuDarkModeTolerance()
        val darkModeTolerance by darkModeTolerancePref.collectAsState()
        val darkModeChunkRangePref = readerPreferences.webgpuDarkModeChunkRange()
        val darkModeChunkRange by darkModeChunkRangePref.collectAsState()
        val continuousMinWidthPref = readerPreferences.continuousMinWidth()
        val continuousMinWidth by continuousMinWidthPref.collectAsState()
        val continuousGapPref = readerPreferences.continuousGap()
        val continuousGap by continuousGapPref.collectAsState()
        val preloadAheadPref = readerPreferences.webgpuPreloadAhead()
        val preloadAhead by preloadAheadPref.collectAsState()
        val preloadBehindPref = readerPreferences.webgpuPreloadBehind()
        val preloadBehind by preloadBehindPref.collectAsState()
        val brightnessPref = readerPreferences.webgpuBrightness()
        val brightness by brightnessPref.collectAsState()
        val contrastPref = readerPreferences.webgpuContrast()
        val contrast by contrastPref.collectAsState()
        val hlgPref = readerPreferences.webgpuHlg()
        val hlg by hlgPref.collectAsState()
        val hlgExposurePref = readerPreferences.webgpuHlgExposure()
        val hlgExposure by hlgExposurePref.collectAsState()
        val lutPresetPref = readerPreferences.webgpuLutPreset()
        val lutPreset by lutPresetPref.collectAsState()
        val sharpenPref = readerPreferences.webgpuSharpen()
        val sharpen by sharpenPref.collectAsState()
        val einkPref = readerPreferences.webgpuEinkPreset()
        val eink by einkPref.collectAsState()
        val presetsPref = readerPreferences.webgpuFilterPresets()
        val presets by presetsPref.collectAsState()
        var showPresetDialog by remember { mutableStateOf(false) }
        val lutIntensityPref = readerPreferences.webgpuLutIntensity()
        val lutIntensity by lutIntensityPref.collectAsState()
        val debugItems = if (eu.kanade.tachiyomi.util.system.isDebugBuildType) {
            persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webgpuPerfHud(),
                    title = stringResource(KMR.strings.pref_webgpu_perf_hud),
                    subtitle = stringResource(KMR.strings.pref_webgpu_perf_hud_summary),
                    icon = Icons.Outlined.Speed,
                ),
            )
        } else {
            persistentListOf()
        }

        if (showPresetDialog) {
            WebGpuFilterPresetDialog(
                presets = presets,
                current = WebGpuFilterPreset(
                    name = "",
                    brightness = brightness,
                    contrast = contrast,
                    sharpen = sharpen,
                    lutPreset = lutPreset,
                    lutIntensity = lutIntensity,
                    eink = eink,
                ),
                onApply = { preset: WebGpuFilterPreset ->
                    brightnessPref.set(preset.brightness)
                    contrastPref.set(preset.contrast)
                    sharpenPref.set(preset.sharpen)
                    lutPresetPref.set(preset.lutPreset)
                    lutIntensityPref.set(preset.lutIntensity)
                    einkPref.set(preset.eink)
                },
                onSave = { preset: WebGpuFilterPreset ->
                    presetsPref.set(
                        (presets.filterNot { it.name == preset.name } + preset)
                            .take(WEBGPU_FILTER_PRESET_LIMIT),
                    )
                },
                onDelete = { preset: WebGpuFilterPreset ->
                    presetsPref.set(presets.filterNot { it.name == preset.name })
                },
                onDismiss = { showPresetDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.webgpu_viewer),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = basePreferences.hardwareBitmapThreshold(),
                    entries = GLUtil.CUSTOM_TEXTURE_LIMIT_OPTIONS
                        .mapIndexed { index, option ->
                            val display = if (index == 0) {
                                stringResource(MR.strings.pref_hardware_bitmap_threshold_default, option)
                            } else {
                                option.toString()
                            }
                            option to display
                        }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_hardware_bitmap_threshold),
                    subtitleProvider = { value, options ->
                        stringResource(MR.strings.pref_hardware_bitmap_threshold_summary, options[value].orEmpty())
                    },
                    enabled = !ImageUtil.HARDWARE_BITMAP_UNSUPPORTED &&
                        GLUtil.DEVICE_TEXTURE_LIMIT > GLUtil.SAFE_TEXTURE_LIMIT,
                    icon = Icons.Outlined.Memory,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.alwaysDecodeLongStripWithSSIV(),
                    title = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_2),
                    subtitle = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_summary),
                    icon = Icons.Outlined.Layers,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.highQualityRenderer(),
                    title = stringResource(MR.strings.pref_high_quality_renderer),
                    subtitle = stringResource(MR.strings.pref_high_quality_renderer_summary),
                    icon = Icons.Outlined.HighQuality,
                ),
                // KMK -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.webGpuPagedOnly(),
                    title = stringResource(KMR.strings.pref_webgpu_paged_only),
                    subtitle = stringResource(KMR.strings.pref_webgpu_paged_only_summary),
                    icon = Icons.Outlined.AutoStories,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.webGpuTileCache(),
                    title = stringResource(KMR.strings.pref_webgpu_tile_cache),
                    subtitle = stringResource(KMR.strings.pref_webgpu_tile_cache_summary),
                    icon = Icons.Outlined.Cached,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageMatchHeights(),
                    title = stringResource(KMR.strings.pref_dual_page_match_heights),
                    subtitle = stringResource(KMR.strings.pref_dual_page_match_heights_summary),
                    icon = Icons.Outlined.Height,
                ),
                // KMK <--
                Preference.PreferenceItem.SliderPreference(
                    value = webgpuPageOffset,
                    valueRange = ReaderPreferences.WEBGPU_PAGE_OFFSET_MIN..ReaderPreferences.WEBGPU_PAGE_OFFSET_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_page_offset),
                    valueString = "$webgpuPageOffset%",
                    onValueChanged = { webgpuPageOffsetPref.set(it) },
                    icon = Icons.Outlined.BorderVertical,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = webgpuDarkModePref,
                    title = stringResource(KMR.strings.pref_webgpu_dark_mode),
                    icon = Icons.Outlined.DarkMode,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webgpuDarkModeAmoled(),
                    title = stringResource(KMR.strings.pref_webgpu_dark_mode_amoled),
                    enabled = webgpuDarkMode,
                    icon = Icons.Outlined.Contrast,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = darkModeTolerance,
                    valueRange = ReaderPreferences.WEBGPU_DARK_MODE_TOLERANCE_MIN..ReaderPreferences.WEBGPU_DARK_MODE_TOLERANCE_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_dark_mode_tolerance),
                    valueString = "%.2f".format(darkModeTolerance / 100f),
                    onValueChanged = { darkModeTolerancePref.set(it) },
                    enabled = webgpuDarkMode,
                    icon = Icons.Outlined.Tune,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = darkModeChunkRange,
                    valueRange = ReaderPreferences.WEBGPU_DARK_MODE_CHUNK_RANGE_MIN..ReaderPreferences.WEBGPU_DARK_MODE_CHUNK_RANGE_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_dark_mode_chunk_range),
                    valueString = "%.2f".format(darkModeChunkRange / 100f),
                    onValueChanged = { darkModeChunkRangePref.set(it) },
                    enabled = webgpuDarkMode,
                    icon = Icons.Outlined.GridView,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webgpuArtCnnUpscaler(),
                    title = stringResource(KMR.strings.pref_webgpu_artcnn_upscaler),
                    subtitle = stringResource(KMR.strings.pref_webgpu_artcnn_upscaler_summary),
                    icon = Icons.Outlined.AutoAwesome,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webgpuFastRender(),
                    title = stringResource(KMR.strings.pref_webgpu_fast_render),
                    subtitle = stringResource(KMR.strings.pref_webgpu_fast_render_summary),
                    icon = Icons.Outlined.Bolt,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = brightness,
                    valueRange = ReaderPreferences.WEBGPU_BRIGHTNESS_MIN..ReaderPreferences.WEBGPU_BRIGHTNESS_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_brightness),
                    valueString = "$brightness%",
                    onValueChanged = { brightnessPref.set(it) },
                    icon = Icons.Outlined.BrightnessMedium,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = contrast,
                    valueRange = ReaderPreferences.WEBGPU_CONTRAST_MIN..ReaderPreferences.WEBGPU_CONTRAST_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_contrast),
                    valueString = numberFormat.format(contrast / 100f),
                    onValueChanged = { contrastPref.set(it) },
                    icon = Icons.Outlined.Contrast,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = sharpen,
                    valueRange = ReaderPreferences.WEBGPU_SHARPEN_MIN..ReaderPreferences.WEBGPU_SHARPEN_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_sharpen),
                    subtitle = stringResource(KMR.strings.pref_webgpu_sharpen_summary),
                    valueString = numberFormat.format(sharpen / 100f),
                    onValueChanged = { sharpenPref.set(it) },
                    icon = Icons.Outlined.BlurOn,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(KMR.strings.pref_webgpu_filter_presets),
                    subtitle = stringResource(KMR.strings.pref_webgpu_filter_presets_summary),
                    icon = Icons.Outlined.Palette,
                    onClick = { showPresetDialog = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = hlgPref,
                    title = stringResource(KMR.strings.pref_webgpu_hlg),
                    subtitle = stringResource(KMR.strings.pref_webgpu_hlg_summary),
                    icon = Icons.Outlined.HdrOn,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = hlgExposure,
                    valueRange = ReaderPreferences.WEBGPU_HLG_EXPOSURE_MIN..ReaderPreferences.WEBGPU_HLG_EXPOSURE_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_hlg_exposure),
                    valueString = "%.2f EV".format(hlgExposure / 100f),
                    onValueChanged = { hlgExposurePref.set(it) },
                    enabled = hlg,
                    icon = Icons.Outlined.Exposure,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = lutPresetPref,
                    entries = ReaderPreferences.webgpuLutPresets
                        .associateWith { stringResource(lutPresetTitle(it)) }
                        .toImmutableMap(),
                    title = stringResource(KMR.strings.pref_webgpu_lut_preset),
                    icon = Icons.Outlined.ColorLens,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = lutIntensity,
                    valueRange = ReaderPreferences.WEBGPU_LUT_INTENSITY_MIN..ReaderPreferences.WEBGPU_LUT_INTENSITY_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_lut_intensity),
                    valueString = "$lutIntensity%",
                    onValueChanged = { lutIntensityPref.set(it) },
                    enabled = lutPreset != "none",
                    icon = Icons.Outlined.Gradient,
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = readerPreferences.webgpuLutCustomPath(),
                    title = stringResource(KMR.strings.pref_webgpu_lut_custom_path),
                    subtitle = stringResource(KMR.strings.pref_webgpu_lut_custom_path_summary),
                    enabled = lutPreset == "custom",
                    validator = { true },
                    icon = Icons.Outlined.FolderOpen,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webgpuEinkPreset(),
                    title = stringResource(KMR.strings.pref_webgpu_eink_preset),
                    subtitle = stringResource(KMR.strings.pref_webgpu_eink_preset_summary),
                    icon = Icons.Outlined.InvertColors,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = preloadAhead,
                    valueRange = ReaderPreferences.WEBGPU_PRELOAD_AHEAD_MIN..ReaderPreferences.WEBGPU_PRELOAD_AHEAD_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_preload_ahead),
                    valueString = "$preloadAhead",
                    onValueChanged = { preloadAheadPref.set(it) },
                    icon = Icons.Outlined.FastForward,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = preloadBehind,
                    valueRange = ReaderPreferences.WEBGPU_PRELOAD_BEHIND_MIN..ReaderPreferences.WEBGPU_PRELOAD_BEHIND_MAX,
                    title = stringResource(KMR.strings.pref_webgpu_preload_behind),
                    valueString = "$preloadBehind",
                    onValueChanged = { preloadBehindPref.set(it) },
                    icon = Icons.Outlined.FastRewind,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.transitionAnimation(),
                    entries = ReaderPreferences.TransitionAnimation.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_transition_animation),
                    icon = Icons.Outlined.Animation,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.transitionAnimationDual(),
                    entries = (
                        ReaderPreferences.TransitionAnimation.entries - ReaderPreferences.TransitionAnimation.FLIP_LEFT -
                            ReaderPreferences.TransitionAnimation.FLIP_RIGHT
                        )
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_transition_animation_dual),
                    icon = Icons.Outlined.AutoStories,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.cutoutMode(),
                    entries = ReaderPreferences.CutoutMode.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_cutout_mode),
                    icon = Icons.Outlined.FitScreen,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.cutoutModeDual(),
                    entries = ReaderPreferences.CutoutMode.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_cutout_mode_dual),
                    icon = Icons.Outlined.Devices,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = continuousMinWidth,
                    valueRange = 1..100,
                    title = stringResource(MR.strings.pref_continuous_minwidth),
                    valueString = numberFormat.format(continuousMinWidth / 100f),
                    onValueChanged = { continuousMinWidthPref.set(it) },
                    icon = Icons.Outlined.Straighten,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = continuousGap,
                    valueRange = 1..100,
                    title = stringResource(MR.strings.pref_continuous_gap),
                    valueString = numberFormat.format(continuousGap / 100f),
                    onValueChanged = { continuousGapPref.set(it) },
                    icon = Icons.Outlined.SpaceBar,
                ),
            ).addingAll(debugItems),
        )
    }
    // Mihon <--

    @Composable
    private fun getNavigationGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val readWithVolumeKeysPref = readerPreferences.readWithVolumeKeys()
        val readWithVolumeKeys by readWithVolumeKeysPref.collectAsState()
        // KMK -->
        val controllerScrollSpeedPref = readerPreferences.controllerScrollSpeed()
        val controllerScrollSpeed by controllerScrollSpeedPref.collectAsState()
        // KMK <--
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_reader_navigation),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readWithVolumeKeysPref,
                    title = stringResource(MR.strings.pref_read_with_volume_keys),
                    icon = Icons.AutoMirrored.Outlined.VolumeUp,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.readWithVolumeKeysInverted(),
                    title = stringResource(MR.strings.pref_read_with_volume_keys_inverted),
                    enabled = readWithVolumeKeys,
                    icon = Icons.Outlined.SwapVert,
                ),
                // KMK -->
                Preference.PreferenceItem.SliderPreference(
                    value = controllerScrollSpeed,
                    valueRange = ReaderPreferences.CONTROLLER_SCROLL_SPEED_MIN..ReaderPreferences.CONTROLLER_SCROLL_SPEED_MAX,
                    title = stringResource(KMR.strings.pref_controller_scroll_speed),
                    valueString = controllerScrollSpeed.toString(),
                    onValueChanged = { controllerScrollSpeedPref.set(it) },
                    icon = Icons.Outlined.SportsEsports,
                ),
                // KMK <--
            ),
        )
    }

    @Composable
    private fun getActionsGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_reader_actions),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.readWithLongTap(),
                    title = stringResource(MR.strings.pref_read_with_long_tap),
                    icon = Icons.Outlined.TouchApp,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.folderPerManga(),
                    title = stringResource(MR.strings.pref_create_folder_per_manga),
                    subtitle = stringResource(MR.strings.pref_create_folder_per_manga_summary),
                    icon = Icons.Outlined.CreateNewFolder,
                ),
            ),
        )
    }

    // SY -->
    @Composable
    private fun getPageDownloadingGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(SYMR.strings.page_downloading),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.preloadSize(),
                    entries = persistentMapOf(
                        4 to stringResource(SYMR.strings.reader_preload_amount_4_pages),
                        6 to stringResource(SYMR.strings.reader_preload_amount_6_pages),
                        8 to stringResource(SYMR.strings.reader_preload_amount_8_pages),
                        10 to stringResource(SYMR.strings.reader_preload_amount_10_pages),
                        12 to stringResource(SYMR.strings.reader_preload_amount_12_pages),
                        14 to stringResource(SYMR.strings.reader_preload_amount_14_pages),
                        16 to stringResource(SYMR.strings.reader_preload_amount_16_pages),
                        20 to stringResource(SYMR.strings.reader_preload_amount_20_pages),
                    ),
                    title = stringResource(SYMR.strings.reader_preload_amount),
                    subtitle = stringResource(SYMR.strings.reader_preload_amount_summary),
                    icon = Icons.Outlined.Downloading,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.readerThreads(),
                    title = stringResource(SYMR.strings.download_threads),
                    subtitle = stringResource(SYMR.strings.download_threads_summary),
                    entries = List(5) { it }.associateWith { it.toString() }.toImmutableMap(),
                    icon = Icons.Outlined.Queue,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.cacheSize(),
                    title = stringResource(SYMR.strings.reader_cache_size),
                    subtitle = stringResource(SYMR.strings.reader_cache_size_summary),
                    entries = persistentMapOf(
                        "50" to "50 MB",
                        "75" to "75 MB",
                        "100" to "100 MB",
                        "150" to "150 MB",
                        "250" to "250 MB",
                        "500" to "500 MB",
                        "750" to "750 MB",
                        "1000" to "1 GB",
                        "1500" to "1.5 GB",
                        "2000" to "2 GB",
                        "2500" to "2.5 GB",
                        "3000" to "3 GB",
                        "3500" to "3.5 GB",
                        "4000" to "4 GB",
                        "4500" to "4.5 GB",
                        "5000" to "5 GB",
                    ),
                    icon = Icons.Outlined.Storage,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.aggressivePageLoading(),
                    title = stringResource(SYMR.strings.aggressively_load_pages),
                    subtitle = stringResource(SYMR.strings.aggressively_load_pages_summary),
                    icon = Icons.Outlined.Bolt,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.readerInstantRetry(),
                    title = stringResource(SYMR.strings.skip_queue_on_retry),
                    subtitle = stringResource(SYMR.strings.skip_queue_on_retry_summary),
                    icon = Icons.Outlined.Replay,
                ),
            ),
        )
    }
    // SY <--
}
