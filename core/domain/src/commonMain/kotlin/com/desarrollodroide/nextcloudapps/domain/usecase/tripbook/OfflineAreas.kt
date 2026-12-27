package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

/** A piece of the map, between two zooms. */
data class MapArea(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
    val minZoom: Double,
    val maxZoom: Double,
)

/**
 * The maps a trip needs without a connection: all of it from afar, as near as it can be without being too much, and the
 * surroundings of each stop with their streets.
 */
fun TripDetails.offlineAreas(): List<MapArea> {
    val points = stops.mapNotNull { it.position }
    if (points.isEmpty()) return emptyList()
    val way = points + lines().flatMap { it.points }
    val south = (way.minOf { it.latitude } - MARGIN).coerceAtLeast(-MAX_LATITUDE)
    val north = (way.maxOf { it.latitude } + MARGIN).coerceAtMost(MAX_LATITUDE)
    val west = (way.minOf { it.longitude } - MARGIN).coerceAtLeast(-180.0)
    val east = (way.maxOf { it.longitude } + MARGIN).coerceAtMost(180.0)
    val far = (MAX_FAR_ZOOM downTo 0).first { zoom -> tilesIn(south, west, north, east, zoom) <= MAX_FAR_TILES }
    val whole = MapArea(south, west, north, east, 0.0, far.toDouble())
    // Two stops in the same town need its streets once.
    val near = cluster(points, STREETS_ZOOM, NEAR_DP) { it }.map { around(it.center) }
    return listOf(whole) + near
}

private fun around(point: GeoPoint): MapArea {
    val latitude = NEAR_KM / KM_PER_DEGREE
    val longitude = latitude / cos(point.latitude * PI / 180).coerceAtLeast(0.1)
    return MapArea(
        point.latitude - latitude, point.longitude - longitude, point.latitude + latitude, point.longitude + longitude,
        MIN_NEAR_ZOOM, STREETS_ZOOM
    )
}

internal fun tilesIn(south: Double, west: Double, north: Double, east: Double, zoom: Int): Long {
    val count = 2.0.pow(zoom)
    fun column(longitude: Double) = floor((longitude + 180) / 360 * count).toLong()
    fun row(latitude: Double): Long {
        val rad = latitude * PI / 180
        return floor((1 - ln(tan(rad) + 1 / cos(rad)) / PI) / 2 * count).toLong()
    }
    return (column(east) - column(west) + 1) * (row(south) - row(north) + 1)
}

private const val MARGIN = 0.15
private const val MAX_LATITUDE = 85.0
private const val MAX_FAR_ZOOM = 10
private const val MAX_FAR_TILES = 150L

/** The tiles have nothing new from here on: nearer, the same ones are drawn bigger. */
private const val STREETS_ZOOM = 14.0
private const val MIN_NEAR_ZOOM = 10.0
private const val NEAR_KM = 4.0
private const val NEAR_DP = 400.0
private const val KM_PER_DEGREE = 111.32
