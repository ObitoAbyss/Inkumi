package eu.kanade.presentation.more.settings.screen

import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterBAndW
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WebAssetOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.text.HtmlCompat
import eu.kanade.domain.source.service.SourcePreferences.DataSaver
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceDependency
import eu.kanade.presentation.more.settings.framework.toItems
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.PREF_DOH_360
import eu.kanade.tachiyomi.network.PREF_DOH_ADGUARD
import eu.kanade.tachiyomi.network.PREF_DOH_ALIDNS
import eu.kanade.tachiyomi.network.PREF_DOH_CLOUDFLARE
import eu.kanade.tachiyomi.network.PREF_DOH_CONTROLD
import eu.kanade.tachiyomi.network.PREF_DOH_DNSPOD
import eu.kanade.tachiyomi.network.PREF_DOH_GOOGLE
import eu.kanade.tachiyomi.network.PREF_DOH_NJALLA
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD101
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD9
import eu.kanade.tachiyomi.network.PREF_DOH_SHECAN
import eu.kanade.tachiyomi.util.system.isDebugBuildType
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.toast
import exh.debug.SettingsDebugRoute
import exh.log.EHLogLevel
import exh.util.toAnnotatedString
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.globalAppGraph
import mihon.core.navigation.util.LocalBackStack
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.io.File
import tachiyomi.core.common.preference.Preference as BasePreference

@Composable
internal fun getNetworkGroup(
    networkPreferences: NetworkPreferences,
): Preference.PreferenceGroup {
    val context = LocalContext.current
    val networkHelper = remember { globalAppGraph.networkHelper }
    val store = remember { globalAppGraph.preferenceStore }

    val userAgentPref = networkPreferences.defaultUserAgent()
    val userAgent by userAgentPref.collectAsState()

    // KMK --> FlareSolverr, ported from jobobby04/TachiyomiSY#1124.
    val scope = rememberCoroutineScope()
    val flareSolverrUrlPref = networkPreferences.flareSolverrUrl
    val enableFlareSolverrPref = networkPreferences.enableFlareSolverr
    val enableFlareSolverr by enableFlareSolverrPref.collectAsState()
    // KMK <--

    return Preference.PreferenceGroup(
        title = stringResource(MR.strings.label_network),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_clear_cookies),
                icon = Icons.Outlined.Cookie,
                onClick = {
                    networkHelper.cookieJar.removeAll()
                    context.toast(MR.strings.cookies_cleared)
                },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_clear_webview_data),
                icon = Icons.Outlined.WebAssetOff,
                onClick = {
                    try {
                        WebView(context).run {
                            setDefaultSettings()
                            clearCache(true)
                            clearFormData()
                            clearHistory()
                            clearSslPreferences()
                        }
                        WebStorage.getInstance().deleteAllData()
                        context.applicationInfo?.dataDir?.let {
                            File("$it/app_webview/").deleteRecursively()
                        }
                        context.toast(MR.strings.webview_data_deleted)
                    } catch (e: Throwable) {
                        context.logcat(LogPriority.ERROR, e)
                        context.toast(MR.strings.cache_delete_error)
                    }
                },
            ),
            Preference.PreferenceItem.ListPreference(
                preference = networkPreferences.dohProvider(),
                entries = persistentMapOf(
                    -1 to stringResource(MR.strings.disabled),
                    PREF_DOH_CLOUDFLARE to "Cloudflare",
                    PREF_DOH_GOOGLE to "Google",
                    PREF_DOH_ADGUARD to "AdGuard",
                    PREF_DOH_QUAD9 to "Quad9",
                    PREF_DOH_ALIDNS to "AliDNS",
                    PREF_DOH_DNSPOD to "DNSPod",
                    PREF_DOH_360 to "360",
                    PREF_DOH_QUAD101 to "Quad 101",
                    PREF_DOH_CONTROLD to "Control D",
                    PREF_DOH_NJALLA to "Njalla",
                    PREF_DOH_SHECAN to "Shecan",
                ),
                title = stringResource(MR.strings.pref_dns_over_https),
                icon = Icons.Outlined.Dns,
                onValueChanged = {
                    context.toast(MR.strings.requires_app_restart)
                    true
                },
            ),
            Preference.PreferenceItem.EditTextPreference(
                preference = userAgentPref,
                title = stringResource(MR.strings.pref_user_agent_string),
                onValueChanged = {
                    try {
                        // OkHttp checks for valid values internally
                        Headers.Builder().add("User-Agent", it)
                        context.toast(MR.strings.requires_app_restart)
                    } catch (_: IllegalArgumentException) {
                        context.toast(MR.strings.error_user_agent_string_invalid)
                        return@EditTextPreference false
                    }
                    true
                },
                icon = Icons.Outlined.Badge,
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_reset_user_agent_string),
                enabled = remember(userAgent) { userAgent != userAgentPref.defaultValue() },
                icon = Icons.Outlined.RestartAlt,
                onClick = {
                    userAgentPref.delete()
                    context.toast(MR.strings.requires_app_restart)
                },
            ),
            // KMK -->
            Preference.PreferenceItem.SwitchPreference(
                preference = enableFlareSolverrPref,
                title = stringResource(KMR.strings.pref_enable_flare_solverr),
                subtitle = stringResource(KMR.strings.pref_enable_flare_solverr_summary),
                icon = Icons.Outlined.Security,
            ),
            Preference.PreferenceItem.EditTextPreference(
                preference = flareSolverrUrlPref,
                title = stringResource(KMR.strings.pref_flare_solverr_url),
                enabled = enableFlareSolverr,
                subtitle = stringResource(KMR.strings.pref_flare_solverr_url_summary),
                onValueChanged = { it.trim().toHttpUrlOrNull() != null },
                icon = Icons.Outlined.Link,
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(KMR.strings.pref_test_flare_solverr_and_update_user_agent),
                enabled = enableFlareSolverr,
                subtitle = stringResource(KMR.strings.pref_test_flare_solverr_and_update_user_agent_summary),
                icon = Icons.Outlined.NetworkCheck,
                onClick = {
                    scope.launch {
                        testFlareSolverrAndUpdateUserAgent(userAgentPref, context)
                    }
                },
            ),
            *CloudflareSettingsHost.items.toItems(store).toTypedArray(),
            Preference.PreferenceItem.SwitchPreference(
                preference = networkPreferences.showCloudflareBypassBanner,
                title = stringResource(KMR.strings.pref_cloudflare_bypass_banner),
                subtitle = stringResource(KMR.strings.pref_cloudflare_bypass_banner_summary),
                icon = Icons.Outlined.Campaign,
            ),
            // KMK <--
        ),
    )
}

