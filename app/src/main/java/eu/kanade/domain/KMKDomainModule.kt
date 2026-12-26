package eu.kanade.domain

import eu.kanade.domain.extension.interactor.RefreshExtensionStores
import tachiyomi.data.libraryUpdateError.LibraryUpdateErrorRepositoryImpl
import tachiyomi.data.libraryUpdateError.LibraryUpdateErrorWithRelationsRepositoryImpl
import tachiyomi.data.libraryUpdateErrorMessage.LibraryUpdateErrorMessageRepositoryImpl
import tachiyomi.data.series.SeriesGroupRepositoryImpl
import tachiyomi.domain.category.interactor.GetCategoryUpdateInterval
import tachiyomi.domain.category.interactor.MergeCategories
import tachiyomi.domain.category.interactor.SetCategoryParent
import tachiyomi.domain.category.interactor.SetCategoryTrackStatus
import tachiyomi.domain.category.interactor.SetCategoryType
import tachiyomi.domain.category.interactor.SetCategoryUpdateInterval
import tachiyomi.domain.category.interactor.SyncCategoriesWithTrackStatus
import tachiyomi.domain.category.interactor.UpdateCategory
import tachiyomi.domain.category.service.CategoryReaderPreferences
import tachiyomi.domain.libraryUpdateError.interactor.DeleteLibraryUpdateErrors
import tachiyomi.domain.libraryUpdateError.interactor.GetLibraryUpdateErrorWithRelations
import tachiyomi.domain.libraryUpdateError.interactor.GetLibraryUpdateErrors
import tachiyomi.domain.libraryUpdateError.interactor.InsertLibraryUpdateErrors
import tachiyomi.domain.libraryUpdateError.repository.LibraryUpdateErrorRepository
import tachiyomi.domain.libraryUpdateError.repository.LibraryUpdateErrorWithRelationsRepository
import tachiyomi.domain.libraryUpdateErrorMessage.interactor.DeleteLibraryUpdateErrorMessages
import tachiyomi.domain.libraryUpdateErrorMessage.interactor.GetLibraryUpdateErrorMessages
import tachiyomi.domain.libraryUpdateErrorMessage.interactor.InsertLibraryUpdateErrorMessages
import tachiyomi.domain.libraryUpdateErrorMessage.repository.LibraryUpdateErrorMessageRepository
import tachiyomi.domain.series.interactor.AssignMangaToSeries
import tachiyomi.domain.series.interactor.GetSeriesGroups
import tachiyomi.domain.series.interactor.ManageSeriesGroup
import tachiyomi.domain.series.repository.SeriesGroupRepository
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addFactory
import uy.kohesive.injekt.api.addSingletonFactory
import uy.kohesive.injekt.api.get

class KMKDomainModule : InjektModule {

    override fun InjektRegistrar.registerInjectables() {
        addSingletonFactory<LibraryUpdateErrorWithRelationsRepository> {
            LibraryUpdateErrorWithRelationsRepositoryImpl(get())
        }
        addFactory { GetLibraryUpdateErrorWithRelations(get()) }

        addSingletonFactory<LibraryUpdateErrorMessageRepository> { LibraryUpdateErrorMessageRepositoryImpl(get()) }
        addFactory { GetLibraryUpdateErrorMessages(get()) }
        addFactory { DeleteLibraryUpdateErrorMessages(get()) }
        addFactory { InsertLibraryUpdateErrorMessages(get()) }

        addSingletonFactory<LibraryUpdateErrorRepository> { LibraryUpdateErrorRepositoryImpl(get()) }
        addFactory { GetLibraryUpdateErrors(get()) }
        addFactory { DeleteLibraryUpdateErrors(get()) }
        addFactory { InsertLibraryUpdateErrors(get()) }

        addFactory { RefreshExtensionStores(get(), get()) }

        addSingletonFactory<SeriesGroupRepository> { SeriesGroupRepositoryImpl(get()) }
        addFactory { GetSeriesGroups(get()) }
        addFactory { AssignMangaToSeries(get()) }
        addFactory { ManageSeriesGroup(get()) }

        addSingletonFactory { CategoryReaderPreferences(get()) }
        addFactory { GetCategoryUpdateInterval(get()) }
        addFactory { SetCategoryUpdateInterval(get()) }
        addFactory { SetCategoryTrackStatus(get()) }
        addFactory { SetCategoryType(get()) }
        addFactory { SetCategoryParent(get()) }
        addFactory { UpdateCategory(get()) }
        addFactory { MergeCategories(get(), get()) }
        addFactory { SyncCategoriesWithTrackStatus(get(), get()) }
    }
}
