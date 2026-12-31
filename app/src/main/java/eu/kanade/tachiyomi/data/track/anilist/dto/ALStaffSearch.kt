package eu.kanade.tachiyomi.data.track.anilist.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class ALStaffSearchResult(
    val data: ALStaffSearchPage? = null,
)

@Serializable
data class ALStaffSearchPage(
    @SerialName("Page")
    val page: ALStaffSearchData? = null,
)

@Serializable
data class ALStaffSearchData(
    val staff: List<ALStaffSearchEntry> = emptyList(),
)

@Serializable
data class ALStaffSearchEntry(
    val id: Long,
    val name: ALStaffName,
    val staffMedia: ALStaffMediaConnection? = null,
)

@Serializable
data class ALStaffMediaConnection(
    val edges: List<ALStaffMediaEdge> = emptyList(),
)

@Serializable
data class ALStaffMediaEdge(
    val staffRole: String? = null,
    val node: ALStaffMediaNode? = null,
)

@Serializable
data class ALStaffMediaNode(
    val id: Long,
    val title: ALItemTitle? = null,
    val coverImage: ItemCover? = null,
    val description: String? = null,
    val format: String? = null,
    val status: String? = null,
    val startDate: ALFuzzyDate? = null,
    val chapters: Long? = null,
    val averageScore: Int? = null,
    val isAdult: Boolean = false,
)
// INKUMI <--
