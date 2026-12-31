package eu.kanade.tachiyomi.data.track.mdlist

import androidx.core.net.toUri
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.track.model.toDbTrack
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.BaseTracker
import eu.kanade.tachiyomi.data.track.core.TrackerLoginMode
import eu.kanade.tachiyomi.data.track.mdlist.dto.MdAuthorCollectionDto
import eu.kanade.tachiyomi.data.track.mdlist.dto.MdAuthorMangaDataDto
import eu.kanade.tachiyomi.data.track.mdlist.dto.MdAuthorMangaListDto
import eu.kanade.tachiyomi.data.track.mdlist.dto.toStringMap
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.source.model.SManga
import exh.md.network.MangaDexAuthInterceptor
import exh.md.network.MangaDexSessionNotifier
import exh.md.utils.FollowStatus
import exh.md.utils.MdConstants
import exh.md.utils.MdUtil
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.i18n.sy.SYMR
import java.util.Locale
import tachiyomi.domain.track.model.Track as DomainTrack

class MdList(id: Long) : BaseTracker(id, "MDList") {

    companion object {
        private const val MANGADEX_API_URL = "https://api.mangadex.org"
        private val AUTHOR_TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val SCORE_LIST = IntRange(0, 10)
            .map(Int::toString)
            .toImmutableList()
    }

    private val json: Json by lazy { globalAppGraph.json }

    private val mdex by lazy { MdUtil.getEnabledMangaDex() }

    // KMK -->
    val sessionNotifier = MangaDexSessionNotifier()

    val interceptor = MangaDexAuthInterceptor(
        trackPreferences,
        this,
        onSessionRejected = { sessionNotifier.notifySessionExpired() },
    )
    // KMK <--

    override fun getLogo() = R.drawable.brand_mangadex

    override fun getStatusList(): List<Long> {
        return FollowStatus.entries.map { it.long }
    }

    override fun getStatus(status: Long): StringResource? = when (status) {
        0L -> SYMR.strings.md_follows_unfollowed
        1L -> MR.strings.reading
        2L -> MR.strings.completed
        3L -> MR.strings.on_hold
        4L -> MR.strings.plan_to_read
        5L -> MR.strings.dropped
        6L -> MR.strings.repeating
        else -> null
    }

    override fun getScoreList() = SCORE_LIST

    override fun displayScore(track: DomainTrack) = track.score.toInt().toString()

    override suspend fun update(track: Track, didReadChapter: Boolean): Track {
        return withIOContext {
            val mdex = mdex ?: throw MangaDexNotFoundException()

            val remoteTrack = mdex.fetchTrackingInfo(track.tracking_url)
            val followStatus = FollowStatus.fromLong(track.status)

            // this updates the follow status in the metadata
            // allow follow status to update
            if (remoteTrack.status != followStatus.long) {
                if (mdex.updateFollowStatus(MdUtil.getMangaId(track.tracking_url), followStatus)) {
                    remoteTrack.status = followStatus.long
                } else {
                    track.status = remoteTrack.status
                }
            }

            if (remoteTrack.score != track.score) {
                mdex.updateRating(track)
            }

            // mangadex wont update chapters if manga is not follows this prevents unneeded network call

            /*if (followStatus != FollowStatus.UNFOLLOWED) {
                if (track.total_chapters != 0 && track.last_chapter_read == track.total_chapters) {
                    track.status = FollowStatus.COMPLETED.int
                    mdex.updateFollowStatus(MdUtil.getMangaId(track.tracking_url), FollowStatus.COMPLETED)
                }
                if (followStatus == FollowStatus.PLAN_TO_READ && track.last_chapter_read > 0) {
                    val newFollowStatus = FollowStatus.READING
                    track.status = FollowStatus.READING.int
                    mdex.updateFollowStatus(MdUtil.getMangaId(track.tracking_url), newFollowStatus)
                    remoteTrack.status = newFollowStatus.int
                }

                mdex.updateReadingProgress(track)
            } else if (track.last_chapter_read != 0) {
                // When followStatus has been changed to unfollowed 0 out read chapters since dex does
                track.last_chapter_read = 0
            }*/
            track
        }
    }

