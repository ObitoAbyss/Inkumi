package tachiyomi.domain.category

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.category.interactor.GetCategoryUpdateInterval
import tachiyomi.domain.category.interactor.SyncCategoriesWithTrackStatus
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.service.CategoryTreeHandler

// KMK -->
@Execution(ExecutionMode.CONCURRENT)
class CategoryBundleTest {

    private val shounen = Category(id = 1L, name = "Shounen", order = 0L, flags = 0L, hidden = false)
    private val shounenReading = Category(id = 2L, name = "Reading", order = 1L, flags = 0L, hidden = false, parentId = 1L, trackStatus = 1)
    private val shounenDone = Category(id = 3L, name = "Completed", order = 2L, flags = 0L, hidden = false, parentId = 1L, trackStatus = 5)
    private val josei = Category(id = 4L, name = "Josei", order = 3L, flags = 0L, hidden = false)
    private val joseiReading = Category(id = 5L, name = "Reading", order = 4L, flags = 0L, hidden = false, parentId = 4L, trackStatus = 1)
    private val all = listOf(shounen, shounenReading, shounenDone, josei, joseiReading)

    @Test
    fun `CategoryTreeHandler flattens hierarchy and rejects cycles`() {
        CategoryTreeHandler.validateNoCycles(all) shouldBe true
        CategoryTreeHandler.descendants(1L, all) shouldBe setOf(2L, 3L)
        CategoryTreeHandler.flattenForDisplay(all).map { it.category.id to it.depth } shouldBe listOf(
            1L to 0,
            2L to 1,
            3L to 1,
            4L to 0,
            5L to 1,
        )
        CategoryTreeHandler.flattenForDisplay(all, alphabetical = true).map { it.category.id } shouldBe listOf(
            4L,
            5L,
            1L,
            3L,
            2L,
        )
    }

    @Test
    fun `Smart Categories move subcategories only within manga branch`() {
        val current = mutableSetOf(2L) // Shounen -> Reading
        val updated = SyncCategoriesWithTrackStatus.updateMembership(current, all, trackStatus = 5)
        updated?.toSet() shouldBe setOf(3L) // moved to Shounen -> Completed, Josei untouched
    }

    @Test
    fun `GetCategoryUpdateInterval inherits parent and picks shortest interval`() {
        val intervals = mapOf(1L to 3, 4L to 7)
        val parents = mapOf(2L to 1L, 3L to 1L, 5L to 4L)
        GetCategoryUpdateInterval.intervalDaysFor(intervals, parents, setOf(2L)) shouldBe 3
        GetCategoryUpdateInterval.intervalDaysFor(intervals, parents, setOf(2L, 5L)) shouldBe 3
        GetCategoryUpdateInterval.intervalDaysFor(intervals, parents, setOf(99L)) shouldBe null
    }
}
// KMK <--
