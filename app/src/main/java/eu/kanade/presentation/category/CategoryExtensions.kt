package eu.kanade.presentation.category

import android.content.Context
import androidx.compose.runtime.Composable
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

val Category.visualName: String
    @Composable
    get() = when {
        isSystemCategory -> stringResource(MR.strings.label_default)
        else -> name
    }

fun Category.visualName(context: Context): String =
    when {
        isSystemCategory -> context.stringResource(MR.strings.label_default)
        else -> name
    }

// KMK -->
/**
 * Orders categories hierarchically: every root category followed immediately by its
 * subcategories. Orphans whose parent is missing are appended at the end.
 */
fun List<Category>.sortedByHierarchy(): List<Category> {
    val ids = mapTo(mutableSetOf()) { it.id }
    val roots = filter { it.parentId == 0L || it.parentId !in ids }
    val subsByParent = filter { it.parentId != 0L && it.parentId in ids }.groupBy { it.parentId }
    val visited = mutableSetOf<Long>()
    return buildList {
        fun visit(cat: Category) {
            if (!visited.add(cat.id)) return
            add(cat)
            subsByParent[cat.id].orEmpty().forEach(::visit)
        }
        roots.forEach(::visit)
        forEach(::visit)
    }
}

/**
 * Label for flat category pickers, prefixing subcategories with an indent marker.
 */
val Category.hierarchicalVisualName: String
    @Composable
    get() = if (parentId == 0L) visualName else "└ $visualName"
// KMK <--
