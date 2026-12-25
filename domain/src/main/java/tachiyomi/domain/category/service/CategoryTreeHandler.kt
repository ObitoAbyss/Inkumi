package tachiyomi.domain.category.service

import tachiyomi.domain.category.model.Category

// KMK -->
/**
 * Pure hierarchy helper for category/subcategory trees (no DB or Android dependencies).
 */
object CategoryTreeHandler {

    data class DisplayNode(
        val category: Category,
        val depth: Int,
    )

    fun roots(categories: List<Category>): List<Category> = categories.filter { it.parentId == 0L }

    fun childrenOf(parentId: Long, categories: List<Category>): List<Category> =
        categories.filter { it.parentId == parentId }

    fun isSubcategory(category: Category): Boolean = category.parentId != 0L

    fun rootIdFor(category: Category, byId: Map<Long, Category>): Long {
        var cur: Category? = category
        var root = category.id
        val visited = mutableSetOf<Long>()
        while (cur != null && cur.parentId != 0L && visited.add(cur.id)) {
            root = cur.parentId
            cur = byId[root]
        }
        return root
    }

    fun descendants(rootId: Long, categories: List<Category>): Set<Long> {
        val byParent = categories.groupBy { it.parentId }
        val out = mutableSetOf<Long>()
        fun dfs(id: Long) {
            for (child in byParent[id].orEmpty()) {
                if (out.add(child.id)) {
                    dfs(child.id)
                }
            }
        }
        dfs(rootId)
        return out
    }

    fun orphans(categories: List<Category>): List<Category> {
        val ids = categories.map { it.id }.toSet()
        return categories.filter { it.parentId != 0L && it.parentId !in ids }
    }

    fun validateNoCycles(categories: List<Category>): Boolean {
        val byId = categories.associateBy { it.id }
        for (cat in categories) {
            var cur = cat
            val visited = mutableSetOf<Long>()
            while (cur.parentId != 0L) {
                if (!visited.add(cur.id)) return false
                cur = byId[cur.parentId] ?: break
            }
        }
        return true
    }

    /**
     * Flattens a category list into depth-annotated rows so subcategories always appear grouped
     * beneath their parent, sorted alphabetically within each sibling level when [alphabetical] is true.
     */
    fun flattenForDisplay(
        categories: List<Category>,
        alphabetical: Boolean = false,
        descending: Boolean = false,
    ): List<DisplayNode> {
        val validIds = categories.map { it.id }.toSet()
        val comparator = when {
            alphabetical && descending -> compareByDescending<Category> { it.name.lowercase() }.thenBy { it.order }
            alphabetical -> compareBy<Category> { it.name.lowercase() }.thenBy { it.order }
            else -> compareBy<Category> { it.order }.thenBy { it.id }
        }
        val byParent = categories.groupBy { cat ->
            if (cat.parentId != 0L && cat.parentId in validIds) cat.parentId else 0L
        }.mapValues { (_, children) -> children.sortedWith(comparator) }

        val result = mutableListOf<DisplayNode>()
        val visited = mutableSetOf<Long>()
        fun visit(parentId: Long, depth: Int) {
            for (child in byParent[parentId].orEmpty()) {
                if (!visited.add(child.id)) continue
                result += DisplayNode(child, depth)
                visit(child.id, (depth + 1).coerceAtMost(4))
            }
        }
        visit(0L, 0)
        // Ensure any cyclic leftovers are still visible
        categories.filterNot { it.id in visited }.sortedWith(comparator).forEach {
            result += DisplayNode(it, 0)
        }
        return result
    }
}
// KMK <--
