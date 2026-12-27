package eu.kanade.tachiyomi.data.track.bangumi

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.bangumi.dto.BGMOAuth
import eu.kanade.tachiyomi.data.track.bangumi.dto.isExpired
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import okhttp3.Interceptor
import okhttp3.Response

class BangumiInterceptor(
    private val bangumi: Bangumi,
    // INKUMI -->
    private val accountId: String = "",
    initialOAuth: BGMOAuth? = null,
    // INKUMI <--
) : Interceptor {

    private val json: Json by lazy { globalAppGraph.json }

    /**
     * OAuth object used for authenticated requests.
     */
    // INKUMI -->
    private var oauth: BGMOAuth? = initialOAuth ?: if (accountId.isNotBlank()) bangumi.restoreToken(accountId) else null
    // INKUMI <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        val currAuth: BGMOAuth = oauth ?: throw Exception("Not authenticated with Bangumi")

        // INKUMI -->
        val activeAuth = if (currAuth.isExpired()) {
            synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with Bangumi")
                if (latest.isExpired()) {
                    val response = chain.proceed(BangumiApi.refreshTokenRequest(latest.refreshToken!!))
                    if (response.isSuccessful) {
                        val refreshed = json.decodeFromString<BGMOAuth>(response.body.string())
                        newAuth(refreshed, persist = accountId.isNotBlank())
                        oauth ?: refreshed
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

        return originalRequest.newBuilder()
            .header(
                "User-Agent",
                "Inkumi v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})",
            )
            .apply {
                addHeader("Authorization", "Bearer ${activeAuth.accessToken}")
            }
            .build()
            .let(chain::proceed)
    }

    fun newAuth(oauth: BGMOAuth?, persist: Boolean = true) {
        val normalized = if (oauth == null) {
            null
        } else {
            BGMOAuth(
                oauth.accessToken,
                oauth.tokenType,
                System.currentTimeMillis() / 1000,
                oauth.expiresIn,
                oauth.refreshToken,
                this.oauth?.userId ?: oauth.userId,
            )
        }
        this.oauth = normalized

        // INKUMI -->
        if (persist && accountId.isNotBlank()) {
            bangumi.saveToken(normalized, accountId)
        }
        // INKUMI <--
    }
}
