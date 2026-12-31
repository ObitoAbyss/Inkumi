package eu.kanade.tachiyomi.data.track.mangaupdates

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.mangaupdates.MangaUpdates.Companion.READING_LIST
import eu.kanade.tachiyomi.data.track.mangaupdates.MangaUpdates.Companion.WISH_LIST
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUAuthorSearchHit
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUAuthorSearchResponse
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUAuthorSeriesItem
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUAuthorSeriesResponse
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUContext
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUListItem
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MULoginResponse
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MURating
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MURecord
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.MUSearchResult
import eu.kanade.tachiyomi.data.track.mangaupdates.dto.toTrackSearch
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.DELETE
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.util.lang.htmlDecode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import mihon.app.di.globalAppGraph
import okhttp3.Headers.Companion.headersOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import tachiyomi.core.common.util.lang.withIOContext
import java.util.Locale
import tachiyomi.domain.track.model.Track as DomainTrack

class MangaUpdatesApi(
    interceptor: MangaUpdatesInterceptor,
    private val client: OkHttpClient,
) {
    private val json: Json by lazy { globalAppGraph.json }

    private val authClient by lazy {
        client.newBuilder()
            .addInterceptor(interceptor)
            .build()
    }

    suspend fun getSeriesListItem(track: Track): Pair<MUListItem, MURating?> {
        val listItem = with(json) {
            authClient.newCall(GET("$BASE_URL/v1/lists/series/${track.remote_id}"))
                .awaitSuccess()
                .parseAs<MUListItem>()
        }

        val rating = getSeriesRating(track)

        return listItem to rating
    }

    suspend fun addSeriesToList(track: Track, hasReadChapters: Boolean) {
        val status = if (hasReadChapters) READING_LIST else WISH_LIST
        val body = buildJsonArray {
            addJsonObject {
                putJsonObject("series") {
                    put("id", track.remote_id)
                }
                put("list_id", status)
            }
        }
        authClient.newCall(
            POST(
                url = "$BASE_URL/v1/lists/series",
                body = body.toString().toRequestBody(CONTENT_TYPE),
            ),
        )
            .awaitSuccess()
        track.status = status
        track.last_chapter_read = if (hasReadChapters) 1.0 else 0.0
    }

    suspend fun updateSeriesListItem(track: Track) {
        val body = buildJsonArray {
            addJsonObject {
                putJsonObject("series") {
                    put("id", track.remote_id)
                }
                put("list_id", track.status)
                putJsonObject("status") {
                    put("chapter", track.last_chapter_read.toInt())
                }
            }
        }
        authClient.newCall(
            POST(
                url = "$BASE_URL/v1/lists/series/update",
                body = body.toString().toRequestBody(CONTENT_TYPE),
            ),
        )
            .awaitSuccess()

        updateSeriesRating(track)
    }

    suspend fun deleteSeriesFromList(track: DomainTrack) {
        val body = buildJsonArray {
            add(track.remoteId)
        }
        authClient.newCall(
            POST(
                url = "$BASE_URL/v1/lists/series/delete",
                body = body.toString().toRequestBody(CONTENT_TYPE),
            ),
        )
            .awaitSuccess()
    }

    private suspend fun getSeriesRating(track: Track): MURating? {
        return try {
            with(json) {
                authClient.newCall(GET("$BASE_URL/v1/series/${track.remote_id}/rating"))
                    .awaitSuccess()
                    .parseAs<MURating>()
            }
        } catch (e: HttpException) {
            if (e.code == 404) null else throw e
        }
    }

    private suspend fun updateSeriesRating(track: Track) {
        if (track.score < 0.0) return
        if (track.score != 0.0) {
            val body = buildJsonObject {
                put("rating", track.score)
            }
            authClient.newCall(
                PUT(
                    url = "$BASE_URL/v1/series/${track.remote_id}/rating",
                    body = body.toString().toRequestBody(CONTENT_TYPE),
                ),
            )
                .awaitSuccess()
        } else {
            authClient.newCall(
                DELETE(url = "$BASE_URL/v1/series/${track.remote_id}/rating"),
            )
                .awaitSuccess()
        }
    }

    suspend fun search(query: String): List<MURecord> {
        val body = buildJsonObject {
            put("search", query)
            put(
                "filter_types",
                buildJsonArray {
                    add("drama cd")
                    add("novel")
                },
            )
        }

        return with(json) {
            client.newCall(
                POST(
                    url = "$BASE_URL/v1/series/search",
                    body = body.toString().toRequestBody(CONTENT_TYPE),
                ),
            )
                .awaitSuccess()
                .parseAs<MUSearchResult>()
                .results
                .map { it.record }
        }
    }

    // INKUMI -->
    suspend fun searchByAuthor(
        query: String,
        trackId: Long,
        includeNovels: Boolean = false,
    ): List<TrackSearch> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        return withIOContext {
            val headers = headersOf("User-Agent", USER_AGENT)
            val searchBody = buildJsonObject {
                put("search", trimmed)
                put("page", 1)
                put("perpage", 15)
            }
            val hits = with(json) {
                client.newCall(
                    POST(
                        url = "$BASE_URL/v1/authors/search",
                        headers = headers,
                        body = searchBody.toString().toRequestBody(CONTENT_TYPE),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<MUAuthorSearchResponse>()
                    .results
            }

            val targetNormalized = trimmed.lowercase(Locale.ROOT)
            val targetTokens = normalizeAuthorTokens(trimmed)
            val eligible = hits
                .filter { (it.record.stats?.totalSeries ?: 0) > 0 }
                .sortedBy { hit ->
                    if (isExactAuthorHit(hit, targetNormalized, targetTokens)) 0 else 1
                }
            if (eligible.isEmpty()) return@withIOContext emptyList()

            val candidates = if (isExactAuthorHit(eligible.first(), targetNormalized, targetTokens)) {
                eligible.take(1)
            } else {
                eligible.take(2)
            }

            val seriesBody = buildJsonObject {
                put("orderby", "year")
            }.toString()
            val merged = LinkedHashMap<Long, MUAuthorSeriesItem>()
            var lastError: Throwable? = null
            for (hit in candidates) {
                val seriesList = try {
                    with(json) {
                        client.newCall(
                            POST(
                                url = "$BASE_URL/v1/authors/${hit.record.id}/series",
                                headers = headers,
                                body = seriesBody.toRequestBody(CONTENT_TYPE),
                            ),
                        )
                            .awaitSuccess()
                            .parseAs<MUAuthorSeriesResponse>()
                            .seriesList
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                    continue
                }

                for (item in seriesList) {
                    if (item.seriesId <= 0L) continue
                    val decodedTitle = item.title.htmlDecode()
                    if (NON_BOOK_SUFFIX_REGEX.containsMatchIn(decodedTitle)) continue
                    if (!includeNovels && NOVEL_SUFFIX_REGEX.containsMatchIn(decodedTitle)) continue
                    merged.putIfAbsent(item.seriesId, item)
                }
            }

            if (merged.isEmpty() && lastError != null) {
                throw lastError
            }
            val semaphore = Semaphore(4)
            coroutineScope {
                merged.values.take(20).map { item ->
                    async {
                        semaphore.withPermit {
                            try {
                                val record = with(json) {
                                    client.newCall(GET("$BASE_URL/v1/series/${item.seriesId}", headers = headers))
                                        .awaitSuccess()
                                        .parseAs<MURecord>()
                                }
                                if (record.type.equals("Drama CD", ignoreCase = true)) {
                                    return@withPermit null
                                }
                                if (!includeNovels && record.type.equals("Novel", ignoreCase = true)) {
                                    return@withPermit null
                                }
                                record.toTrackSearch(trackId).apply {
                                    score = record.bayesianRating ?: -1.0
                                    publishing_type = record.type.orEmpty()
                                    start_date = record.year ?: item.year?.toString().orEmpty()
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                                item.toTrackSearch(trackId)
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        }
    }

    private fun isExactAuthorHit(
        hit: MUAuthorSearchHit,
        targetNormalized: String,
        targetTokens: List<String>,
    ): Boolean {
        return listOfNotNull(hit.record.name, hit.hitName).any { raw ->
            val candidate = raw.trim()
            if (candidate.isEmpty()) return@any false
            candidate.lowercase(Locale.ROOT) == targetNormalized ||
                (targetTokens.isNotEmpty() && normalizeAuthorTokens(candidate) == targetTokens)
        }
    }

    private fun normalizeAuthorTokens(name: String): List<String> =
        name.lowercase(Locale.ROOT)
            .split(AUTHOR_TOKEN_SPLIT_REGEX)
            .filter { it.isNotEmpty() }
            .sorted()
    // INKUMI <--

    suspend fun authenticate(username: String, password: String): MUContext {
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
        }
        return with(json) {
            client.newCall(
                PUT(
                    url = "$BASE_URL/v1/account/login",
                    body = body.toString().toRequestBody(CONTENT_TYPE),
                ),
            )
                .awaitSuccess()
                .parseAs<MULoginResponse>()
                .context
        }
    }

    suspend fun getSeries(track: DomainTrack): MURecord =
        getSeries(track.remoteId)

    // SY -->
    suspend fun getSeries(remoteId: Long): MURecord {
        return with(json) {
            client.newCall(GET("$BASE_URL/v1/series/$remoteId"))
                .awaitSuccess()
                .parseAs<MURecord>()
        }
    }

    suspend fun convertToNewId(legacyId: Int): String? = withIOContext {
        client.newBuilder()
            .followRedirects(false)
            .build()
            .newCall(GET("https://www.mangaupdates.com/series.html?id=$legacyId"))
            .await()
            .use { response ->
                response.takeIf(Response::isRedirect)
                    ?.header("Location")
                    ?.let { location ->
                        // Extract the new id from the redirected URL
                        Regex("""/series/(\w+)""")
                            .find(location)
                            ?.groups?.get(1)
                            ?.value
                    }
            }
    }
    // SY <--

    companion object {
        private const val BASE_URL = "https://api.mangaupdates.com"

        private val CONTENT_TYPE = "application/json".toMediaType()
        private val USER_AGENT: String
            get() = "Inkumi v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"
        private val AUTHOR_TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private val NON_BOOK_SUFFIX_REGEX =
            Regex("\\((Artbook|Doujinshi|Drama CD|Databook|Guidebook|Fanbook)\\)\\s*$", RegexOption.IGNORE_CASE)
        private val NOVEL_SUFFIX_REGEX =
            Regex("\\((Novel|Light Novel)\\)\\s*$", RegexOption.IGNORE_CASE)
    }
}
