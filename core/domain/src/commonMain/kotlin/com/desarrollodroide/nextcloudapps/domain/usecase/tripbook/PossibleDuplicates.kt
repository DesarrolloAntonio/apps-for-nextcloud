package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.foldForSearch

/**
 * The places that may be the one that is being written, with the same rule as the web: a name that is the same or that
 * is inside the other, and less than a kilometre away. Until there is a position, the name is enough.
 */
fun List<PlaceItem>.possibleDuplicatesOf(draft: PlaceDraft): List<PlaceItem> {
    val name = draft.name.compact()
    if (name.isEmpty()) return emptyList()
    val position = point(draft.latitude, draft.longitude)
    return filter { item ->
        item.place.name.compact().isLike(name) && (position == null || item.isNear(position))
    }
}

private fun PlaceItem.isNear(position: GeoPoint): Boolean =
    point(place.latitude, place.longitude)?.let { metresBetween(it, position) <= NEAR_M } ?: false

private fun point(latitude: Double?, longitude: Double?): GeoPoint? =
    if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null

/** `Saint-Malo` and `Saintmalo` are the same. */
private fun String.compact(): String = foldForSearch().filter(Char::isLetterOrDigit)

private fun String.isLike(other: String): Boolean {
    val (shorter, longer) = if (length <= other.length) this to other else other to this
    // A very short one is inside too many: `spa`, `bar`.
    return shorter == longer || (shorter.length >= MIN_INSIDE && shorter in longer)
}

private const val NEAR_M = 1_000.0
private const val MIN_INSIDE = 3
