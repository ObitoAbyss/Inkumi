package eu.kanade.tachiyomi.ui.reader.viewer.novel

import eu.kanade.tachiyomi.ui.reader.loader.TextPageLoader
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer

/**
 * Shared contract for text/book viewers ([ReadiumEpubViewer] and [NovelWebViewer]) so
 * [eu.kanade.tachiyomi.ui.reader.ReaderActivity] drives TOC jumps, section navigation,
 * and book progress identically regardless of which rendering engine backs the chapter.
 */
internal interface BookViewer : Viewer {
    val chapterLoader: TextPageLoader?
    val currentDocument: String?
    val currentSectionName: String?
    val bookProgressPercent: Int?
    val scrollFraction: Float
    val chapterPage: NovelChapterPage?
    val typography: NovelTypography
    val hasNextSection: Boolean
    val hasPreviousSection: Boolean

    fun nextSection()
    fun previousSection()
    fun jumpTo(document: String, fragment: String?)
    fun jumpToFraction(documentIndex: Int, fraction: Float)
    fun seekFraction(fraction: Float)
    fun seekFractionEnd()

    /** Reads raw bytes for an image URL inside the open book (used by Readium's image viewer). */
    suspend fun readImageBytes(imageUrl: String): ByteArray? = null

    /** Applies saved highlights / footnote bridge hooks when supported by the viewer. */
    fun addHighlight(
        selection: NovelHighlights.Selection,
        color: Int,
        page: eu.kanade.tachiyomi.ui.reader.model.ReaderPage,
    ) {}

    fun removeHighlight(
        id: String,
        page: eu.kanade.tachiyomi.ui.reader.model.ReaderPage,
    ) {}
}
