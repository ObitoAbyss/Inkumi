package eu.kanade.tachiyomi.data.track.comick.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class CKPersonSearchItem(
    val name: String = "",
    val slug: String = "",
    val sml: Double = 0.0,
)

@Serializable
data class CKPersonDetailResponse(
    val artistAuthors: List<CKPersonWork> = emptyList(),
    val artists: List<CKPersonWork> = emptyList(),
    val authors: List<CKPersonWork> = emptyList(),
)

@Serializable
data class CKPersonWork(
    val slug: String = "",
    val title: String = "",
    @SerialName("bayesian_rating")
    val bayesianRating: String? = null,
    @SerialName("user_follow_count")
    val userFollowCount: Int = 0,
    @SerialName("md_covers")
    val mdCovers: List<CKPersonCover> = emptyList(),
)

@Serializable
data class CKPersonCover(
    val b2key: String? = null,
)

@Serializable
data class CKComicSlugResponse(
    val comic: CKComicHid? = null,
)

@Serializable
data class CKComicHid(
    val hid: String? = null,
)
// INKUMI <--
