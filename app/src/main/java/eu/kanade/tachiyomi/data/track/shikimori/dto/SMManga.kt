package eu.kanade.tachiyomi.data.track.shikimori.dto

import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.shikimori.ShikimoriApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SMManga(
    val id: Long,
    val name: String,
    val chapters: Long = 0,
    val image: SUMangaCover,
    val score: Double? = null,
    @SerialName("mal_score")
    val malScore: Double? = null,
    val url: String,
    val status: String = "",
    val kind: String = "",
    @SerialName("aired_on")
    val airedOn: String? = null,
) {
    fun toTrack(trackId: Long): TrackSearch {
        return TrackSearch.create(trackId).apply {
            remote_id = this@SMManga.id
            title = name
            total_chapters = chapters
            cover_url = ShikimoriApi.BASE_URL + image.preview
            summary = ""
            score = this@SMManga.score?.takeIf { it > 0.0 }
                ?: this@SMManga.malScore?.takeIf { it > 0.0 }
                ?: -1.0
            tracking_url = ShikimoriApi.BASE_URL + url
            publishing_status = this@SMManga.status
            publishing_type = kind
            start_date = airedOn ?: ""
        }
    }
}

@Serializable
data class SUMangaCover(
    val preview: String,
)
