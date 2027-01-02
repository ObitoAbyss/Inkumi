package eu.kanade.presentation.more.settings.screen

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import androidx.navigation3.runtime.NavKey
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.data.library.MetadataUpdateJob
import eu.kanade.tachiyomi.util.CrashLogUtil
import eu.kanade.tachiyomi.util.system.powerManager
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.DebugInfoRoute
import mihon.core.navigation.LogViewerRoute
import mihon.core.navigation.OnboardingRoute
import mihon.core.navigation.util.LocalBackStack
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

@Serializable
data object SettingsAdvancedRoute : NavKey, SearchableRoute {
    @Suppress("unused")
    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_advanced

    @Composable
    override fun getPreferences(): List<Preference> {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val backStack = LocalBackStack.current

        val networkPreferences = remember { globalAppGraph.networkPreferences }
        val libraryPreferences = remember { globalAppGraph.libraryPreferences }

        return listOf(
            Preference.PreferenceGroup(
                title = stringResource(KMR.strings.pref_category_diagnostics),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_dump_crash_logs),
                        subtitle = stringResource(MR.strings.pref_dump_crash_logs_summary),
                        icon = Icons.Outlined.Share,
                        onClick = {
                            scope.launch {
                                CrashLogUtil(context).dumpLogs()
                            }
                        },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_debug_info),
                        icon = Icons.Outlined.Info,
                        onClick = { backStack.add(DebugInfoRoute) },
                    ),
                    // KMK --> Local-only source/extensions health (#98)
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(KMR.strings.pref_source_health),
                        subtitle = stringResource(KMR.strings.pref_source_health_summary),
                        icon = Icons.Outlined.HealthAndSafety,
                        onClick = { backStack.add(SettingsSourceHealthRoute) },
                    ),
                    // KMK <--
                    // KMK --> In-app log viewer + clear-logs action
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(KMR.strings.pref_log_viewer),
                        subtitle = stringResource(KMR.strings.pref_log_viewer_summary),
                        icon = Icons.AutoMirrored.Outlined.Article,
                        onClick = { backStack.add(LogViewerRoute) },
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(KMR.strings.pref_clear_logs),
                        icon = Icons.Outlined.DeleteSweep,
                        onClick = {
                            scope.launch {
                                // Disk I/O + logcat -c: keep it off the main thread.
                                val result = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                    eu.kanade.tachiyomi.util.CrashLogUtil(context).clearLogs()
                                }
                                context.toast(result)
                            }
                        },
                    ),
                    // KMK <--
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.pref_onboarding_guide),
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        onClick = { backStack.add(OnboardingRoute) },
                    ),
                ),
            ),
            getBackgroundActivityGroup(),
            getNetworkGroup(networkPreferences = networkPreferences),
            getLibraryGroup(libraryPreferences = libraryPreferences),
            // SY -->
            getDataSaverGroup(),
            getDeveloperToolsGroup(),
            // SY <--
        )
    }

    @Composable
    private fun getBackgroundActivityGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_background_activity),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_disable_battery_optimization),
                    subtitle = stringResource(MR.strings.pref_disable_battery_optimization_summary),
                    icon = Icons.Outlined.BatteryAlert,
                    onClick = {
                        val packageName: String = context.packageName
                        if (!context.powerManager.isIgnoringBatteryOptimizations(packageName)) {
                            try {
                                @SuppressLint("BatteryLife")
                                val intent = Intent().apply {
                                    action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                    data = "package:$packageName".toUri()
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (_: ActivityNotFoundException) {
                                context.toast(MR.strings.battery_optimization_setting_activity_not_found)
                            }
                        } else {
                            context.toast(MR.strings.battery_optimization_disabled)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Don't kill my app!",
                    subtitle = stringResource(MR.strings.about_dont_kill_my_app),
                    icon = Icons.Outlined.BugReport,
                    onClick = { uriHandler.openUri("https://dontkillmyapp.com/") },
                ),
            ),
        )
    }

    @Composable
    private fun getLibraryGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_library),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_refresh_library_covers),
                    icon = Icons.Outlined.Refresh,
                    onClick = { MetadataUpdateJob.startNow(context) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_reset_viewer_flags),
                    subtitle = stringResource(MR.strings.pref_reset_viewer_flags_summary),
                    icon = Icons.Outlined.RestartAlt,
                    onClick = {
                        scope.launchNonCancellable {
                            val success = globalAppGraph.resetViewerFlags.await()
                            withUIContext {
                                val message = if (success) {
                                    MR.strings.pref_reset_viewer_flags_success
                                } else {
                                    MR.strings.pref_reset_viewer_flags_error
                                }
                                context.toast(message)
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.disallowNonAsciiFilenames(),
                    title = stringResource(MR.strings.pref_disallow_non_ascii_filenames),
                    subtitle = stringResource(MR.strings.pref_disallow_non_ascii_filenames_details),
                    icon = Icons.Outlined.TextFields,
                ),
            ),
        )
    }
}
