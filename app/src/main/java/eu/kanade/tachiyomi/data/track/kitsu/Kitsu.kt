package eu.kanade.tachiyomi.data.track.kitsu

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
import eu.kanade.tachiyomi.data.track.kitsu.dto.KitsuOAuth
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.interceptor.rateLimit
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
import java.text.DecimalFormat
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds
import tachiyomi.domain.track.model.Track as DomainTrack

class Kitsu(id: Long) : BaseTracker(id, "Kitsu"), DeletableTracker, MultiAccountTracker {

    companion object {
        const val READING = 1L
        const val COMPLETED = 2L
        const val ON_HOLD = 3L
        const val DROPPED = 4L
        const val PLAN_TO_READ = 5L

        // KMK -->
        // Not part of [getStatusList]; Kitsu models rereads via the reconsuming attribute
        const val REREADING = 6L
        // KMK <--
    }

    override val supportsReadingDates: Boolean = true

    override val supportsPrivateTracking: Boolean = true

    private val json: Json by lazy { globalAppGraph.json }
    // INKUMI -->
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val client: OkHttpClient by lazy {
        super.client.newBuilder()
            .rateLimit(permits = 8, period = 15.seconds)
            .addInterceptor(TrackerRateLimitInterceptor(id, name))
            .build()
    }

    private data class AccountSession(
        val interceptor: KitsuInterceptor,
        val api: KitsuApi,
    )

    private val sessions = ConcurrentHashMap<String, AccountSession>()
    private val accountsHelper by lazy {
        MultiAccountPrefsHelper(
            tracker = this,
            trackPreferences = trackPreferences,
            preferenceStore = globalAppGraph.preferenceStore,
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
    // INKUMI <--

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

    // KMK -->
    override val supportsRereadCount: Boolean = true
    // KMK <--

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
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Kitsu")
        track.account_id = account.id
        return apiFor(account.id).addLibManga(track, account.userId)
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

        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        return apiFor(accountId).updateLibManga(track)
    }

    override suspend fun delete(track: DomainTrack) {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        apiFor(accountId).removeLibManga(track)
    }

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track {
        val account = resolveAccount(track.account_id)
            ?: throw Exception("Not authenticated with Kitsu")
        track.account_id = account.id
        val remoteTrack = apiFor(account.id).findLibManga(track, account.userId)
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

    override suspend fun search(query: String): List<TrackSearch> = search(query, defaultAccountId())

    override suspend fun search(query: String, accountId: String): List<TrackSearch> {
        return apiFor(accountId).search(query)
    }

    override suspend fun refresh(track: Track): Track {
        val accountId = resolveAccount(track.account_id)?.id ?: defaultAccountId()
        track.account_id = accountId
        val remoteTrack = apiFor(accountId).getLibManga(track)
        track.copyPersonalFrom(remoteTrack)
        track.total_chapters = remoteTrack.total_chapters
        return track
    }

    override suspend fun login(username: String, password: String) {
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
    }

    override fun logout() {
        sessions.values.forEach { it.interceptor.newAuth(null, persist = false) }
        sessions.clear()
        accountsHelper.clearAll()
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        val accountId = resolveAccount(track.accountId)?.id ?: defaultAccountId()
        return apiFor(accountId).getMangaMetadata(track)
    }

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

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == PLAN_TO_READ
    override fun getUsernameLabel(): StringResource = MR.strings.email
    // KMK <--
    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.CREDENTIALS
}
