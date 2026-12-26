package eu.kanade.tachiyomi.data.track.shikimori

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMOAuth
import eu.kanade.tachiyomi.data.track.shikimori.dto.isExpired
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import okhttp3.Interceptor
import okhttp3.Response

class ShikimoriInterceptor(
    private val shikimori: Shikimori,
    // INKUMI -->
    private val accountId: String = "",
    initialOAuth: SMOAuth? = null,
    // INKUMI <--
) : Interceptor {

    private val json: Json by lazy { globalAppGraph.json }

    /**
     * OAuth object used for authenticated requests.
     */
    // INKUMI -->
    private var oauth: SMOAuth? = initialOAuth ?: if (accountId.isNotBlank()) shikimori.restoreToken(accountId) else null
    // INKUMI <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        val currAuth = oauth ?: throw Exception("Not authenticated with Shikimori")

        // INKUMI -->
        val activeAuth = if (currAuth.isExpired()) {
            synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with Shikimori")
                if (latest.isExpired()) {
                    val refreshToken = latest.refreshToken
                        ?: throw Exception("No refresh token available for Shikimori")
                    val response = chain.proceed(ShikimoriApi.refreshTokenRequest(refreshToken))
                    if (response.isSuccessful) {
                        val refreshed = json.decodeFromString<SMOAuth>(response.body.string())
                        newAuth(refreshed, persist = accountId.isNotBlank())
                        refreshed
                    } else {
                        response.close()
                        latest
                    }
                } else {
                    latest
                }
            }
        } else {
            currAuth
        }
        // INKUMI <--
        // Add the authorization header to the original request.
        val authRequest = originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${activeAuth.accessToken}")
            .header("User-Agent", "Inkumi v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})")
            .build()

        return chain.proceed(authRequest)
    }

    fun newAuth(oauth: SMOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // INKUMI -->
        if (persist && accountId.isNotBlank()) {
            shikimori.saveToken(oauth, accountId)
        }
        // INKUMI <--
    }
}
