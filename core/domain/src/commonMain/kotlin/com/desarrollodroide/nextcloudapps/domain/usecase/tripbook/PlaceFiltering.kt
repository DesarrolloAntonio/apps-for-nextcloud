package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.foldForSearch
import com.desarrollodroide.nextcloudapps.model.tripbook.tagKey

/** The places that pass [filter], in its order. */
fun List<PlaceItem>.matching(filter: PlaceFilter): List<PlaceItem> {
    val query = filter.query.trim().foldForSearch()
    return filter { item ->
        val place = item.place
        (filter.status == null || place.status == filter.status) &&
            (filter.categories.isEmpty() || item.category.key in filter.categories) &&
            (filter.collectionId == null || filter.collectionId in item.collectionIds) &&
            (filter.tags.isEmpty() || place.tags.any { it.tagKey() in filter.tags }) &&
            // One without a rating, or without a known drive time, never passes them.
            (filter.minRating?.let { min -> (place.rating ?: 0) >= min } ?: true) &&
            (filter.maxDriveMinutes?.let { max -> item.driveSeconds()?.let { it <= max * SECONDS } ?: false } ?: true) &&
            (query.isEmpty() || listOfNotNull(place.name, place.locationText, place.description)
                .any { query in it.foldForSearch() })
    }.sortedWith(comparator(filter))
}

private fun PlaceItem.driveSeconds(): Int? = travel?.takeIf { it.isKnown }?.durationS

/** What has no value goes last, whatever the order, and the name decides the ties. */
private fun comparator(filter: PlaceFilter): Comparator<PlaceItem> {
    val byName = compareBy<PlaceItem> { it.place.name.foldForSearch() }.thenBy { it.id }
    fun <T : Comparable<T>> by(value: (PlaceItem) -> T?): Comparator<PlaceItem> {
        val order: Comparator<T> = if (filter.isAscending) naturalOrder() else reverseOrder()
        return compareBy<PlaceItem, T?>(nullsLast(order), value).then(byName)
    }
    return when (filter.sort) {
        PlaceSort.NAME -> by { it.place.name.foldForSearch() }
        PlaceSort.UPDATED -> by { place -> place.place.updatedAt.takeIf { it.isNotEmpty() } }
        PlaceSort.RATING -> by { it.place.rating }
        PlaceSort.DRIVE_TIME -> by { it.driveSeconds() }
    }
}

private const val SECONDS = 60
