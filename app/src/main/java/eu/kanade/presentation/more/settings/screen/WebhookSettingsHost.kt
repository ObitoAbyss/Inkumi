// AM (CONNECTIONS) -->
package eu.kanade.presentation.more.settings.screen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import eu.kanade.domain.connections.service.WebhookSettingKeys
import eu.kanade.presentation.more.settings.framework.SettingDefinition
import eu.kanade.presentation.more.settings.framework.editTextSetting
import eu.kanade.presentation.more.settings.framework.switchSetting
import tachiyomi.core.common.preference.SettingHost
import tachiyomi.core.common.preference.SettingsRegistry
import tachiyomi.i18n.kmk.KMR

/**
 * Pilot host for the modular settings framework.
 *
 * Each entry is one full setting: storage key + default ([WebhookSettingKeys]), title, and
 * row type. The screen renders them with `toItems(store)` instead of hand-building
 * `PreferenceItem` instances — adding a new webhook toggle is now one [switchSetting]
 * declaration plus one list entry here.
 *
 * Non-standard rows (test button, info text, async category multi-select) stay hand-built
 * in [SettingsWebhookScreen] as documented escape hatches.
 */
object WebhookSettingsHost : SettingHost {
    override val settingKeys = WebhookSettingKeys.all

    init {
        SettingsRegistry.register(this)
    }

    val connectionSwitch: SettingDefinition<Boolean> = switchSetting(
        key = WebhookSettingKeys.ENABLED,
        titleRes = KMR.strings.pref_webhook_enabled,
        icon = Icons.Outlined.PowerSettingsNew,
    )

    val urlFields: List<SettingDefinition<String>> = listOf(
        editTextSetting(
            key = WebhookSettingKeys.DISCORD_URL,
            titleRes = KMR.strings.pref_webhook_discord_url,
            icon = Icons.Outlined.Forum,
        ),
        editTextSetting(
            key = WebhookSettingKeys.GENERIC_URL,
            titleRes = KMR.strings.pref_webhook_generic_url,
            icon = Icons.Outlined.Link,
        ),
    )

    /** Connection rows (master switch + URL fields) in screen order. */
    val connectionItems: List<SettingDefinition<*>> = listOf<SettingDefinition<*>>(connectionSwitch) + urlFields

    /** Event toggles in the exact order previously hand-built in [SettingsWebhookScreen]. */
    val eventSwitches: List<SettingDefinition<Boolean>> = listOf(
        switchSetting(
            key = WebhookSettingKeys.CHAPTER_STARTED,
            titleRes = KMR.strings.pref_webhook_chapter_started,
            icon = Icons.Outlined.PlayArrow,
        ),
        switchSetting(
            key = WebhookSettingKeys.CHAPTER_READ,
            titleRes = KMR.strings.pref_webhook_chapter_read,
            icon = Icons.Outlined.CheckCircle,
        ),
        switchSetting(
            key = WebhookSettingKeys.INCLUDE_READING_TIME,
            titleRes = KMR.strings.pref_webhook_include_reading_time,
            subtitleRes = KMR.strings.pref_webhook_include_reading_time_summary,
            icon = Icons.Outlined.Timer,
        ),
        switchSetting(
            key = WebhookSettingKeys.NEW_MANGA_STARTED,
            titleRes = KMR.strings.pref_webhook_new_manga_started,
            icon = Icons.AutoMirrored.Outlined.MenuBook,
        ),
        switchSetting(
            key = WebhookSettingKeys.MANGA_FINISHED,
            titleRes = KMR.strings.pref_webhook_manga_finished,
            icon = Icons.Outlined.TaskAlt,
        ),
        switchSetting(
            key = WebhookSettingKeys.LIBRARY_UPDATE,
            titleRes = KMR.strings.pref_webhook_library_update,
            icon = Icons.Outlined.Sync,
        ),
        switchSetting(
            key = WebhookSettingKeys.BACKUP_CREATED,
            titleRes = KMR.strings.pref_webhook_backup_created,
            icon = Icons.Outlined.Backup,
        ),
        // KMK -->
        switchSetting(
            key = WebhookSettingKeys.MANGA_ADDED,
            titleRes = KMR.strings.pref_webhook_manga_added,
            icon = Icons.Outlined.BookmarkAdded,
        ),
        switchSetting(
            key = WebhookSettingKeys.MANGA_REMOVED,
            titleRes = KMR.strings.pref_webhook_manga_removed,
            icon = Icons.Outlined.BookmarkRemove,
        ),
        switchSetting(
            key = WebhookSettingKeys.DOWNLOADS_FINISHED,
            titleRes = KMR.strings.pref_webhook_downloads_finished,
            icon = Icons.Outlined.DownloadDone,
        ),
        switchSetting(
            key = WebhookSettingKeys.BACKUP_RESTORED,
            titleRes = KMR.strings.pref_webhook_backup_restored,
            icon = Icons.Outlined.Restore,
        ),
        switchSetting(
            key = WebhookSettingKeys.MANGA_MIGRATED,
            titleRes = KMR.strings.pref_webhook_manga_migrated,
            icon = Icons.Outlined.SwapHoriz,
        ),
        switchSetting(
            key = WebhookSettingKeys.APP_UPDATED,
            titleRes = KMR.strings.pref_webhook_app_updated,
            icon = Icons.Outlined.SystemUpdate,
        ),
        switchSetting(
            key = WebhookSettingKeys.ACHIEVEMENT_UNLOCKED,
            titleRes = KMR.strings.pref_webhook_achievement_unlocked,
            icon = Icons.Outlined.EmojiEvents,
        ),
        // KMK <--
    )
}
// <-- AM (CONNECTIONS)
