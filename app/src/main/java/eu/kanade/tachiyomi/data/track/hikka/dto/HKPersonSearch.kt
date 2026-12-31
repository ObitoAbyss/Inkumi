package eu.kanade.tachiyomi.data.track.hikka.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// INKUMI -->
@Serializable
data class HKPerson(
    val slug: String,
    @SerialName("name_en")
    val nameEn: String? = null,
    @SerialName("name_ua")
    val nameUa: String? = null,
    @SerialName("name_native")
    val nameNative: String? = null,
)

@Serializable
data class HKPersonPagination(
    val pagination: HKPagination,
    val list: List<HKPerson> = emptyList(),
)

@Serializable
data class HKPersonMangaRole(
    @SerialName("name_en")
    val nameEn: String? = null,
    @SerialName("name_ua")
    val nameUa: String? = null,
)

@Serializable
data class HKPersonMangaItem(
    val roles: List<HKPersonMangaRole> = emptyList(),
    val manga: HKManga,
)

@Serializable
data class HKPersonMangaPagination(
    val pagination: HKPagination,
    val list: List<HKPersonMangaItem> = emptyList(),
)
// INKUMI <--
