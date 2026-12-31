package eu.kanade.tachiyomi.data.track.mdlist.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
    val title: JsonElement? = null,
    val description: JsonElement? = null,
    val status: String? = null,
    val year: Int? = null,
    val originalLanguage: String? = null,
)

fun JsonElement?.toStringMap(): Map<String, String> =
    (this as? JsonObject)
        ?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }
        ?.toMap()
        .orEmpty()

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
