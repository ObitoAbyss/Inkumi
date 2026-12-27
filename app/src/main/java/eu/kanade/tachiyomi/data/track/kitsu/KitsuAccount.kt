package eu.kanade.tachiyomi.data.track.kitsu

import eu.kanade.tachiyomi.data.track.kitsu.dto.KitsuOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class KitsuAccount(
    val id: String,
    val email: String,
    val userId: String,
    val oauth: KitsuOAuth,
    val isDefault: Boolean = false,
)
// KMK <--
