package eu.kanade.tachiyomi.data.track.hikka

import android.net.Uri
import androidx.core.net.toUri
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.hikka.dto.HKManga
import eu.kanade.tachiyomi.data.track.hikka.dto.HKMangaPagination
import eu.kanade.tachiyomi.data.track.hikka.dto.HKOAuth
import eu.kanade.tachiyomi.data.track.hikka.dto.HKPerson
import eu.kanade.tachiyomi.data.track.hikka.dto.HKPersonMangaPagination
import eu.kanade.tachiyomi.data.track.hikka.dto.HKPersonPagination
import eu.kanade.tachiyomi.data.track.hikka.dto.HKRead
import eu.kanade.tachiyomi.data.track.hikka.dto.HKUser
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.DELETE
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.jsonMime
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import logcat.LogPriority
import mihon.app.di.globalAppGraph
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import java.util.Locale
import tachiyomi.domain.track.model.Track as DomainTrack

class HikkaApi(
    private val trackId: Long,
    private val client: OkHttpClient,
    interceptor: HikkaInterceptor,
) {
    suspend fun getCurrentUser(): HKUser {
        return withIOContext {
            val request = Request.Builder()
                .url("${BASE_API_URL}/user/me")
                .get()
                .build()
            with(json) {
                authClient.newCall(request)
                    .awaitSuccess()
                    .parseAs<HKUser>()
            }
        }
    }

    suspend fun accessToken(reference: String): HKOAuth {
        return withIOContext {
            client.newCall(authTokenCreate(reference))
                .await()
                .use { response ->
                    if (!response.isSuccessful) {
                        val errorBody = response.body.string().take(300)
                        logcat(LogPriority.ERROR) {
                            "Hikka accessToken failed: HTTP ${response.code} - $errorBody"
                        }
                        if (errorBody.isBlank()) {
                            throw HttpException(response.code)
                        } else {
                            throw Exception("HTTP ${response.code}: $errorBody")
                        }
                    }
                    with(json) {
                        response.parseAs<HKOAuth>()
                    }
                }
        }
    }

    suspend fun searchManga(query: String): List<TrackSearch> {
        return withIOContext {
            val url = "$BASE_API_URL/manga".toUri().buildUpon()
                .appendQueryParameter("page", "1")
                .appendQueryParameter("size", "50")
                .build()

            val payload = buildJsonObject {
                put("media_type", buildJsonArray { })
                put("status", buildJsonArray { })
                put("only_translated", false)
                put("magazines", buildJsonArray { })
                put("genres", buildJsonArray { })
                put(
                    "score",
                    buildJsonArray {
                        add(0)
                        add(10)
                    },
                )
                put("query", query)
                put(
                    "sort",
                    buildJsonArray {
                        add("score:desc")
                        add("scored_by:desc")
                    },
                )
            }

            with(json) {
                authClient.newCall(POST(url.toString(), body = payload.toString().toRequestBody(jsonMime)))
                    .awaitSuccess()
                    .parseAs<HKMangaPagination>()
                    .list
                    .map { it.toTrack(trackId) }
            }
        }
    }

    // INKUMI -->
    suspend fun searchByAuthor(
        query: String,
        includeNovels: Boolean = false,
    ): List<TrackSearch> {
        val trimmed = query.trim()
        // Hikka rejects 1-character queries with HTTP 400 system:validation_error.
        if (trimmed.length < 2) return emptyList()

        return withIOContext {
            val peopleUrl = "$BASE_API_URL/people".toUri().buildUpon()
                .appendQueryParameter("page", "1")
                .appendQueryParameter("size", "5")
                .build()
            val payload = buildJsonObject {
                put("query", trimmed)
            }
            val people = with(json) {
                authClient.newCall(POST(peopleUrl.toString(), body = payload.toString().toRequestBody(jsonMime)))
                    .awaitSuccess()
                    .parseAs<HKPersonPagination>()
                    .list
            }

            val merged = LinkedHashMap<String, HKManga>()
            val targetNormalized = trimmed.lowercase(Locale.ROOT)
            var lastError: Throwable? = null

            for (person in people.take(3)) {
                val mangaUrl = "$BASE_API_URL/people/${Uri.encode(person.slug)}/manga".toUri().buildUpon()
                    .appendQueryParameter("page", "1")
                    .appendQueryParameter("size", "25")
                    .build()
                val items = try {
                    with(json) {
                        authClient.newCall(GET(mangaUrl.toString()))
                            .awaitSuccess()
                            .parseAs<HKPersonMangaPagination>()
                            .list
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                    continue
                }

                for (item in items) {
                    if (!includeNovels && item.manga.mediaType?.contains("novel", ignoreCase = true) == true) {
                        continue
                    }
                    merged.putIfAbsent(item.manga.slug, item.manga)
                }

                if (merged.isNotEmpty() && isExactPersonMatch(person, targetNormalized)) {
                    break
                }
            }

            if (merged.isEmpty() && lastError != null) {
                throw lastError
            }
            merged.values.map { it.toTrack(trackId) }
        }
    }

    private fun isExactPersonMatch(person: HKPerson, targetNormalized: String): Boolean {
        return listOfNotNull(person.nameEn, person.nameUa, person.nameNative).any {
            it.trim().lowercase(Locale.ROOT) == targetNormalized
        }
    }
    // INKUMI <--

    suspend fun getMangaDetails(slug: String): TrackSearch? {
        return withIOContext {
            val url = "$BASE_API_URL/manga/$slug"

            with(json) {
                val response = authClient.newCall(GET(url))
                    .await()

                if (response.code == 404) {
                    null
                } else {
                    response
                        .parseAs<HKManga>()
                        .toTrack(trackId)
                }
            }
        }
    }

    suspend fun getRead(track: Track): HKRead? {
        return withIOContext {
            val slug = runCatching { slugFromUrl(track.tracking_url) }.getOrNull() ?: return@withIOContext null
            val url = "$BASE_API_URL/read/manga/$slug".toUri().buildUpon().build()
            with(json) {
                try {
                    authClient.newCall(GET(url.toString()))
                        .awaitSuccess()
                        .parseAs<HKRead>()
                } catch (e: HttpException) {
                    if (e.code == 404) {
                        null
                    } else {
                        throw e
                    }
                }
            }
        }
    }

    suspend fun getManga(track: Track): TrackSearch {
        return withIOContext {
            val slug = slugFromUrl(track.tracking_url)
            val url = "$BASE_API_URL/manga/$slug".toUri().buildUpon()
                .build()

            with(json) {
                authClient.newCall(GET(url.toString()))
                    .awaitSuccess()
                    .parseAs<HKManga>()
                    .toTrack(trackId)
            }
        }
    }

    suspend fun deleteUserManga(track: DomainTrack) {
        return withIOContext {
            val slug = slugFromUrl(track.remoteUrl)

            val url = "$BASE_API_URL/read/manga/$slug".toUri().buildUpon()
                .build()

            authClient.newCall(DELETE(url.toString()))
                .awaitSuccess()
        }
    }

    suspend fun addUserManga(track: Track): Track {
        return withIOContext {
            val slug = slugFromUrl(track.tracking_url)

            val url = "$BASE_API_URL/read/manga/$slug".toUri().buildUpon()
                .build()

            // KMK -->
            var rereads = track.reread_count.coerceAtLeast(getRead(track)?.rereads ?: 0)
            if (track.status == Hikka.REREADING && rereads == 0) {
                rereads = 1
            }
            // KMK <--

            val payload = buildJsonObject {
                put("note", "")
                put("chapters", track.last_chapter_read.toInt())
                put("volumes", 0)
                put("rereads", rereads)
                put("score", track.score.toInt())
                put("status", track.toApiStatus())
                put("start_date", if (track.started_reading_date > 0L) track.started_reading_date / 1000 else null)
                put("end_date", if (track.finished_reading_date > 0L) track.finished_reading_date / 1000 else null)
            }

            with(json) {
                authClient.newCall(PUT(url.toString(), body = payload.toString().toRequestBody(jsonMime)))
                    .awaitSuccess()
                    .parseAs<HKRead>()
                    .toTrack(trackId)
            }
        }
    }

    suspend fun updateUserManga(track: Track): Track = addUserManga(track)

    private val json: Json by lazy { globalAppGraph.json }
    private val authClient = client.newBuilder().addInterceptor(interceptor).build()

    private fun slugFromUrl(url: String): String {
        val slug = url.trimEnd('/').substringAfterLast('/').substringBefore('?').substringBefore('#')
        require(slug.isNotBlank() && slug != "manga") { "Invalid Hikka tracking URL: $url" }
        return slug
    }

    companion object {
        const val BASE_API_URL = "https://api.hikka.io"
        const val BASE_URL = "https://hikka.io"
        private const val SCOPE = "readlist,read:user-details"
        private val CLIENT_REFERENCE: String get() = eu.kanade.tachiyomi.BuildConfig.HIKKA_CLIENT_REFERENCE
        private val CLIENT_SECRET: String get() = eu.kanade.tachiyomi.BuildConfig.HIKKA_CLIENT_SECRET

        fun authUrl(): Uri = "$BASE_URL/oauth".toUri().buildUpon()
            .appendQueryParameter("reference", CLIENT_REFERENCE)
            .appendQueryParameter("scope", SCOPE)
            .build()

        fun refreshTokenRequest(accessToken: String): Request {
            val headers = Headers.Builder()
                .add("auth", accessToken)
                .build()

            return GET("$BASE_API_URL/user/me", headers = headers) // Any request with auth
        }

        fun authTokenCreate(reference: String): Request {
            val payload = buildJsonObject {
                put("request_reference", reference)
                put("client_secret", CLIENT_SECRET)
            }
            return POST("$BASE_API_URL/auth/token", body = payload.toString().toRequestBody(jsonMime))
        }

        fun authTokenInfo(accessToken: String): Request {
            val headers = Headers.Builder()
                .add("auth", accessToken)
                .build()

            return GET("$BASE_API_URL/auth/token/info", headers = headers)
        }
    }
}
