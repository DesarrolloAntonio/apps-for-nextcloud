package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDay
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFigures
import com.desarrollodroide.nextcloudapps.model.tripbook.TripItem
import com.desarrollodroide.nextcloudapps.model.tripbook.TripLeg
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Builds a trip out of its rows, with the same rules as the web (`tripStops.ts`) and the server (`StopPositions.php`,
 * `StopPlaceMatcher.php`): both have to number the stops and count the days in the same way.
 */
fun buildTrip(
    trip: Trip,
    stops: List<Stop>,
    photos: List<TripPhoto>,
    places: List<Place>,
    matchRadiusM: Int,
    route: TripRoute? = null,
    isShared: Boolean = false,
    /** `YYYY-MM-DD`. Where the user has not been yet, nothing is asked. */
    today: String? = null,
): TripDetails {
    val visible = photos.filter { !it.hidden }.sortedWith(IN_ORDER_TAKEN)
    val placesById = places.associateBy { it.id }
    val shown = shownStops(stops, photos, visible, placesById).mapIndexed { index, stop ->
        // Without a day it has the one the trip starts.
        val isToCome = today != null && (stop.day ?: trip.startDate).orEmpty() > today
        stop.copy(
            number = index + 1,
            suggestedPlace = if (isToCome) null else suggestedPlace(stop, places, matchRadiusM)
        )
    }
    val days = buildDays(trip, shown, visible)
    val currentRoute = route?.takeIf { it.isOf(shown) }
    val legs = buildLegs(shown, currentRoute)
    val dates = days.mapNotNull { it.date }
    val located = shown.count { it.position != null }
    return TripDetails(
        trip = trip,
        days = days,
        stops = shown,
        legs = legs,
        figures = TripFigures(
            days = dates.size,
            stops = shown.size,
            photos = visible.size,
            distanceM = if (located < 2) null else currentRoute?.distanceM ?: legs.sumOf { it.distanceM },
            isEstimate = currentRoute == null
        ),
        firstDate = trip.startDate ?: dates.firstOrNull(),
        lastDate = trip.endDate ?: dates.lastOrNull(),
        cover = coverOf(trip, visible),
        hiddenPhotos = photos.filter { it.hidden }.sortedWith(IN_ORDER_TAKEN),
        route = currentRoute,
        isShared = isShared
    )
}

fun TripDetails.toItem() = TripItem(
    trip = trip,
    firstDate = firstDate,
    lastDate = lastDate,
    dayCount = figures.days,
    stopCount = figures.stops,
    photoCount = figures.photos,
    cover = cover,
    points = stops.mapNotNull { it.position },
    isShared = isShared
)

/** The one the user chose while it can be seen, or the first of the trip. */
private fun coverOf(trip: Trip, visible: List<TripPhoto>): TripPhoto? =
    visible.firstOrNull { it.id == trip.coverPhotoId } ?: visible.firstOrNull()

private val IN_ORDER_TAKEN: Comparator<TripPhoto> = compareBy<TripPhoto, String?>(nullsLast()) { it.takenAt }.thenBy { it.id }

private fun shownStops(
    stops: List<Stop>,
    all: List<TripPhoto>,
    visible: List<TripPhoto>,
    places: Map<String, Place>
): List<TripStop> {
    val byStop = visible.filter { it.stopId != null }.groupBy { it.stopId }
    // One that had photos and now has all of them hidden is not a planned stop.
    val hadPhotos = all.mapNotNull { it.stopId }.toSet()
    return stops.filter { it.id in byStop || (it.id !in hadPhotos && it.isPlanned()) }.map { stop ->
        val own = byStop[stop.id].orEmpty()
        val place = if (stop.isConfirmed) places[stop.placeId] else null
        TripStop(
            stop = stop,
            number = 0,
            photos = own,
            position = own.firstOrNull { it.hasPosition }?.let { GeoPoint(it.latitude!!, it.longitude!!) }
                ?: point(stop.latitude, stop.longitude)
                ?: point(place?.latitude, place?.longitude),
            day = own.firstOrNull()?.day ?: stop.date,
            place = place
        )
    }.sortedWith(
        // The day, the order the user gave inside it, the hour of the first photo and, at last, the id.
        compareBy<TripStop, String?>(nullsLast()) { it.day }
            .thenBy(nullsLast()) { it.stop.position }
            .thenBy(nullsLast()) { it.photos.firstOrNull()?.takenAt }
            .thenBy { it.id }
    )
}

