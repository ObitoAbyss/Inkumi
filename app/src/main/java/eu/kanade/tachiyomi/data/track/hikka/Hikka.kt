package eu.kanade.tachiyomi.data.track.hikka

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
import eu.kanade.tachiyomi.data.track.hikka.dto.HKOAuth
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.interceptor.rateLimit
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

class Hikka(id: Long) : BaseTracker(id, "Hikka"), DeletableTracker, MultiAccountTracker {

    companion object {
        const val READING = 0L
        const val COMPLETED = 1L
        const val ON_HOLD = 2L
        const val DROPPED = 3L
        const val PLAN_TO_READ = 4L
        const val REREADING = 5L

        private val SCORE_LIST = IntRange(0, 10)
            .map(Int::toString)
            .toImmutableList()

        private const val SEARCH_ID_PREFIX = "id:"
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
        val interceptor: HikkaInterceptor,
        val api: HikkaApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = globalAppGraph.preferenceStore,
            json = json,
            itemSerializer = HikkaAccount.serializer(),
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
                val legacyRef = super.getUsername()
                val legacyOAuth = loadLegacyOAuth()
                if (legacyRef.isNotBlank() && legacyOAuth != null) {
                    HikkaAccount(
                        id = legacyRef,
                        username = legacyRef,
                        oauth = legacyOAuth,
                        isDefault = true,
                    )
                } else {
                    null
                }
            },
            syncLegacyPrefs = { primary ->
                if (primary != null) {
                    saveCredentials(primary.id, primary.oauth.accessToken)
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

    fun markAccountExpired(accountId: String) {
        if (accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(authExpired = true) }
    }

    private fun resolveAccount(accountId: String): HikkaAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = HikkaInterceptor(this, resolvedId, account?.oauth)
            AccountSession(interceptor, HikkaApi(id, client, interceptor))
        }
    }

    private fun apiFor(accountId: String = ""): HikkaApi = sessionFor(accountId).api
    // INKUMI <--

    override val supportsReadingDates: Boolean = true

    override fun getLogo(): Int = R.drawable.brand_hikka

    override fun getStatusList(): List<Long> {
        return listOf(
            READING,
            COMPLETED,
            ON_HOLD,
            DROPPED,
            PLAN_TO_READ,
            REREADING,
        )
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

    override suspend fun update(
        track: Track,
        didReadChapter: Boolean,
    ): Track {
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
        return apiFor(accountId).updateUserManga(track)
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val api = apiFor(accountId)
        val readContent = api.getRead(track)
        val remoteTrack = api.getManga(track)

        track.copyPersonalFrom(remoteTrack)
        track.remote_id = remoteTrack.remote_id
        track.library_id = remoteTrack.library_id

        if (track.status != COMPLETED) {
            val isRereading = track.status == REREADING
            track.status = if (!isRereading && hasReadChapters) READING else track.status
        }

        return if (readContent != null) {
            track.score = readContent.score.toDouble()
            track.last_chapter_read = readContent.chapters.toDouble()
            track.started_reading_date = (readContent.startDate ?: 0L) * 1000
            track.finished_reading_date = (readContent.endDate ?: 0L) * 1000
            update(track)
        } else {
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            track.score = 0.0
            update(track)
        }
    }

    override suspend fun search(query: String): List<TrackSearch> = search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        val api = apiFor(accountId)
        if (query.startsWith(SEARCH_ID_PREFIX)) {
            query.substringAfter(SEARCH_ID_PREFIX).trim().let { slug ->
                return api.getMangaDetails(slug)?.let { listOf(it) } ?: emptyList()
            }
        }

        return api.searchManga(query)
    }

    // INKUMI -->
    override val supportsAuthorSearch: Boolean = true

    override suspend fun searchByAuthor(query: String, includeNovels: Boolean): List<TrackSearch> =
        searchByAuthor(query, defaultAccountId(), includeNovels)

    override suspend fun searchByAuthor(
        query: String,
        accountId: String,
        includeNovels: Boolean,
    ): List<TrackSearch> = apiFor(accountId).searchByAuthor(query, includeNovels)
    // INKUMI <--

    override suspend fun refresh(track: Track): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val api = apiFor(accountId)
        val remoteTrack = api.getManga(track)
        track.copyPersonalFrom(remoteTrack)
        track.total_chapters = remoteTrack.total_chapters

        val readContent = api.getRead(track) ?: throw Exception("Could not find manga")

        track.score = readContent.score.toDouble()
        track.last_chapter_read = readContent.chapters.toDouble()
        track.status = toTrackStatus(readContent.status)
        track.started_reading_date = (readContent.startDate ?: 0L) * 1000
        track.finished_reading_date = (readContent.endDate ?: 0L) * 1000

        return track
    }

    override suspend fun login(username: String, password: String) = login(password)

    suspend fun login(reference: String) {
        try {
            val tempInterceptor = HikkaInterceptor(this, accountId = "", initialOAuth = null)
            val tempApi = HikkaApi(id, client, tempInterceptor)
            val oauth = tempApi.accessToken(reference)
            tempInterceptor.setAuth(oauth, persist = false)
            val user = tempApi.getCurrentUser()
            val saved = accountsHelper.upsertAccount(
                HikkaAccount(
                    id = user.reference,
                    username = user.username.ifBlank { user.reference },
                    oauth = oauth,
                ),
            )
            val newInterceptor = HikkaInterceptor(this, saved.id, saved.oauth)
            sessions[saved.id]?.interceptor?.setAuth(null, persist = false)
            sessions[saved.id] = AccountSession(newInterceptor, HikkaApi(id, client, newInterceptor))
            accountsHelper.adoptLegacyTracksIfNeeded()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (accountsHelper.getAccounts().isEmpty()) {
                logout()
            }
            throw e
        }
    }

    override suspend fun delete(track: DomainTrack) {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteUserManga(track)
    }

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    // KMK <--
    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.OAUTH

    override fun getAuthUrl(): String? = HikkaApi.authUrl().toString()

    override fun logout() {
        sessions.values.forEach { it.interceptor.setAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
    }

    fun saveOAuth(oAuth: HKOAuth?, accountId: String = defaultAccountId()) {
        if (oAuth == null || accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(oauth = oAuth, authExpired = false) }
    }

    fun loadOAuth(accountId: String = defaultAccountId()): HKOAuth? {
        return resolveAccount(accountId)?.oauth ?: loadLegacyOAuth()
    }

    private fun loadLegacyOAuth(): HKOAuth? {
        return try {
            json.decodeFromString<HKOAuth>(trackPreferences.trackToken(this).get())
        } catch (_: Exception) {
            null
        }
    }
}
