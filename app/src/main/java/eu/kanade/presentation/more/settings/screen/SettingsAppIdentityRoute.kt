package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.navigation3.runtime.NavKey
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.tachiyomi.data.personalization.AppIconManager
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Launcher identity: Inkumi's 6 built-in icon aliases.
 */
@Serializable
data object SettingsAppIdentityRoute : NavKey, SearchableRoute {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = KMR.strings.pref_app_identity

    @Composable
    override fun getPreferences(): List<Preference> {
        val manager = remember { globalAppGraph.appIconManager }
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        var iconTick by remember { mutableIntStateOf(0) }
        val activeIcon = remember(iconTick) { manager.activeIcon() }

        return listOf(
            Preference.PreferenceGroup(
                title = stringResource(KMR.strings.pref_app_icon_section),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.CustomPreference(
                        title = stringResource(KMR.strings.pref_app_icon_section),
                        content = {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PrefsHorizontalPadding, vertical = 4.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Apps,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                        Text(
                                            text = stringResource(KMR.strings.pref_app_icon_summary),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    IconChoiceGrid(
                                        icons = manager.builtInIcons,
                                        selectedIconId = activeIcon.id,
                                        onIconClick = { icon ->
                                            scope.launch {
                                                val applied = withContext(Dispatchers.IO) {
                                                    manager.apply(icon)
                                                }
                                                if (applied) {
                                                    iconTick++
                                                    context.toast(KMR.strings.pref_app_icon_applied)
                                                } else {
                                                    context.toast(KMR.strings.pref_app_icon_failed)
                                                }
                                            }
                                        },
                                    )
                                }
                            }
                        },
                    ),
                ),
            ),
        )
    }
}

@Composable
private fun IconChoiceGrid(
    icons: List<AppIconManager.BuiltInIcon>,
    selectedIconId: String?,
    onIconClick: (AppIconManager.BuiltInIcon) -> Unit,
) {
    icons.chunked(3).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            row.forEach { icon ->
                IconChoice(
                    icon = icon,
                    selected = selectedIconId == icon.id,
                    onClick = { onIconClick(icon) },
                    modifier = Modifier.weight(1f),
                )
            }
            repeat(3 - row.size) {
                Box(modifier = Modifier.weight(1f))
            }
        }
    }
}

/** One icon tile: the adaptive-icon preview, its name, and a check mark for the active choice. */
@Composable
private fun IconChoice(
    icon: AppIconManager.BuiltInIcon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Adaptive icons are not a painterResource-supported drawable type on every platform level;
    // rasterising them here keeps the preview identical to what the launcher draws.
    val preview = remember(icon.preview) {
        runCatching {
            ContextCompat.getDrawable(context, icon.preview)?.toBitmap(width = 96, height = 96)
        }.getOrNull()
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                if (preview != null) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = stringResource(icon.labelRes),
                        modifier = Modifier.size(56.dp),
                    )
                } else {
                    Box(modifier = Modifier.size(56.dp))
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = stringResource(icon.labelRes),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
