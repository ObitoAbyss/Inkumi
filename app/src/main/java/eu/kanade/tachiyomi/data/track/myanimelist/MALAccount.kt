package eu.kanade.tachiyomi.data.track.myanimelist

import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class MALAccount(
    val id: String,
    val username: String,
    val oauth: MALOAuth,
    val isDefault: Boolean = false,
    val authExpired: Boolean = false,
)
// KMK <--
