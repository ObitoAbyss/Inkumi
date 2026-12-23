package eu.kanade.tachiyomi.data.personalization

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class AppIconCatalogTest {

    @Test
    fun `catalog has unique ids components resources and one default`() {
        appIconDefinitions.size shouldBe 6
        appIconDefinitions.map(AppIconDefinition::id).distinct().size shouldBe appIconDefinitions.size
        appIconDefinitions.map(AppIconDefinition::componentSuffix).distinct().size shouldBe appIconDefinitions.size
        appIconDefinitions.map(AppIconDefinition::mipmapName).distinct().size shouldBe appIconDefinitions.size
        appIconDefinitions.count(AppIconDefinition::defaultEnabled) shouldBe 1
        appIconDefinitions.single(AppIconDefinition::defaultEnabled).id shouldBe AppIconManager.DEFAULT_ICON_ID
    }

    @Test
    fun `catalog keeps preview resources distinct`() {
        appIconDefinitions.map(AppIconDefinition::preview).distinct().size shouldBe appIconDefinitions.size
    }

    @Test
    fun `custom preset preference is registered independently from alias selection`() {
        AppIdentitySettingKeys.customIconPreset.key shouldBe "pref_app_custom_icon_preset"
        AppIdentitySettingKeys.customIconPreset.default shouldBe ""
        AppIdentitySettingKeys.all.contains(AppIdentitySettingKeys.customIconPreset) shouldBe true
        (AppIdentitySettingKeys.customIconPreset.key != AppIdentitySettingKeys.selectedIcon.key) shouldBe true
    }
}
