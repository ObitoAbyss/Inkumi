package eu.kanade.tachiyomi.data.track.mangaupdates

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableTracker
import eu.kanade.tachiyomi.data.track.MultiAccountPrefsHelper
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUListItem
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MURating
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.copyTo
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.toTrackSearch
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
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
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.MR
import uy.kohesive.injekt.injectLazy
import java.util.concurrent.ConcurrentHashMap
import tachiyomi.domain.track.model.Track as DomainTrack

// KMK -->
class MangaUpdates(id: Long) : BaseTracker(id, "MangaUpdates"), DeletableTracker, MultiAccountTracker {
// KMK <--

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

    // KMK -->
    private val json: Json by injectLazy()
    private val preferenceStore: PreferenceStore by injectLazy()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class AccountSession(
        val interceptor: MangaUpdatesInterceptor,
        val api: MangaUpdatesApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = preferenceStore,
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

    override fun isAccountLoggedIn(accountId: String): Boolean {
        return accountsHelper.accountFor(accountId) != null
    }

    override fun getAccountSummaries(): List<TrackerAccountSummary> = accountsHelper.getSummaries()

    override val accountSummariesFlow: Flow<List<TrackerAccountSummary>>
        get() = accountsHelper.summariesFlow

    override fun defaultAccountId(): String = accountsHelper.defaultAccountId()

    override fun setDefaultAccount(accountId: String) = accountsHelper.setDefault(accountId)

    override fun logoutAccount(accountId: String) {
        sessions.remove(accountId)?.interceptor?.newAuth(null)
        if (accountsHelper.removeAccount(accountId)) {
            cleanupScope.launch { accountsHelper.deleteAccountTracks(accountId) }
        }
    }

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
    // KMK <--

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

    override fun indexToScore(index: Int): Double = if (index == 0) 0.0 else SCORE_LIST[index].toDouble()

    override fun displayScore(track: DomainTrack): String = track.score.toString()

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETE_LIST && didReadChapter) {
            track.status = READING_LIST
        }
        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        apiFor(accountId).updateSeriesListItem(track)
        // KMK <--
        return track
    }

    override suspend fun delete(track: DomainTrack) {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).deleteSeriesFromList(track)
        // KMK <--
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val api = apiFor(accountId)
        // KMK <--
        return try {
            val (series, rating) = api.getSeriesListItem(track)
            track.copyFrom(series, rating)
        } catch (e: Exception) {
            track.score = 0.0
            api.addSeriesToList(track, hasReadChapters)
            track
        }
    }

    override suspend fun search(query: String): List<TrackSearch> =
        // KMK -->
        search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        return apiFor(accountId).search(query)
            .map {
                it.toTrackSearch(id)
            }
    }
    // KMK <--

    override suspend fun refresh(track: Track): Track {
        // KMK -->
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val (series, rating) = apiFor(accountId).getSeriesListItem(track)
        // KMK <--
        return track.copyFrom(series, rating)
    }

    private fun Track.copyFrom(item: MUListItem, rating: MURating?): Track = apply {
        item.copyTo(this)
        score = rating?.rating ?: 0.0
    }

    override suspend fun login(username: String, password: String) {
        // KMK -->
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
        // KMK <--
    }

    // KMK -->
    override fun logout() {
        sessions.values.forEach { it.interceptor.newAuth(null) }
        sessions.clear()
        accountsHelper.clearAll()
    }
    // KMK <--

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        val series = apiFor(accountId).getSeries(track)
        // KMK <--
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
        /*
         * MangaUpdates uses newer base36 IDs (in URLs displayed as an encoded string, internally as a long)
         * as well as older sequential numeric IDs, which were phased out to prevent heavy load caused by
         * database scraping. Unfortunately, sites like MD sometimes still provides links with the old IDs,
         * so we need to convert them.
         * Because the API only accepts the newer IDs, we are forced to access the legacy non-API website
         * (ex. https://www.mangaupdates.com/series.html?id=15), which is a permanent redirect (HTTP 308) to the new one.
         */

        // KMK -->
        val api = apiFor(defaultAccountId())
        // KMK <--
        val base36Id = if (id.matches(Regex("""^\d+$"""))) {
            api.convertToNewId(id.toInt()) ?: return null
        } else {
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

    // KMK -->
    fun restoreSession(accountId: String = defaultAccountId()): String? {
        return resolveAccount(accountId)?.sessionToken ?: restoreLegacySession()
    }

    private fun restoreLegacySession(): String? {
        return trackPreferences.trackPassword(this).get().ifBlank { null }
    }
    // KMK <--

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == WISH_LIST
    // KMK <--
}
