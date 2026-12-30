package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop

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
 *
 * @param day only what is travelled between the stops of that day, or null for all of it. How one got to the first of
 *   them is not there: it comes from a stop of another day, which is not on the map.
 */
fun TripDetails.lines(day: Int? = null): List<TripLine> {
    val located = stops.filter { it.position != null }
    if (located.size < 2) return emptyList()
    val dayOf = days.flatMap { day -> day.stops.map { it.id to day.number } }.toMap()
    val way = route?.segments.orEmpty().flatMap { segment ->
        segment.coordinates.filter { it.size >= 2 }.map { (longitude, latitude) -> GeoPoint(latitude, longitude) }
    }
    fun isShown(start: TripStop, end: TripStop) = day == null || dayOf[start.id] == day && dayOf[end.id] == day
    var from = 0
    return located.zipWithNext().mapIndexedNotNull { index, (start, end) ->
        val endDay = dayOf[end.id] ?: 1
        val target = end.position!!
        val isEstimate = legs.getOrNull(index)?.isEstimate ?: true
        if (way.size < 2) return@mapIndexedNotNull TripLine(listOf(start.position!!, target), endDay, isEstimate = true)
            .takeIf { isShown(start, end) }
        val to = if (index == located.size - 2) way.lastIndex
            else (from..way.lastIndex).minBy { metresBetween(way[it], target) }
        val part = way.subList(from, to + 1).toList()
        from = to
        TripLine(part, endDay, isEstimate).takeIf { part.size > 1 && isShown(start, end) }
    }
}

/**
 * The corners of what a map of the trip has to show: the stops of [day], or all of them, and the whole way between them,
 * which can go around further than any stop. None if the trip is nowhere.
 */
fun TripDetails.areaOnMap(day: Int? = null): List<GeoPoint> {
    val located = stops.filter { it.position != null }
    val ofDay = days.filter { day == null || it.number == day }.flatMap { it.stops }.map { it.id }.toSet()
    val points = located.filter { it.id in ofDay }.ifEmpty { located }.mapNotNull { it.position } +
        lines(day).flatMap { it.points }
    if (points.isEmpty()) return emptyList()
    return listOf(
        GeoPoint(points.minOf { it.latitude }, points.minOf { it.longitude }),
        GeoPoint(points.maxOf { it.latitude }, points.maxOf { it.longitude })
    )
}
