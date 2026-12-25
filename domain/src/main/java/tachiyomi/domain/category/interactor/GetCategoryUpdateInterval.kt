package tachiyomi.domain.category.interactor

import tachiyomi.domain.category.repository.CategoryRepository

// KMK -->
/**
 * Resolves the update interval (in days) for a manga given its categories.
 * Subcategories inherit their parent's interval; shortest applicable interval wins.
 */
class GetCategoryUpdateInterval(
    private val categoryRepository: CategoryRepository,
) {
    suspend fun intervalDaysFor(categoryIds: Set<Long>): Int? {
        if (categoryIds.isEmpty()) return null
        val categories = categoryRepository.getAll()
        val intervals = categories
            .mapNotNull { category -> category.updateInterval?.let { category.id to it } }
            .toMap()
        val parents = categories
            .filter { it.parentId != 0L }
            .associate { it.id to it.parentId }
        return intervalDaysFor(intervals, parents, categoryIds)
    }

    companion object {
        fun intervalDaysFor(
            intervalsByCategoryId: Map<Long, Int>,
            parentByCategoryId: Map<Long, Long>,
            categoryIds: Set<Long>,
        ): Int? {
            if (categoryIds.isEmpty()) return null
            return categoryIds.mapNotNull { categoryId ->
                resolve(categoryId, intervalsByCategoryId, parentByCategoryId)
            }.minOrNull()
        }

        private fun resolve(
            categoryId: Long,
            intervalsByCategoryId: Map<Long, Int>,
            parentByCategoryId: Map<Long, Long>,
        ): Int? {
            var current = categoryId
            var hops = 0
            val limit = intervalsByCategoryId.size + parentByCategoryId.size + 1
            while (hops++ <= limit) {
                intervalsByCategoryId[current]?.let { return it }
                current = parentByCategoryId[current] ?: return null
                if (current == 0L) return null
            }
            return null
        }
    }
}
// KMK <--
