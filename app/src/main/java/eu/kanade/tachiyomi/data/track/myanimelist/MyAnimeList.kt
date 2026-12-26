package eu.kanade.tachiyomi.data.track.myanimelist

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
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALOAuth
import exh.log.xLogW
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
class MyAnimeList(id: Long) : BaseTracker(id, "MyAnimeList"), DeletableTracker, MultiAccountTracker {
// KMK <--

    companion object {
        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 6L
        const val REREADING = 7L

        private const val SEARCH_ID_PREFIX = "id:"
        private const val SEARCH_LIST_PREFIX = "my:"

        private val SCORE_LIST = IntRange(0, 10)
            .map(Int::toString)
            .toImmutableList()
    }

    private val json: Json by injectLazy()
    // KMK -->
    private val preferenceStore: PreferenceStore by injectLazy()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class AccountSession(
        val interceptor: MyAnimeListInterceptor,
        val api: MyAnimeListApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = preferenceStore,
            json = json,
            itemSerializer = MALAccount.serializer(),
            idOf = { it.id },
            isDefaultOf = { it.isDefault },
            withDefault = { acc, isDefault -> acc.copy(isDefault = isDefault) },
            toSummary = { acc ->
                TrackerAccountSummary(
                    id = acc.id,
                    displayName = acc.username.ifBlank { acc.id },
                    isDefault = acc.isDefault,
                    isExpired = acc.authExpired,
                )
            },
            legacyMigrator = {
                val legacyUsername = super.getUsername()
                val legacyOAuth = loadLegacyOAuth()
                if (legacyUsername.isNotBlank() && legacyOAuth != null) {
                    MALAccount(
                        id = legacyUsername,
                        username = legacyUsername,
                        oauth = legacyOAuth,
                        isDefault = true,
                        authExpired = trackPreferences.trackAuthExpired(this).get(),
                    )
                } else {
                    null
                }
            },
            syncLegacyPrefs = { primary ->
                if (primary != null) {
                    saveCredentials(primary.username, primary.oauth.accessToken)
                    trackPreferences.trackToken(this).set(json.encodeToString(primary.oauth))
                    trackPreferences.trackAuthExpired(this).set(primary.authExpired)
                } else {
                    super.logout()
                    trackPreferences.trackToken(this).delete()
                    trackPreferences.trackAuthExpired(this).set(false)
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
        sessions.remove(accountId)?.interceptor?.setAuth(null, persist = false)
        if (accountsHelper.removeAccount(accountId)) {
            cleanupScope.launch { accountsHelper.deleteAccountTracks(accountId) }
        }
    }

    private fun resolveAccount(accountId: String): MALAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = MyAnimeListInterceptor(this, resolvedId, account?.oauth)
            AccountSession(interceptor, MyAnimeListApi(id, client, interceptor))
        }
    }

    private fun apiFor(accountId: String = ""): MyAnimeListApi = sessionFor(accountId).api
    // KMK <--

    override val supportsReadingDates: Boolean = true

    override fun getLogo() = R.drawable.brand_myanimelist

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

    override fun getScoreList(): ImmutableList<String> = SCORE_LIST

    override fun displayScore(track: DomainTrack): String {
        return track.score.toInt().toString()
    }

