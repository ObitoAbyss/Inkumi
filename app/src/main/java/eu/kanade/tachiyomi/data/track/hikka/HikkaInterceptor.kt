package eu.kanade.tachiyomi.data.track.hikka

import eu.kanade.tachiyomi.data.track.hikka.dto.HKAuthTokenInfo
import eu.kanade.tachiyomi.data.track.hikka.dto.HKOAuth
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class HikkaInterceptor(
    private val hikka: Hikka,
    // INKUMI -->
    private val accountId: String = "",
    initialOAuth: HKOAuth? = null,
    // INKUMI <--
) : Interceptor {
    private val json: Json by lazy { globalAppGraph.json }

    // INKUMI -->
    @Volatile
    private var oauth: HKOAuth? = initialOAuth ?: if (accountId.isNotBlank()) hikka.loadOAuth(accountId) else null
    // INKUMI <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        var currAuth = oauth ?: throw Exception("Hikka: You are not authorized")

        // INKUMI -->
        if (currAuth.isExpired()) {
            currAuth = synchronized(this) {
                val latest = oauth ?: throw Exception("Hikka: You are not authorized")
                if (!latest.isExpired()) return@synchronized latest

                val refreshTokenResponse = chain.proceed(HikkaApi.refreshTokenRequest(latest.accessToken))
                if (!refreshTokenResponse.isSuccessful) {
                    val code = refreshTokenResponse.code
                    refreshTokenResponse.close()
                    if (code == 400 || code == 401 || code == 403) {
                        if (accountId.isNotBlank()) {
                            hikka.markAccountExpired(accountId)
                        }
                        throw IOException("Hikka session expired — please re-login")
                    }
                    throw IOException("Hikka token refresh failed (HTTP $code)")
                } else {
                    refreshTokenResponse.close()
                }

                val authTokenInfoResponse = chain.proceed(HikkaApi.authTokenInfo(latest.accessToken))
                if (!authTokenInfoResponse.isSuccessful) {
                    authTokenInfoResponse.close()
                    throw Exception("Hikka: Auth token info failed")
                }

                val authTokenInfo = json.decodeFromString<HKAuthTokenInfo>(authTokenInfoResponse.body.string())
                HKOAuth(latest.accessToken, authTokenInfo.expiration, authTokenInfo.created).also {
                    setAuth(it, persist = accountId.isNotBlank())
                }
            }
        }
        // INKUMI <--

        val authRequest = originalRequest.newBuilder()
            .addHeader("auth", currAuth.accessToken)
            .addHeader("accept", "application/json")
            .build()

        return chain.proceed(authRequest)
    }

    fun setAuth(oauth: HKOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // INKUMI -->
        if (persist && accountId.isNotBlank()) {
            hikka.saveOAuth(oauth, accountId)
        }
        // INKUMI <--
    }
}
