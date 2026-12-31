package eu.kanade.tachiyomi.data.track.comick

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableTracker
import eu.kanade.tachiyomi.data.track.MultiAccountPrefsHelper
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.TrackerRateLimitInterceptor
import eu.kanade.tachiyomi.data.track.comick.dto.ComickOAuth
import eu.kanade.tachiyomi.data.track.core.TrackerLoginMode
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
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
import logcat.LogPriority
import mihon.app.di.globalAppGraph
import okhttp3.OkHttpClient
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import tachiyomi.domain.track.model.Track as DomainTrack

/**
 * Comick tracker (https://comick.dev) — OAuth 2.0 Authorization Code + S256 PKCE
 * against the official Library API (api.comick.dev/integrations/v1).
 *
 * Ported from mihonapp/mihon#4056 ("Add Comick Tracker", @MajorTanya), adapted to
 * this repo's tracker framework (login mode, token preferences, `ComicK` naming).
 *
 * Note: the tracker only works once [ComicKApi]'s CLIENT_ID is filled in — see the
 * registration instructions there.
 */
class ComicK(id: Long) : BaseTracker(id, "ComicK"), DeletableTracker, MultiAccountTracker {

    private val json: Json by lazy { globalAppGraph.json }
    // INKUMI -->
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val client: OkHttpClient by lazy {
        super.client.newBuilder()
            .rateLimit(permits = 55, period = 1.minutes)
            .addInterceptor(TrackerRateLimitInterceptor(id, name))
            .build()
    }

    private data class AccountSession(
        val interceptor: ComicKInterceptor,
        val api: ComicKApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = globalAppGraph.preferenceStore,
            json = json,
            itemSerializer = ComicKAccount.serializer(),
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
                val legacyToken = restoreLegacyToken()
                if (legacyUsername.isNotBlank() && legacyToken != null) {
                    ComicKAccount(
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

    private fun resolveAccount(accountId: String): ComicKAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = ComicKInterceptor(this, resolvedId, account?.oauth)
            AccountSession(interceptor, ComicKApi(id, client, interceptor))
        }
    }

    private fun apiFor(accountId: String = ""): ComicKApi = sessionFor(accountId).api
    // INKUMI <--

    override fun getLogo(): Int = R.drawable.brand_comick

    override fun getStatusList(): List<Long> {
        return listOf(READING, COMPLETED, ON_HOLD, PLAN_TO_READ, DROPPED)
    }

    override fun getStatus(status: Long): StringResource? = when (status) {
        READING -> MR.strings.reading
        COMPLETED -> MR.strings.completed
        ON_HOLD -> MR.strings.on_hold
        PLAN_TO_READ -> MR.strings.plan_to_read
        DROPPED -> MR.strings.dropped
        else -> null
    }

    override fun getReadingStatus(): Long = READING

    override fun getRereadingStatus(): Long = READING // ComicK has no re-reading concept

    override fun getCompletionStatus(): Long = COMPLETED

    override fun getScoreList(): ImmutableList<String> = SCORE_LIST

    override fun indexToScore(index: Int): Double = index.toDouble()

    override fun displayScore(track: DomainTrack): String = track.score.toInt().toString()

    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ

    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.OAUTH

    override fun getAuthUrl(): String? = ComicKApi.authUrl().toString()

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED && track.status != READING && didReadChapter) {
            track.status = READING
            if (track.last_chapter_read == 1.0) {
                track.started_reading_date = System.currentTimeMillis()
            }
        }

        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateLibManga(track)
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val api = apiFor(accountId)
        // INKUMI --> Author search returns slugs without 8-char HIDs; resolve lazily on bind.
        if (track.remote_id == 0L && track.tracking_url.isNotBlank()) {
            val slug = track.tracking_url.trimEnd('/')
                .substringAfterLast('/')
                .substringBefore('?')
                .substringBefore('#')
            val resolvedHid = slug.takeIf { it.isNotBlank() }?.let { api.resolveComicHid(it) }
                ?: throw Exception("Could not resolve ComicK ID for '$slug'")
            track.remote_id = resolvedHid.asHidToLong()
        }
        // INKUMI <--
        val remoteTrack = api.findLibManga(track) ?: run {
            track.status = if (hasReadChapters) READING else PLAN_TO_READ
            track.score = 0.0

            return api.addLibManga(track)
        }
        // Keep the remote status/score/progress; only adjust status locally.
        track.copyPersonalFrom(remoteTrack)
        track.title = remoteTrack.title
        track.remote_id = remoteTrack.remote_id

