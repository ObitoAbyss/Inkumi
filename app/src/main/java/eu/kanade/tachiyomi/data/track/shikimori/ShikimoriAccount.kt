package eu.kanade.tachiyomi.data.track.shikimori

import eu.kanade.tachiyomi.data.track.shikimori.dto.SMOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class ShikimoriAccount(
    val id: String,
    val username: String,
    val userId: String,
    val oauth: SMOAuth,
    val isDefault: Boolean = false,
)
// KMK <--
