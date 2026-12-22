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
}
