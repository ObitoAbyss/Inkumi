package eu.kanade.tachiyomi.data.track.mangabaka

import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaOAuth
import kotlinx.serialization.json.Json
import mihon.app.di.globalAppGraph
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class MangaBakaInterceptor(
    private val mangaBaka: MangaBaka,
    // INKUMI -->
    private val accountId: String = "",
    initialOAuth: MangaBakaOAuth? = null,
    // INKUMI <--
) : Interceptor {

    private val json: Json by lazy { globalAppGraph.json }

    // INKUMI -->
    @Volatile
    private var oauth: MangaBakaOAuth? = initialOAuth ?: if (accountId.isNotBlank()) mangaBaka.restoreToken(accountId) else null
    // INKUMI <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        var currentAuth = oauth ?: throw Exception("Not authenticated with MangaBaka")

        // INKUMI -->
        if (currentAuth.isExpired()) {
            currentAuth = synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with MangaBaka")
                if (!latest.isExpired()) return@synchronized latest

                if (latest.refreshToken.isBlank()) {
                    if (accountId.isNotBlank()) {
                        mangaBaka.markAccountExpired(accountId)
                    }
                    throw IOException("MangaBaka session expired — please re-login")
                }
                val response = chain.proceed(MangaBakaApi.refreshTokenRequest(latest.refreshToken))
                if (response.isSuccessful) {
                    json.decodeFromString<MangaBakaOAuth>(response.body.string()).also {
                        setAuth(it, persist = accountId.isNotBlank())
                    }
                } else {
                    val code = response.code
                    response.close()
                    if (code == 400 || code == 401 || code == 403) {
                        if (accountId.isNotBlank()) {
                            mangaBaka.markAccountExpired(accountId)
                        }
                        throw IOException("MangaBaka session expired — please re-login")
                    }
                    throw IOException("MangaBaka token refresh failed (HTTP $code)")
                }
            }
        }
        // INKUMI <--

        return originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${currentAuth.accessToken}")
            .build()
            .let(chain::proceed)
    }

    fun setAuth(oauth: MangaBakaOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // INKUMI -->
        if (persist && accountId.isNotBlank()) {
            mangaBaka.saveToken(oauth, accountId)
        }
        // INKUMI <--
    }
}
