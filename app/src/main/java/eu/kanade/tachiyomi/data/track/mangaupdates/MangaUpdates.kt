package eu.kanade.tachiyomi.data.track.mangaupdates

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
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUListItem
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MURating
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.copyTo
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.toTrackSearch
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.totalChapters
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.util.lang.htmlDecode
import exh.log.xLogW
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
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

class MangaUpdates(id: Long) : BaseTracker(id, "MangaUpdates"), DeletableTracker, MultiAccountTracker {

    companion object {
        const val READING_LIST = 0L
        const val WISH_LIST = 1L
        const val COMPLETE_LIST = 2L
        const val UNFINISHED_LIST = 3L
        const val ON_HOLD_LIST = 4L

        private val SCORE_LIST = (0..10)
            .flatMap { decimal ->
                when (decimal) {
                    0 -> listOf("-")
                    10 -> listOf("10.0")
                    else -> (0..9).map { fraction ->
                        "$decimal.$fraction"
                    }
                }
            }
            .toImmutableList()
    }

    // INKUMI -->
    private val json: Json by lazy { globalAppGraph.json }
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val client: OkHttpClient by lazy {
        super.client.newBuilder()
            .rateLimit(permits = 2, period = 1.seconds)
            .addInterceptor(TrackerRateLimitInterceptor(id, name))
            .build()
    }

