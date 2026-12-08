package eu.kanade.tachiyomi.data.track.anilist

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.anilist.dto.ALOAuth
import eu.kanade.tachiyomi.data.track.anilist.dto.isExpired
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class AnilistInterceptor(
    val anilist: Anilist,
    private val accountId: String = "",
    private var token: String? = null,
) : Interceptor {

    /**
     * OAuth object used for authenticated requests.
     *
     * Anilist returns the date without milliseconds. We fix that and make the token expire 1 minute
     * before its original expiration date.
     */
    private var oauth: ALOAuth? = null
        set(value) {
            field = value?.copy(expires = value.expires * 1000 - 60 * 1000)
        }

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        if (oauth == null) {
            oauth = anilist.loadOAuth(accountId)
        }
        val activeToken = token?.takeIf { it.isNotEmpty() } ?: oauth?.accessToken
        if (activeToken.isNullOrEmpty()) {
            throw Exception("Not authenticated with Anilist")
        }
        // Refresh access token if null or expired.
        val currentOauth = oauth
        if (currentOauth == null) {
            throw IOException("No authentication token")
        }
        if (currentOauth.isExpired()) {
            if (accountId.isNotBlank()) {
                anilist.logoutAccount(accountId)
            } else {
                anilist.logout()
            }
            throw IOException("Token expired")
        }

        // Add the authorization header to the original request.
        val authRequest = originalRequest.newBuilder()
            .addHeader("Authorization", "Bearer ${currentOauth.accessToken}")
            .header("User-Agent", "Inkumi v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})")
            .build()

        return chain.proceed(authRequest)
    }

    /**
     * Called when the user authenticates with Anilist for the first time. Sets the refresh token
     * and the oauth object.
     */
    fun setAuth(oauth: ALOAuth?, persist: Boolean = true) {
        token = oauth?.accessToken
        this.oauth = oauth
        if (persist) {
            anilist.saveOAuth(oauth, accountId)
        }
    }
}
