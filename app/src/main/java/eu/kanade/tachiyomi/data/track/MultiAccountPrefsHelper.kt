package eu.kanade.tachiyomi.data.track

import eu.kanade.domain.track.service.TrackPreferences
import exh.log.xLogW
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

// INKUMI -->
/**
 * Shared JSON-backed multi-account store for trackers implementing [MultiAccountTracker].
 * Keeps a reactive [MutableStateFlow] in sync and mirrors the default account onto legacy
 * single-account preferences so existing migrations and helpers stay consistent.
 */
class MultiAccountPrefsHelper<T : Any>(
    private val tracker: Tracker,
    private val trackPreferences: TrackPreferences,
    private val preferenceStore: PreferenceStore,
    private val json: Json,
    private val itemSerializer: KSerializer<T>,
    private val idOf: (T) -> String,
    private val isDefaultOf: (T) -> Boolean,
    private val withDefault: (T, Boolean) -> T,
    private val toSummary: (T) -> TrackerAccountSummary,
    private val legacyMigrator: () -> T?,
    private val syncLegacyPrefs: (T?) -> Unit,
) {
    private val lock = Any()
    private val listSerializer = ListSerializer(itemSerializer)
    private val pref = preferenceStore.getString(
        Preference.privateKey("track_accounts_${tracker.id}"),
        "",
    )

    @Volatile
    private var legacyMigrated = false
    private val _accountsFlow = MutableStateFlow<List<T>>(emptyList())
    private val loadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun preload() {
        if (legacyMigrated) return
        loadScope.launch { ensureLoaded() }
    }

    val accountsFlow: Flow<List<T>>
        get() {
            preload()
            return _accountsFlow.asStateFlow()
        }

    val summariesFlow: Flow<List<TrackerAccountSummary>>
        get() = accountsFlow.map { list -> list.map(toSummary) }

    fun getAccounts(): List<T> = ensureLoaded()

    fun getSummaries(): List<TrackerAccountSummary> = getAccounts().map(toSummary)

    fun defaultAccount(): T? {
        val list = getAccounts()
        return list.firstOrNull(isDefaultOf) ?: list.firstOrNull()
    }

    fun defaultAccountId(): String = defaultAccount()?.let(idOf) ?: ""

    fun accountFor(accountId: String): T? {
        val list = getAccounts()
        if (accountId.isNotBlank()) {
            return list.firstOrNull { idOf(it) == accountId }
        }
        return list.firstOrNull(isDefaultOf) ?: list.firstOrNull()
    }

    fun upsertAccount(account: T): T {
        synchronized(lock) {
            val current = ensureLoaded()
            val targetId = idOf(account)
            val existing = current.firstOrNull { idOf(it) == targetId }
            val shouldBeDefault = current.isEmpty() || existing?.let(isDefaultOf) == true || isDefaultOf(account)
            val normalizedAccount = withDefault(account, shouldBeDefault)
            val updated = if (shouldBeDefault) {
                current.filterNot { idOf(it) == targetId }.map { withDefault(it, false) } + normalizedAccount
            } else {
                current.filterNot { idOf(it) == targetId } + normalizedAccount
            }
            writeAccounts(updated)
            return normalizedAccount
        }
    }

    fun updateAccount(accountId: String, transform: (T) -> T) {
        synchronized(lock) {
            val current = ensureLoaded()
            val updated = current.map { item ->
                if (idOf(item) == accountId) transform(item) else item
            }
            writeAccounts(updated)
        }
    }

    fun setDefault(accountId: String) {
        synchronized(lock) {
            val current = ensureLoaded()
            if (current.none { idOf(it) == accountId }) return
            val updated = current.map { withDefault(it, idOf(it) == accountId) }
            writeAccounts(updated)
        }
    }

    fun removeAccount(accountId: String): Boolean {
        synchronized(lock) {
            val current = ensureLoaded()
            val remaining = current.filterNot { idOf(it) == accountId }
            if (remaining.size == current.size) return false
            val normalized = if (remaining.isNotEmpty() && remaining.none(isDefaultOf)) {
                remaining.mapIndexed { index, item -> withDefault(item, index == 0) }
            } else {
                remaining
            }
            writeAccounts(normalized)
            return true
        }
    }

    fun clearAll() {
        synchronized(lock) {
            pref.delete()
            _accountsFlow.value = emptyList()
            syncLegacyPrefs(null)
            trackPreferences.trackUsername(tracker).delete()
            trackPreferences.trackPassword(tracker).delete()
            trackPreferences.trackToken(tracker).delete()
            trackPreferences.trackAuthExpired(tracker).set(false)
        }
    }

    suspend fun adoptLegacyTracksIfNeeded() {
        val primaryId = defaultAccountId()
        if (primaryId.isBlank()) return
        runCatching {
            globalAppGraph.trackRepository.assignDefaultAccountForTracker(tracker.id, primaryId)
        }
    }

    suspend fun deleteAccountTracks(accountId: String) {
        if (accountId.isBlank()) return
        runCatching {
            globalAppGraph.trackRepository.deleteAllByTrackerIdAndAccountId(tracker.id, accountId)
        }
    }

    private fun ensureLoaded(): List<T> {
        synchronized(lock) {
            if (legacyMigrated) return _accountsFlow.value
            legacyMigrated = true
            val stored = readStored()
            if (stored.isNotEmpty()) {
                _accountsFlow.value = stored
                return stored
            }
            val migrated = runCatching(legacyMigrator).getOrNull()
            if (migrated != null) {
                val list = listOf(withDefault(migrated, true))
                writeAccounts(list)
                return list
            }
            _accountsFlow.value = emptyList()
            return emptyList()
        }
    }

    private fun readStored(): List<T> {
        val raw = pref.get()
        if (raw.isBlank()) return emptyList()
        return try {
            json.decodeFromString(listSerializer, raw)
        } catch (e: Exception) {
            xLogW("Failed to decode accounts for ${tracker.name}", e)
            emptyList()
        }
    }

    private fun writeAccounts(accounts: List<T>) {
        pref.set(json.encodeToString(listSerializer, accounts))
        _accountsFlow.value = accounts
        val primary = accounts.firstOrNull(isDefaultOf) ?: accounts.firstOrNull()
        syncLegacyPrefs(primary)
    }
}
// INKUMI <--
