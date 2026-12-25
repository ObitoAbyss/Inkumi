package tachiyomi.domain.category.interactor

import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository

// KMK -->
/**
 * Keeps status-bound Smart Categories in step with a manga's tracker status.
 * Subcategories only move within a branch the manga already belongs to.
 */
class SyncCategoriesWithTrackStatus(
    private val categoryRepository: CategoryRepository,
    private val setMangaCategories: SetMangaCategories,
) {
    suspend fun await(mangaId: Long, trackStatus: Int?) {
        if (mangaId <= 0L) return
        val categories = categoryRepository.getAll()
        if (categories.none { it.trackStatus != null }) return

        val current = categoryRepository.getCategoriesByMangaId(mangaId).mapTo(mutableSetOf()) { it.id }
        val previous = current.toSet()
        val updated = updateMembership(current, categories, trackStatus) ?: return
        if (updated.toSet() == previous) return

        logcat(LogPriority.DEBUG) {
            "SyncCategoriesWithTrackStatus: manga $mangaId -> status $trackStatus, categories $updated"
        }
        setMangaCategories.await(mangaId, updated)
    }

    companion object {
        fun updateMembership(
            current: MutableSet<Long>,
            allCategories: List<Category>,
            trackStatus: Int?,
        ): List<Long>? {
            val bound = allCategories.filter { it.trackStatus != null }
            if (bound.isEmpty()) return null

            val scope = scopeOf(current, allCategories)
            for (category in bound) {
                if (!inScope(category, scope)) continue
                if (category.trackStatus == trackStatus) {
                    current.add(category.id)
                } else {
                    current.remove(category.id)
                }
            }
            return current.toList()
        }

        private fun scopeOf(current: Set<Long>, allCategories: List<Category>): Set<Long> {
            val parentOf = allCategories.associate { it.id to it.parentId }
            val scope = mutableSetOf<Long>()
            for (id in current) {
                scope.add(id)
                var parent = parentOf[id] ?: continue
                while (parent != 0L && scope.add(parent)) {
                    parent = parentOf[parent] ?: break
                }
            }
            return scope
        }

        private fun inScope(category: Category, scope: Set<Long>): Boolean =
            category.parentId == 0L || category.parentId in scope
    }
}
// KMK <--