// KMK --> FlareSolverr, ported from jobobby04/TachiyomiSY#1124.

internal suspend fun testFlareSolverrAndUpdateUserAgent(
    userAgentPref: BasePreference<String>,
    context: android.content.Context,
) {
    try {
        val response = withContext(Dispatchers.IO) {
            globalAppGraph.flareSolverr.request(url = "https://www.google.com/")
        }
        val solution = response.solution
        if (response.status == "ok" && solution != null) {
            userAgentPref.set(solution.userAgent)
            context.toast(KMR.strings.flare_solver_user_agent_update_success)
        } else {
            context.logcat(LogPriority.ERROR, tag = "FlareSolverr") { "FlareSolverr test failed: ${response.message}" }
            context.toast(KMR.strings.flare_solver_update_user_agent_failed)
        }
    } catch (e: Exception) {
        context.logcat(LogPriority.ERROR, e, tag = "FlareSolverr") { "Failed to contact FlareSolverr" }
        context.toast(KMR.strings.flare_solver_error)
    }
}
// KMK <--

// SY -->
@Composable
internal fun getDataSaverGroup(): Preference.PreferenceGroup {
    val sourcePreferences = remember { globalAppGraph.sourcePreferences }
    return Preference.PreferenceGroup(
        title = stringResource(SYMR.strings.data_saver),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.ListPreference(
                preference = sourcePreferences.dataSaver(),
                entries = persistentMapOf(
                    DataSaver.NONE to stringResource(MR.strings.disabled),
                    DataSaver.BANDWIDTH_HERO to stringResource(SYMR.strings.bandwidth_hero),
                    DataSaver.WSRV_NL to stringResource(SYMR.strings.wsrv),
                ),
                title = stringResource(SYMR.strings.data_saver),
                subtitle = stringResource(SYMR.strings.data_saver_summary),
                icon = Icons.Outlined.DataSaverOn,
            ),
            Preference.PreferenceItem.EditTextPreference(
                preference = sourcePreferences.dataSaverServer(),
                title = stringResource(SYMR.strings.bandwidth_data_saver_server),
                subtitle = stringResource(SYMR.strings.data_saver_server_summary),
                dependsOn = PreferenceDependency(
                    sourcePreferences.dataSaver(),
                    expected = DataSaver.BANDWIDTH_HERO,
                ),
                icon = Icons.Outlined.Link,
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.dataSaverDownloader(),
                title = stringResource(SYMR.strings.data_saver_downloader),
                dependsOn = PreferenceDependency(
                    sourcePreferences.dataSaver(),
                    expected = DataSaver.NONE,
                    invert = true,
                ),
                icon = Icons.Outlined.Download,
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.dataSaverIgnoreJpeg(),
                title = stringResource(SYMR.strings.data_saver_ignore_jpeg),
                dependsOn = PreferenceDependency(
                    sourcePreferences.dataSaver(),
                    expected = DataSaver.NONE,
                    invert = true,
                ),
                icon = Icons.Outlined.Image,
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.dataSaverIgnoreGif(),
                title = stringResource(SYMR.strings.data_saver_ignore_gif),
                dependsOn = PreferenceDependency(
                    sourcePreferences.dataSaver(),
                    expected = DataSaver.NONE,
                    invert = true,
                ),
                icon = Icons.Outlined.GifBox,
            ),
            Preference.PreferenceItem.ListPreference(
                preference = sourcePreferences.dataSaverImageQuality(),
                entries = listOf(
                    "10%",
                    "20%",
                    "40%",
                    "50%",
                    "70%",
                    "80%",
                    "90%",
                    "95%",
                ).associateBy { it.trimEnd('%').toInt() }.toImmutableMap(),
                title = stringResource(SYMR.strings.data_saver_image_quality),
                subtitle = stringResource(SYMR.strings.data_saver_image_quality_summary),
                icon = Icons.Outlined.HighQuality,
                dependsOn = PreferenceDependency(
                    sourcePreferences.dataSaver(),
                    expected = DataSaver.NONE,
                    invert = true,
                ),
            ),
            run {
                val dataSaverImageFormatJpeg by sourcePreferences.dataSaverImageFormatJpeg()
                    .collectAsState()
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverImageFormatJpeg(),
                    title = stringResource(SYMR.strings.data_saver_image_format),
                    subtitle = if (dataSaverImageFormatJpeg) {
                        stringResource(SYMR.strings.data_saver_image_format_summary_on)
                    } else {
                        stringResource(SYMR.strings.data_saver_image_format_summary_off)
                    },
                    dependsOn = PreferenceDependency(
                        sourcePreferences.dataSaver(),
                        expected = DataSaver.NONE,
                        invert = true,
                    ),
                    icon = Icons.Outlined.Transform,
                )
            },
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.dataSaverColorBW(),
                title = stringResource(SYMR.strings.data_saver_color_bw),
                dependsOn = PreferenceDependency(
                    sourcePreferences.dataSaver(),
                    expected = DataSaver.BANDWIDTH_HERO,
                ),
                icon = Icons.Outlined.FilterBAndW,
            ),
        ),
    )
}

