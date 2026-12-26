package eu.kanade.domain.manga.service

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

// KMK -->
/**
 * The read state a manga had when its reread started.
 *
 * Recording the baseline at the start lets [eu.kanade.domain.manga.interactor.StopRereading]
 * restore what was actually read instead of guessing from `dateFetch`.
 */
class RereadPreferences(
    private val preferenceStore: PreferenceStore,
) {

    @Synchronized
    fun recordBaseline(mangaId: Long, chapterIds: List<Long>) {
        if (mangaId <= 0L) return
        baselineFor(mangaId).set(chapterIds.takeLast(MAX_BASELINE).joinToString(","))
    }

    @Synchronized
    fun baseline(mangaId: Long): Set<Long>? {
        if (mangaId <= 0L) return null
        val raw = baselineFor(mangaId).get()
        if (raw.isBlank()) return null
        return raw.splitToSequence(',')
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()
    }

    @Synchronized
    fun clearBaseline(mangaId: Long) {
        if (mangaId <= 0L) return
        baselineFor(mangaId).delete()
    }

    private fun baselineFor(mangaId: Long) =
        preferenceStore.getString(Preference.appStateKey("pref_reread_baseline_$mangaId"), "")

    private companion object {
        const val MAX_BASELINE = 5_000
    }
}
// KMK <--
