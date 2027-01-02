package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Panorama
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Recommend
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.fragment.app.FragmentActivity
import androidx.navigation3.runtime.NavKey
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.browse.components.labelRes
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceDependency
import eu.kanade.tachiyomi.extension.ExtensionAutoUpdateWorker
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.isShizukuInstalled
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.ExtensionStoresRoute
import mihon.core.navigation.SourceCategoryRoute
import mihon.core.navigation.util.LocalBackStack
import mihon.domain.extension.model.ContentWarning
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsBrowseRoute : NavKey, SearchableRoute {
    @Suppress("unused")
    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.browse

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val backStack = LocalBackStack.current
        val uriHandler = LocalUriHandler.current

        val basePreferences = remember { globalAppGraph.basePreferences }
        val sourcePreferences = remember { globalAppGraph.sourcePreferences }
        val getExtensionStoreCountAsFlow = remember { globalAppGraph.getExtensionStoreCountAsFlow }
        val trustExtension = remember { globalAppGraph.trustExtension }

        val reposCount by getExtensionStoreCountAsFlow().collectAsState(0)
        val extensionInstallerPref = basePreferences.extensionInstaller()
        var shizukuMissing by rememberSaveable { mutableStateOf(false) }
        val autoUpdatePref = sourcePreferences.extensionAutoUpdate()
        val autoUpdateIntervalPref = sourcePreferences.extensionAutoUpdateInterval()
        val autoUpdateSupported = sourcePreferences.extensionAutoUpdateSupported()

        // SY -->
        val uiPreferences = remember { globalAppGraph.uiPreferences }
        val relatedMangasEnabled by sourcePreferences.relatedMangas().collectAsState()
        val expandRelatedMangas by uiPreferences.expandRelatedMangas().collectAsState()
        // SY <--

        if (shizukuMissing) {
            val dismiss = { shizukuMissing = false }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(text = stringResource(MR.strings.ext_installer_shizuku)) },
                text = { Text(text = stringResource(MR.strings.ext_installer_shizuku_unavailable_dialog)) },
                dismissButton = {
                    TextButton(onClick = dismiss) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            dismiss()
                            uriHandler.openUri("https://shizuku.rikka.app/download")
                        },
                    ) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                },
            )
        }

        return listOf(
            // SY -->
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = persistentListOf(
                    run {
                        val count by sourcePreferences.sourcesTabCategories().collectAsState()
                        Preference.PreferenceItem.TextPreference(
                            title = stringResource(MR.strings.action_edit_categories),
                            subtitle = pluralStringResource(MR.plurals.num_categories, count.size, count.size),
                            icon = Icons.Outlined.Edit,
                            onClick = {
                                backStack.add(SourceCategoryRoute)
                            },
                        )
                    },
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.sourcesTabCategoriesFilter(),
                        title = stringResource(SYMR.strings.pref_source_source_filtering),
                        subtitle = stringResource(SYMR.strings.pref_source_source_filtering_summery),
                        icon = Icons.Outlined.FilterAlt,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.useNewSourceNavigation(),
                        title = stringResource(SYMR.strings.pref_source_navigation),
                        subtitle = stringResource(SYMR.strings.pref_source_navigation_summery),
                        icon = Icons.Outlined.SwapHoriz,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.allowLocalSourceHiddenFolders(),
                        title = stringResource(SYMR.strings.pref_local_source_hidden_folders),
                        subtitle = stringResource(SYMR.strings.pref_local_source_hidden_folders_summery),
                        icon = Icons.Outlined.FolderOpen,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryItems(),
                        title = stringResource(MR.strings.pref_hide_in_library_items),
                        icon = Icons.Outlined.VisibilityOff,
                    ),
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.usePanoramaCoverFlow(),
                        title = stringResource(KMR.strings.pref_panorama_cover_flow),
                        subtitle = stringResource(KMR.strings.pref_panorama_cover_flow_summary),
                        icon = Icons.Outlined.Panorama,
                    ),
                    // KMK <--
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.expandFilters(),
                        title = stringResource(SYMR.strings.toggle_expand_search_filters),
                        icon = Icons.Outlined.FilterList,
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(KMR.strings.pref_category_suggestions_discovery),
                preferenceItems = persistentListOf(
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.relatedMangas(),
                        title = stringResource(KMR.strings.pref_source_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_source_related_mangas_summary),
                        icon = Icons.Outlined.Recommend,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.expandRelatedMangas(),
                        title = stringResource(KMR.strings.pref_expand_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_expand_related_mangas_summary),
                        dependsOn = PreferenceDependency(sourcePreferences.relatedMangas()),
                        icon = Icons.Outlined.UnfoldMore,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.relatedMangasInOverflow(),
                        dependsOn = PreferenceDependency(uiPreferences.expandRelatedMangas(), invert = true),
                        enabled = relatedMangasEnabled && !expandRelatedMangas,
                        title = stringResource(KMR.strings.put_related_mangas_in_overflow),
                        subtitle = stringResource(KMR.strings.put_related_mangas_in_overflow_summary),
                        icon = Icons.Outlined.MoreVert,
                    ),
                    // KMK --> The scanlator-priority entry, beside the Suggestions switch it is
                    // modelled on: both move a details-page entry into the toolbar overflow, and
                    // the first one also hides it entirely.
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showScanlatorPriority(),
                        title = stringResource(KMR.strings.pref_show_scanlator_priority),
                        subtitle = stringResource(KMR.strings.pref_show_scanlator_priority_summary),
                        icon = Icons.Outlined.PriorityHigh,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.scanlatorPriorityInOverflow(),
                        dependsOn = PreferenceDependency(uiPreferences.showScanlatorPriority()),
                        title = stringResource(KMR.strings.put_scanlator_priority_in_overflow),
                        subtitle = stringResource(KMR.strings.put_scanlator_priority_in_overflow_summary),
                        icon = Icons.Outlined.MoreVert,
                    ),
                    // KMK <--
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showHomeOnRelatedMangas(),
                        title = stringResource(KMR.strings.pref_show_home_on_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_show_home_on_related_mangas_summary),
                        dependsOn = PreferenceDependency(sourcePreferences.relatedMangas()),
                        icon = Icons.Outlined.Home,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showSequelPrequel(),
                        title = stringResource(KMR.strings.pref_sequel_prequel),
                        subtitle = stringResource(KMR.strings.pref_sequel_prequel_summary),
                        icon = Icons.Outlined.AutoStories,
                    ),
                    // KMK <--
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(SYMR.strings.feed),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.hideFeedTab(),
                        title = stringResource(SYMR.strings.pref_hide_feed),
                        icon = Icons.Outlined.DynamicFeed,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.feedTabInFront(),
                        title = stringResource(SYMR.strings.pref_feed_position),
                        subtitle = stringResource(SYMR.strings.pref_feed_position_summery),
                        dependsOn = PreferenceDependency(uiPreferences.hideFeedTab(), invert = true),
                        icon = Icons.Outlined.VerticalAlignTop,
                    ),
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryFeedItems(),
                        title = stringResource(MR.strings.pref_hide_in_library_items),
                        icon = Icons.Outlined.VisibilityOff,
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.feedEnhancements(),
                        title = stringResource(KMR.strings.feed_enhancements),
                        subtitle = stringResource(KMR.strings.feed_enhancements_summary),
                        icon = Icons.Outlined.AutoAwesome,
                    ),
                    // KMK <--
                ),
            ),
            // SY <--
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_extensions),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.MultiSelectListPreference(
                        preference = sourcePreferences.enabledContentWarnings(),
                        entries = ContentWarning.entries
                            .associate { it to stringResource(it.labelRes) }
                            .toImmutableMap(),
                        title = stringResource(MR.strings.pref_allowed_content_warnings),
                        icon = Icons.Outlined.Warning,
                        onValueChanged = { newValue ->
                            // KMK -->
                            val added = newValue - sourcePreferences.enabledContentWarnings().get()
                            if (added.any { it != ContentWarning.SAFE }) {
                                (context as FragmentActivity).authenticate(
                                    title = context.stringResource(MR.strings.pref_allowed_content_warnings),
                                )
                            } else {
                                true
                            }
                            // KMK <--
                        },
                    ),
                    Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.content_warnings_info)),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.extensionStores),
                        subtitle = pluralStringResource(MR.plurals.num_repos, reposCount.toInt(), reposCount),
                        icon = Icons.Outlined.Store,
                        onClick = {
                            backStack.add(ExtensionStoresRoute())
                        },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(KMR.strings.pref_novel_plugins),
                        subtitle = stringResource(KMR.strings.pref_novel_plugins_summary),
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        onClick = { backStack.add(SettingsNovelPluginsRoute) },
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = extensionInstallerPref,
                        entries = extensionInstallerPref.entries
                            .associateWith { stringResource(it.titleRes) }
                            .toImmutableMap(),
                        title = stringResource(MR.strings.ext_installer_pref),
                        icon = Icons.Outlined.InstallMobile,
                        onValueChanged = {
                            if (it == BasePreferences.ExtensionInstaller.SHIZUKU &&
                                !context.isShizukuInstalled
                            ) {
                                shizukuMissing = true
                                false
                            } else {
                                true
                            }
                        },
                    ),
                    // KMK -->
                    Preference.PreferenceItem.InfoPreference(stringResource(KMR.strings.pref_private_installer_warning)),
                    // KMK <--
                    Preference.PreferenceItem.SwitchPreference(
                        preference = autoUpdatePref,
                        title = stringResource(KMR.strings.pref_auto_update_extensions),
                        subtitle = stringResource(
                            if (autoUpdateSupported) {
                                KMR.strings.pref_auto_update_extensions_summary
                            } else {
                                KMR.strings.pref_auto_update_extensions_unsupported
                            },
                        ),
                        enabled = autoUpdateSupported,
                        icon = Icons.Outlined.SystemUpdate,
                        onValueChanged = {
                            ExtensionAutoUpdateWorker.schedule(context)
                            true
                        },
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = autoUpdateIntervalPref,
                        entries = persistentMapOf(
                            6 to stringResource(KMR.strings.update_6hour),
                            12 to stringResource(MR.strings.update_12hour),
                            24 to stringResource(MR.strings.update_24hour),
                            168 to stringResource(MR.strings.update_weekly),
                        ),
                        title = stringResource(MR.strings.pref_library_update_interval),
                        enabled = autoUpdateSupported,
                        icon = Icons.Outlined.Schedule,
                        onValueChanged = {
                            ExtensionAutoUpdateWorker.schedule(context)
                            true
                        },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.ext_revoke_trust),
                        icon = Icons.Outlined.GppBad,
                        onClick = {
                            trustExtension.revokeAll()
                            context.toast(MR.strings.requires_app_restart)
                        },
                    ),
                ),
            ),
        )
    }
}
