package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.restore.restorers.isRelocatedMangaPreferenceKey
import eu.kanade.tachiyomi.data.backup.restore.restorers.restorePerMangaSettings
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class PerMangaSettingsRestorerTest {

    @Test
    fun `feature flags are restored against the newly assigned manga id`() {
        val writes = mutableListOf<Triple<String, Long, Boolean>>()

        restorePerMangaSettings(
            mangaId = 42,
            upscaleEnabled = false,
            setUpscaleEnabled = { id, enabled -> writes += Triple("upscale", id, enabled) },
        )

        writes shouldBe listOf(
            Triple("upscale", 42L, false),
        )
    }

    @Test
    fun `missing fields from an old backup leave current toggles untouched`() {
        val writes = mutableListOf<Triple<String, Long, Boolean>>()

        restorePerMangaSettings(
            mangaId = 7,
            upscaleEnabled = null,
            setUpscaleEnabled = { id, enabled -> writes += Triple("upscale", id, enabled) },
        )

        writes shouldBe emptyList()
    }

    @Test
    fun `explicit false is restored rather than treated as absent`() {
        val writes = mutableListOf<Pair<Long, Boolean>>()

        restorePerMangaSettings(
            mangaId = 9,
            upscaleEnabled = false,
            setUpscaleEnabled = { id, enabled -> writes += id to enabled },
        )

        writes shouldBe listOf(9L to false)
    }

    @Test
    fun `relocated id-keyed preferences are excluded from generic restore`() {
        isRelocatedMangaPreferenceKey("yakuyomi_translate_manga_123") shouldBe true
        isRelocatedMangaPreferenceKey("upscale_manga_123") shouldBe true
    }

    @Test
    fun `unrelated and category preferences are not excluded`() {
        isRelocatedMangaPreferenceKey("pref_translate_info_123") shouldBe false
        isRelocatedMangaPreferenceKey("upscale_category_123") shouldBe false
    }
}
