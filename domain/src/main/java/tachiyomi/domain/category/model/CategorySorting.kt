package tachiyomi.domain.category.model

// KMK -->
/**
 * Display-only ordering for the library's category tabs and the category management screen.
 * None of these mutate the stored `sort` column.
 */
enum class CategorySortOrder {
    MANUAL,
    NAME_ASC,
    NAME_DESC,
    DATE_ADDED_NEWEST,
    DATE_ADDED_OLDEST,
    DATE_MODIFIED_NEWEST,
    DATE_MODIFIED_OLDEST,
    MOST_ITEMS,
    LEAST_ITEMS,
    ;

    companion object {
        fun fromStored(value: Int): CategorySortOrder {
            return entries.getOrElse(value) { MANUAL }
        }
    }
}

fun List<Category>.sortedForDisplay(sortOrder: CategorySortOrder): List<Category> {
    if (sortOrder == CategorySortOrder.MANUAL) return sortedBy { it.order }
    if (sortOrder == CategorySortOrder.MOST_ITEMS || sortOrder == CategorySortOrder.LEAST_ITEMS) {
        return sortedBy { it.order }
    }

    val byName = when (sortOrder) {
        CategorySortOrder.NAME_DESC -> compareBy(String.CASE_INSENSITIVE_ORDER, Category::name).reversed()
        else -> compareBy(String.CASE_INSENSITIVE_ORDER, Category::name)
    }
    if (sortOrder == CategorySortOrder.NAME_ASC || sortOrder == CategorySortOrder.NAME_DESC) {
        return sortedWith(byName)
    }

    val dateOf: (Category) -> Long = when (sortOrder) {
        CategorySortOrder.DATE_ADDED_NEWEST, CategorySortOrder.DATE_ADDED_OLDEST -> Category::dateAdded
        else -> Category::dateModified
    }
    val byDate: Comparator<Category> =
        if (sortOrder == CategorySortOrder.DATE_ADDED_NEWEST ||
            sortOrder == CategorySortOrder.DATE_MODIFIED_NEWEST
        ) {
            compareByDescending(dateOf)
        } else {
            compareBy(dateOf)
        }

    val dated = mutableListOf<Category>()
    val undated = mutableListOf<Category>()
    for (category in this) {
        if (dateOf(category) == Category.DATE_UNKNOWN) undated += category else dated += category
    }
    return dated.sortedWith(byDate) + undated.sortedBy { it.order }
}

fun List<Category>.sortedForDisplay(
    sortOrder: CategorySortOrder,
    counts: Map<Long, Int>?,
): List<Category> {
    val byCount = counts ?: return sortedForDisplay(sortOrder)
    return when (sortOrder) {
        CategorySortOrder.MOST_ITEMS -> sortedByDescending { byCount[it.id] ?: 0 }
        CategorySortOrder.LEAST_ITEMS -> sortedBy { byCount[it.id] ?: 0 }
        else -> sortedForDisplay(sortOrder)
    }
}
// KMK <--
