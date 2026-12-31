package eu.kanade.tachiyomi.data.track

import eu.kanade.tachiyomi.data.track.model.TrackSearch
import kotlinx.coroutines.flow.Flow

// INKUMI -->
data class TrackerAccountSummary(
    val id: String,
    val displayName: String,
    val isDefault: Boolean = false,
    val isExpired: Boolean = false,
)

interface MultiAccountTracker : Tracker {
    fun getAccountSummaries(): List<TrackerAccountSummary>
    val accountSummariesFlow: Flow<List<TrackerAccountSummary>>
    fun defaultAccountId(): String
    fun setDefaultAccount(accountId: String)
    fun logoutAccount(accountId: String, deleteTracks: Boolean = false)
    suspend fun adoptLegacyTracksIfNeeded() {}
    fun expiredAccountIds(): Set<String> = emptySet()
    suspend fun search(query: String, accountId: String): List<TrackSearch>
    suspend fun searchByAuthor(
        query: String,
        accountId: String,
        includeNovels: Boolean = false,
    ): List<TrackSearch> = searchByAuthor(query, includeNovels)
}
// INKUMI <--
