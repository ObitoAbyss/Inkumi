package tachiyomi.domain.category.interactor

import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryUpdate
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.category.service.CategoryTreeHandler

// KMK -->
class SetCategoryParent(
    private val categoryRepository: CategoryRepository,
) {
    suspend fun await(categoryId: Long, parentId: Long): Boolean {
        if (categoryId == Category.UNCATEGORIZED_ID || categoryId == parentId) return false
        val all = categoryRepository.getAll()
        val descendants = CategoryTreeHandler.descendants(categoryId, all)
        if (parentId != 0L && (parentId in descendants || all.none { it.id == parentId })) {
            return false
        }
        categoryRepository.updatePartial(
            CategoryUpdate(
                id = categoryId,
                parentId = parentId,
            ),
        )
        return true
    }
}
// KMK <--
