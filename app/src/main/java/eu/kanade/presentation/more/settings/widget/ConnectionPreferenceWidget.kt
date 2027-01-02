// AM (CONNECTIONS) -->
package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.connection.components.ConnectionLogoIcon
import eu.kanade.presentation.more.settings.LocalPreferenceEnabled
import eu.kanade.presentation.more.settings.LocalPreferenceHighlighted
import eu.kanade.presentation.more.settings.LocalPreferenceItemPosition
import eu.kanade.presentation.more.settings.LocalPreferenceMinHeight
import eu.kanade.presentation.more.settings.toCardShape
import eu.kanade.tachiyomi.data.connections.ConnectionsService
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
@Suppress("MagicNumber")
fun ConnectionPreferenceWidget(
    service: ConnectionsService,
    checked: Boolean,
    subtitle: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val highlighted = LocalPreferenceHighlighted.current
    val minHeight = LocalPreferenceMinHeight.current
    val position = LocalPreferenceItemPosition.current
    val cardShape = position.toCardShape()
    // KMK -->
    val rowEnabled = LocalPreferenceEnabled.current
    // KMK <--
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PrefsHorizontalPadding)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .highlightBackground(highlighted),
    ) {
        Row(
            modifier = Modifier
                .sizeIn(minHeight = minHeight)
                // KMK -->
                .clickable(enabled = onClick != null && rowEnabled, onClick = { onClick?.invoke() })
                // KMK <--
                .fillMaxWidth()
                .padding(horizontal = PrefsHorizontalPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ConnectionLogoIcon(service)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = PrefsHorizontalPadding),
            ) {
                Text(
                    text = stringResource(service.nameStrRes()),
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = TitleFontSize,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (checked) {
                Icon(
                    imageVector = Icons.Outlined.Done,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(32.dp),
                    tint = Color(0xFF4CAF50),
                    contentDescription = stringResource(MR.strings.login_success),
                )
            }
        }
    }
}
// <-- AM (CONNECTIONS)
