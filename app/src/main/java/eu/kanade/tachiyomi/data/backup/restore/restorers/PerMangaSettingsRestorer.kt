package eu.kanade.tachiyomi.data.backup.restore.restorers

fun isRelocatedMangaPreferenceKey(key: String): Boolean =
    key.startsWith("yakuyomi_translate_manga_") || key.startsWith("upscale_manga_")
