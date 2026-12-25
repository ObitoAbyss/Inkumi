package eu.kanade.tachiyomi.ui.reader.epub

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.navigator.preferences.Color as ReadiumColor

// KMK -->
enum class EpubTheme {
    LIGHT,
    SEPIA,
    DARK,
    AMOLED,
}

enum class EpubFontOption(val readiumFamily: FontFamily?) {
    PUBLISHER(null),
    SERIF(FontFamily.SERIF),
    SANS_SERIF(FontFamily.SANS_SERIF),
    LITERATA(FontFamily("Literata")),
    ATKINSON(FontFamily.ACCESSIBLE_DFA),
    OPEN_DYSLEXIC(FontFamily.OPEN_DYSLEXIC),
}

enum class EpubAlignOption(val readiumAlign: TextAlign?) {
    START(TextAlign.START),
    JUSTIFY(TextAlign.JUSTIFY),
    LEFT(TextAlign.LEFT),
}

data class LocalEpubSettings(
    val scroll: Boolean = true,
    val theme: EpubTheme = EpubTheme.DARK,
    val font: EpubFontOption = EpubFontOption.PUBLISHER,
    val fontSize: Double = 1.0,
    val lineHeight: Double = 1.5,
    val pageMargins: Double = 1.25,
    val textAlign: EpubAlignOption = EpubAlignOption.START,
    val columnCount: Int = 0, // 0 = auto, 1 = single, 2 = two columns
    val hyphens: Boolean = true,
    val publisherStyles: Boolean = true,
) {
    @OptIn(ExperimentalReadiumApi::class)
    fun toReadiumPreferences(): EpubPreferences {
        val (readiumTheme, bg, fg) = when (theme) {
            EpubTheme.LIGHT -> Triple(Theme.LIGHT, 0xFFFFFFFF.toInt(), 0xFF1A1A1A.toInt())
            EpubTheme.SEPIA -> Triple(Theme.SEPIA, 0xFFF4ECD8.toInt(), 0xFF3E3326.toInt())
            EpubTheme.DARK -> Triple(Theme.DARK, 0xFF18181B.toInt(), 0xFFE4E4E7.toInt())
            EpubTheme.AMOLED -> Triple(Theme.DARK, 0xFF000000.toInt(), 0xFFD4D4D8.toInt())
        }
        return EpubPreferences(
            backgroundColor = ReadiumColor(bg),
            textColor = ReadiumColor(fg),
            theme = readiumTheme,
            scroll = scroll,
            columnCount = when (columnCount) {
                1 -> ColumnCount.ONE
                2 -> ColumnCount.TWO
                else -> ColumnCount.AUTO
            },
            fontFamily = font.readiumFamily,
            fontSize = fontSize.coerceIn(0.7, 2.2),
            lineHeight = lineHeight.coerceIn(1.0, 2.4),
            pageMargins = pageMargins.coerceIn(0.5, 2.5),
            textAlign = textAlign.readiumAlign,
            hyphens = hyphens,
            publisherStyles = publisherStyles,
        )
    }

    fun chromeBgColor(): Int = when (theme) {
        EpubTheme.LIGHT -> 0xFFFFFFFF.toInt()
        EpubTheme.SEPIA -> 0xFFF4ECD8.toInt()
        EpubTheme.DARK -> 0xFF18181B.toInt()
        EpubTheme.AMOLED -> 0xFF000000.toInt()
    }
}

/**
 * Lightweight SharedPreferences store for the local Readium EPUB reader and per-chapter locator JSON.
 */
class LocalEpubPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<LocalEpubSettings> = _settings.asStateFlow()

    private fun loadSettings(): LocalEpubSettings {
        val theme = prefs.getString(KEY_THEME, null)
            ?.let { name -> EpubTheme.entries.firstOrNull { it.name == name } }
            ?: EpubTheme.DARK
        val font = prefs.getString(KEY_FONT, null)
            ?.let { name -> EpubFontOption.entries.firstOrNull { it.name == name } }
            ?: EpubFontOption.PUBLISHER
        val align = prefs.getString(KEY_ALIGN, null)
            ?.let { name -> EpubAlignOption.entries.firstOrNull { it.name == name } }
            ?: EpubAlignOption.START
        return LocalEpubSettings(
            scroll = prefs.getBoolean(KEY_SCROLL, true),
            theme = theme,
            font = font,
            fontSize = prefs.getFloat(KEY_FONT_SIZE, 1.0f).toDouble(),
            lineHeight = prefs.getFloat(KEY_LINE_HEIGHT, 1.5f).toDouble(),
            pageMargins = prefs.getFloat(KEY_MARGINS, 1.25f).toDouble(),
            textAlign = align,
            columnCount = prefs.getInt(KEY_COLUMNS, 0),
            hyphens = prefs.getBoolean(KEY_HYPHENS, true),
            publisherStyles = prefs.getBoolean(KEY_PUBLISHER_STYLES, true),
        )
    }

    fun update(transform: (LocalEpubSettings) -> LocalEpubSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit {
            putBoolean(KEY_SCROLL, next.scroll)
            putString(KEY_THEME, next.theme.name)
            putString(KEY_FONT, next.font.name)
            putFloat(KEY_FONT_SIZE, next.fontSize.toFloat())
            putFloat(KEY_LINE_HEIGHT, next.lineHeight.toFloat())
            putFloat(KEY_MARGINS, next.pageMargins.toFloat())
            putString(KEY_ALIGN, next.textAlign.name)
            putInt(KEY_COLUMNS, next.columnCount)
            putBoolean(KEY_HYPHENS, next.hyphens)
            putBoolean(KEY_PUBLISHER_STYLES, next.publisherStyles)
        }
    }

    fun loadLocatorJson(mangaId: Long, chapterId: Long): String? =
        prefs.getString(locatorKey(mangaId, chapterId), null)

    fun saveLocatorJson(mangaId: Long, chapterId: Long, json: String) {
        prefs.edit {
            putString(locatorKey(mangaId, chapterId), json)
        }
    }

    private fun locatorKey(mangaId: Long, chapterId: Long): String = "locator_${mangaId}_$chapterId"

    companion object {
        private const val PREFS_NAME = "inkumi_local_epub_prefs"
        private const val KEY_SCROLL = "scroll"
        private const val KEY_THEME = "theme"
        private const val KEY_FONT = "font"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_LINE_HEIGHT = "line_height"
        private const val KEY_MARGINS = "margins"
        private const val KEY_ALIGN = "align"
        private const val KEY_COLUMNS = "columns"
        private const val KEY_HYPHENS = "hyphens"
        private const val KEY_PUBLISHER_STYLES = "publisher_styles"
    }
}
// KMK <--
