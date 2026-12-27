package eu.kanade.tachiyomi.data.track.myanimelist

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableTracker
import eu.kanade.tachiyomi.data.track.MultiAccountPrefsHelper
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.TrackerRateLimitInterceptor
import eu.kanade.tachiyomi.data.track.core.TrackerLoginMode
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALOAuth
import eu.kanade.tachiyomi.network.interceptor.rateLimit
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
import mihon.app.di.globalAppGraph
import okhttp3.OkHttpClient
import tachiyomi.i18n.MR
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds
import tachiyomi.domain.track.model.Track as DomainTrack

class MyAnimeList(id: Long) : BaseTracker(id, "MyAnimeList"), DeletableTracker, MultiAccountTracker {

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

    private val json: Json by lazy { globalAppGraph.json }
    // INKUMI -->
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val client: OkHttpClient by lazy {
        super.client.newBuilder()
            .rateLimit(permits = 2, period = 1.seconds)
            .addInterceptor(TrackerRateLimitInterceptor(id, name))
            .build()
    }

    private data class AccountSession(
        val interceptor: MyAnimeListInterceptor,
        val api: MyAnimeListApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = globalAppGraph.preferenceStore,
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

    override fun isAccountLoggedIn(accountId: String): Boolean = accountsHelper.accountFor(accountId) != null

    override fun getAccountSummaries(): List<TrackerAccountSummary> = accountsHelper.getSummaries()

    override val accountSummariesFlow: Flow<List<TrackerAccountSummary>>
        get() = accountsHelper.summariesFlow

    override fun defaultAccountId(): String = accountsHelper.defaultAccountId()

    override fun setDefaultAccount(accountId: String) = accountsHelper.setDefault(accountId)

    override fun logoutAccount(accountId: String, deleteTracks: Boolean) {
        sessions.remove(accountId)?.interceptor?.setAuth(null, persist = false)
        if (accountsHelper.removeAccount(accountId) && deleteTracks) {
            cleanupScope.launch { accountsHelper.deleteAccountTracks(accountId) }
        }
    }

    override suspend fun adoptLegacyTracksIfNeeded() = accountsHelper.adoptLegacyTracksIfNeeded()

    override fun expiredAccountIds(): Set<String> = accountsHelper.getAccounts()
        .filter { it.authExpired }
        .map { it.id }
        .toSet()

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
    // INKUMI <--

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

    // KMK -->
    override val supportsRereadCount: Boolean = true
    // KMK <--

    override fun getCompletionStatus(): Long = COMPLETED

    override fun getScoreList(): ImmutableList<String> = SCORE_LIST

    override fun displayScore(track: DomainTrack): String {
        return track.score.toInt().toString()
    }

    private suspend fun add(track: Track): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateItem(track)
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

        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateItem(track)
    }

    override suspend fun delete(track: DomainTrack) {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteItem(track)
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val remoteTrack = apiFor(accountId).findListItem(track)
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

    override suspend fun search(query: String): List<TrackSearch> = search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        val api = apiFor(accountId)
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
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val remote = apiFor(accountId).findListItem(track) ?: add(track)
        remote.account_id = accountId
        return remote
    }

    override suspend fun login(username: String, password: String) = login(password)

    suspend fun login(authCode: String) {
        try {
            val tempInterceptor = MyAnimeListInterceptor(this, accountId = "", initialOAuth = null)
            val tempApi = MyAnimeListApi(id, client, tempInterceptor)
            val oauth = tempApi.getAccessToken(authCode)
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
            sessions[saved.id] = AccountSession(newInterceptor, MyAnimeListApi(id, client, newInterceptor))
            accountsHelper.adoptLegacyTracksIfNeeded()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            xLogW("MAL login failed", e)
            if (accountsHelper.getAccounts().isEmpty()) {
                logout()
            }
        }
    }

    override fun logout() {
        sessions.values.forEach { it.interceptor.setAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        return apiFor(accountId).getMangaMetadata(track)
    }

    // SY -->
    override suspend fun searchById(id: String): TrackSearch? {
        val searchId = id.toIntOrNull()
            ?: run {
                xLogW("Invalid ID format for searchById: $id")
                return null
            }
        // KMK --> never query placeholder IDs
        if (searchId <= 0) {
            xLogW("Ignoring placeholder ID for searchById: $id")
            return null
        }
        // KMK <--
        return try {
            apiFor(defaultAccountId()).getMangaDetails(searchId)
        } catch (e: Exception) {
            xLogW("Error during searchById '$id': ${e.message}", e)
            null
        }
    }
    // SY <--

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

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    // KMK <--
    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.OAUTH

    override fun getAuthUrl(): String? = MyAnimeListApi.authUrl().toString()
}
