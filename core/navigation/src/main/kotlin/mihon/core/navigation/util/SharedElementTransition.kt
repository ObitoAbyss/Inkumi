package mihon.core.navigation.util

import androidx.navigation3.runtime.NavMetadataKey
import androidx.navigation3.runtime.metadata

/**
 * Metadata marker for routes that animate with a shared-element cover transition.
 *
 * When present on a destination entry, [eu.kanade.tachiyomi.ui.main.MainActivity] swaps the
 * default horizontal `materialSharedAxisX` slide for a clean fade so the screen motion does not
 * fight the flying cover element.
 */
object SharedElementHeroKey : NavMetadataKey<Boolean>

fun sharedElementHeroTransition() = metadata {
    put(SharedElementHeroKey, true)
}