    private suspend fun add(track: Track): Track {
        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateItem(track)
        // KMK <--
    }

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED) {
            if (didReadChapter) {
                if (track.last_chapter_read.toLong() == track.total_chapters && track.total_chapters > 0) {
                    track.status = COMPLETED
                    track.finished_reading_date = System.currentTimeMillis()
                } else if (track.status != REREADING) {
                    track.status = READING
                    if (track.last_chapter_read == 1.0) {
                        track.started_reading_date = System.currentTimeMillis()
                    }
                }
            }
        }

        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateItem(track)
        // KMK <--
    }

    override suspend fun delete(track: DomainTrack) {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteItem(track)
        // KMK <--
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val remoteTrack = apiFor(accountId).findListItem(track)
        // KMK <--
        return if (remoteTrack != null) {
            track.copyPersonalFrom(remoteTrack)
            track.remote_id = remoteTrack.remote_id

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
        val api = apiFor(accountId)
        // KMK <--
        if (query.startsWith(SEARCH_ID_PREFIX)) {
            query.substringAfter(SEARCH_ID_PREFIX).toIntOrNull()?.let { id ->
                return listOf(api.getMangaDetails(id))
            }
        }

        if (query.startsWith(SEARCH_LIST_PREFIX)) {
            query.substringAfter(SEARCH_LIST_PREFIX).let { title ->
                return api.findListItems(title)
            }
        }

        return api.search(query)
    }

    override suspend fun refresh(track: Track): Track {
        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val remote = apiFor(accountId).findListItem(track) ?: add(track)
        remote.account_id = accountId
        return remote
        // KMK <--
    }

    override suspend fun login(username: String, password: String) = login(password)

    suspend fun login(authCode: String) {
        // KMK -->
        // The verifier stored when the login URL was built, maybe by a process that was killed since.
        val codeVerifierPreference = trackPreferences.trackPkceCodeVerifier(this)
        val codeVerifier = codeVerifierPreference.get()
        if (codeVerifier.isEmpty()) {
            // Any other verifier would fail the server's PKCE check. Nothing was sent, so a session the user
            // may already have is kept.
            logcat(LogPriority.ERROR) { "MAL login failed: no PKCE code verifier stored for this login" }
            return
        }
        val tempInterceptor = MyAnimeListInterceptor(this, accountId = "", initialOAuth = null)
        val tempApi = MyAnimeListApi(id, client, tempInterceptor)
        val exchange = runCatching { tempApi.getAccessToken(authCode, codeVerifier) }
        val exchangeError = exchange.exceptionOrNull()
        // Cancelled, e.g. because the login activity was recreated, which delivers the redirect again. The code
        // may not have reached the server, so keep the verifier for that retry and leave the session alone.
        if (exchangeError is CancellationException) throw exchangeError
        // The exchange completed: a verifier is good for a single code exchange, whatever its outcome.
        codeVerifierPreference.delete()
        try {
            val oauth = exchange.getOrThrow()
            tempInterceptor.setAuth(oauth, persist = false)
            val username = tempApi.getCurrentUser()
            val saved = accountsHelper.upsertAccount(
                MALAccount(
                    id = username,
                    username = username,
                    oauth = oauth,
                    authExpired = false,
                ),
            )
            val newInterceptor = MyAnimeListInterceptor(this, saved.id, saved.oauth)
            sessions[saved.id]?.interceptor?.setAuth(null, persist = false)
            sessions[saved.id] = AccountSession(
                newInterceptor,
                MyAnimeListApi(id, client, newInterceptor),
            )
            accountsHelper.adoptLegacyTracksIfNeeded()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "MAL login failed" }
            if (accountsHelper.getAccounts().isEmpty()) {
                logout()
            }
        }
        // KMK <--
    }

    override fun logout() {
        // KMK -->
        sessions.values.forEach { it.interceptor.setAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
        // KMK <--
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        return apiFor(accountId).getMangaMetadata(track)
        // KMK <--
    }

    // SY -->
    override suspend fun searchById(id: String): TrackSearch? {
        val searchId = id.toIntOrNull()
            ?: run {
                xLogW("Invalid ID format for searchById: $id")
                return null
            }
        return try {
            // KMK -->
            apiFor(defaultAccountId()).getMangaDetails(searchId)
            // KMK <--
        } catch (e: Exception) {
            xLogW("Error during searchById '$id': ${e.message}", e)
            null
        }
    }
    // SY <--

    // KMK -->
    fun getIfAuthExpired(accountId: String = defaultAccountId()): Boolean {
        return resolveAccount(accountId)?.authExpired ?: trackPreferences.trackAuthExpired(this).get()
    }

    fun setAuthExpired(accountId: String = defaultAccountId()) {
        if (accountId.isBlank()) {
            trackPreferences.trackAuthExpired(this).set(true)
            return
        }
        accountsHelper.updateAccount(accountId) { it.copy(authExpired = true) }
    }

    fun saveOAuth(oAuth: MALOAuth?, accountId: String = defaultAccountId()) {
        if (oAuth == null || accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(oauth = oAuth, authExpired = false) }
    }

    fun loadOAuth(accountId: String = defaultAccountId()): MALOAuth? {
        return resolveAccount(accountId)?.oauth ?: loadLegacyOAuth()
    }

    private fun loadLegacyOAuth(): MALOAuth? {
        return try {
            json.decodeFromString<MALOAuth>(trackPreferences.trackToken(this).get())
        } catch (e: Exception) {
            null
        }
    }
    // KMK <--

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    // KMK <--
}