        if (track.status != COMPLETED && hasReadChapters) {
            track.status = READING
        }

        return update(track)
    }

    override suspend fun search(query: String): List<TrackSearch> = search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        val api = apiFor(accountId)
        if (query.startsWith(SEARCH_ID_PREFIX)) {
            query.substringAfter(SEARCH_ID_PREFIX).trim().let { hid ->
                return api.getMangaDetails(hid)?.let { listOf(it) } ?: emptyList()
            }
        }

        return api.search(query)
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
        val remoteTrack = apiFor(accountId).findLibManga(track) ?: throw Exception("Could not find manga")
        track.copyPersonalFrom(remoteTrack)
        track.remote_id = remoteTrack.remote_id
        track.title = remoteTrack.title
        return track
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        val remote = apiFor(accountId).getMangaDetails(track.remoteId.toHid())
            ?: throw Exception("Could not find manga")
        return TrackMangaMetadata(
            remoteId = track.remoteId,
            title = remote.title,
            thumbnailUrl = remote.cover_url,
            description = remote.summary,
        )
    }

    override suspend fun login(username: String, password: String) = login(password)

    /**
     * Complete the OAuth flow with the authorization code from the redirect.
     * Requires the user to have granted `offline_access` (refresh token) and
     * `library:write`, otherwise [ComickMissingScopesException] propagates.
     */
    suspend fun login(code: String) {
        try {
            val tempInterceptor = ComicKInterceptor(this, accountId = "", initialOAuth = null)
            val tempApi = ComicKApi(id, client, tempInterceptor)
            val oauth = tempApi.getAccessToken(code)
            tempInterceptor.setAuth(oauth, persist = false)
            val currentUser = tempApi.getCurrentUser()
            val saved = accountsHelper.upsertAccount(
                ComicKAccount(
                    id = currentUser.id,
                    username = currentUser.username ?: currentUser.id,
                    oauth = oauth,
                ),
            )
            val newInterceptor = ComicKInterceptor(this, saved.id, saved.oauth)
            sessions[saved.id]?.interceptor?.setAuth(null, persist = false)
            sessions[saved.id] = AccountSession(newInterceptor, ComicKApi(id, client, newInterceptor))
            accountsHelper.adoptLegacyTracksIfNeeded()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "ComicK OAuth login failed" }
            if (accountsHelper.getAccounts().isEmpty()) {
                logout()
            }
            if (e is ComickMissingScopesException) throw e
        }
    }

    fun saveToken(oauth: ComickOAuth?, accountId: String = defaultAccountId()) {
        if (oauth == null || accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(oauth = oauth, authExpired = false) }
    }

    fun restoreToken(accountId: String = defaultAccountId()): ComickOAuth? {
        return resolveAccount(accountId)?.oauth ?: restoreLegacyToken()
    }

    private fun restoreLegacyToken(): ComickOAuth? {
        return try {
            json.decodeFromString(trackPreferences.trackToken(this).get())
        } catch (_: Exception) {
            null
        }
    }

    fun verifyOAuthState(state: String): Boolean = apiFor(defaultAccountId()).verifyOAuthState(state)

    override fun logout() {
        sessions.values.forEach { it.interceptor.setAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
    }

    override suspend fun delete(track: DomainTrack) {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteLibManga(track)
    }

    companion object {
        // Tracker status constants
        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val PLAN_TO_READ = 4L
        const val DROPPED = 5L

        private val SCORE_LIST = (0..10)
            .map { if (it == 0) "-" else it.toString() }
            .toImmutableList()

        private const val SEARCH_ID_PREFIX = "id:"
    }
}
