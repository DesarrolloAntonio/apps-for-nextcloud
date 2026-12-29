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
    }.sortedWith(comparator(filter.sort))
}

private fun PlaceItem.driveSeconds(): Int? = travel?.takeIf { it.isKnown }?.durationS

/** What has no value goes last, whatever the order, and the name decides the ties. */
private fun comparator(sort: PlaceSort): Comparator<PlaceItem> {
    val byName = compareBy<PlaceItem> { it.place.name.foldForSearch() }.thenBy { it.id }
    return when (sort) {
        PlaceSort.NAME -> byName
        PlaceSort.UPDATED -> compareByDescending<PlaceItem> { it.place.updatedAt }.then(byName)
        PlaceSort.RATING -> compareByDescending<PlaceItem> { it.place.rating ?: 0 }.then(byName)
        PlaceSort.DRIVE_TIME -> compareBy<PlaceItem> { it.driveSeconds() ?: Int.MAX_VALUE }.then(byName)
    }
}

private const val SECONDS = 60
