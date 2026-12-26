package eu.kanade.tachiyomi.data.track.kitsu

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.kitsu.dto.KitsuOAuth
import eu.kanade.tachiyomi.data.track.kitsu.dto.isExpired
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import okhttp3.Interceptor
import okhttp3.Response

class KitsuInterceptor(
    private val kitsu: Kitsu,
    // INKUMI -->
    private val accountId: String = "",
    initialOAuth: KitsuOAuth? = null,
    // INKUMI <--
) : Interceptor {

    private val json: Json by lazy { globalAppGraph.json }

    /**
     * OAuth object used for authenticated requests.
     */
    // INKUMI -->
    private var oauth: KitsuOAuth? = initialOAuth ?: if (accountId.isNotBlank()) kitsu.restoreToken(accountId) else null
    // INKUMI <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        val currAuth = oauth ?: throw Exception("Not authenticated with Kitsu")

        // INKUMI -->
        val activeAuth = if (currAuth.isExpired()) {
            synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with Kitsu")
                if (latest.isExpired()) {
                    val refreshToken = latest.refreshToken
                        ?: throw Exception("No refresh token available for Kitsu")
                    val response = chain.proceed(KitsuApi.refreshTokenRequest(refreshToken))
                    if (response.isSuccessful) {
                        val refreshed = json.decodeFromString<KitsuOAuth>(response.body.string())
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
            .header("Accept", "application/vnd.api+json")
            .header("Content-Type", "application/vnd.api+json")
            .build()

        return chain.proceed(authRequest)
    }

    fun newAuth(oauth: KitsuOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // INKUMI -->
        if (persist && accountId.isNotBlank()) {
            kitsu.saveToken(oauth, accountId)
        }
        // INKUMI <--
    }
}
