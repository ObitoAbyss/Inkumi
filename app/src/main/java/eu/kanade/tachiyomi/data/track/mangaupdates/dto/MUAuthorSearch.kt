package eu.kanade.tachiyomi.data.track.mangaupdates.dto

import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.util.lang.htmlDecode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class MUAuthorSearchResponse(
    @SerialName("total_hits")
    val totalHits: Int = 0,
    val results: List<MUAuthorSearchHit> = emptyList(),
)

@Serializable
data class MUAuthorSearchHit(
    val record: MUAuthorRecord,
    @SerialName("hit_name")
    val hitName: String? = null,
)

@Serializable
data class MUAuthorRecord(
    val id: Long,
    val name: String = "",
    val stats: MUAuthorStats? = null,
)

@Serializable
data class MUAuthorStats(
    @SerialName("total_series")
    val totalSeries: Int = 0,
)

@Serializable
data class MUAuthorSeriesResponse(
    @SerialName("series_list")
    val seriesList: List<MUAuthorSeriesItem> = emptyList(),
)

@Serializable
data class MUAuthorSeriesItem(
    val title: String = "",
    @SerialName("series_id")
    val seriesId: Long,
    val url: String? = null,
    val year: Int? = null,
) {
    fun toTrackSearch(trackId: Long): TrackSearch = TrackSearch.create(trackId).apply {
        remote_id = seriesId
        title = this@MUAuthorSeriesItem.title.htmlDecode()
        tracking_url = url.orEmpty()
        start_date = year?.toString() ?: ""
        cover_url = ""
        summary = ""
        score = -1.0
    }
}
// INKUMI <--
