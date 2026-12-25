package tachiyomi.domain.series.interactor

import kotlinx.coroutines.flow.Flow
import tachiyomi.domain.series.model.SeriesGroupWithMembers
import tachiyomi.domain.series.repository.SeriesGroupRepository

// KMK -->
class GetSeriesGroups(
    private val seriesGroupRepository: SeriesGroupRepository,
) {
    fun subscribe(): Flow<List<SeriesGroupWithMembers>> = seriesGroupRepository.getAllAsFlow()

    suspend fun await(): List<SeriesGroupWithMembers> = seriesGroupRepository.getAll()

    suspend fun awaitById(id: Long): SeriesGroupWithMembers? = seriesGroupRepository.getById(id)
}
// KMK <--
