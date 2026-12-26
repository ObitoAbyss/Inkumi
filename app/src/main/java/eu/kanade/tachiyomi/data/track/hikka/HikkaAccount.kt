package eu.kanade.tachiyomi.data.track.hikka

import eu.kanade.tachiyomi.data.track.hikka.dto.HKOAuth
import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class HikkaAccount(
    val id: String,
    val username: String,
    val oauth: HKOAuth,
    val isDefault: Boolean = false,
    val authExpired: Boolean = false,
)
// KMK <--