private fun Stop.isPlanned() = isConfirmed || name != null || date != null || note != null || latitude != null

private fun point(latitude: Double?, longitude: Double?): GeoPoint? =
    if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null

/** The nearest place that is close enough, while the user has not said yes or no. */
private fun suggestedPlace(stop: TripStop, places: List<Place>, radiusM: Int): Place? {
    if (stop.stop.match != null) return null
    val from = stop.position ?: return null
    return places.mapNotNull { place -> point(place.latitude, place.longitude)?.let { place to metresBetween(from, it) } }
        .filter { it.second <= radiusM }
        .minByOrNull { it.second }?.first
}

private fun buildDays(trip: Trip, stops: List<TripStop>, visible: List<TripPhoto>): List<TripDay> {
    val inStops = stops.map { it.id }.toSet()
    val loose = visible.filter { it.stopId == null || it.stopId !in inStops }.groupBy { it.day }
    val planned = datesBetween(trip.startDate, trip.endDate)
    val dates = (planned + stops.map { it.day } + loose.keys).distinct().sortedWith(nullsLast(naturalOrder()))
    return dates.mapIndexed { index, date ->
        TripDay(
            date = date,
            number = index + 1,
            note = date?.let { trip.dayNotes?.get(it) },
            stops = stops.filter { it.day == date },
            loosePhotos = loose[date].orEmpty()
        )
    }
}

private const val MAX_PLANNED_DAYS = 366

/** Every day of the trip, both ends included. */
internal fun datesBetween(start: String?, end: String?): List<String> {
    val from = (start ?: end)?.toDate() ?: return emptyList()
    val to = (end ?: start)?.toDate()?.takeIf { it >= from } ?: from
    return generateSequence(from) { it.plus(1, DateTimeUnit.DAY) }.takeWhile { it <= to }.take(MAX_PLANNED_DAYS)
        .map { it.toString() }.toList()
}

private fun String.toDate(): LocalDate? = try {
    LocalDate.parse(this)
} catch (_: IllegalArgumentException) {
    null
}

/** A route that was worked out for other stops says nothing about these. */
private fun TripRoute.isOf(stops: List<TripStop>): Boolean {
    val located = stops.filter { it.position != null }.map { it.id }
    return located.size > 1 && legs.map { it.fromStopId to it.toStopId } == located.zipWithNext()
}

private fun buildLegs(stops: List<TripStop>, route: TripRoute?): List<TripLeg> =
    stops.filter { it.position != null }.zipWithNext().mapIndexed { index, (from, to) ->
        val leg = route?.legs?.get(index)
        TripLeg(
            fromStopId = from.id,
            toStopId = to.id,
            distanceM = leg?.distanceM ?: metresBetween(from.position!!, to.position!!).roundToInt(),
            durationS = leg?.durationS,
            onFoot = leg?.kind == "foot",
            isEstimate = leg == null || leg.kind == "straight"
        )
    }

private const val EARTH_RADIUS_M = 6_371_000.0

fun metresBetween(a: GeoPoint, b: GeoPoint): Double {
    fun Double.rad() = this * PI / 180
    val dLat = (b.latitude - a.latitude).rad()
    val dLon = (b.longitude - a.longitude).rad()
    val h = sin(dLat / 2).pow(2) + cos(a.latitude.rad()) * cos(b.latitude.rad()) * sin(dLon / 2).pow(2)
    return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
}
