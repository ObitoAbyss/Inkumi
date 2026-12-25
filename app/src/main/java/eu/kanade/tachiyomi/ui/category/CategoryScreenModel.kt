package eu.kanade.tachiyomi.ui.category

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import dev.icerock.moko.resources.StringResource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tachiyomi.domain.category.interactor.CreateCategoryWithName
import tachiyomi.domain.category.interactor.DeleteCategory
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.HideCategory
import tachiyomi.domain.category.interactor.RenameCategory
import tachiyomi.domain.category.interactor.ReorderCategory
import tachiyomi.domain.category.interactor.SetCategoryParent
import tachiyomi.domain.category.interactor.SetCategoryTrackStatus
import tachiyomi.domain.category.interactor.SetCategoryUpdateInterval
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategoryUpdate
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.category.service.CategoryReaderPreferences
import tachiyomi.domain.category.service.CategoryTreeHandler
import tachiyomi.i18n.MR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class CategoryScreenModel(
    private val getCategories: GetCategories = Injekt.get(),
    private val createCategoryWithName: CreateCategoryWithName = Injekt.get(),
    private val deleteCategory: DeleteCategory = Injekt.get(),
    private val reorderCategory: ReorderCategory = Injekt.get(),
    private val renameCategory: RenameCategory = Injekt.get(),
    // KMK -->
    private val hideCategory: HideCategory = Injekt.get(),
    private val setCategoryParent: SetCategoryParent = Injekt.get(),
    private val setCategoryTrackStatus: SetCategoryTrackStatus = Injekt.get(),
    private val setCategoryUpdateInterval: SetCategoryUpdateInterval = Injekt.get(),
    private val categoryReaderPreferences: CategoryReaderPreferences = Injekt.get(),
    private val categoryRepository: CategoryRepository = Injekt.get(),
    // KMK <--
) : StateScreenModel<CategoryScreenState>(CategoryScreenState.Loading) {

    private val _events: Channel<CategoryEvent> = Channel()
    val events = _events.receiveAsFlow()

    init {
        screenModelScope.launch {
            getCategories.subscribe()
                .collectLatest { categories ->
                    mutableState.update {
                        CategoryScreenState.Success(
                            categories = categories
                                .filterNot(Category::isSystemCategory)
                                .toImmutableList(),
                        )
                    }
                }
        }
    }

    fun createCategory(name: String) {
        screenModelScope.launch {
            when (createCategoryWithName.await(name)) {
                is CreateCategoryWithName.Result.InternalError -> _events.send(CategoryEvent.InternalError)
                else -> {}
            }
        }
    }

    // KMK -->
    fun createSubcategory(name: String, parentId: Long) {
        screenModelScope.launch {
            when (createCategoryWithName.await(name, parentId = parentId)) {
                is CreateCategoryWithName.Result.InternalError -> _events.send(CategoryEvent.InternalError)
                else -> {}
            }
        }
    }

    fun hideCategory(category: Category) {
        screenModelScope.launch {
            when (hideCategory.await(category)) {
                is HideCategory.Result.InternalError -> _events.send(CategoryEvent.InternalError)
                else -> {}
            }
        }
    }
    // KMK <--

    fun deleteCategory(categoryId: Long) {
        screenModelScope.launch {
            when (deleteCategory.await(categoryId = categoryId)) {
                is DeleteCategory.Result.InternalError -> _events.send(CategoryEvent.InternalError)
                else -> {}
            }
        }
    }

    fun changeOrder(category: Category, newIndex: Int) {
        screenModelScope.launch {
            when (reorderCategory.await(category, newIndex)) {
                is ReorderCategory.Result.InternalError -> _events.send(CategoryEvent.InternalError)
                else -> {}
            }
        }
    }

    fun renameCategory(category: Category, name: String) {
        screenModelScope.launch {
            when (renameCategory.await(category, name)) {
                is RenameCategory.Result.InternalError -> _events.send(CategoryEvent.InternalError)
                else -> {}
            }
        }
    }

    // KMK -->
    fun getCategoryReaderMode(category: Category): String? =
        categoryReaderPreferences.getReaderMode(category.id, category.parentId)

    fun saveCategoryOptions(
        category: Category,
        parentId: Long,
        trackStatus: Int?,
        updateIntervalDays: Int?,
        readerMode: String?,
        excludeFromAll: Boolean,
    ) {
        screenModelScope.launch {
            if (parentId != category.parentId) {
                setCategoryParent.await(category.id, parentId)
            }
            if (excludeFromAll != category.excludeFromAll) {
                categoryRepository.updatePartial(
                    CategoryUpdate(id = category.id, excludeFromAll = excludeFromAll),
                )
            }
            if (trackStatus != category.trackStatus) {
                setCategoryTrackStatus.await(category.id, trackStatus)
            }
            if (updateIntervalDays != category.updateInterval) {
                setCategoryUpdateInterval.await(category.id, updateIntervalDays)
            }
            categoryReaderPreferences.setReaderMode(category.id, readerMode, parentId)
        }
    }

    fun sortCategories(descending: Boolean) {
        val current = (state.value as? CategoryScreenState.Success)?.categories ?: return
        screenModelScope.launch {
            val sorted = CategoryTreeHandler.flattenForDisplay(
                categories = current,
                alphabetical = true,
                descending = descending,
            )
            val updates = sorted.mapIndexed { index, node ->
                CategoryUpdate(id = node.category.id, order = index.toLong())
            }
            categoryRepository.updatePartial(updates)
        }
    }
    // KMK <--

    fun showDialog(dialog: CategoryDialog) {
        mutableState.update {
            when (it) {
                CategoryScreenState.Loading -> it
                is CategoryScreenState.Success -> it.copy(dialog = dialog)
            }
        }
    }

    fun dismissDialog() {
        mutableState.update {
            when (it) {
                CategoryScreenState.Loading -> it
                is CategoryScreenState.Success -> it.copy(dialog = null)
            }
        }
    }
}

sealed interface CategoryDialog {
    data object Create : CategoryDialog
    data class Rename(val category: Category) : CategoryDialog
    data class Delete(val category: Category) : CategoryDialog
    // KMK -->
    data class CreateSubcategory(val parent: Category) : CategoryDialog
    data class Options(val category: Category) : CategoryDialog
    // KMK <--
}

sealed interface CategoryEvent {
    sealed class LocalizedMessage(val stringRes: StringResource) : CategoryEvent
    data object InternalError : LocalizedMessage(MR.strings.internal_error)
}

sealed interface CategoryScreenState {

    @Immutable
    data object Loading : CategoryScreenState

    @Immutable
    data class Success(
        val categories: ImmutableList<Category>,
        val dialog: CategoryDialog? = null,
    ) : CategoryScreenState {

        val isEmpty: Boolean
            get() = categories.isEmpty()
    }
}
