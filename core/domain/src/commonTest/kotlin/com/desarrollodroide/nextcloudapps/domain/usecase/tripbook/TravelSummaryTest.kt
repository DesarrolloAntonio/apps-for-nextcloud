package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TravelSummaryTest {

    private fun trip(name: String, start: String?, end: String?, vararg longitudes: Double): TripDetails {
        val stops = longitudes.mapIndexed { index, longitude ->
            Stop("$name$index", name, name = "S", date = start, latitude = 47.0, longitude = longitude, position = index)
        }
        return buildTrip(Trip(name, name, startDate = start, endDate = end), stops, emptyList(), emptyList(), 300)
    }

    private val alps = trip("Alps", "2026-07-30", "2026-08-02", 10.0, 11.0)
    private val lake = trip("Lake", "2026-08-01", "2026-08-03", 10.0, 10.5)
    private val newYear = trip("New Year", "2026-12-31", "2027-01-02")
    private val someday = trip("Someday", null, null)
    private val all = listOf(alps, lake, newYear, someday)

    @Test
    fun `a day that is in two trips counts once`() {
        val summary = all.travelSummary()
        // From the 30th of July to the 3rd of August and the three of the New Year.
        assertEquals(5 + 3, summary.days)
        assertEquals(4 to 4, summary.trips.size to summary.stops)
        assertEquals(alps.figures.distanceM!! + lake.figures.distanceM!!, summary.distanceM)
        assertTrue(summary.isEstimate, "nobody has asked for the way by road")
        assertEquals(listOf(8) to 3, summary.busiestMonths to summary.busiestMonthDays)
    }

    @Test
    fun `of a year only its days count`() {
        assertEquals(listOf(2027, 2026), all.travelYears())
        val next = all.travelSummary(2027)
        assertEquals(listOf("New Year") to 2, next.trips.map { it.trip.name } to next.days)
        assertEquals(6, all.travelSummary(2026).days)
        assertEquals(3, all.travelSummary(2026).trips.size, "the one without dates is of no year")
    }

    @Test
    fun `the calendar has the months of each year`() {
        val calendar = all.travelCalendar()
        assertEquals(listOf(2027, 2026), calendar.map { it.year })
        assertEquals(List(12) { if (it == 0) 2 else 0 }, calendar.first().daysByMonth)
        assertEquals(listOf(2, 3, 1), listOf(6, 7, 11).map { calendar.last().daysByMonth[it] })
    }

    @Test
    fun `the trips go by what is asked for`() {
        fun names(ranking: TripRanking) = all.rankedBy(ranking).map { it.trip.name }
        assertEquals(listOf("Alps", "Lake", "New Year", "Someday"), names(TripRanking.DISTANCE))
        assertEquals(listOf("Alps", "Lake", "New Year", "Someday"), names(TripRanking.DAYS))
        assertEquals("Alps", names(TripRanking.PHOTOS).first())
    }

    @Test
    fun `without trips there is nothing to add up`() {
        val nothing = emptyList<TripDetails>().travelSummary()
        assertEquals(0 to emptyList(), nothing.days to nothing.busiestMonths)
        assertEquals(emptyList(), emptyList<TripDetails>().travelCalendar())
    }
}
