package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails

/** The way that leads to a stop, drawn with the colour of its day. */
data class TripLine(
    val points: List<GeoPoint>,
    /** The number of the day of the stop it leads to. */
    val day: Int,
    /** A straight line, because the way by road is not known. */
    val isEstimate: Boolean
)

/**
 * The way of the trip, cut at each stop. The server gives it in parts that are not the ones from stop to stop: it joins
 * the stops that are in the same point, and what goes along the same road.
 */
fun TripDetails.lines(): List<TripLine> {
    val located = stops.filter { it.position != null }
    if (located.size < 2) return emptyList()
    val dayOf = days.flatMap { day -> day.stops.map { it.id to day.number } }.toMap()
    val way = route?.segments.orEmpty().flatMap { segment ->
        segment.coordinates.filter { it.size >= 2 }.map { (longitude, latitude) -> GeoPoint(latitude, longitude) }
    }
    var from = 0
    return located.zipWithNext().mapIndexedNotNull { index, (start, end) ->
        val day = dayOf[end.id] ?: 1
        val target = end.position!!
        val isEstimate = legs.getOrNull(index)?.isEstimate ?: true
        if (way.size < 2) return@mapIndexedNotNull TripLine(listOf(start.position!!, target), day, isEstimate = true)
        val to = if (index == located.size - 2) way.lastIndex
            else (from..way.lastIndex).minBy { metresBetween(way[it], target) }
        val part = way.subList(from, to + 1).toList()
        from = to
        TripLine(part, day, isEstimate).takeIf { part.size > 1 }
    }
}
