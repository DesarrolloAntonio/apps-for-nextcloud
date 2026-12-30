package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OfflineAreasTest {

    private fun trip(vararg positions: Pair<Double, Double>) = buildTrip(
        Trip("t", "Trip"),
        positions.mapIndexed { index, (lat, lon) -> Stop("s$index", "t", name = "s$index", latitude = lat, longitude = lon) },
        emptyList(), emptyList(), 300
    )

    private fun MapArea.tiles() = (minZoom.toInt()..maxZoom.toInt()).sumOf { tilesIn(south, west, north, east, it) }

    @Test
    fun `a trip has all of it from afar and the streets of each stop`() {
        val areas = trip(47.5576 to 10.7498, 47.7981 to 13.0465, 46.3636 to 14.0938).offlineAreas()
        assertEquals(4, areas.size)
        assertTrue(areas.first().let { it.south < 46.36 && it.north > 47.79 && it.maxZoom >= 7 })
        assertEquals(listOf(14.0), areas.drop(1).map { it.maxZoom }.distinct())
        assertTrue(areas.sumOf { it.tiles() } < 1_500, "it is not too much: ${areas.map { it.tiles() }}")
    }

    @Test
    fun `a trip around the world does not download the world`() {
        val areas = trip(40.4 to -3.7, 35.6 to 139.7, -33.9 to 151.2, 40.7 to -74.0).offlineAreas()
        assertTrue(areas.sumOf { it.tiles() } < 1_500, "${areas.map { it.tiles() }}")
    }

    @Test
    fun `the stops of the same town share its streets`() {
        assertEquals(2, trip(47.8000 to 13.0450, 47.8010 to 13.0460).offlineAreas().size)
        assertTrue(trip().offlineAreas().isEmpty())
    }
}
