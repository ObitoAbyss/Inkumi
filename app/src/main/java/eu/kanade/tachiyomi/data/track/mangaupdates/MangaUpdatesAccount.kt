package eu.kanade.tachiyomi.data.track.mangaupdates

import kotlinx.serialization.Serializable

// KMK -->
@Serializable
data class MangaUpdatesAccount(
    val id: String,
    val username: String,
    val sessionToken: String,
    val isDefault: Boolean = false,
)
// KMK <--
