package eu.kanade.tachiyomi.data.track.mangabaka

import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaOAuth
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class MangaBakaInterceptor(
    private val mangaBaka: MangaBaka,
    // KMK -->
    private val accountId: String = "",
    initialOAuth: MangaBakaOAuth? = null,
    // KMK <--
) : Interceptor {

    private val json: Json by lazy { Injekt.get<Json>() }

    // KMK -->
    @Volatile
    private var oauth: MangaBakaOAuth? = initialOAuth ?: if (accountId.isNotBlank()) mangaBaka.restoreToken(accountId) else null
    // KMK <--

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        var currentAuth = oauth ?: throw Exception("Not authenticated with MangaBaka")

        // KMK -->
        if (currentAuth.isExpired()) {
            currentAuth = synchronized(this) {
                val latest = oauth ?: throw Exception("Not authenticated with MangaBaka")
                if (!latest.isExpired()) return@synchronized latest

                if (latest.refreshToken.isBlank()) {
                    if (accountId.isNotBlank()) {
                        mangaBaka.logoutAccount(accountId)
                    }
                    throw Exception("MangaBaka session expired")
                }
                val response = chain.proceed(MangaBakaApi.refreshTokenRequest(latest.refreshToken))
                if (response.isSuccessful) {
                    json.decodeFromString<MangaBakaOAuth>(response.body.string()).also {
                        setAuth(it, persist = accountId.isNotBlank())
                    }
                } else {
                    response.close()
                    // Never proceed with an expired token: force re-login instead of 401-chaining.
                    if (accountId.isNotBlank()) {
                        mangaBaka.logoutAccount(accountId)
                    }
                    throw Exception("MangaBaka session expired")
                }
            }
        }
        // KMK <--

        return originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${currentAuth.accessToken}")
            .build()
            .let(chain::proceed)
    }

    fun setAuth(oauth: MangaBakaOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // KMK -->
        if (persist && accountId.isNotBlank()) {
            mangaBaka.saveToken(oauth, accountId)
        }
        // KMK <--
    }
}
