package eu.kanade.tachiyomi.data.personalization

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.main.MainActivity
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.kmk.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Manages Inkumi's 6 built-in launcher icon `<activity-alias>` entries.
 */
class AppIconManager(
    private val context: Context,
    preferenceStore: PreferenceStore = Injekt.get(),
) {
    data class BuiltInIcon(
        val id: String,
        val component: ComponentName,
        @DrawableRes val preview: Int,
        val labelRes: StringResource,
        val defaultEnabled: Boolean = false,
    )

    private val packageManager: PackageManager get() = context.packageManager
    private val aliasPackage = MainActivity::class.java.name.substringBeforeLast('.')

    val selectedIconId = preferenceStore.getString("pref_app_icon_id", DEFAULT_ICON_ID)

    val builtInIcons: List<BuiltInIcon> = listOf(
        BuiltInIcon(
            id = DEFAULT_ICON_ID,
            component = ComponentName(context, "$aliasPackage.MainActivityDefault"),
            preview = R.mipmap.ic_launcher,
            labelRes = KMR.strings.pref_app_icon_default,
            defaultEnabled = true,
        ),
        BuiltInIcon(
            id = "midnight",
            component = ComponentName(context, "$aliasPackage.MainActivityMidnight"),
            preview = R.mipmap.ic_launcher_midnight,
            labelRes = KMR.strings.pref_app_icon_midnight,
        ),
        BuiltInIcon(
            id = "sakura",
            component = ComponentName(context, "$aliasPackage.MainActivitySakura"),
            preview = R.mipmap.ic_launcher_sakura,
            labelRes = KMR.strings.pref_app_icon_sakura,
        ),
        BuiltInIcon(
            id = "ocean",
            component = ComponentName(context, "$aliasPackage.MainActivityOcean"),
            preview = R.mipmap.ic_launcher_ocean,
            labelRes = KMR.strings.pref_app_icon_ocean,
        ),
        BuiltInIcon(
            id = "ember",
            component = ComponentName(context, "$aliasPackage.MainActivityEmber"),
            preview = R.mipmap.ic_launcher_ember,
            labelRes = KMR.strings.pref_app_icon_ember,
        ),
        BuiltInIcon(
            id = "paper",
            component = ComponentName(context, "$aliasPackage.MainActivityPaper"),
            preview = R.mipmap.ic_launcher_paper,
            labelRes = KMR.strings.pref_app_icon_paper,
        ),
    )

    fun activeIcon(): BuiltInIcon {
        val selected = builtInIcons.firstOrNull { it.id == selectedIconId.get() }
        if (selected != null && isEnabled(selected)) return selected
        return builtInIcons.firstOrNull(::isEnabled) ?: builtInIcons.first()
    }

    fun apply(icon: BuiltInIcon): Boolean = runCatching {
        // Enable first, then disable the rest so the launcher never sees zero icons.
        setEnabled(icon.component, true)
        builtInIcons.filterNot { it.id == icon.id }.forEach { setEnabled(it.component, false) }
        selectedIconId.set(icon.id)
        true
    }.getOrDefault(false)

    private fun isEnabled(icon: BuiltInIcon): Boolean {
        val state = packageManager.getComponentEnabledSetting(icon.component)
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon.defaultEnabled)
    }

    private fun setEnabled(component: ComponentName, enabled: Boolean) {
        packageManager.setComponentEnabledSetting(
            component,
            if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            },
            PackageManager.DONT_KILL_APP,
        )
    }

    companion object {
        const val DEFAULT_ICON_ID = "default"
    }
}
