package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Downloading
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.SwipeRight
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.util.fastMap
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavKey
import eu.kanade.presentation.category.hierarchicalVisualName
import eu.kanade.presentation.category.sortedByHierarchy
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceDependency
import eu.kanade.presentation.more.settings.widget.TriStateListDialog
import eu.kanade.tachiyomi.data.coil.MangaCoverMetadata
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.SortTagRoute
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.library.model.GroupLibraryMode
import tachiyomi.domain.library.model.SubcategoryUpdateScope
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_CHARGING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_NETWORK_NOT_METERED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_HAS_UNREAD
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_NON_COMPLETED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_NON_READ
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MANGA_OUTSIDE_RELEASE_PERIOD
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_EXISTING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.MARK_DUPLICATE_CHAPTER_READ_NEW
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsLibraryRoute : NavKey, SearchableRoute {
    @Suppress("unused")
    @Composable
    @ReadOnlyComposable
    override fun getTitleRes() = MR.strings.pref_category_library

    @Composable
    override fun getPreferences(): List<Preference> {
        val getCategories = remember { globalAppGraph.getCategories }
        val libraryPreferences = remember { globalAppGraph.libraryPreferences }
        val allCategories by getCategories.subscribe().collectAsState(initial = emptyList())

        return listOf(
            getCategoriesGroup(LocalBackStack.current, allCategories, libraryPreferences),
            getGlobalUpdateGroup(allCategories, libraryPreferences),
            getBehaviorGroup(libraryPreferences),
            // SY -->
            getSortingCategory(LocalBackStack.current, libraryPreferences),
            // SY <--
        )
    }

    @Composable
    private fun getCategoriesGroup(
        backStack: androidx.navigation3.runtime.NavBackStack<androidx.navigation3.runtime.NavKey>,
        allCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val userCategoriesCount = allCategories.filterNot(Category::isSystemCategory).size

        // For default category
        // KMK -->
        val orderedCategories = allCategories.sortedByHierarchy()
        val ids = listOf(libraryPreferences.defaultCategory().defaultValue()) +
            orderedCategories.fastMap { it.id.toInt() }
        val labels = listOf(stringResource(MR.strings.default_category_summary)) +
            orderedCategories.fastMap { it.hierarchicalVisualName }
        // KMK <--

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.categories),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.action_edit_categories),
                    subtitle = pluralStringResource(
                        MR.plurals.num_categories,
                        count = userCategoriesCount,
                        userCategoriesCount,
                    ),
                    icon = Icons.Outlined.Edit,
                    onClick = { backStack.add(CategoryRoute) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.defaultCategory(),
                    entries = ids.zip(labels).toMap().toImmutableMap(),
                    title = stringResource(MR.strings.default_category),
                    icon = Icons.Outlined.Bookmark,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.categorizedDisplaySettings(),
                    title = stringResource(MR.strings.categorized_display_settings),
                    onValueChanged = {
                        if (!it) {
                            scope.launch {
                                globalAppGraph.resetCategoryFlags.await()
                            }
                        }
                        true
                    },
                    icon = Icons.Outlined.Widgets,
                ),
            ),
        )
    }

    @Composable
    private fun getGlobalUpdateGroup(
        allCategories: List<Category>,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current

        val autoUpdateIntervalPref = libraryPreferences.autoUpdateInterval()
        val autoUpdateCategoriesPref = libraryPreferences.updateCategories()
        val autoUpdateCategoriesExcludePref = libraryPreferences.updateCategoriesExclude()

        val autoUpdateInterval by autoUpdateIntervalPref.collectAsState()

        val included by autoUpdateCategoriesPref.collectAsState()
        val excluded by autoUpdateCategoriesExcludePref.collectAsState()
        var showCategoriesDialog by rememberSaveable { mutableStateOf(false) }
        if (showCategoriesDialog) {
            // KMK -->
            val orderedCategories = allCategories.sortedByHierarchy()
            // KMK <--
            TriStateListDialog(
                title = stringResource(MR.strings.categories),
                message = stringResource(MR.strings.pref_library_update_categories_details),
                items = orderedCategories,
                initialChecked = included.mapNotNull { id -> allCategories.find { it.id.toString() == id } },
                initialInversed = excluded.mapNotNull { id -> allCategories.find { it.id.toString() == id } },
                // KMK -->
                itemLabel = { it.hierarchicalVisualName },
                // KMK <--
                onDismissRequest = { showCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    autoUpdateCategoriesPref.set(newIncluded.map { it.id.toString() }.toSet())
                    autoUpdateCategoriesExcludePref.set(newExcluded.map { it.id.toString() }.toSet())
                    showCategoriesDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_library_update),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = autoUpdateIntervalPref,
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.update_never),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        72 to stringResource(MR.strings.update_72hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_library_update_interval),
                    icon = Icons.Outlined.Schedule,
                    onValueChanged = {
                        LibraryUpdateJob.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateDeviceRestrictions(),
                    entries = persistentMapOf(
                        DEVICE_ONLY_ON_WIFI to stringResource(MR.strings.connected_to_wifi),
                        DEVICE_NETWORK_NOT_METERED to stringResource(MR.strings.network_not_metered),
                        DEVICE_CHARGING to stringResource(MR.strings.charging),
                    ),
                    title = stringResource(MR.strings.pref_library_update_restriction),
                    subtitle = stringResource(MR.strings.restrictions),
                    icon = Icons.Outlined.CheckBox,
                    enabled = autoUpdateInterval > 0,
                    onValueChanged = {
                        // Post to event looper to allow the preference to be updated.
                        ContextCompat.getMainExecutor(context).execute { LibraryUpdateJob.setupTask(context) }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.categories),
                    subtitle = getCategoriesLabel(
                        allCategories = allCategories,
                        included = included,
                        excluded = excluded,
                    ),
                    icon = Icons.Outlined.Category,
                    onClick = { showCategoriesDialog = true },
                ),
                // SY -->
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.groupLibraryUpdateType(),
                    entries = persistentMapOf(
                        GroupLibraryMode.GLOBAL to stringResource(SYMR.strings.library_group_updates_global),
                        GroupLibraryMode.ALL_BUT_UNGROUPED to
                            stringResource(SYMR.strings.library_group_updates_all_but_ungrouped),
                        GroupLibraryMode.ALL to stringResource(SYMR.strings.library_group_updates_all),
                    ),
                    title = stringResource(SYMR.strings.library_group_updates),
                    icon = Icons.Outlined.Update,
                ),
                // SY <--
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoUpdateMetadata(),
                    title = stringResource(MR.strings.pref_library_update_refresh_metadata),
                    subtitle = stringResource(MR.strings.pref_library_update_refresh_metadata_summary),
                    icon = Icons.Outlined.Autorenew,
                ),
                // KMK -->
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.subcategoryUpdateScope(),
                    entries = persistentMapOf(
                        SubcategoryUpdateScope.WHOLE_CATEGORY to
                            stringResource(KMR.strings.pref_subcategory_update_scope_whole_category),
                        SubcategoryUpdateScope.SUBCATEGORY_ONLY to
                            stringResource(KMR.strings.pref_subcategory_update_scope_subcategory_only),
                    ),
                    title = stringResource(KMR.strings.pref_subcategory_update_scope),
                    icon = Icons.Outlined.CreateNewFolder,
                ),
                // KMK <--
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.autoUpdateMangaRestrictions(),
                    entries = persistentMapOf(
                        MANGA_HAS_UNREAD to stringResource(MR.strings.pref_update_only_completely_read),
                        MANGA_NON_READ to stringResource(MR.strings.pref_update_only_started),
                        MANGA_NON_COMPLETED to stringResource(MR.strings.pref_update_only_non_completed),
                        MANGA_OUTSIDE_RELEASE_PERIOD to stringResource(MR.strings.pref_update_only_in_release_period),
                    ),
                    title = stringResource(MR.strings.pref_library_update_smart_update),
                    icon = Icons.Outlined.AutoFixHigh,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.newShowUpdatesCount(),
                    title = stringResource(MR.strings.pref_library_update_show_tab_badge),
                    icon = Icons.Outlined.Bookmarks,
                ),
                // KMK -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.showUpdatingProgressBanner(),
                    title = stringResource(KMR.strings.pref_show_updating_progress_banner),
                    icon = Icons.Outlined.Downloading,
                ),
                // KMK <--
            ),
        )
    }

    @Composable
    private fun getBehaviorGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val uiPreferences = remember { globalAppGraph.uiPreferences }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_behavior),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeToStartAction(),
                    entries = persistentMapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(MR.strings.action_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                        LibraryPreferences.ChapterSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(MR.strings.pref_chapter_swipe_start),
                    icon = Icons.Outlined.SwipeLeft,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = libraryPreferences.swipeToEndAction(),
                    entries = persistentMapOf(
                        LibraryPreferences.ChapterSwipeAction.Disabled to
                            stringResource(MR.strings.disabled),
                        LibraryPreferences.ChapterSwipeAction.ToggleBookmark to
                            stringResource(MR.strings.action_bookmark),
                        LibraryPreferences.ChapterSwipeAction.ToggleRead to
                            stringResource(MR.strings.action_mark_as_read),
                        LibraryPreferences.ChapterSwipeAction.Download to
                            stringResource(MR.strings.action_download),
                    ),
                    title = stringResource(MR.strings.pref_chapter_swipe_end),
                    icon = Icons.Outlined.SwipeRight,
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    preference = libraryPreferences.markDuplicateReadChapterAsRead(),
                    entries = persistentMapOf(
                        MARK_DUPLICATE_CHAPTER_READ_EXISTING to
                            stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_existing),
                        MARK_DUPLICATE_CHAPTER_READ_NEW to
                            stringResource(MR.strings.pref_mark_duplicate_read_chapter_read_new),
                    ),
                    title = stringResource(MR.strings.pref_mark_duplicate_read_chapter_read),
                    icon = Icons.Outlined.ContentCopy,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hideMissingChapters(),
                    title = stringResource(MR.strings.pref_hide_missing_chapter_indicators),
                    icon = Icons.Outlined.VisibilityOff,
                ),
                // KMK -->
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.showEmptyCategoriesSearch(),
                    title = stringResource(KMR.strings.pref_show_empty_categories_search),
                    icon = Icons.Outlined.Search,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.subcategoryFolderLayout(),
                    title = stringResource(KMR.strings.pref_subcategory_folder_layout),
                    subtitle = stringResource(KMR.strings.pref_subcategory_folder_layout_summary),
                    icon = Icons.Outlined.FolderSpecial,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.hideSubcategoryAllChip(),
                    title = stringResource(KMR.strings.pref_hide_subcategory_all_chip),
                    icon = Icons.Outlined.FilterList,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.fetchMetadataOnAdd(),
                    title = stringResource(KMR.strings.pref_fetch_manga_metadata_on_add),
                    subtitle = stringResource(KMR.strings.pref_fetch_manga_metadata_on_add_description),
                    icon = Icons.Outlined.Sync,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.fetchChaptersOnAdd(),
                    title = stringResource(KMR.strings.pref_fetch_manga_chapters_on_add),
                    subtitle = stringResource(KMR.strings.pref_fetch_manga_chapters_on_add_description),
                    icon = Icons.Outlined.LibraryAdd,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.librarySearchAstEnabled(),
                    title = stringResource(KMR.strings.pref_library_search_ast),
                    subtitle = stringResource(KMR.strings.pref_library_search_ast_summary),
                    icon = Icons.AutoMirrored.Outlined.PlaylistAddCheck,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.preloadLibraryColor(),
                    title = stringResource(KMR.strings.preload_library_cover_color),
                    subtitle = stringResource(KMR.strings.preload_library_cover_color_summary),
                    icon = Icons.Outlined.Palette,
                    onValueChanged = { enabled ->
                        if (enabled) {
                            scope.launchNonCancellable {
                                withUIContext {
                                    context.toast(KMR.strings.preload_library_cover_color_start)
                                }
                                val processed = withContext(Dispatchers.IO) {
                                    val favorites = globalAppGraph.getFavorites.await()
                                    val coverCache = globalAppGraph.coverCache
                                    val onlyDominantColor = !uiPreferences.themeCoverBased().get()
                                    var count = 0
                                    for (manga in favorites) {
                                        val file = coverCache.getCustomCoverFile(manga.id).takeIf { it.exists() }
                                            ?: coverCache.getCoverFile(manga.thumbnailUrl)?.takeIf { it.exists() }
                                        if (file != null) {
                                            val extracted = MangaCoverMetadata.setRatioAndColors(
                                                mangaCover = manga.asMangaCover(),
                                                ogFile = file,
                                                onlyDominantColor = onlyDominantColor,
                                            )
                                            if (extracted) {
                                                count++
                                            }
                                        }
                                    }
                                    MangaCoverMetadata.savePrefsAndAwait()
                                    count
                                }
                                withUIContext {
                                    context.toast(
                                        context.stringResource(KMR.strings.preload_library_cover_color_done, processed),
                                    )
                                }
                            }
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateMangaTitles(),
                    title = stringResource(MR.strings.pref_update_library_manga_titles),
                    subtitle = stringResource(MR.strings.pref_update_library_manga_titles_summary),
                    icon = Icons.Outlined.Title,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.smartScanlatorMerge(),
                    title = stringResource(KMR.strings.pref_smart_scanlator_merge),
                    subtitle = stringResource(KMR.strings.pref_smart_scanlator_merge_summary),
                    icon = Icons.Outlined.Merge,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.showSmartScanlatorInDetails(),
                    title = stringResource(KMR.strings.pref_show_smart_scanlator_details),
                    subtitle = stringResource(KMR.strings.pref_show_smart_scanlator_details_summary),
                    dependsOn = PreferenceDependency(libraryPreferences.smartScanlatorMerge()),
                    icon = Icons.Outlined.AutoAwesome,
                ),
                // KMK <--
            ),
        )
    }

    // SY -->
    @Composable
    fun getSortingCategory(backStack: androidx.navigation3.runtime.NavBackStack<androidx.navigation3.runtime.NavKey>, libraryPreferences: LibraryPreferences): Preference.PreferenceGroup {
        val tagCount by libraryPreferences.sortTagsForLibrary().collectAsState()
        return Preference.PreferenceGroup(
            stringResource(SYMR.strings.pref_sorting_settings),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(SYMR.strings.pref_tag_sorting),
                    subtitle = pluralStringResource(SYMR.plurals.pref_tag_sorting_desc, tagCount.size, tagCount.size),
                    icon = Icons.AutoMirrored.Outlined.Sort,
                    onClick = {
                        backStack.add(SortTagRoute)
                    },
                ),
            ),
        )
    }
    // SY <--
}