    override fun getCompletionStatus(): Long = FollowStatus.COMPLETED.long

    override fun getReadingStatus(): Long = FollowStatus.READING.long

    override fun getRereadingStatus(): Long = FollowStatus.RE_READING.long

    override suspend fun bind(track: Track, hasReadChapters: Boolean): Track = update(
        refresh(track).also {
            if (it.status == FollowStatus.UNFOLLOWED.long) {
                it.status = if (hasReadChapters) {
                    FollowStatus.READING.long
                } else {
                    FollowStatus.PLAN_TO_READ.long
                }
            }
        },
    )

    override suspend fun refresh(track: Track): Track {
        return withIOContext {
            val mdex = mdex ?: throw MangaDexNotFoundException()
            val remoteTrack = mdex.fetchTrackingInfo(track.tracking_url)
            track.copyPersonalFrom(remoteTrack)
            /*if (track.total_chapters == 0 && mangaMetadata.status == SManga.COMPLETED) {
                track.total_chapters = mangaMetadata.maxChapterNumber ?: 0
            }*/
            track
        }
    }

    fun createInitialTracker(dbManga: Manga, mdManga: Manga = dbManga): Track {
        return Track.create(id).apply {
            manga_id = dbManga.id
            status = FollowStatus.UNFOLLOWED.long
            tracking_url = MdUtil.baseUrl + mdManga.url
            title = mdManga.title
        }
    }

    override suspend fun search(query: String): List<TrackSearch> {
        return withIOContext {
            val mdex = mdex ?: throw MangaDexNotFoundException()
            mdex.getSearchManga(1, query, mdex.getFilterList())
                .mangas
                .map {
                    toTrackSearch(mdex.getMangaDetails(it))
                }
                .distinct()
        }
    }

    // INKUMI -->
    override val supportsAuthorSearch: Boolean = true

