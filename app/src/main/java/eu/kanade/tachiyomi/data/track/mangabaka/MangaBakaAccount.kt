package eu.kanade.tachiyomi.data.track.mangabaka

import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class MangaBakaAccount(
    val id: String,
    val displayName: String,
    val oauth: MangaBakaOAuth,
    val isDefault: Boolean = false,
    val authExpired: Boolean = false,
)
// KMK <--
