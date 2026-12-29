package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlin.test.Test
import kotlin.test.assertEquals

class StopToPlaceTest {

    @Test
    fun `a place made from a stop is where it was and already visited`() {
        val stop = TripStop(Stop("s", "t", name = "Cudillero"), 1, position = GeoPoint(43.56291234567, -6.14539876543))
        assertEquals(
            PlaceDraft(
                name = "Cudillero", latitude = 43.562912, longitude = -6.145399, status = PlaceStatus.VISITED, fromStopId = "s"
            ),
            stop.toPlaceDraft()
        )
    }

    @Test
    fun `a stop without a name or a position leaves them to be written`() {
        assertEquals(PlaceDraft(status = PlaceStatus.VISITED, fromStopId = "s"), TripStop(Stop("s", "t"), 1).toPlaceDraft())
    }
}
