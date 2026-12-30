package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.RouteLeg
import com.desarrollodroide.nextcloudapps.model.tripbook.RouteSegment
import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TripLinesTest {

    private val stops = listOf(
        Stop("a", "t", name = "A", date = "2026-07-10", latitude = 47.0, longitude = 10.0),
        Stop("b", "t", name = "B", date = "2026-07-11", latitude = 47.0, longitude = 11.0),
        Stop("c", "t", name = "C", date = "2026-07-12", latitude = 47.0, longitude = 12.0),
    )

    private fun trip(route: TripRoute? = null, stops: List<Stop> = this.stops) =
        buildTrip(Trip("t", "Alps"), stops, emptyList(), emptyList(), 300, route)

    @Test
    fun `without a route they are straight lines with the colour of the day they lead to`() {
        val lines = trip().lines()
        assertEquals(listOf(2, 3), lines.map { it.day })
        assertEquals(listOf(10.0 to 11.0, 11.0 to 12.0), lines.map { it.points.first().longitude to it.points.last().longitude })
        assertTrue(lines.all { it.isEstimate })
    }

    @Test
    fun `a way that comes in one piece is cut at the stops`() {
        // The road does not go through the very point of the stop.
        val road = listOf(10.0, 10.5, 11.01, 11.5, 12.0).map { listOf(it, 47.1) }
        val legs = listOf(RouteLeg("a", "b", "road", 90, 60), RouteLeg("b", "c", "road", 90, 60))
        val lines = trip(TripRoute(180, listOf(RouteSegment("road", road)), legs)).lines()
        assertEquals(listOf(listOf(10.0, 10.5, 11.01), listOf(11.01, 11.5, 12.0)), lines.map { line -> line.points.map { it.longitude } })
        assertEquals(listOf(2 to false, 3 to false), lines.map { it.day to it.isEstimate })
    }

    @Test
    fun `of one day there is only what is travelled between its stops`() {
        val twoDays = stops + Stop("d", "t", name = "D", date = "2026-07-12", latitude = 47.0, longitude = 13.0)
        val road = listOf(10.0, 11.0, 12.0, 12.5, 13.0).map { listOf(it, 47.0) }
        val legs = listOf("a" to "b", "b" to "c", "c" to "d").map { (from, to) -> RouteLeg(from, to, "road", 90, 60) }
        for (trip in listOf(trip(stops = twoDays), trip(TripRoute(270, listOf(RouteSegment("road", road)), legs), twoDays))) {
            assertEquals(3, trip.lines().size)
            val third = trip.lines(day = 3).single()
            assertEquals(12.0 to 13.0, third.points.first().longitude to third.points.last().longitude)
            assertTrue(trip.lines(day = 2).isEmpty(), "it has a single stop")
        }
    }

    @Test
    fun `two stops in the same point have no line between them`() {
        val same = stops.take(2).map { it.copy(longitude = 10.0) } + stops.last()
        val road = listOf(10.0, 11.0, 12.0).map { listOf(it, 47.0) }
        val legs = listOf(RouteLeg("a", "b", "straight", 0, null), RouteLeg("b", "c", "road", 180, 60))
        val lines = trip(TripRoute(180, listOf(RouteSegment("road", road)), legs), same).lines()
        assertEquals(listOf(3), lines.map { it.day })
        assertEquals(3, lines.single().points.size)
        assertTrue(trip(stops = stops.take(1)).lines().isEmpty())
    }

    @Test
    fun `the map shows the whole way of the day and not only its stops`() {
        val twoDays = stops + Stop("d", "t", name = "D", date = "2026-07-12", latitude = 47.0, longitude = 13.0)
        // From the third stop to the last one the road goes around by the north.
        val road = listOf(10.0 to 47.0, 11.0 to 47.0, 12.0 to 47.0, 12.5 to 48.5, 13.0 to 47.0)
        val legs = listOf("a" to "b", "b" to "c", "c" to "d").map { (from, to) -> RouteLeg(from, to, "road", 90, 60) }
        val route = TripRoute(270, listOf(RouteSegment("road", road.map { (x, y) -> listOf(x, y) })), legs)
        val trip = trip(route, twoDays)

        fun area(day: Int?) = trip.areaOnMap(day).map { it.latitude to it.longitude }
        assertEquals(listOf(47.0 to 10.0, 48.5 to 13.0), area(null))
        assertEquals(listOf(47.0 to 12.0, 48.5 to 13.0), area(3))
        assertEquals(listOf(47.0 to 11.0, 47.0 to 11.0), area(2))
        assertEquals(listOf(47.0 to 10.0, 47.0 to 13.0), area(9), "a day without stops shows the ones there are")
        assertTrue(trip(stops = emptyList()).areaOnMap().isEmpty())
    }
}
