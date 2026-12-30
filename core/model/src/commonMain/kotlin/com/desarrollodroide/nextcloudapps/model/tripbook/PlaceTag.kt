package com.desarrollodroide.nextcloudapps.model.tripbook

/** A tag, however it is written in each place. */
data class PlaceTag(
    /** What its ways of being written have in common, see [tagKey]. */
    val key: String,
    /** As it is written in most of its places. */
    val name: String,
    val placeCount: Int,
)

/**
 * The same for `Pueblo bonito`, `pueblo-bonito` and `PuebloBonito`: only the letters and the figures, without accents. A
 * tag that has none of them is its own key.
 */
fun String.tagKey(): String = foldForSearch().filter(Char::isLetterOrDigit).ifEmpty { trim().lowercase() }

/** The tags of these places, the most used first. */
fun List<PlaceItem>.tagsByUse(): List<PlaceTag> {
    val placeCounts = flatMap { item -> item.place.tags.map { it.tagKey() }.distinct() }.groupingBy { it }.eachCount()
    return flatMap { it.place.tags }.groupBy { it.tagKey() }
        .map { (key, written) -> PlaceTag(key, written.mostUsed(), placeCounts.getValue(key)) }
        .sortedWith(compareByDescending<PlaceTag> { it.placeCount }.thenBy { it.key })
}

/** Between two that are used as much, the last one by letter: `otoño` goes after `otono`. */
private fun List<String>.mostUsed(): String =
    groupingBy { it }.eachCount().entries.maxWith(compareBy({ it.value }, { it.key })).key

/** The ones to have at hand: the [chosen] ones, by their key, and then the most used until there are [size]. */
fun List<PlaceTag>.atHand(chosen: Set<String>, size: Int = TAGS_AT_HAND): List<PlaceTag> {
    val (first, others) = partition { it.key in chosen }
    return first + others.take((size - first.size).coerceAtLeast(0))
}

/** The ones that have [query] in them, in the same order; without a query, all of them. */
fun List<PlaceTag>.withText(query: String): List<PlaceTag> =
    if (query.isBlank()) this else query.tagKey().let { wanted -> filter { wanted in it.key } }

const val TAGS_AT_HAND = 10
