package eu.kanade.tachiyomi.data.track.bangumi.dto

import eu.kanade.tachiyomi.data.track.model.TrackSearch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class BGMPersonSearchResult(
    val total: Int = 0,
    val data: List<BGMPerson> = emptyList(),
)

@Serializable
data class BGMPerson(
    val id: Long,
    val name: String = "",
    val type: Int = 1,
    val career: List<String> = emptyList(),
)

@Serializable
data class BGMPersonSubject(
    val id: Long,
    val type: Int = 0,
    val name: String = "",
    @SerialName("name_cn")
    val nameCn: String = "",
    val image: String? = null,
    val staff: String = "",
    val eps: String = "",
) {
    fun toTrackSearch(
        trackId: Long,
        roles: List<String> = emptyList(),
    ): TrackSearch = TrackSearch.create(trackId).apply {
        remote_id = this@BGMPersonSubject.id
        title = nameCn.ifBlank { name }
        cover_url = image.orEmpty()
        summary = listOfNotNull(
            if (nameCn.isNotBlank() && name.isNotBlank()) "作品原名：$name" else null,
            if (roles.isNotEmpty()) "Staff: ${roles.distinct().joinToString(", ")}" else null,
        ).joinToString("\n")
        score = -1.0
        tracking_url = "https://bangumi.tv/subject/${this@BGMPersonSubject.id}"
        total_chapters = eps.toLongOrNull() ?: 0L
        start_date = ""
    }
}
// INKUMI <--
