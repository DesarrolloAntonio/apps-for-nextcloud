package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

/**
 * What a tab shows. It is asked for each time the tab is opened, and meanwhile what there was stays.
 *
 * @param loadFailed no [items] does not mean that there are none.
 */
data class TabItems<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = false,
    val loadFailed: Boolean = false
) {
    /** Only while there is nothing to show: refreshing does not take away what is being read. */
    val showsSpinner: Boolean get() = isLoading && items.isEmpty()
}
