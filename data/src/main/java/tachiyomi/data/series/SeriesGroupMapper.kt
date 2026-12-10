package tachiyomi.data.series

import tachiyomi.domain.series.model.SeriesGroup
import tachiyomi.domain.series.model.SeriesGroupMember

object SeriesGroupMapper {
    fun mapSeriesGroup(
        id: Long,
        name: String,
        coverUpdatedAt: Long,
        coverMangaId: Long?,
    ): SeriesGroup = SeriesGroup(
        id = id,
        name = name,
        coverUpdatedAt = coverUpdatedAt,
        coverMangaId = coverMangaId,
    )

    fun mapSeriesGroupMember(
        seriesId: Long,
        mangaId: Long,
        sortOrder: Long,
    ): SeriesGroupMember = SeriesGroupMember(
        seriesId = seriesId,
        mangaId = mangaId,
        sortOrder = sortOrder.toInt(),
    )
}
