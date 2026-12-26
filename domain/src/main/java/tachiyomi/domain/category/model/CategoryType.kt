package tachiyomi.domain.category.model

// KMK -->
/**
 * Role a subcategory plays: two subcategories can share a name while meaning different things
 * ("Jane Doe" as author vs. as artist). Stored as a raw Int; `null` means unclassified.
 */
enum class CategoryType {
    AUTHOR,
    ARTIST,
    ILLUSTRATOR,
    DESIGNER,
    ;

    companion object {
        fun fromStored(value: Int?): CategoryType? =
            if (value == null) null else entries.getOrElse(value) { null }
    }
}
// KMK <--
