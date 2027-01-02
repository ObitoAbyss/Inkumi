package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.TachiyomiPreviewTheme

@Composable
fun TextPreferenceWidget(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: CharSequence? = null,
    // KMK -->
    /** Can be either [ImageVector] or [Painter] */
    icon: Any? = null,
    // KMK <--
    iconTint: Color = Color.Unspecified,
    widget: @Composable (() -> Unit)? = null,
    onPreferenceClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    BasePreferenceWidget(
        modifier = modifier,
        title = title,
        subcomponent = if (!subtitle.isNullOrBlank()) {
            {
                // SY -->
                if (subtitle is AnnotatedString) {
                    Text(
                        text = subtitle,
                        modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor,
                        maxLines = 10,
                    )
                } else {
                    // SY <--
                    Text(
                        text = subtitle.toString(),
                        modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor,
                        maxLines = 10,
                    )
                }
            }
        } else {
            null
        },
        icon = if (icon is ImageVector || icon is Painter) {
            {
                val resolvedTint = if (iconTint == Color.Unspecified) LocalContentColor.current else iconTint
                if (icon is ImageVector) {
                    Icon(
                        imageVector = icon,
                        tint = resolvedTint,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    // KMK -->
                } else if (icon is Painter) {
                    Icon(
                        painter = icon,
                        tint = resolvedTint,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    // KMK <--
                }
            }
        } else {
            null
        },
        onClick = onPreferenceClick,
        widget = widget,
        containerColor = containerColor,
        contentColor = contentColor,
        iconContainerColor = iconContainerColor,
        iconContentColor = iconContentColor,
    )
}

@PreviewLightDark
@Composable
private fun TextPreferenceWidgetPreview() {
    TachiyomiPreviewTheme {
        Surface {
            Column {
                TextPreferenceWidget(
                    title = "Text preference with icon",
                    subtitle = "Text preference summary",
                    icon = Icons.Filled.Preview,
                    onPreferenceClick = {},
                )
                TextPreferenceWidget(
                    title = "Text preference",
                    subtitle = "Text preference summary",
                    onPreferenceClick = {},
                )
                // SY -->
                TextPreferenceWidget(
                    title = "Text preference",
                    subtitle = buildAnnotatedString {
                        append("Text preference ")

                        withStyle(SpanStyle(Color.Red)) {
                            append("summary")
                        }
                    },
                    onPreferenceClick = {},
                )
                // SY <--
            }
        }
    }
}
