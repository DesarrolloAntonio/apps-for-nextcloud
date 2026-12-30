package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.RouteLeg
import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripBuilderTest {

    private val trip = Trip(id = "t", name = "Alps")

    private fun build(
        stops: List<Stop> = emptyList(),
        photos: List<TripPhoto> = emptyList(),
        places: List<Place> = emptyList(),
        trip: Trip = this.trip,
        route: TripRoute? = null,
        radius: Int = 300
    ) = buildTrip(trip, stops, photos, places, radius, route)

    private fun photo(id: String, taken: String?, stop: String? = null, lat: Double? = null, lon: Double? = null, hidden: Boolean = false) =
        TripPhoto(id = id, tripId = "t", takenAt = taken, stopId = stop, latitude = lat, longitude = lon, hidden = hidden)

    @Test
    fun `stops go in the order they were visited and are numbered across the days`() {
        val details = build(
            stops = listOf(Stop("b", "t"), Stop("a", "t")),
            photos = listOf(
                photo("1", "2026-07-11T09:00:00", "b"),
                photo("2", "2026-07-10T17:00:00", "a"),
                photo("3", "2026-07-10T09:30:00", "a"),
            )
        )
        assertEquals(listOf("a" to 1, "b" to 2), details.stops.map { it.id to it.number })
        assertEquals(listOf("2026-07-10" to 1, "2026-07-11" to 2), details.days.map { it.date to it.number })
        assertEquals("09:30" to "17:00", details.stops.first().let { it.firstHour to it.lastHour })
        assertEquals("2026-07-10" to "2026-07-11", details.firstDate to details.lastDate)
    }

    @Test
    fun `the order the user gives inside a day wins over the hours`() {
        val details = build(
            stops = listOf(Stop("a", "t", position = 1), Stop("b", "t", position = 0), Stop("c", "t")),
            photos = listOf(
                photo("1", "2026-07-10T09:00:00", "a"), photo("2", "2026-07-10T12:00:00", "b"), photo("3", "2026-07-10T08:00:00", "c")
            )
        )
        assertEquals(listOf("b", "a", "c"), details.stops.map { it.id }, "the ones without an order go last")
    }

    @Test
    fun `a planned trip shows every day even the empty ones`() {
        val planned = trip.copy(startDate = "2027-02-27", endDate = "2027-03-02", dayNotes = mapOf("2027-02-28" to "rest"))
        val details = build(trip = planned, stops = listOf(Stop("a", "t", name = "Verona", date = "2027-03-01")))
        assertEquals(listOf("2027-02-27", "2027-02-28", "2027-03-01", "2027-03-02"), details.days.map { it.date })
        assertEquals("rest", details.days[1].note)
        assertEquals("a", details.days[2].stops.single().id)
        assertEquals(4, details.figures.days)
        assertTrue(details.toItem().isPlanned)
    }

    @Test
    fun `what has no date goes at the end and is not counted as a day`() {
        val details = build(
            stops = listOf(Stop("x", "t", name = "Somewhere"), Stop("a", "t", date = "2026-07-10")),
            photos = listOf(photo("1", null))
        )
        assertEquals(listOf("2026-07-10", null), details.days.map { it.date })
        assertEquals(1, details.figures.days)
        assertEquals("1", details.days.last().loosePhotos.single().id)
    }

    @Test
    fun `hidden photos are out of the trip and a stop left without photos too`() {
        val details = build(
            stops = listOf(Stop("a", "t", name = "Named"), Stop("b", "t")),
            photos = listOf(photo("1", "2026-07-10T09:00:00", "a", hidden = true), photo("2", "2026-07-10T10:00:00", "b"))
        )
        assertEquals(listOf("b"), details.stops.map { it.id })
        assertEquals(1, details.figures.photos)
        assertEquals("1", details.hiddenPhotos.single().id)
        assertEquals("2", details.cover?.id)
    }

    @Test
    fun `a photo whose stop is not known yet is loose and not lost`() {
        val details = build(photos = listOf(photo("1", "2026-07-10T09:00:00", stop = "unknown")))
        assertEquals("1", details.days.single().loosePhotos.single().id)
    }

    @Test
    fun `a stop is where its photos are and otherwise where it was put or where its place is`() {
        val place = Place(id = "p", name = "Bled", latitude = 46.36, longitude = 14.09)
        val details = build(
            stops = listOf(
                Stop("a", "t", latitude = 1.0, longitude = 1.0),
                Stop("b", "t", latitude = 2.0, longitude = 2.0, date = "2026-07-11"),
                Stop("c", "t", placeId = "p", match = "confirmed", date = "2026-07-12"),
                Stop("d", "t", placeId = "p", match = "rejected", name = "Other", date = "2026-07-13"),
            ),
            photos = listOf(photo("0", "2026-07-10T08:00:00", "a"), photo("1", "2026-07-10T09:00:00", "a", 47.5, 13.6)),
            places = listOf(place)
        )
        assertEquals(listOf(47.5, 2.0, 46.36, null), details.stops.map { it.position?.latitude })
        assertEquals(listOf(null, null, "p", null), details.stops.map { it.place?.id })
    }

    @Test
    fun `the nearest place in the radius is suggested until the user answers`() {
        val near = Place(id = "near", latitude = 47.5625, longitude = 13.6493)
        val nearer = Place(id = "nearer", latitude = 47.5623, longitude = 13.6493)
        val far = Place(id = "far", latitude = 47.60, longitude = 13.6493)
        val stop = Stop("a", "t", latitude = 47.5622, longitude = 13.6493)
        fun suggested(stop: Stop) = build(listOf(stop), places = listOf(far, near, nearer)).stops.single().suggestedPlace?.id
        assertEquals("nearer", suggested(stop))
        assertNull(suggested(stop.copy(placeId = "nearer", match = "rejected")))
        assertNull(build(listOf(stop), places = listOf(far)).stops.single().suggestedPlace)
    }

    @Test
    fun `nobody is asked whether they were somewhere before the day comes`() {
        val place = Place(id = "p", latitude = 47.5622, longitude = 13.6493)
        val stop = Stop("a", "t", latitude = 47.5622, longitude = 13.6493)
        fun suggested(date: String?, start: String? = null) =
            buildTrip(trip.copy(startDate = start), listOf(stop.copy(date = date)), emptyList(), listOf(place), 300, today = "2026-07-10")
                .stops.single().suggestedPlace?.id
        assertNull(suggested("2026-07-11"))
        assertEquals("p", suggested("2026-07-10"))
        assertEquals("p", suggested("2026-07-09"))
        assertNull(suggested(date = null, start = "2026-07-11"), "it has no day but the trip has not started")
        assertEquals("p", suggested(date = null))
    }

    private val two = listOf(
        Stop("a", "t", latitude = 47.5576, longitude = 10.7498, date = "2026-07-10"),
        Stop("b", "t", latitude = 47.7995, longitude = 13.0434, date = "2026-07-11")
    )

    @Test
    fun `without a route the distance is a straight line and says so`() {
        val details = build(two)
        val leg = details.legs.single()
        assertTrue(leg.isEstimate && leg.durationS == null)
        assertTrue(leg.distanceM in 173_000..175_000, "${leg.distanceM}")
        assertEquals(leg.distanceM, details.figures.distanceM)
        assertTrue(details.figures.isEstimate)
        assertNull(build(two.take(1)).figures.distanceM)
    }

    @Test
    fun `a route is used only while it is of these stops`() {
        val route = TripRoute(232_000, legs = listOf(RouteLeg("a", "b", "road", 232_000, 9_600)))
        val details = build(two, route = route)
        assertEquals(232_000, details.figures.distanceM)
        assertFalse(details.figures.isEstimate || details.legs.single().isEstimate)
        assertEquals(9_600, details.legs.single().durationS)

        val more = two + Stop("c", "t", latitude = 47.56, longitude = 13.64, date = "2026-07-12")
        assertNull(build(more, route = route).route, "a stop was added since")
        assertNotNull(build(more).figures.distanceM)
    }

    @Test
    fun `the cover is the chosen photo while it can be seen`() {
        val photos = listOf(photo("1", "2026-07-10T09:00:00"), photo("2", "2026-07-10T10:00:00"))
        assertEquals("2", build(photos = photos, trip = trip.copy(coverPhotoId = "2")).cover?.id)
        assertEquals("1", build(photos = listOf(photos[0], photos[1].copy(hidden = true)), trip = trip.copy(coverPhotoId = "2")).cover?.id)
    }

    @Test
    fun `dates that make no sense do not break the trip`() {
        assertEquals(emptyList(), datesBetween("not a date", "2026-07-10"))
        assertEquals(listOf("2026-07-10"), datesBetween("2026-07-10", "2026-07-01"))
        assertEquals(listOf("2026-07-10"), datesBetween(null, "2026-07-10"))
        assertEquals(366, datesBetween("2000-01-01", "2050-01-01").size)
    }

    @Test
    fun `the visits to a place are the confirmed stops and the last one goes first`() {
        val stops = listOf(
            Stop("a", "t", placeId = "p", match = "confirmed", date = "2026-07-10"),
            Stop("b", "t", placeId = "p", match = "confirmed"),
            Stop("c", "t", placeId = "p", match = "confirmed", date = "2026-07-12"),
            Stop("d", "t", placeId = "p", match = "rejected", date = "2026-07-13")
        )
        assertEquals(listOf("c", "a", "b"), listOf(build(stops)).visitsTo("p").map { it.stopId })
    }
}
