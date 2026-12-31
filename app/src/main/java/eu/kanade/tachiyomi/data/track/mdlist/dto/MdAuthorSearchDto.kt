package eu.kanade.tachiyomi.data.track.mdlist.dto

import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class MdAuthorCollectionDto(
    val data: List<MdAuthorDataDto> = emptyList(),
)

@Serializable
data class MdAuthorDataDto(
    val id: String,
    val attributes: MdAuthorAttributesDto? = null,
)

@Serializable
data class MdAuthorAttributesDto(
    val name: String = "",
)

@Serializable
data class MdAuthorMangaListDto(
    val data: List<MdAuthorMangaDataDto> = emptyList(),
)

@Serializable
data class MdAuthorMangaDataDto(
    val id: String,
    val attributes: MdAuthorMangaAttributesDto? = null,
    val relationships: List<MdAuthorRelationshipDto> = emptyList(),
)

@Serializable
data class MdAuthorMangaAttributesDto(
    val title: Map<String, String> = emptyMap(),
    val description: Map<String, String> = emptyMap(),
    val status: String? = null,
    val year: Int? = null,
    val originalLanguage: String? = null,
)

@Serializable
data class MdAuthorRelationshipDto(
    val id: String = "",
    val type: String = "",
    val attributes: MdAuthorRelationshipAttributesDto? = null,
)

@Serializable
data class MdAuthorRelationshipAttributesDto(
    val name: String? = null,
    val fileName: String? = null,
)
// INKUMI <--
