package eu.kanade.tachiyomi.data.track.bangumi

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.MultiAccountPrefsHelper
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.TrackerRateLimitInterceptor
import eu.kanade.tachiyomi.data.track.bangumi.dto.BGMOAuth
import eu.kanade.tachiyomi.data.track.core.TrackerLoginMode
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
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

class Bangumi(id: Long) : BaseTracker(id, "Bangumi"), MultiAccountTracker {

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
        val interceptor: BangumiInterceptor,
        val api: BangumiApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = globalAppGraph.preferenceStore,
            json = json,
            itemSerializer = BangumiAccount.serializer(),
            idOf = { it.id },
            isDefaultOf = { it.isDefault },
            withDefault = { acc, isDefault -> acc.copy(isDefault = isDefault) },
            toSummary = { acc ->
                TrackerAccountSummary(
                    id = acc.id,
                    displayName = acc.username.ifBlank { acc.id },
                    isDefault = acc.isDefault,
                    isExpired = false,
                )
            },
            legacyMigrator = {
                val legacyUsername = super.getUsername()
                val legacyToken = restoreLegacyToken()
                if (legacyUsername.isNotBlank() && legacyToken != null) {
                    BangumiAccount(
                        id = legacyUsername,
                        username = legacyUsername,
                        oauth = legacyToken,
                        isDefault = true,
                    )
                } else {
                    null
                }
            },
            syncLegacyPrefs = { primary ->
                if (primary != null) {
                    saveCredentials(primary.username, primary.oauth.accessToken)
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
        sessions.remove(accountId)?.interceptor?.newAuth(null, persist = false)
        if (accountsHelper.removeAccount(accountId) && deleteTracks) {
            cleanupScope.launch { accountsHelper.deleteAccountTracks(accountId) }
        }
    }

    override suspend fun adoptLegacyTracksIfNeeded() = accountsHelper.adoptLegacyTracksIfNeeded()

    private fun resolveAccount(accountId: String): BangumiAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = BangumiInterceptor(this, resolvedId, account?.oauth)
            AccountSession(interceptor, BangumiApi(id, client, interceptor))
        }
    }

    private fun apiFor(accountId: String = ""): BangumiApi = sessionFor(accountId).api
    // INKUMI <--

    override val supportsPrivateTracking: Boolean = true

    override fun getScoreList(): ImmutableList<String> = SCORE_LIST

    override fun displayScore(track: DomainTrack): String {
        return track.score.toInt().toString()
    }

    private suspend fun add(track: Track): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).addLibManga(track)
    }

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED) {
            if (didReadChapter) {
                if (track.last_chapter_read.toLong() == track.total_chapters && track.total_chapters > 0) {
                    track.status = COMPLETED
                } else {
                    track.status = READING
                }
            }
        }

        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateLibManga(track)
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Bangumi")
        track.account_id = account.id
        val statusTrack = apiFor(account.id).statusLibManga(track, account.username)
        return if (statusTrack != null) {
            track.copyPersonalFrom(statusTrack, copyRemotePrivate = false)
            track.library_id = statusTrack.library_id
            track.score = statusTrack.score
            track.last_chapter_read = statusTrack.last_chapter_read
            track.total_chapters = statusTrack.total_chapters
            if (track.status != COMPLETED) {
                track.status = if (hasReadChapters) READING else statusTrack.status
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
        return apiFor(accountId).search(query)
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

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        return apiFor(accountId).getMangaMetadata(track)
    }

    override suspend fun refresh(track: Track): Track {
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Bangumi")
        track.account_id = account.id
        val remoteStatusTrack = apiFor(account.id).statusLibManga(track, account.username)
            ?: throw Exception("Could not find manga")
        track.copyPersonalFrom(remoteStatusTrack)
        return track
    }

    override fun getLogo() = R.drawable.brand_bangumi

    override fun getStatusList(): List<Long> {
        return listOf(READING, COMPLETED, ON_HOLD, DROPPED, PLAN_TO_READ)
    }

    override fun getStatus(status: Long): StringResource? = when (status) {
        READING -> MR.strings.reading
        PLAN_TO_READ -> MR.strings.plan_to_read
        COMPLETED -> MR.strings.completed
        ON_HOLD -> MR.strings.on_hold
        DROPPED -> MR.strings.dropped
        else -> null
    }

    override fun getReadingStatus(): Long = READING

    override fun getRereadingStatus(): Long = -1

    override fun getCompletionStatus(): Long = COMPLETED

    override suspend fun login(username: String, password: String) = login(password)

    suspend fun login(code: String) {
        try {
            val tempInterceptor = BangumiInterceptor(this, accountId = "", initialOAuth = null)
            val tempApi = BangumiApi(id, client, tempInterceptor)
            val oauth = tempApi.accessToken(code)
            tempInterceptor.newAuth(oauth, persist = false)
            // Users can set a 'username' (not nickname) once which effectively
            // replaces the stringified ID in certain queries.
            // If no username is set, the API returns the user ID as a strings
            val username = tempApi.getUsername()
            val normalizedOAuth = BGMOAuth(
                oauth.accessToken,
                oauth.tokenType,
                System.currentTimeMillis() / 1000,
                oauth.expiresIn,
                oauth.refreshToken,
                oauth.userId,
            )
            val saved = accountsHelper.upsertAccount(
                BangumiAccount(
                    id = username,
                    username = username,
                    oauth = normalizedOAuth,
                ),
            )
            val newInterceptor = BangumiInterceptor(this, saved.id, saved.oauth)
            sessions[saved.id]?.interceptor?.newAuth(null, persist = false)
            sessions[saved.id] = AccountSession(newInterceptor, BangumiApi(id, client, newInterceptor))
            accountsHelper.adoptLegacyTracksIfNeeded()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            xLogW("Bangumi login failed", e)
            if (accountsHelper.getAccounts().isEmpty()) {
                logout()
            }
        }
    }

    fun saveToken(oauth: BGMOAuth?, accountId: String = defaultAccountId()) {
        if (oauth == null || accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(oauth = oauth) }
    }

    fun restoreToken(accountId: String = defaultAccountId()): BGMOAuth? {
        return resolveAccount(accountId)?.oauth ?: restoreLegacyToken()
    }

    private fun restoreLegacyToken(): BGMOAuth? {
        return try {
            json.decodeFromString<BGMOAuth>(trackPreferences.trackToken(this).get())
        } catch (_: Exception) {
            null
        }
    }

    override fun logout() {
        sessions.values.forEach { it.interceptor.newAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
    }

    companion object {
        const val PLAN_TO_READ = 1L
        const val COMPLETED = 2L
        const val READING = 3L
        const val ON_HOLD = 4L
        const val DROPPED = 5L

        private val SCORE_LIST = IntRange(0, 10)
            .map(Int::toString)
            .toImmutableList()
    }

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    // KMK <--
    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.OAUTH

    override fun getAuthUrl(): String? = BangumiApi.authUrl().toString()
}
