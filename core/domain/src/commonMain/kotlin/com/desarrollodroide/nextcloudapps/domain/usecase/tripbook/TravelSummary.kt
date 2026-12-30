package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails

enum class TripRanking { DISTANCE, DAYS, PHOTOS }

/** The days that were travelled in each month of [year], January first. */
data class TravelYear(val year: Int, val daysByMonth: List<Int>)

/** What the trips add up to. A day that is in two of them counts once. */
data class TravelSummary(
    val trips: List<TripDetails>,
    val days: Int,
    val distanceM: Int,
    /** Some of the distance is in a straight line, because the way by road is not known. */
    val isEstimate: Boolean,
    val stops: Int,
    val photos: Int,
    /** From 1 to 12: more than one if they are even, and none without dates. */
    val busiestMonths: List<Int>,
    val busiestMonthDays: Int,
)

/** The years that were travelled, the last one first. */
fun List<TripDetails>.travelYears(): List<Int> = flatMap { it.years() }.distinct().sortedDescending()

/** Every year with its months, the last one first. */
fun List<TripDetails>.travelCalendar(): List<TravelYear> {
    val dates = flatMap { it.dates() }.distinct()
    return travelYears().map { year ->
        TravelYear(year, (1..MONTHS).map { month -> dates.count { it.year() == year && it.month() == month } })
    }
}

/**
 * All the trips, or the ones of a [year]. Of a trip that goes from one year to the next only the days of that year count,
 * and all of the rest.
 */
fun List<TripDetails>.travelSummary(year: Int? = null): TravelSummary {
    val trips = filter { year == null || year in it.years() }
    val dates = trips.flatMap { it.dates() }.distinct().filter { year == null || it.year() == year }
    val byMonth = dates.groupingBy { it.month() }.eachCount()
    val most = byMonth.values.maxOrNull() ?: 0
    return TravelSummary(
        trips = trips,
        days = dates.size,
        distanceM = trips.sumOf { it.figures.distanceM ?: 0 },
        isEstimate = trips.any { (it.figures.distanceM ?: 0) > 0 && it.figures.isEstimate },
        stops = trips.sumOf { it.figures.stops },
        photos = trips.sumOf { it.figures.photos },
        busiestMonths = byMonth.filterValues { it == most }.keys.sorted(),
        busiestMonthDays = most
    )
}

/** The one with the most first. */
fun List<TripDetails>.rankedBy(ranking: TripRanking): List<TripDetails> {
    val distance = compareByDescending<TripDetails> { it.figures.distanceM ?: -1 }
    val days = compareByDescending<TripDetails> { it.figures.days }
    val photos = compareByDescending<TripDetails> { it.figures.photos }
    val order = when (ranking) {
        TripRanking.DISTANCE -> distance.then(days).then(photos)
        TripRanking.DAYS -> days.then(distance).then(photos)
        TripRanking.PHOTOS -> photos.then(days).then(distance)
    }
    return sortedWith(order.thenBy { it.trip.name.lowercase() })
}

private fun TripDetails.dates(): List<String> = days.mapNotNull { it.date }
private fun TripDetails.years(): List<Int> = dates().map { it.year() }.distinct()

/** Of a `YYYY-MM-DD`. */
private fun String.year(): Int = take(4).toIntOrNull() ?: 0
private fun String.month(): Int = drop(5).take(2).toIntOrNull() ?: 0

private const val MONTHS = 12
