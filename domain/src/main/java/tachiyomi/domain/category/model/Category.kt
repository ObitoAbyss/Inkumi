package tachiyomi.domain.category.model

import java.io.Serializable

data class Category(
    val id: Long,
    val name: String,
    val order: Long,
    val flags: Long,
    // KMK -->
    val hidden: Boolean,
    val parentId: Long = 0L,
    val trackStatus: Int? = null,
    val updateInterval: Int? = null,
    val excludeFromAll: Boolean = false,
    val type: Int? = null,
    val dateAdded: Long = DATE_UNKNOWN,
    val dateModified: Long = DATE_UNKNOWN,
    // KMK <--
) : Serializable {

    val isSystemCategory: Boolean = id == UNCATEGORIZED_ID

    companion object {
        const val UNCATEGORIZED_ID = 0L

        // KMK --> 0 = "unknown, predates tracking". Sorters treat it as a fallback to id.
        const val DATE_UNKNOWN = 0L
        // KMK <--
    }
}
