package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import eu.kanade.tachiyomi.data.track.MultiAccountTracker
import eu.kanade.tachiyomi.data.track.Tracker
import kotlinx.coroutines.launch

class TrackLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(uri: Uri) {
        val data = when {
            !uri.encodedQuery.isNullOrBlank() -> uri.encodedQuery
            !uri.encodedFragment.isNullOrBlank() -> uri.encodedFragment
            else -> null
        }
            ?.split("&")
            ?.filter { it.isNotBlank() }
            ?.associate {
                val parts = it.split("=", limit = 2).map<String, String>(Uri::decode)
                parts[0] to parts.getOrNull(1)
            }
            .orEmpty()

        lifecycleScope.launch {
            try {
                when (uri.host) {
                    "anilist-auth" -> handleAniList(data["access_token"])
                    "bangumi-auth" -> handleBangumi(data["code"])
                    "myanimelist-auth" -> handleMyAnimeList(data["code"])
                    "shikimori-auth" -> handleShikimori(data["code"])
                    // KMK -->
                    "hikka-auth" -> handleHikka(data["reference"])
                    "mangabaka-auth" -> handleMangaBaka(data["code"], data["state"])
                    "comick-auth" -> handleComick(data["code"], data["state"])
                    // KMK <--
                }
            } finally {
                returnToSettings()
            }
        }
    }

    // KMK --> Do not wipe existing accounts on cancelled OAuth logins for MultiAccountTracker.
    private fun logoutOnCancel(tracker: Tracker) {
        if (tracker is MultiAccountTracker && tracker.getAccountSummaries().isNotEmpty()) {
            return
        }
        tracker.logout()
    }
    // KMK <--

    private suspend fun handleAniList(accessToken: String?) {
        if (accessToken != null) {
            trackerManager.aniList.login(accessToken)
        } else {
            logoutOnCancel(trackerManager.aniList)
        }
    }

    private suspend fun handleBangumi(code: String?) {
        if (code != null) {
            trackerManager.bangumi.login(code)
        } else {
            logoutOnCancel(trackerManager.bangumi)
        }
    }

    private suspend fun handleMyAnimeList(code: String?) {
        if (code != null) {
            trackerManager.myAnimeList.login(code)
        } else {
            logoutOnCancel(trackerManager.myAnimeList)
        }
    }

    private suspend fun handleShikimori(code: String?) {
        if (code != null) {
            trackerManager.shikimori.login(code)
        } else {
            logoutOnCancel(trackerManager.shikimori)
        }
    }

    // KMK -->
    private suspend fun handleHikka(reference: String?) {
        if (reference != null) {
            trackerManager.hikka.login(reference)
        } else {
            logoutOnCancel(trackerManager.hikka)
        }
    }

    private suspend fun handleMangaBaka(code: String?, state: String?) {
        if (code != null && (state == null || trackerManager.mangaBaka.verifyOAuthState(state))) {
            trackerManager.mangaBaka.login(code)
        } else {
            logoutOnCancel(trackerManager.mangaBaka)
        }
    }

    private suspend fun handleComick(code: String?, state: String?) {
        if (code != null && (state == null || trackerManager.comicK.verifyOAuthState(state))) {
            trackerManager.comicK.login(code)
        } else {
            logoutOnCancel(trackerManager.comicK)
        }
    }
    // KMK <--
}
