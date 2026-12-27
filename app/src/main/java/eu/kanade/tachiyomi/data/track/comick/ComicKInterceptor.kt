package eu.kanade.tachiyomi.data.track.comick

import eu.kanade.tachiyomi.data.track.comick.dto.ComickOAuth
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Adds the bearer access token to Comick requests and refreshes it when expired.
 * Refreshes are serialized so parallel requests trigger at most one token
 * rotation (Comick refresh tokens rotate on use), and both rotated tokens are
 * persisted atomically by [setAuth].
 */
class ComicKInterceptor(
    private val comicK: ComicK,
    // INKUMI -->
    private val accountId: String = "",
    initialOAuth: ComickOAuth? = null,
    // INKUMI <--
) : Interceptor {

    private val json: Json by lazy { globalAppGraph.json }

    @Volatile
    // INKUMI -->
    private var oauth: ComickOAuth? = initialOAuth ?: if (accountId.isNotBlank()) comicK.restoreToken(accountId) else null
    // INKUMI <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        var currentAuth = oauth ?: throw Exception("Not authenticated with ComicK")

        if (currentAuth.isExpired()) {
            currentAuth = synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with ComicK")
                if (!latest.isExpired()) return@synchronized latest

                val refreshToken = latest.refreshToken
                if (refreshToken.isNullOrBlank()) {
                    // INKUMI -->
                    if (accountId.isNotBlank()) {
                        comicK.markAccountExpired(accountId)
                    }
                    // INKUMI <--
                    throw IOException("ComicK session expired — please re-login")
                }

                val response = chain.proceed(ComicKApi.refreshTokenRequest(refreshToken))
                if (response.isSuccessful) {
                    response.use { res ->
                        with(json) { res.parseAs<ComickOAuth>() }
                    }.also { setAuth(it, persist = accountId.isNotBlank()) }
                } else {
                    val code = response.code
                    response.close()
                    // INKUMI --> Only mark expired on auth rejection; never wipe accounts/rows on transient 429/5xx.
                    if (code == 400 || code == 401 || code == 403) {
                        if (accountId.isNotBlank()) {
                            comicK.markAccountExpired(accountId)
                        }
                        throw IOException("ComicK session expired — please re-login")
                    }
                    throw IOException("ComicK token refresh failed (HTTP $code)")
                    // INKUMI <--
                }
            }
        }

        return originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${currentAuth.accessToken}")
            .build()
            .let(chain::proceed)
    }

    fun setAuth(oauth: ComickOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // INKUMI -->
        if (persist && accountId.isNotBlank()) {
            comicK.saveToken(oauth, accountId)
        }
        // INKUMI <--
    }
}
