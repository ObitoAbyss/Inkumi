package eu.kanade.tachiyomi.data.track.kitsu

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.DeletableTracker
import eu.kanade.tachiyomi.data.track.MultiAccountPrefsHelper
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.TrackerAccountSummary
import eu.kanade.tachiyomi.data.track.kitsu.dto.KitsuOAuth
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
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
import java.text.DecimalFormat
import java.util.concurrent.ConcurrentHashMap
import tachiyomi.domain.track.model.Track as DomainTrack

// KMK -->
class Kitsu(id: Long) : BaseTracker(id, "Kitsu"), DeletableTracker, MultiAccountTracker {
// KMK <--

    companion object {
        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 5L
        // KMK -->
        const val REREADING = 6L
        // KMK <--
    }

    override val supportsReadingDates: Boolean = true

    override val supportsPrivateTracking: Boolean = true

    private val json: Json by injectLazy()
    // KMK -->
    private val preferenceStore: PreferenceStore by injectLazy()
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class AccountSession(
        val interceptor: KitsuInterceptor,
        val api: KitsuApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = preferenceStore,
            json = json,
            itemSerializer = KitsuAccount.serializer(),
            idOf = { it.id },
            isDefaultOf = { it.isDefault },
            withDefault = { acc, isDefault -> acc.copy(isDefault = isDefault) },
            toSummary = { acc ->
                TrackerAccountSummary(
                    id = acc.id,
                    displayName = acc.email.ifBlank { acc.userId },
                    isDefault = acc.isDefault,
                    isExpired = false,
                )
            },
            legacyMigrator = {
                val legacyEmail = super.getUsername()
                val legacyUserId = super.getPassword()
                val legacyToken = restoreLegacyToken()
                if (legacyUserId.isNotBlank() && legacyToken != null) {
                    KitsuAccount(
                        id = legacyUserId,
                        email = legacyEmail,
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
                    saveCredentials(primary.email, primary.userId)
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

    private fun resolveAccount(accountId: String): KitsuAccount? = accountsHelper.accountFor(accountId)

    private fun sessionFor(accountId: String): AccountSession {
        val resolvedId = resolveAccount(accountId)?.id ?: accountId
        return sessions.getOrPut(resolvedId) {
            val account = resolveAccount(resolvedId)
            val interceptor = KitsuInterceptor(this, resolvedId, account?.oauth)
            AccountSession(interceptor, KitsuApi(client, interceptor))
        }
    }

    private fun apiFor(accountId: String = ""): KitsuApi = sessionFor(accountId).api
    // KMK <--

    override fun getLogo() = R.drawable.brand_kitsu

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

    override fun getScoreList(): ImmutableList<String> {
        val df = DecimalFormat("0.#")
        return (listOf("0") + IntRange(2, 20).map { df.format(it / 2f) }).toImmutableList()
    }

    override fun indexToScore(index: Int): Double {
        return if (index > 0) (index + 1) / 2.0 else 0.0
    }

    override fun displayScore(track: DomainTrack): String {
        val df = DecimalFormat("0.#")
        return df.format(track.score)
    }

    private suspend fun add(track: Track): Track {
        // KMK -->
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Kitsu")
        track.account_id = account.id
        return apiFor(account.id).addLibManga(track, account.userId)
        // KMK <--
    }

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        if (track.status != COMPLETED) {
            if (didReadChapter) {
                if (track.last_chapter_read.toLong() == track.total_chapters && track.total_chapters > 0) {
                    track.status = COMPLETED
                    track.finished_reading_date = System.currentTimeMillis()
                } else {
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
        return apiFor(accountId).updateLibManga(track)
        // KMK <--
    }

    override suspend fun delete(track: DomainTrack) {
        // KMK -->
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).removeLibManga(track)
        // KMK <--
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        // KMK -->
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Kitsu")
        track.account_id = account.id
        val remoteTrack = apiFor(account.id).findLibManga(track, account.userId)
        // KMK <--
        return if (remoteTrack != null) {
            track.copyPersonalFrom(remoteTrack, copyRemotePrivate = false)
            track.remote_id = remoteTrack.remote_id
            track.library_id = remoteTrack.library_id

            if (track.status != COMPLETED) {
                track.status = if (hasReadChapters) READING else track.status
            }

            update(track)
        } else {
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
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val remoteTrack = apiFor(accountId).getLibManga(track)
        // KMK <--
        track.copyPersonalFrom(remoteTrack)
        track.total_chapters = remoteTrack.total_chapters
        return track
    }

    override suspend fun login(username: String, password: String) {
        // KMK -->
        val tempInterceptor = KitsuInterceptor(this, accountId = "", initialOAuth = null)
        val tempApi = KitsuApi(client, tempInterceptor)
        val token = tempApi.login(username, password)
        tempInterceptor.newAuth(token, persist = false)
        val userId = tempApi.getCurrentUser()
        val saved = accountsHelper.upsertAccount(
            KitsuAccount(
                id = userId,
                email = username,
                userId = userId,
                oauth = token,
            ),
        )
        val newInterceptor = KitsuInterceptor(this, saved.id, saved.oauth)
        sessions[saved.id]?.interceptor?.newAuth(null, persist = false)
        sessions[saved.id] = AccountSession(newInterceptor, KitsuApi(client, newInterceptor))
        accountsHelper.adoptLegacyTracksIfNeeded()
        // KMK <--
    }

    override fun logout() {
        // KMK -->
        sessions.values.forEach { it.interceptor.newAuth(null, persist = false) }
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

    // KMK -->
    fun saveToken(oauth: KitsuOAuth?, accountId: String = defaultAccountId()) {
        if (oauth == null || accountId.isBlank()) return
        accountsHelper.updateAccount(accountId) { it.copy(oauth = oauth) }
    }

    fun restoreToken(accountId: String = defaultAccountId()): KitsuOAuth? {
        return resolveAccount(accountId)?.oauth ?: restoreLegacyToken()
    }

    private fun restoreLegacyToken(): KitsuOAuth? {
        return try {
            json.decodeFromString<KitsuOAuth>(trackPreferences.trackToken(this).get())
        } catch (_: Exception) {
            null
        }
    }
    // KMK <--

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    // KMK <--
}
