package eu.kanade.tachiyomi.data.track.shikimori.dto

import eu.kanade.tachiyomi.data.track.model.TrackSearch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class SMPersonGraphQLResponse(
    val data: SMPersonGraphQLData? = null,
)

@Serializable
data class SMPersonGraphQLData(
    val people: List<SMPersonSummary> = emptyList(),
)

@Serializable
data class SMPersonSummary(
    val id: String,
    val name: String = "",
    val russian: String? = null,
    val isMangaka: Boolean = false,
)

@Serializable
data class SMPersonDetails(
    val id: Long,
    val name: String = "",
    val works: List<SMPersonWork> = emptyList(),
)

@Serializable
data class SMPersonWork(
    val manga: SMPersonManga? = null,
    val role: String? = null,
)

@Serializable
data class SMPersonManga(
    val id: Long,
    val name: String = "",
    val chapters: Long = 0,
    val image: SMPersonMangaImage? = null,
    val score: String? = null,
    @SerialName("mal_score")
    val malScore: String? = null,
    val url: String = "",
    val status: String = "",
    val kind: String = "",
    @SerialName("aired_on")
    val airedOn: String? = null,
) {
    fun parsedScore(): Double =
        score?.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: malScore?.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: -1.0

    fun toTrack(trackId: Long, baseUrl: String): TrackSearch {
        val rawImage = image?.preview?.takeIf { it.isNotBlank() }
            ?: image?.original?.takeIf { it.isNotBlank() }
        return TrackSearch.create(trackId).apply {
            remote_id = this@SMPersonManga.id
            title = name
            total_chapters = chapters
            cover_url = rawImage?.let {
                if (it.startsWith("http", ignoreCase = true)) it else baseUrl + it
            }.orEmpty()
            summary = ""
            score = parsedScore()
            tracking_url = if (url.isBlank() || url.startsWith("http", ignoreCase = true)) {
                url
            } else {
                baseUrl + url
            }
            publishing_status = this@SMPersonManga.status
            publishing_type = kind
            start_date = airedOn ?: ""
        }
    }
}

@Serializable
data class SMPersonMangaImage(
    val original: String? = null,
    val preview: String? = null,
)
// INKUMI <--
