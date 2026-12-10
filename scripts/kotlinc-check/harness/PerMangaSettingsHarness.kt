import eu.kanade.tachiyomi.data.backup.restore.restorers.isRelocatedMangaPreferenceKey

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

fun main() {
    check("old translation id keys are excluded", isRelocatedMangaPreferenceKey("yakuyomi_translate_manga_123"), true)
    check("old upscale id keys are excluded", isRelocatedMangaPreferenceKey("upscale_manga_123"), true)
    check("unrelated metadata key is retained", isRelocatedMangaPreferenceKey("pref_translate_info_123"), false)
    check("category upscale key is retained", isRelocatedMangaPreferenceKey("upscale_category_123"), false)

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
