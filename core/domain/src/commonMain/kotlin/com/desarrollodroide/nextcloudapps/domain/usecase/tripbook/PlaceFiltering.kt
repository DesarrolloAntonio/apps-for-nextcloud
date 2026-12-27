package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort

/** The places that pass [filter], in its order. */
fun List<PlaceItem>.matching(filter: PlaceFilter): List<PlaceItem> {
    val query = filter.query.trim().foldForSearch()
    val tags = filter.tags.map { it.lowercase() }.toSet()
    return filter { item ->
        val place = item.place
        (filter.status == null || place.status == filter.status) &&
            (filter.categories.isEmpty() || item.category.key in filter.categories) &&
            (filter.collectionId == null || filter.collectionId in item.collectionIds) &&
            (tags.isEmpty() || place.tags.any { it.lowercase() in tags }) &&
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

/** Lower case and without accents, as a person looks for a name: `avila` finds `Ávila`. */
internal fun String.foldForSearch(): String = buildString(length) {
    for (char in this@foldForSearch.lowercase()) append(FOLDED[char] ?: char)
}

private val FOLDED: Map<Char, String> = buildMap {
    fun put(plain: String, accented: String) = accented.forEach { put(it, plain) }
    put("a", "àáâãäåāăą")
    put("c", "çćĉċč")
    put("d", "ďđ")
    put("e", "èéêëēĕėęě")
    put("g", "ĝğġģ")
    put("h", "ĥħ")
    put("i", "ìíîïĩīĭįı")
    put("j", "ĵ")
    put("k", "ķ")
    put("l", "ĺļľŀł")
    put("n", "ñńņňŉ")
    put("o", "òóôõöøōŏő")
    put("r", "ŕŗř")
    put("s", "śŝşšș")
    put("t", "ţťŧț")
    put("u", "ùúûüũūŭůűų")
    put("w", "ŵ")
    put("y", "ýÿŷ")
    put("z", "źżž")
    put("ae", "æ")
    put("oe", "œ")
    put("ss", "ß")
}
