package eu.kanade.tachiyomi.data.track.shikimori

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableTracker
import eu.kanade.tachiyomi.data.track.MultiAccountPrefsHelper
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMOAuth
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import uy.kohesive.injekt.injectLazy
import java.util.concurrent.ConcurrentHashMap
import tachiyomi.domain.track.model.Track as DomainTrack

// KMK -->
class Shikimori(id: Long) : BaseTracker(id, "Shikimori"), DeletableTracker, MultiAccountTracker {
// KMK <--

    companion object {
        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 5L
        const val REREADING = 6L

        private val SCORE_LIST = IntRange(0, 10)
            .map(Int::toString)
            .toImmutableList()
    }

    private val json: Json by injectLazy()
    // KMK -->
    private val preferenceStore: PreferenceStore by injectLazy()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class AccountSession(
        val interceptor: ShikimoriInterceptor,
        val api: ShikimoriApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = preferenceStore,
            json = json,
            itemSerializer = ShikimoriAccount.serializer(),
            idOf = { it.id },
            isDefaultOf = { it.isDefault },
            withDefault = { acc, isDefault -> acc.copy(isDefault = isDefault) },
            toSummary = { acc ->
                TrackerAccountSummary(
                    id = acc.id,
                    displayName = acc.username.ifBlank { acc.userId },
                    isDefault = acc.isDefault,
                    isExpired = false,
                )
            },
            legacyMigrator = {
                val legacyUserId = super.getUsername()
                val legacyToken = restoreLegacyToken()
                if (legacyUserId.isNotBlank() && legacyToken != null) {
                    ShikimoriAccount(
                        id = legacyUserId,
                        username = legacyUserId,
                        userId = legacyUserId,
                        oauth = legacyToken,
                        isDefault = true,
                    )
                } else {
                    null
                }
            },
            syncLegacyPrefs = { primary ->
                if (primary != null) {
                    saveCredentials(primary.userId, primary.oauth.accessToken)
                    trackPreferences.trackToken(this).set(json.encodeToString(primary.oauth))
                } else {
                    super.logout()
                    trackPreferences.trackToken(this).delete()
                }
            },
        )
    }

    override val isLoggedIn: Boolean
        get() = accountsHelper.getAccounts().isNotEmpty()

    override val isLoggedInFlow: Flow<Boolean>
        get() = accountsHelper.accountsFlow.map { it.isNotEmpty() }

    override fun isAccountLoggedIn(accountId: String): Boolean {
        return accountsHelper.accountFor(accountId) != null
    }

    override fun getAccountSummaries(): List<TrackerAccountSummary> = accountsHelper.getSummaries()

    override val accountSummariesFlow: Flow<List<TrackerAccountSummary>>
        get() = accountsHelper.summariesFlow

    override fun defaultAccountId(): String = accountsHelper.defaultAccountId()

    override fun setDefaultAccount(accountId: String) = accountsHelper.setDefault(accountId)

    override fun logoutAccount(accountId: String) {
        sessions.remove(accountId)?.interceptor?.newAuth(null, persist = false)
        if (accountsHelper.removeAccount(accountId)) {
            cleanupScope.launch { accountsHelper.deleteAccountTracks(accountId) }
        }
    }

    private fun resolveAccount(accountId: String): ShikimoriAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = ShikimoriInterceptor(this, resolvedId, account?.oauth)
            AccountSession(interceptor, ShikimoriApi(id, client, interceptor))
        }
    }

    private fun apiFor(accountId: String = ""): ShikimoriApi = sessionFor(accountId).api
    // KMK <--

    override fun getScoreList(): ImmutableList<String> = SCORE_LIST

    override fun displayScore(track: DomainTrack): String {
        return track.score.toInt().toString()
    }

    private suspend fun add(track: Track): Track {
        // KMK -->
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Shikimori")
        track.account_id = account.id
        return apiFor(account.id).addLibManga(track, account.userId)
        // KMK <--
    }

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED) {
            if (didReadChapter) {
                if (track.last_chapter_read.toLong() == track.total_chapters && track.total_chapters > 0) {
                    track.status = COMPLETED
                } else if (track.status != REREADING) {
                    track.status = READING
                }
            }
        }

        // KMK -->
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Shikimori")
        track.account_id = account.id
        return apiFor(account.id).updateLibManga(track, account.userId)
        // KMK <--
    }

    override suspend fun delete(track: DomainTrack) {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteLibManga(track)
        // KMK <--
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        // KMK -->
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Shikimori")
        track.account_id = account.id
        val remoteTrack = apiFor(account.id).findLibManga(track, account.userId)
        // KMK <--
        return if (remoteTrack != null) {
            track.copyPersonalFrom(remoteTrack)
            track.library_id = remoteTrack.library_id

            if (track.status != COMPLETED) {
                val isRereading = track.status == REREADING
                track.status = if (!isRereading && hasReadChapters) READING else track.status
            }

            update(track)
        } else {
            // Set default fields if it's not found in the list
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            track.score = 0.0
            add(track)
        }
    }

    override suspend fun search(query: String): List<TrackSearch> =
        // KMK -->
        search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        return apiFor(accountId).search(query)
    }
    // KMK <--

    override suspend fun refresh(track: Track): Track {
        // KMK -->
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Shikimori")
        track.account_id = account.id
        apiFor(account.id).findLibManga(track, account.userId)?.let { remoteTrack ->
            // KMK <--
            track.library_id = remoteTrack.library_id
            track.copyPersonalFrom(remoteTrack)
            track.total_chapters = remoteTrack.total_chapters
        } ?: throw Exception("Could not find manga")
        return track
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        return apiFor(accountId).getMangaMetadata(track)
        // KMK <--
    }

    override fun getLogo() = R.drawable.brand_shikimori

    override fun getStatusList(): List<Long> {
        return listOf(READING, COMPLETED, ON_HOLD, DROPPED, PLAN_TO_READ, REREADING)
    }

    override fun getStatus(status: Long): StringResource? = when (status) {
        READING -> MR.strings.reading
        PLAN_TO_READ -> MR.strings.plan_to_read
        COMPLETED -> MR.strings.completed
        ON_HOLD -> MR.strings.on_hold
        DROPPED -> MR.strings.dropped
        REREADING -> MR.strings.repeating
        else -> null
    }

    override fun getReadingStatus(): Long = READING

    override fun getRereadingStatus(): Long = REREADING

    override fun getCompletionStatus(): Long = COMPLETED

    override suspend fun login(username: String, password: String) = login(password)

    suspend fun login(code: String) {
        // KMK -->
        try {
            val tempInterceptor = ShikimoriInterceptor(this, accountId = "", initialOAuth = null)
            val tempApi = ShikimoriApi(id, client, tempInterceptor)
            val oauth = tempApi.accessToken(code)
            tempInterceptor.newAuth(oauth, persist = false)
            val userId = tempApi.getCurrentUser().toString()
            val saved = accountsHelper.upsertAccount(
                ShikimoriAccount(
                    id = userId,
                    username = userId,
                    userId = userId,
                    oauth = oauth,
                ),
            )
            val newInterceptor = ShikimoriInterceptor(this, saved.id, saved.oauth)
            sessions[saved.id]?.interceptor?.newAuth(null, persist = false)
            sessions[saved.id] = AccountSession(newInterceptor, ShikimoriApi(id, client, newInterceptor))
            accountsHelper.adoptLegacyTracksIfNeeded()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "Shikimori login failed" }
            if (accountsHelper.getAccounts().isEmpty()) {
                logout()
            }
        }
        // KMK <--
    }

    // KMK -->
    fun saveToken(oauth: SMOAuth?, accountId: String = defaultAccountId()) {
        if (oauth == null || accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(oauth = oauth) }
    }

    fun restoreToken(accountId: String = defaultAccountId()): SMOAuth? {
        return resolveAccount(accountId)?.oauth ?: restoreLegacyToken()
    }

    private fun restoreLegacyToken(): SMOAuth? {
        return try {
            json.decodeFromString<SMOAuth>(trackPreferences.trackToken(this).get())
        } catch (e: Exception) {
            null
        }
    }
    // KMK <--

    override fun logout() {
        // KMK -->
        sessions.values.forEach { it.interceptor.newAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
        // KMK <--
    }

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    // KMK <--
}
