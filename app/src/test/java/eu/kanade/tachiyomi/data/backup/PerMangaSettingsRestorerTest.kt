package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.restore.restorers.isRelocatedMangaPreferenceKey
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class PerMangaSettingsRestorerTest {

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
