package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

/*
 * Where things fall on a map in Web Mercator, which is the one both platforms draw. A map that neither turns nor tilts
 * needs nothing else to put a view of the app on top of a place, and it can be tested without a map.
 */

/** What the map shows: [center] in the middle, and tiles of 512 dp doubling with each [zoom]. */
data class MapCamera(val center: GeoPoint, val zoom: Double) {

    /** Where [point] falls, in dp from the middle of the map: right and down are positive. */
    fun offsetOf(point: GeoPoint): MapOffset {
        val size = worldSize(zoom)
        return MapOffset(
            x = (mercatorX(point.longitude) - mercatorX(center.longitude)) * size,
            y = (mercatorY(point.latitude) - mercatorY(center.latitude)) * size
        )
    }

    /** What is at [offset]. */
    fun pointAt(offset: MapOffset): GeoPoint {
        val size = worldSize(zoom)
        return GeoPoint(
            latitude = latitudeOf(mercatorY(center.latitude) + offset.y / size),
            longitude = longitudeOf(mercatorX(center.longitude) + offset.x / size)
        )
    }
}

data class MapOffset(val x: Double, val y: Double)

/** The space in dp that something covers on each side of the map. */
data class MapPadding(val left: Double = 0.0, val top: Double = 0.0, val right: Double = 0.0, val bottom: Double = 0.0) {
    constructor(all: Double) : this(all, all, all, all)
}

private const val TILE_SIZE = 512.0
private const val MAX_LATITUDE = 85.0511
private const val MIN_ZOOM = 1.0

/** The nearest a map opens on its own: around a single place, its streets. */
const val CLOSE_ZOOM = 13.0

private fun worldSize(zoom: Double) = TILE_SIZE * 2.0.pow(zoom)
private fun mercatorX(longitude: Double) = (longitude + 180) / 360
private fun mercatorY(latitude: Double): Double {
    val rad = latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE) * PI / 180
    return (1 - ln(tan(PI / 4 + rad / 2)) / PI) / 2
}

private fun longitudeOf(x: Double) = x * 360 - 180
private fun latitudeOf(y: Double) = (2 * atan(exp(PI * (1 - 2 * y))) - PI / 2) * 180 / PI

/** The camera that shows all of [points] in a map of [width] by [height] dp, or null if there are none. */
fun cameraFor(
    points: List<GeoPoint>,
    width: Double,
    height: Double,
    padding: MapPadding = MapPadding(),
    maxZoom: Double = CLOSE_ZOOM
): MapCamera? {
    if (points.isEmpty()) return null
    val left = points.minOf { mercatorX(it.longitude) }
    val right = points.maxOf { mercatorX(it.longitude) }
    val top = points.minOf { mercatorY(it.latitude) }
    val bottom = points.maxOf { mercatorY(it.latitude) }
    val freeWidth = max(1.0, width - padding.left - padding.right)
    val freeHeight = max(1.0, height - padding.top - padding.bottom)
    fun zoomFor(free: Double, span: Double) = if (span <= 0) maxZoom else log2(free / (span * TILE_SIZE))
    val zoom = min(zoomFor(freeWidth, right - left), zoomFor(freeHeight, bottom - top)).coerceIn(MIN_ZOOM, maxZoom)
    // The middle of the points goes to the middle of what is free, which is not the one of the map.
    val size = worldSize(zoom)
    val x = (left + right) / 2 - (padding.left - padding.right) / 2 / size
    val y = (top + bottom) / 2 - (padding.top - padding.bottom) / 2 / size
    return MapCamera(GeoPoint(latitudeOf(y), longitudeOf(x)), zoom)
}

/** Several things of the map that would be drawn one on top of another. */
data class MapCluster<T>(val items: List<T>, val center: GeoPoint) {
    val single: T? get() = items.singleOrNull()
}

/**
 * Joins what is nearer than [radius] dp at [zoom]. The zoom is taken in halves: the groups do not change with every
 * frame of a pinch.
 */
fun <T> cluster(items: List<T>, zoom: Double, radius: Double, pointOf: (T) -> GeoPoint): List<MapCluster<T>> {
    val size = worldSize(floor(zoom * 2) / 2)
    class Group(val x: Double, val y: Double, val items: MutableList<T>)
    val groups = mutableListOf<Group>()
    items.forEach { item ->
        val point = pointOf(item)
        val x = mercatorX(point.longitude) * size
        val y = mercatorY(point.latitude) * size
        val near = groups.firstOrNull { abs(it.x - x) < radius && abs(it.y - y) < radius }
        if (near != null) near.items += item else groups += Group(x, y, mutableListOf(item))
    }
    return groups.map { group ->
        val points = group.items.map(pointOf)
        MapCluster(group.items, GeoPoint(points.sumOf { it.latitude } / points.size, points.sumOf { it.longitude } / points.size))
    }
}
