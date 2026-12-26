package eu.kanade.presentation.category

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.model.CategorySortOrder
import tachiyomi.domain.category.model.CategoryType
import tachiyomi.domain.category.model.sortedForDisplay
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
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
fun List<Category>.sortedByHierarchy(
    sortOrder: CategorySortOrder = CategorySortOrder.MANUAL,
): List<Category> {
    val roots = filter { it.parentId == 0L }.sortedForDisplay(sortOrder)
    val subcategories = filter { it.parentId != 0L }
    return buildList {
        val attached = mutableSetOf<Long>()
        roots.forEach { root ->
            add(root)
            subcategories.filter { it.parentId == root.id }
                .sortedForDisplay(sortOrder)
                .forEach {
                    add(it)
                    attached += it.id
                }
        }
        subcategories.filterNot { it.id in attached }
            .sortedForDisplay(sortOrder)
            .forEach(::add)
    }
}

val Category.hierarchicalVisualName: String
    @Composable
    get() = if (parentId == 0L) visualName else "└ $visualName"

private val categoryTypeLabels = mapOf(
    CategoryType.AUTHOR.ordinal to { MR.strings.author },
    CategoryType.ARTIST.ordinal to { MR.strings.artist },
    CategoryType.ILLUSTRATOR.ordinal to { KMR.strings.subcategory_type_illustrator },
    CategoryType.DESIGNER.ordinal to { KMR.strings.subcategory_type_designer },
)

@Composable
fun categoryTypeLabel(type: Int?): String? =
    type?.let { stored ->
        categoryTypeLabels[stored]?.let { selector -> stringResource(selector()) }
    }

@Composable
fun CategoryTypeBadge(
    type: Int?,
    modifier: Modifier = Modifier,
) {
    val label = categoryTypeLabel(type) ?: return
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 6.dp),
        maxLines = 1,
    )
}
// KMK <--
