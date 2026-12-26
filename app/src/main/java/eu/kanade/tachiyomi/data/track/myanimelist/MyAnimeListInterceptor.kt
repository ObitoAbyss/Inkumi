package eu.kanade.tachiyomi.data.track.myanimelist

import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALOAuth
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Response
import uy.kohesive.injekt.injectLazy
import java.io.IOException

class MyAnimeListInterceptor(
    private val myanimelist: MyAnimeList,
    // KMK -->
    private val accountId: String = "",
    initialOAuth: MALOAuth? = null,
    // KMK <--
) : Interceptor {

    private val json: Json by injectLazy()

    // KMK -->
    private var oauth: MALOAuth? = initialOAuth ?: if (accountId.isNotBlank()) myanimelist.loadOAuth(accountId) else null
    private val tokenExpired get() = accountId.isNotBlank() && myanimelist.getIfAuthExpired(accountId)
    // KMK <--

    override fun intercept(chain: Interceptor.Chain): Response {
        if (tokenExpired) {
            throw MALTokenExpired()
        }
        val originalRequest = chain.request()

        if (oauth?.isExpired() == true) {
            refreshToken(chain)
        }

        if (oauth == null) {
            throw IOException("MAL: User is not authenticated")
        }

        // Add the authorization header to the original request
        val authRequest = originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${oauth!!.accessToken}")
            // TODO(antsy): Add back custom user agent when they stop blocking us for no apparent reason
            // .header("User-Agent", "Komikku v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})")
            .build()

        return chain.proceed(authRequest)
    }

    /**
     * Called when the user authenticates with MyAnimeList for the first time. Sets the refresh token
     * and the oauth object.
     */
    fun setAuth(oauth: MALOAuth?, persist: Boolean = true) {
        this.oauth = oauth
        // KMK -->
        if (persist && accountId.isNotBlank()) {
            myanimelist.saveOAuth(oauth, accountId)
        }
        // KMK <--
    }

    private fun refreshToken(chain: Interceptor.Chain): MALOAuth = synchronized(this) {
        if (tokenExpired) throw MALTokenExpired()
        oauth?.takeUnless { it.isExpired() }?.let { return@synchronized it }

        val response = try {
            chain.proceed(MyAnimeListApi.refreshTokenRequest(oauth!!))
        } catch (_: Throwable) {
            throw MALTokenRefreshFailed()
        }

        if (response.code == 401) {
            // KMK -->
            if (accountId.isNotBlank()) {
                myanimelist.setAuthExpired(accountId)
            }
            // KMK <--
            throw MALTokenExpired()
        }

        return runCatching {
            if (response.isSuccessful) {
                with(json) { response.parseAs<MALOAuth>() }
            } else {
                response.close()
                null
            }
        }
            .getOrNull()
            ?.also {
                this.oauth = it
                // KMK -->
                if (accountId.isNotBlank()) {
                    myanimelist.saveOAuth(it, accountId)
                }
                // KMK <--
            }
            ?: throw MALTokenRefreshFailed()
    }
}

class MALTitleNotApproved : IOException("MAL: This title can't be added because it is waiting for approval.")
class MALTokenRefreshFailed : IOException("MAL: Failed to refresh account token")
class MALTokenExpired : IOException("MAL: Login has expired")
