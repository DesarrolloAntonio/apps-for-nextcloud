package com.desarrollodroide.nextcloudapps.data.tasks

/**
 * The places of some tasks after moving the one at [moved] there: these ones are as they were, in the new order.
 *
 * It takes a place that is free next to its neighbours, so that as few as possible change: each one that does has to go
 * to the server.
 */
internal fun List<Long>.withMoved(moved: Int): List<Long> {
    if (moved !in indices) return this
    val places = toMutableList()
    val before = getOrNull(moved - 1)
    val after = getOrNull(moved + 1)
    places[moved] = when {
        after != null && (before == null || after - 1 > before) -> after - 1
        before != null -> before + 1
        else -> places[moved]
    }.coerceAtLeast(0)
    for (at in 1..places.lastIndex) {
        if (places[at] <= places[at - 1]) places[at] = places[at - 1] + 1
    }
    return places
}