    override suspend fun searchByAuthor(
        query: String,
        @Suppress("UNUSED_PARAMETER") includeNovels: Boolean,
    ): List<TrackSearch> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        return withIOContext {
            val authorUrl = "$MANGADEX_API_URL/author".toUri().buildUpon()
                .appendQueryParameter("name", trimmed)
                .appendQueryParameter("limit", "5")
                .build()
                .toString()
            // NetworkHelper.client includes MangaDexUserAgentInterceptor so MangaDex gets a non-browser UA.
            val authorCandidates = with(json) {
                client.newCall(GET(authorUrl))
                    .awaitSuccess()
                    .parseAs<MdAuthorCollectionDto>()
                    .data
            }

            val targetNormalized = trimmed.lowercase(Locale.ROOT)
            val targetTokens = normalizeAuthorTokens(trimmed)
            val merged = LinkedHashMap<String, MdAuthorMangaDataDto>()
            var lastError: Throwable? = null

            for (author in authorCandidates.take(3)) {
                val (items, error) = fetchAuthorAndArtistManga(author.id)
                if (error != null) lastError = error
                for (manga in items) {
                    merged.putIfAbsent(manga.id, manga)
                }

                val candidateName = author.attributes?.name?.trim().orEmpty()
                val isExact = candidateName.isNotEmpty() && (
                    candidateName.lowercase(Locale.ROOT) == targetNormalized ||
                        (targetTokens.isNotEmpty() && normalizeAuthorTokens(candidateName) == targetTokens)
                    )
                if (merged.isNotEmpty() && isExact) {
                    break
                }
            }

            if (merged.isEmpty() && lastError != null) {
                throw lastError
            }
            merged.values.map { it.toAuthorTrackSearch() }
        }
    }

    private suspend fun fetchAuthorAndArtistManga(
        authorUuid: String,
    ): Pair<List<MdAuthorMangaDataDto>, Throwable?> {
        val collected = mutableListOf<MdAuthorMangaDataDto>()
        var lastError: Throwable? = null
        for (filterKey in listOf("authors[]", "artists[]")) {
            val url = "$MANGADEX_API_URL/manga".toUri().buildUpon()
                .appendQueryParameter(filterKey, authorUuid)
                .appendQueryParameter("includes[]", "author")
                .appendQueryParameter("includes[]", "artist")
                .appendQueryParameter("includes[]", "cover_art")
                .appendQueryParameter("limit", "25")
                .appendQueryParameter("contentRating[]", "safe")
                .appendQueryParameter("contentRating[]", "suggestive")
                .appendQueryParameter("contentRating[]", "erotica")
                .build()
                .toString()
            try {
                val page = with(json) {
                    client.newCall(GET(url))
                        .awaitSuccess()
                        .parseAs<MdAuthorMangaListDto>()
                        .data
                }
                collected.addAll(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
            }
        }
        return collected to lastError
    }

    private fun MdAuthorMangaDataDto.toAuthorTrackSearch(): TrackSearch {
        val attrs = attributes
        val titleMap = attrs?.title.toStringMap()
        val descMap = attrs?.description.toStringMap()
        val coverFile = relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName
        return TrackSearch.create(this@MdList.id).apply {
            remote_id = 0L
            tracking_url = "${MdUtil.baseUrl}/manga/${this@toAuthorTrackSearch.id}"
            title = titleMap["en"]
                ?: titleMap["ja-ro"]
                ?: titleMap.values.firstOrNull().orEmpty()
            cover_url = coverFile?.takeIf { it.isNotBlank() }?.let {
                MdUtil.cdnCoverUrl(this@toAuthorTrackSearch.id, it)
            }.orEmpty()
            authors = relationships
                .filter { it.type == "author" }
                .mapNotNull { it.attributes?.name?.takeIf(String::isNotBlank) }
                .distinct()
            artists = relationships
                .filter { it.type == "artist" }
                .mapNotNull { it.attributes?.name?.takeIf(String::isNotBlank) }
                .distinct()
            summary = descMap["en"]
                ?: descMap.values.firstOrNull().orEmpty()
            publishing_status = attrs?.status.orEmpty()
            start_date = attrs?.year?.toString().orEmpty()
        }
    }

    private fun normalizeAuthorTokens(name: String): List<String> =
        name.lowercase(Locale.ROOT)
            .split(AUTHOR_TOKEN_SPLIT_REGEX)
            .filter { it.isNotEmpty() }
            .sorted()
    // INKUMI <--

    private fun toTrackSearch(mangaInfo: SManga): TrackSearch = TrackSearch.create(id).apply {
        tracking_url = MdUtil.baseUrl + mangaInfo.url
        title = mangaInfo.title
        cover_url = mangaInfo.thumbnail_url.orEmpty()
        summary = mangaInfo.description.orEmpty()
    }

    override suspend fun login(username: String, password: String): Unit = throw Exception("not used")

    override fun logout() {
        super.logout()
        // KMK -->
        // Clear the interceptor's in-memory credentials too (it also deletes the stored token), so a stale token
        // is neither kept in use nor saved again by a later refresh.
        interceptor.setAuth(null)
        sessionNotifier.dismiss()
        // KMK <--
    }

    override suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        return withIOContext {
            val mdex = mdex ?: throw MangaDexNotFoundException()
            val manga = mdex.getMangaMetadata(track.toDbTrack())
            TrackMangaMetadata(
                remoteId = 0,
                title = manga.title,
                // KMK -->
                // Loaded as a plain URL; MangaDexUserAgentInterceptor gives it a User-Agent MangaDex doesn't block.
                thumbnailUrl = manga.thumbnail_url,
                // KMK <--
                description = manga.description,
                authors = manga.author,
                artists = manga.artist,
            )
        }
    }

    override val isLoggedIn: Boolean
        get() = trackPreferences.trackToken(this).get().isNotEmpty()

    override val isLoggedInFlow: Flow<Boolean> by lazy {
        trackPreferences.trackToken(this).changes().map { it.isNotEmpty() }
    }

    class MangaDexNotFoundException : Exception("Mangadex not enabled")

    // KMK -->
    override fun hasNotStartedReading(status: Long): Boolean = status == FollowStatus.PLAN_TO_READ.long
    // KMK <--

    // INKUMI -->
    override fun getLoginMode(): TrackerLoginMode = TrackerLoginMode.OAUTH

    override fun getAuthUrl(): String =
        MdConstants.Login.authUrl(MdUtil.newLoginCodeVerifier(trackPreferences, this))
    // INKUMI <--
}
