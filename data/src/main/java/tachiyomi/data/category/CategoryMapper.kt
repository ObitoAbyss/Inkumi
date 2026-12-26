package tachiyomi.data.category

import tachiyomi.domain.category.model.Category

object CategoryMapper {
    fun mapCategory(
        id: Long,
        name: String,
        order: Long,
        flags: Long,
        // KMK -->
        hidden: Long,
        parentId: Long,
        trackStatus: Long?,
        updateInterval: Long?,
        excludeFromAll: Long,
        type: Long?,
        dateAdded: Long,
        dateModified: Long,
        // KMK <--
    ): Category {
        return Category(
            id = id,
            name = name,
            order = order,
            flags = flags,
            // KMK -->
            hidden = hidden == 1L,
            parentId = parentId,
            trackStatus = trackStatus?.toInt(),
            updateInterval = updateInterval?.toInt(),
            excludeFromAll = excludeFromAll == 1L,
            type = type?.toInt(),
            dateAdded = dateAdded,
            dateModified = dateModified,
            // KMK <--
        )
    }
}