    private data class AccountSession(
        val interceptor: MangaUpdatesInterceptor,
        val api: MangaUpdatesApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = globalAppGraph.preferenceStore,
            json = json,
            itemSerializer = MangaUpdatesAccount.serializer(),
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
                val legacyUid = super.getUsername()
                val legacySession = restoreLegacySession()
                if (legacyUid.isNotBlank() && legacySession != null) {
                    MangaUpdatesAccount(
                        id = legacyUid,
                        username = legacyUid,
                        sessionToken = legacySession,
                        isDefault = true,
                    )
                } else {
                    null
                }
            },
            syncLegacyPrefs = { primary ->
                if (primary != null) {
                    saveCredentials(primary.id, primary.sessionToken)
                } else {
                    super.logout()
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
        sessions.remove(accountId)?.interceptor?.newAuth(null)
        if (accountsHelper.removeAccount(accountId) && deleteTracks) {
            cleanupScope.launch { accountsHelper.deleteAccountTracks(accountId) }
        }
    }

    override suspend fun adoptLegacyTracksIfNeeded() = accountsHelper.adoptLegacyTracksIfNeeded()

    private fun resolveAccount(accountId: String): MangaUpdatesAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = MangaUpdatesInterceptor(this, resolvedId, account?.sessionToken)
            AccountSession(interceptor, MangaUpdatesApi(interceptor, client))
        }
    }

    private fun apiFor(accountId: String = ""): MangaUpdatesApi = sessionFor(accountId).api
    // INKUMI <--

    override fun getLogo(): Int = R.drawable.brand_mangaupdates

    override fun getStatusList(): List<Long> {
        return listOf(READING_LIST, COMPLETE_LIST, ON_HOLD_LIST, UNFINISHED_LIST, WISH_LIST)
    }

    override fun getStatus(status: Long): StringResource? = when (status) {
        READING_LIST -> MR.strings.reading_list
        WISH_LIST -> MR.strings.wish_list
        COMPLETE_LIST -> MR.strings.complete_list
        ON_HOLD_LIST -> MR.strings.on_hold_list
        UNFINISHED_LIST -> MR.strings.unfinished_list
        else -> null
    }

    override fun getReadingStatus(): Long = READING_LIST

    override fun getRereadingStatus(): Long = -1

    override fun getCompletionStatus(): Long = COMPLETE_LIST

    override fun getScoreList(): ImmutableList<String> = SCORE_LIST

    override fun indexToScore(index: Int): Double {
        // KMK --> defensive: clamp out-of-range indices (e.g. stale -1 from a
        // display string with extra decimals) instead of throwing.
        if (index <= 0) return 0.0
        val list = SCORE_LIST
        if (index >= list.size) return 10.0
        return list[index].toDouble()
    }

    override fun displayScore(track: DomainTrack): String {
        // KMK --> round to one decimal so values like 8.55 snap onto the 0.1 wheel
        // grid; 0.0 stays "-" to match index 0.
        if (track.score == 0.0) return "-"
        val rounded = (kotlin.math.round(track.score * 10) / 10.0)
        return if (rounded == 0.0) "-" else rounded.toString()
    }

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETE_LIST && didReadChapter) {
            track.status = READING_LIST
        }
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        apiFor(accountId).updateSeriesListItem(track)
        return track
    }

    override suspend fun delete(track: DomainTrack) {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteSeriesFromList(track)
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        // KMK --> placeholder remote IDs can never bind; fail fast instead of POSTing id 0
        if (track.remote_id <= 0L) {
            xLogW("Ignoring bind for placeholder MangaUpdates remote_id=${track.remote_id}")
            throw IllegalArgumentException("Invalid MangaUpdates id: ${track.remote_id}")
        }
        // KMK <--
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val api = apiFor(accountId)
        return try {
            val (series, rating) = api.getSeriesListItem(track)
            track.copyFrom(series, rating)
            runCatching {
                val rec = api.getSeries(track.remote_id)
                // KMK -->
                track.total_chapters = rec.totalChapters()
                // KMK <--
            }
            runCatching { globalAppGraph.achievementManager.onTrackerConnected(1) }
            track
        } catch (e: Exception) {
            track.score = 0.0
            api.addSeriesToList(track, hasReadChapters)
            runCatching {
                val rec = api.getSeries(track.remote_id)
                // KMK -->
                track.total_chapters = rec.totalChapters()
                // KMK <--
            }
            runCatching { globalAppGraph.achievementManager.onTrackerConnected(1) }
            track
        }
    }

    override suspend fun search(query: String): List<TrackSearch> = search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        return apiFor(accountId).search(query)
            .filter { (it.seriesId ?: 0L) > 0L }
            .map {
                it.toTrackSearch(id)
            }
    }

    // INKUMI -->
    override val supportsAuthorSearch: Boolean = true

    override suspend fun searchByAuthor(query: String, includeNovels: Boolean): List<TrackSearch> =
        searchByAuthor(query, defaultAccountId(), includeNovels)

    override suspend fun searchByAuthor(
        query: String,
        accountId: String,
        includeNovels: Boolean,
    ): List<TrackSearch> = apiFor(accountId).searchByAuthor(query, id, includeNovels)
    // INKUMI <--

    override suspend fun refresh(track: Track): Track {
        // KMK --> placeholder remote IDs can never refresh; fail fast instead of GETting id 0
        if (track.remote_id <= 0L) {
            xLogW("Ignoring refresh for placeholder MangaUpdates remote_id=${track.remote_id}")
            throw IllegalArgumentException("Invalid MangaUpdates id: ${track.remote_id}")
        }
        // KMK <--
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val api = apiFor(accountId)
        val (series, rating) = api.getSeriesListItem(track)
        track.copyFrom(series, rating)
        runCatching {
            val rec = api.getSeries(track.remote_id)
            // KMK -->
            track.total_chapters = rec.totalChapters()
            // KMK <--
        }
        return track
    }

    private fun Track.copyFrom(item: MUListItem, rating: MURating?): Track = apply {
        item.copyTo(this)
        score = rating?.rating ?: 0.0
    }

    override suspend fun login(username: String, password: String) {
        val tempInterceptor = MangaUpdatesInterceptor(this, accountId = "", initialToken = null)
        val tempApi = MangaUpdatesApi(tempInterceptor, client)
        val authenticated = tempApi.authenticate(username, password)
        val accountId = authenticated.uid?.toString()?.takeIf { it.isNotBlank() }
            ?: username.lowercase()
        val saved = accountsHelper.upsertAccount(
            MangaUpdatesAccount(
                id = accountId,
                username = username.ifBlank { accountId },
                sessionToken = authenticated.sessionToken,
            ),
        )
        val newInterceptor = MangaUpdatesInterceptor(this, saved.id, saved.sessionToken)
        sessions[saved.id]?.interceptor?.newAuth(null)
        sessions[saved.id] = AccountSession(newInterceptor, MangaUpdatesApi(newInterceptor, client))
        accountsHelper.adoptLegacyTracksIfNeeded()
    }

    override fun logout() {
        sessions.values.forEach { it.interceptor.newAuth(null) }
        sessions.clear()
        accountsHelper.clearAll()
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        val series = apiFor(accountId).getSeries(track)
        return series.let {
            TrackMangaMetadata(
                it.seriesId,
                it.title?.htmlDecode(),
                it.image?.url?.original,
                it.description?.htmlDecode(),
                it.authors?.filter { it.type != null && "Author" in it.type }
                    ?.joinToString(separator = ", ") { it.name ?: "" },
                it.authors?.filter { it.type != null && "Artist" in it.type }
                    ?.joinToString(separator = ", ") { it.name ?: "" },
            )
        }
    }

    // SY -->
    override suspend fun searchById(id: String): TrackSearch? {
        val api = apiFor(defaultAccountId())
        val base36Id = if (id.matches(Regex("""^\d+$"""))) {
            // KMK --> placeholder numeric IDs can never resolve; fail fast instead of GETting id 0
            if ((id.toLongOrNull() ?: 0L) <= 0L) return null
            // KMK <--
            api.convertToNewId(id.toInt()) ?: return null
        } else {
            if (id.isBlank() || id == "0") return null
            id
        }

        return try {
            base36Id.toLong(36).let { longId ->
                api.getSeries(longId).toTrackSearch(this.id)
            }
        } catch (e: Exception) {
            xLogW("Error during searchById '$id': ${e.message}", e)
            null
        }
    }
    // SY <--

    fun restoreSession(accountId: String = defaultAccountId()): String? {
        return resolveAccount(accountId)?.sessionToken ?: restoreLegacySession()
    }

    private fun restoreLegacySession(): String? {
        return trackPreferences.trackPassword(this).get().ifBlank { null }
    }

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == WISH_LIST
    // KMK <--
    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.CREDENTIALS
}
