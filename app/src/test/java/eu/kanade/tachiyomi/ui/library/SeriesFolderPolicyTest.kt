package eu.kanade.tachiyomi.ui.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.series.model.SeriesGroup
import tachiyomi.domain.series.model.SeriesGroupMember
import tachiyomi.domain.series.model.SeriesGroupWithMembers

// KMK -->
@Execution(ExecutionMode.CONCURRENT)
class SeriesFolderPolicyTest {

    private val narutoGroup = SeriesGroup(
        id = 10L,
        name = "Naruto",
        coverUpdatedAt = 555L,
        coverMangaId = 2L,
    )
    private val naruto = SeriesGroupWithMembers(
        group = narutoGroup,
        members = listOf(
            SeriesGroupMember(seriesId = 10L, mangaId = 3L, sortOrder = 2),
            SeriesGroupMember(seriesId = 10L, mangaId = 1L, sortOrder = 0),
            SeriesGroupMember(seriesId = 10L, mangaId = 2L, sortOrder = 1),
            SeriesGroupMember(seriesId = 10L, mangaId = 99L, sortOrder = 3),
        ),
    )

    @Test
    fun `orderedActiveMemberIds respects sortOrder and filters inactive entries`() {
        SeriesFolderPolicy.orderedActiveMemberIds(naruto, setOf(1L, 2L, 3L)) shouldBe listOf(1L, 2L, 3L)
    }

    @Test
    fun `foldCategoryItems collapses members when browsing and flattens when searching`() {
        val byManga = mapOf(1L to naruto, 2L to naruto, 3L to naruto)
        val activeBySeries = mapOf(10L to listOf(1L, 2L, 3L))

        val folded = SeriesFolderPolicy.foldCategoryItems(
            orderedCategoryMangaIds = listOf(5L, 2L, 6L, 1L, 3L),
            seriesByMangaId = byManga,
            activeMembersBySeriesId = activeBySeries,
            isSearching = false,
        )
        folded shouldBe listOf(
            SeriesFolderPolicy.FoldedEntry.MangaEntry(5L),
            SeriesFolderPolicy.FoldedEntry.FolderEntry(10L, "Naruto", listOf(1L, 2L, 3L)),
            SeriesFolderPolicy.FoldedEntry.MangaEntry(6L),
        )

        val flat = SeriesFolderPolicy.foldCategoryItems(
            orderedCategoryMangaIds = listOf(5L, 2L, 1L),
            seriesByMangaId = byManga,
            activeMembersBySeriesId = activeBySeries,
            isSearching = true,
        )
        flat.size shouldBe 3
        flat.all { it is SeriesFolderPolicy.FoldedEntry.MangaEntry } shouldBe true
    }

    @Test
    fun `resolveCoverChoice prioritizes file, url, member manga, then collage`() {
        val snaps = listOf(
            SeriesFolderPolicy.MemberSnapshot(1L, unreadCount = 0, downloadCount = 2),
            SeriesFolderPolicy.MemberSnapshot(2L, unreadCount = 5, downloadCount = 1),
            SeriesFolderPolicy.MemberSnapshot(3L, unreadCount = 1, downloadCount = 0),
        )
        SeriesFolderPolicy.resolveCoverChoice(narutoGroup, snaps, "/covers/series_10") shouldBe
            SeriesFolderPolicy.CoverChoice.CustomFile(10L, "/covers/series_10", 555L)

        SeriesFolderPolicy.resolveCoverChoice(
            narutoGroup.copy(coverUrl = "HTTPS://Example.com/cover.png"),
            snaps,
            null,
        ) shouldBe SeriesFolderPolicy.CoverChoice.CustomUrl(10L, "https://Example.com/cover.png", 555L)

        SeriesFolderPolicy.resolveCoverChoice(narutoGroup, snaps, null) shouldBe
            SeriesFolderPolicy.CoverChoice.MemberManga(2L)

        SeriesFolderPolicy.resolveCoverChoice(narutoGroup.copy(coverMangaId = null), snaps, null) shouldBe
            SeriesFolderPolicy.CoverChoice.Collage(listOf(1L, 2L, 3L))
    }

    @Test
    fun `normalizeCoverUrl rejects invalid schemes and blank bodies`() {
        SeriesFolderPolicy.normalizeCoverUrl("ftp://example.com/a.jpg") shouldBe null
        SeriesFolderPolicy.normalizeCoverUrl("https://   ") shouldBe null
        SeriesFolderPolicy.normalizeCoverUrl("file:///sdcard/cover.jpg") shouldBe "file:///sdcard/cover.jpg"
    }

    @Test
    fun `aggregate helpers and moveItem behave consistently`() {
        val snaps = listOf(
            SeriesFolderPolicy.MemberSnapshot(1L, unreadCount = 0, downloadCount = 2),
            SeriesFolderPolicy.MemberSnapshot(2L, unreadCount = 5, downloadCount = 1),
            SeriesFolderPolicy.MemberSnapshot(3L, unreadCount = 1, downloadCount = 0),
        )
        SeriesFolderPolicy.totalUnreadCount(snaps) shouldBe 6L
        SeriesFolderPolicy.totalDownloadCount(snaps) shouldBe 3L
        SeriesFolderPolicy.continueReadingMangaId(snaps) shouldBe 2L
        SeriesFolderPolicy.moveItem(listOf("a", "b", "c"), 0, 2) shouldBe listOf("b", "c", "a")
        SeriesFolderPolicy.toggleFolderSelection(setOf(9L), listOf(1L, 2L)) shouldBe setOf(9L, 1L, 2L)
        SeriesFolderPolicy.toggleFolderSelection(setOf(9L, 1L, 2L), listOf(1L, 2L)) shouldBe setOf(9L)
    }
}
// KMK <--
