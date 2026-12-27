package eu.kanade.tachiyomi.data.track.bangumi

import eu.kanade.tachiyomi.data.track.bangumi.dto.BGMOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class BangumiAccount(
    val id: String,
    val username: String,
    val oauth: BGMOAuth,
    val isDefault: Boolean = false,
)
// KMK <--
