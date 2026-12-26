package eu.kanade.tachiyomi.data.track.shikimori

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.shikimori.dto.SMOAuth
import eu.kanade.tachiyomi.data.track.shikimori.dto.isExpired
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Response
import uy.kohesive.injekt.injectLazy

class ShikimoriInterceptor(
    private val shikimori: Shikimori,
    // KMK -->
    private val accountId: String = "",
    initialOAuth: SMOAuth? = null,
    // KMK <--
) : Interceptor {

    private val json: Json by injectLazy()

    /**
     * OAuth object used for authenticated requests.
     */
    // KMK -->
    private var oauth: SMOAuth? = initialOAuth ?: if (accountId.isNotBlank()) shikimori.restoreToken(accountId) else null
    // KMK <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        val currAuth = oauth ?: throw Exception("Not authenticated with Shikimori")

        // KMK -->
        // Refresh access token if expired, synchronized per account so concurrent calls don't race.
        val activeAuth = if (currAuth.isExpired()) {
            synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with Shikimori")
                if (latest.isExpired()) {
                    val refreshToken = latest.refreshToken!!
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
        // KMK <--
        // Add the authorization header to the original request.
        val authRequest = originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${activeAuth.accessToken}")
            .header("User-Agent", "Komikku v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})")
            .build()

        return chain.proceed(authRequest)
    }

    fun newAuth(oauth: SMOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // KMK -->
        if (persist && accountId.isNotBlank()) {
            shikimori.saveToken(oauth, accountId)
        }
        // KMK <--
    }
}
