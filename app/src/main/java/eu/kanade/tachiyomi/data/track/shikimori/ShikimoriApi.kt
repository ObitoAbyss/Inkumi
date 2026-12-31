package eu.kanade.tachiyomi.data.track.shikimori

import android.net.Uri
import androidx.compose.ui.util.fastAny
import androidx.core.net.toUri
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.model.TrackMangaMetadata
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMAddMangaResponse
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMManga
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMMetadata
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMOAuth
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMPersonDetails
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMPersonGraphQLResponse
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMPersonManga
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMPersonSummary
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMUser
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMUserListEntry
import eu.kanade.tachiyomi.network.DELETE
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.jsonMime
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import mihon.app.di.globalAppGraph
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import java.util.Locale
import tachiyomi.domain.track.model.Track as DomainTrack

class ShikimoriApi(
    private val trackId: Long,
    private val client: OkHttpClient,
    interceptor: ShikimoriInterceptor,
) {

    private val json: Json by lazy { globalAppGraph.json }

    private val authClient = client.newBuilder().addInterceptor(interceptor).build()

    suspend fun addLibManga(track: Track, userId: String): Track {
        return withIOContext {
            with(json) {
                val payload = buildJsonObject {
                    putJsonObject("user_rate") {
                        put("user_id", userId)
                        put("target_id", track.remote_id)
                        put("target_type", "Manga")
                        put("chapters", track.last_chapter_read.toInt())
                        put("score", track.score.toInt())
                        put("status", track.toShikimoriStatus())
                        // KMK -->
                        put("rewatches", track.reread_count)
                        // KMK <--
                    }
                }
                authClient.newCall(
                    POST(
                        "$API_URL/v2/user_rates",
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                ).awaitSuccess()
                    .parseAs<SMAddMangaResponse>()
                    .let {
                        // save id of the entry for possible future delete request
                        track.library_id = it.id
                    }
                track
            }
        }
    }

    suspend fun updateLibManga(track: Track, userId: String): Track = addLibManga(track, userId)

    suspend fun deleteLibManga(track: DomainTrack) {
        withIOContext {
            authClient
                .newCall(DELETE("$API_URL/v2/user_rates/${track.libraryId}"))
                .awaitSuccess()
        }
    }

    suspend fun search(search: String): List<TrackSearch> {
        return withIOContext {
            val url = "$API_URL/mangas".toUri().buildUpon()
                .appendQueryParameter("order", "popularity")
                .appendQueryParameter("search", search)
                .appendQueryParameter("limit", "20")
                .build()
            with(json) {
                authClient.newCall(GET(url.toString()))
                    .awaitSuccess()
                    .parseAs<List<SMManga>>()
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
        if (trimmed.length < 2) return emptyList()

        return withIOContext {
            val graphQlQuery = """
                |query(${'$'}search: String!) {
                    |people(search: ${'$'}search, limit: 10) {
                        |id
                        |name
                        |russian
                        |isMangaka
                    |}
                |}
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", graphQlQuery)
                putJsonObject("variables") {
                    put("search", trimmed)
                }
            }
            val people = with(json) {
                authClient.newCall(
                    POST(
                        "$SHIKIMORI_AUTHOR_BASE_URL/api/graphql",
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<SMPersonGraphQLResponse>()
                    .data?.people.orEmpty()
            }

            val targetTokens = normalizePersonTokens(trimmed)
            val mangaka = people
                .filter { it.isMangaka }
                .sortedBy { person ->
                    if (isNormalizedPersonMatch(person, targetTokens)) 0 else 1
                }
            if (mangaka.isEmpty()) return@withIOContext emptyList()

            val candidates = if (isNormalizedPersonMatch(mangaka.first(), targetTokens)) {
                mangaka.take(1)
            } else {
                mangaka.take(2)
            }

            val merged = LinkedHashMap<Long, SMPersonManga>()
            var lastError: Throwable? = null
            for (person in candidates) {
                val works = try {
                    with(json) {
                        authClient.newCall(GET("$SHIKIMORI_AUTHOR_BASE_URL/api/people/${person.id}"))
                            .awaitSuccess()
                            .parseAs<SMPersonDetails>()
                            .works
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                    continue
                }

                for (work in works) {
                    val manga = work.manga ?: continue
                    if (!includeNovels && (manga.kind == "novel" || manga.kind == "light_novel")) {
                        continue
                    }
                    merged.putIfAbsent(manga.id, manga)
                }
            }

            if (merged.isEmpty() && lastError != null) {
                throw lastError
            }
            merged.values
                .sortedByDescending { it.parsedScore() }
                .map { it.toTrack(trackId, SHIKIMORI_AUTHOR_BASE_URL) }
        }
    }

    private fun isNormalizedPersonMatch(person: SMPersonSummary, targetTokens: List<String>): Boolean {
        if (targetTokens.isEmpty()) return false
        return listOfNotNull(person.name, person.russian).any { candidate ->
            normalizePersonTokens(candidate) == targetTokens
        }
    }

    private fun normalizePersonTokens(name: String): List<String> =
        name.lowercase(Locale.ROOT)
            .replace("ou", "o")
            .replace("uu", "u")
            .split(PERSON_TOKEN_SPLIT_REGEX)
            .filter { it.isNotEmpty() }
            .sorted()
    // INKUMI <--

    suspend fun findLibManga(track: Track, userId: String): Track? {
        return withIOContext {
            val urlMangas = "$API_URL/mangas".toUri().buildUpon()
                .appendPath(track.remote_id.toString())
                .build()
            val manga = with(json) {
                authClient.newCall(GET(urlMangas.toString()))
                    .awaitSuccess()
                    .parseAs<SMManga>()
            }

            val url = "$API_URL/v2/user_rates".toUri().buildUpon()
                .appendQueryParameter("user_id", userId)
                .appendQueryParameter("target_id", track.remote_id.toString())
                .appendQueryParameter("target_type", "Manga")
                .build()
            with(json) {
                authClient.newCall(GET(url.toString()))
                    .awaitSuccess()
                    .parseAs<List<SMUserListEntry>>()
                    .let { entries ->
                        if (entries.size > 1) {
                            throw Exception("Too many manga in response")
                        }
                        entries
                            .map { it.toTrack(trackId, manga) }
                            .firstOrNull()
                    }
            }
        }
    }

    suspend fun getCurrentUser(): Int {
        return with(json) {
            authClient.newCall(GET("$API_URL/users/whoami"))
                .awaitSuccess()
                .parseAs<SMUser>()
                .id
        }
    }

    suspend fun getMangaMetadata(track: DomainTrack): TrackMangaMetadata {
        return withIOContext {
            val query = """
                |query(${'$'}ids: String!) {
                    |mangas(ids: ${'$'}ids) {
                        |id
                        |name
                        |description
                        |poster {
                            |originalUrl
                        |}
                        |personRoles {
                            |person {
                                |name
                            |}
                            |rolesEn
                        |}
                    |}
                |}
            """.trimMargin()
            val payload = buildJsonObject {
                put("query", query)
                putJsonObject("variables") {
                    put("ids", "${track.remoteId}")
                }
            }
            with(json) {
                authClient.newCall(
                    POST(
                        "https://shikimori.one/api/graphql",
                        body = payload.toString().toRequestBody(jsonMime),
                    ),
                )
                    .awaitSuccess()
                    .parseAs<SMMetadata>()
                    .let {
                        if (it.data.mangas.isEmpty()) throw Exception("Could not get metadata from Shikimori")
                        val manga = it.data.mangas[0]
                        TrackMangaMetadata(
                            remoteId = manga.id.toLong(),
                            title = manga.name,
                            thumbnailUrl = manga.poster.originalUrl,
                            description = manga.description,
                            authors = manga.personRoles
                                .filter { it.rolesEn.fastAny { "Story" in it } }
                                .joinToString(", ") { it.person.name }
                                .ifEmpty { null },
                            artists = manga.personRoles
                                .filter { it.rolesEn.fastAny { "Art" in it } }
                                .joinToString(", ") { it.person.name }
                                .ifEmpty { null },
                        )
                    }
            }
        }
    }

    suspend fun accessToken(code: String): SMOAuth {
        return withIOContext {
            with(json) {
                client.newCall(accessTokenRequest(code))
                    .awaitSuccess()
                    .parseAs()
            }
        }
    }

    private fun accessTokenRequest(code: String) = POST(
        OAUTH_URL,
        body = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", CLIENT_ID)
            .add("client_secret", CLIENT_SECRET)
            .add("code", code)
            .add("redirect_uri", REDIRECT_URL)
            .build(),
    )

    companion object {
        const val BASE_URL = "https://shikimori.one"
        private const val SHIKIMORI_AUTHOR_BASE_URL = "https://shikimori.io"
        private val PERSON_TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")
        private const val API_URL = "$BASE_URL/api"
        private const val OAUTH_URL = "$BASE_URL/oauth/token"
        private const val LOGIN_URL = "$BASE_URL/oauth/authorize"

        private val REDIRECT_URL: String get() = eu.kanade.tachiyomi.BuildConfig.SHIKIMORI_REDIRECT_URI

        private val CLIENT_ID: String get() = eu.kanade.tachiyomi.BuildConfig.SHIKIMORI_CLIENT_ID
        private val CLIENT_SECRET: String get() = eu.kanade.tachiyomi.BuildConfig.SHIKIMORI_CLIENT_SECRET

        fun authUrl(): Uri = LOGIN_URL.toUri().buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", REDIRECT_URL)
            .appendQueryParameter("response_type", "code")
            .build()

        fun refreshTokenRequest(token: String) = POST(
            OAUTH_URL,
            body = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("client_id", CLIENT_ID)
                .add("client_secret", CLIENT_SECRET)
                .add("refresh_token", token)
                .build(),
        )
    }
}
