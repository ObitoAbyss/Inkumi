package eu.kanade.tachiyomi.data.track.account

import eu.kanade.domain.track.service.TrackPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// KMK -->
/**
 * Stored account metadata for any tracker that supports multi-account linking.
 */
@Serializable
data class TrackerAccount(
    val id: String,
    val label: String,
    val username: String,
    val token: String = "",
    val password: String = "",
    val isDefault: Boolean = false,
    val isExpired: Boolean = false,
)

/**
 * Reusable multi-account store backed by [TrackPreferences] so every tracker shares a single
 * clean implementation instead of duplicating per-tracker account stores.
 */
class TrackerAccountStore(
    private val trackPreferences: TrackPreferences,
    private val json: Json,
) {
    fun accounts(trackerId: Long): List<TrackerAccount> {
        val raw = trackPreferences.trackerAccountsJson(trackerId).get()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<TrackerAccount>>(raw)
        }.getOrDefault(emptyList())
    }

    fun accountsFlow(trackerId: Long): Flow<List<TrackerAccount>> =
        trackPreferences.trackerAccountsJson(trackerId).changes().map { raw ->
            if (raw.isBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<TrackerAccount>>(raw) }.getOrDefault(emptyList())
            }
        }

    fun defaultAccount(trackerId: Long): TrackerAccount? {
        val list = accounts(trackerId)
        return list.firstOrNull { it.isDefault } ?: list.firstOrNull()
    }

    fun accountFor(trackerId: Long, accountId: String): TrackerAccount? {
        val list = accounts(trackerId)
        if (accountId.isBlank()) return list.firstOrNull { it.isDefault } ?: list.firstOrNull()
        return list.firstOrNull { it.id == accountId }
    }

    fun upsertAccount(trackerId: Long, account: TrackerAccount) {
        val current = accounts(trackerId).toMutableList()
        val existingIdx = current.indexOfFirst { it.id == account.id }
        val normalized = if (current.isEmpty() || (existingIdx != -1 && current[existingIdx].isDefault)) {
            account.copy(isDefault = true)
        } else {
            account
        }
        if (existingIdx != -1) {
            current[existingIdx] = normalized
        } else {
            current.add(normalized)
        }
        persist(trackerId, ensureSingleDefault(current))
    }

    fun setDefaultAccount(trackerId: Long, accountId: String) {
        val current = accounts(trackerId)
        if (current.none { it.id == accountId }) return
        persist(trackerId, current.map { it.copy(isDefault = it.id == accountId) })
    }

    fun removeAccount(trackerId: Long, accountId: String) {
        val remaining = accounts(trackerId).filterNot { it.id == accountId }
        persist(trackerId, ensureSingleDefault(remaining))
    }

    fun markExpired(trackerId: Long, accountId: String, expired: Boolean = true) {
        val targetId = accountId.ifBlank { defaultAccount(trackerId)?.id ?: return }
        val updated = accounts(trackerId).map {
            if (it.id == targetId) it.copy(isExpired = expired) else it
        }
        persist(trackerId, updated)
    }

    private fun ensureSingleDefault(list: List<TrackerAccount>): List<TrackerAccount> {
        if (list.isEmpty()) return emptyList()
        val defaultIdx = list.indexOfFirst { it.isDefault }.takeIf { it >= 0 } ?: 0
        return list.mapIndexed { idx, acc -> acc.copy(isDefault = idx == defaultIdx) }
    }

    private fun persist(trackerId: Long, accounts: List<TrackerAccount>) {
        val pref = trackPreferences.trackerAccountsJson(trackerId)
        if (accounts.isEmpty()) {
            pref.delete()
        } else {
            pref.set(json.encodeToString(accounts))
        }
    }
}
// KMK <--
