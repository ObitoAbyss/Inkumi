package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import tachiyomi.data.DatabaseHandler
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class CategoriesRestorer(
    private val handler: DatabaseHandler = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
) {

    suspend operator fun invoke(backupCategories: List<BackupCategory>) {
        if (backupCategories.isNotEmpty()) {
            val dbCategories = getCategories.await()
            val dbCategoriesByName = dbCategories.associateBy { it.name }
            var nextOrder = dbCategories.maxOfOrNull { it.order }?.plus(1) ?: 0
            // KMK --> Track backup ID -> restored DB ID so parentId relationships survive restore.
            val idMap = mutableMapOf<Long, Long>()
            // KMK <--

            val categories = backupCategories
                .sortedBy { it.order }
                .map {
                    val dbCategory = dbCategoriesByName[it.name]
                    if (dbCategory != null) {
                        // KMK --> Also apply restored metadata to existing matching categories.
                        if (it.id != 0L) idMap[it.id] = dbCategory.id
                        handler.await(inTransaction = true) {
                            categoriesQueries.update(
                                name = null,
                                order = null,
                                flags = null,
                                hidden = if (it.hidden) 1L else 0L,
                                parentId = null,
                                excludeFromAll = if (it.excludeFromAll) 1L else 0L,
                                type = it.type?.toLong(),
                                categoryId = dbCategory.id,
                            )
                            if (it.trackStatus != null) {
                                categoriesQueries.updateTrackStatus(
                                    trackStatus = it.trackStatus?.toLong(),
                                    categoryId = dbCategory.id,
                                )
                            }
                            if (it.updateInterval != null) {
                                categoriesQueries.updateUpdateInterval(
                                    updateInterval = it.updateInterval?.toLong(),
                                    categoryId = dbCategory.id,
                                )
                            }
                            if (it.type != null) {
                                categoriesQueries.updateType(
                                    type = it.type?.toLong(),
                                    categoryId = dbCategory.id,
                                )
                            }
                        }
                        return@map dbCategory.copy(
                            hidden = it.hidden,
                            trackStatus = it.trackStatus ?: dbCategory.trackStatus,
                            updateInterval = it.updateInterval ?: dbCategory.updateInterval,
                            type = it.type ?: dbCategory.type,
                            excludeFromAll = it.excludeFromAll,
                        )
                        // KMK <--
                    }
                    val order = nextOrder++
                    handler.awaitOneExecutable(
                        // KMK -->
                        inTransaction = true,
                        // KMK <--
                    ) {
                        categoriesQueries.insert(
                            it.name,
                            order,
                            it.flags,
                            // KMK -->
                            hidden = if (it.hidden) 1L else 0L,
                            parentId = 0L,
                            trackStatus = it.trackStatus?.toLong(),
                            updateInterval = it.updateInterval?.toLong(),
                            excludeFromAll = if (it.excludeFromAll) 1L else 0L,
                            type = it.type?.toLong(),
                            dateAdded = it.dateAdded,
                            dateModified = it.dateModified,
                            // KMK <--
                        )
                        categoriesQueries.selectLastInsertedRowId()
                    }
                        .let { id ->
                            if (it.id != 0L) idMap[it.id] = id
                            it.toCategory(id).copy(order = order)
                        }
                }

            // KMK --> Second pass: restore parentId links once all categories exist.
            backupCategories
                .filter { it.parentId != 0L }
                .forEach { backupCat ->
                    val newId = idMap[backupCat.id] ?: return@forEach
                    val newParentId = idMap[backupCat.parentId] ?: return@forEach
                    if (newId != newParentId) {
                        handler.await {
                            categoriesQueries.update(
                                name = null,
                                order = null,
                                flags = null,
                                hidden = null,
                                parentId = newParentId,
                                excludeFromAll = null,
                                type = null,
                                categoryId = newId,
                            )
                        }
                    }
                }
            // KMK <--

            libraryPreferences.categorizedDisplaySettings.set(
                (dbCategories + categories)
                    .distinctBy { it.flags }
                    .size > 1,
            )
        }
    }
}
