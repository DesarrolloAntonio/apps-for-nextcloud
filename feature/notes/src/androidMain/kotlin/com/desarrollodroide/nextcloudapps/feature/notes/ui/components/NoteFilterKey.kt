package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

/**
 * The keys of the filters in a lazy list: the chips and the rows of the sidebar.
 *
 * A category can have any name, also the one of a fixed filter, and two equal keys in the same list close the app. That
 * is why a category always goes with its prefix, which none of the fixed ones has.
 */
internal object NoteFilterKey {
    const val ALL = "all"
    const val FAVORITES = "favorites"
    const val UNCATEGORIZED = "uncategorized"

    fun of(category: String): String = "category_$category"
}
