package eu.kanade.tachiyomi.data.track.comick

import eu.kanade.tachiyomi.data.track.comick.dto.ComickOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class ComicKAccount(
    val id: String,
    val username: String,
    val oauth: ComickOAuth,
    val isDefault: Boolean = false,
    val authExpired: Boolean = false,
)
// KMK <--
