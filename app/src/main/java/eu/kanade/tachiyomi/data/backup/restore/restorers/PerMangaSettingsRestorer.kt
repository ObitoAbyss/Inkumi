package eu.kanade.tachiyomi.data.backup.restore.restorers

fun isRelocatedMangaPreferenceKey(key: String): Boolean =
    key.startsWith("yakuyomi_translate_manga_") || key.startsWith("upscale_manga_")

fun restorePerMangaSettings(
    mangaId: Long,
    upscaleEnabled: Boolean?,
    setUpscaleEnabled: (Long, Boolean) -> Unit,
) {
    upscaleEnabled?.let { setUpscaleEnabled(mangaId, it) }
}