@Composable
internal fun getDeveloperToolsGroup(): Preference.PreferenceGroup {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val sourcePreferences = remember { globalAppGraph.sourcePreferences }
    val exhPreferences = remember { globalAppGraph.exhPreferences }
    // KMK -->
    val delegateSourcePreferences = remember { globalAppGraph.delegateSourcePreferences }
    // KMK <--
    return Preference.PreferenceGroup(
        title = stringResource(SYMR.strings.developer_tools),
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = exhPreferences.isHentaiEnabled(),
                title = stringResource(SYMR.strings.toggle_hentai_features),
                subtitle = stringResource(SYMR.strings.toggle_hentai_features_summary),
                onValueChanged = {
                    true
                },
                icon = Icons.Outlined.VisibilityOff,
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.enableSourceBlacklist(),
                title = stringResource(SYMR.strings.enable_source_blacklist),
                subtitle = stringResource(
                    SYMR.strings.enable_source_blacklist_summary,
                    stringResource(MR.strings.app_name),
                ),
                icon = Icons.Outlined.Block,
            ),
            // KMK -->
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.extensionWatchdogEnabled(),
                title = stringResource(KMR.strings.ext_watchdog_enabled),
                subtitle = stringResource(KMR.strings.ext_watchdog_enabled_summary),
                icon = Icons.Outlined.MonitorHeart,
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = sourcePreferences.extensionErrorTextEnabled(),
                title = stringResource(KMR.strings.ext_error_text_enabled),
                subtitle = stringResource(KMR.strings.ext_error_text_enabled_summary),
                icon = Icons.Outlined.ErrorOutline,
            ),
            Preference.PreferenceItem.SwitchPreference(
                // KMK --> The switch the app was left without after the delegated sources were
                // pruned: the preference survived and still gates the substitution in
                // AndroidSourceManager, but nothing could flip it (issue #69). Komga is now the
                // only source this applies to, so it is named rather than listed dynamically.
                preference = delegateSourcePreferences.delegateSources(),
                title = stringResource(SYMR.strings.toggle_delegated_sources),
                subtitle = stringResource(
                    SYMR.strings.toggle_delegated_sources_summary,
                    stringResource(MR.strings.app_name),
                    "Komga",
                ),
                onValueChanged = {
                    context.toast(MR.strings.requires_app_restart)
                    true
                },
                icon = Icons.AutoMirrored.Outlined.AltRoute,
            ),
            // KMK <--
            Preference.PreferenceItem.ListPreference(
                // KMK -->
                preference = exhPreferences.logLevel(isDebugBuildType),
                // KMK <--
                entries = EHLogLevel.entries.mapIndexed { index, ehLogLevel ->
                    index to "${context.stringResource(ehLogLevel.nameRes)} (${
                        context.stringResource(ehLogLevel.description)
                    })"
                }.toMap().toImmutableMap(),
                title = stringResource(SYMR.strings.log_level),
                subtitle = stringResource(SYMR.strings.log_level_summary),
                icon = Icons.Outlined.BugReport,
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(SYMR.strings.open_debug_menu),
                subtitle = remember {
                    HtmlCompat.fromHtml(
                        context.stringResource(SYMR.strings.open_debug_menu_summary),
                        HtmlCompat.FROM_HTML_MODE_COMPACT,
                    ).toAnnotatedString()
                },
                icon = Icons.Outlined.Terminal,
                onClick = { backStack.add(SettingsDebugRoute) },
            ),
        ),
    )
}
// SY <--
