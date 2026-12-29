package eu.kanade.domain.ui.model

import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.kmk.KMR

enum class AnimationSpeed(
    val scaleFactor: Float,
    val titleRes: StringResource,
) {
    FAST(0.65f, KMR.strings.pref_animation_speed_fast),
    BALANCED(0.85f, KMR.strings.pref_animation_speed_balanced),
    RELAXING(1.10f, KMR.strings.pref_animation_speed_relaxing),
}
