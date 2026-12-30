package com.desarrollodroide.nextcloudapps.e2e.tripbook

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The trips of Tripbook against a real server. */
class TripbookTripsE2ETest : TripbookE2EBase() {

    private fun stopField(stopId: String, name: String): String? =
        TripbookFixture.onServer(stopId, "stops")?.get(name)?.jsonPrimitive?.contentOrNull

    @Test
    fun aTripMadeHereOpensAndReachesTheServer() {
        openTripbook()
        find("tb_tab_trips").click()
        find("tb_new_trip").click()
        find("tb_trip_name").text = "QA_Weekend in Prague"
        find("tb_trip_save").click()
        find("tb_trip")
        findText("QA_Weekend in Prague")
        findText("An empty trip")
        val id = TripbookFixture.tripId("QA_Weekend in Prague")
        waitFor("the trip is on the server") { TripbookFixture.onServer(id, "trips") != null }
    }

    @Test
    fun aStopAtOneOfMyPlacesVisitsIt() {
        val place = TripbookFixture.createPlace(
            PlaceDraft(name = "QA_Hallstatt", latitude = 47.5622, longitude = 13.6493)
        )
        val trip = TripbookFixture.createTrip("QA_Alps", "2026-07-10", "2026-07-11")
        openTrip(trip)
        find("tb_add_stop_1").click()
        find("tb_stop_place").click()
        find("tb_choose_$place").click()
        find("tb_stop_save").click()
        find("tb_stop_1")
        findText("In your places")
        waitFor("the place is visited on the server") {
            TripbookFixture.onServer(place)?.get("status")?.jsonPrimitive?.contentOrNull == "visited"
        }
    }

    @Test
    fun theTripsAreSeenOnAMapAndAddedUp() {
        val trip = TripbookFixture.createTrip("QA_Sum", "2026-07-10", "2026-07-12")
        for ((day, latitude) in listOf("2026-07-10" to 46.36, "2026-07-12" to 46.24)) {
            TripbookFixture.createStop(
                StopDraft(tripId = trip, date = day, name = "Stop", latitude = latitude, longitude = 14.09)
            )
        }
        openTripbook()
        find("tb_tab_trips").click()
        find("tb_trips_view_map").click()
        checkNotNull(waitFresh(By.descContains("QA_Sum"), TIMEOUT)) { "The trip is not on the map" }.click()
        find("tb_trips_map_card")
        find("tb_trips_view_summary").click()
        find("tb_summary_totals")
        findText("days of travel")
        find("tb_ranked_$trip").click()
        find("tb_trip")
    }

    /** The one furthest to the north has photos, which are drawn above its place. */
    @Test
    fun whatTheMapsShowIsBelowTheirBars() {
        val trip = TripbookFixture.createTrip("QA_North to south", "2026-07-11", "2026-07-12")
        TripbookFixture.sync()
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.takeLast(2))
        TripbookFixture.importPhotos(trip)
        for (day in listOf("2026-07-11", "2026-07-12")) {
            TripbookFixture.createStop(
                StopDraft(tripId = trip, date = day, name = "South", latitude = 45.0, longitude = 13.05)
            )
        }
        val north = TripbookFixture.trip(trip).stops.single { it.photos.isNotEmpty() }.number

        fun assertBelow(bar: String, pin: BySelector) {
            waitFor(MAP_MOVES)
            val bottom = find(bar).visibleBounds.bottom
            val top = checkNotNull(waitFresh(pin, TIMEOUT)) { "There is no $pin on the map" }.visibleBounds.top
            assertTrue("$pin begins at $top, and the bar ends at $bottom", top >= bottom)
        }
        openTrip(trip)
        find("tb_trip_map").click()
        assertBelow("tb_day_all", By.descStartsWith("Stop $north,"))
        device.pressBack()
        device.pressBack()
        find("tb_trips_view_map").click()
        assertBelow("tb_trips_all", By.descContains("QA_North to south"))
    }

    @Test
    fun aFingerAtTheEdgeOfTheButtonsDoesNotOpenTheMapBehind() {
        openTrip(TripbookFixture.createTrip("QA_Edge", "2026-07-10", "2026-07-10"))
        val menu = find("tb_trip_menu").visibleBounds
        device.click(menu.centerX(), menu.bottom - 4)
        find("tb_trip_edit")
        device.pressBack()
        assertTrue(isGone(By.res("tb_trip_edit")))
        // Not on the button: it stays in the trip, without the map.
        device.click(menu.right + 8, menu.centerY())
        find("tb_trip_menu").click()
        find("tb_trip_edit")
    }

    @Test
    fun aPlaceNearAStopIsSuggestedAndNotDecided() {
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Bled", latitude = 46.3636, longitude = 14.0938))
        val trip = TripbookFixture.createTrip("QA_Alps", "2026-07-10", "2026-07-10")
        val stop = TripbookFixture.createStop(
            StopDraft(tripId = trip, date = "2026-07-10", name = "By the lake", latitude = 46.3640, longitude = 14.0940)
        )
        openTrip(trip)
        findText("Is this stop your place “QA_Bled”?")
        findText("Yes, it is").click()
        findText("QA_Bled")
        assertTrue(isGone(By.text("Yes, it is")))
        waitFor("the server has the answer") { stopField(stop, "match") == "confirmed" }
    }

    @Test
    fun theOrderOfTheStopsIsTheOneOfTheUser() {
        val trip = TripbookFixture.createTrip("QA_Alps", "2026-07-10", "2026-07-10")
        TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-10", name = "First"))
        TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-10", name = "Second"))
        openTrip(trip)
        find("tb_stop_menu_2").click()
        findText("Move earlier").click()
        waitFor("the second is the first one") {
            TripbookFixture.trip(trip).stops.map { it.stop.name } == listOf("Second", "First")
        }
    }

    @Test
    fun aTripIsWrittenWithoutAConnection() {
        val trip = TripbookFixture.createTrip("QA_Alps", "2026-07-10", "2026-07-11")
        TripbookFixture.sync()
        openTrip(trip)
        NetworkHelper.goOffline()
        find("tb_day_note_1").click()
        find("tb_note").text = "It rained all day"
        find("tb_note_save").click()
        findText("It rained all day")
        assertNull("it is somewhere else", device.findObject(By.res("tb_note")))
        NetworkHelper.goOnline()
        waitFor("the server has the note") {
            val row = runCatching { TripbookFixture.onServer(trip, "trips") }.getOrNull()
            "It rained all day" in row.toString()
        }
    }

    @Test
    fun aTripIsDeletedOnTheServerToo() {
        val trip = TripbookFixture.createTrip("QA_Alps")
        TripbookFixture.sync()
        openTrip(trip)
        find("tb_trip_menu").click()
        find("tb_trip_delete").click()
        find("tb_trip_delete_confirm").click()
        findText("No trips yet")
        waitFor("the server deletes it") { TripbookFixture.onServer(trip, "trips") == null }
        assertEquals(0, TripbookFixture.tripCount())
    }

    private companion object {
        /** What it takes a map to have what it shows in its place. */
        const val MAP_MOVES = 3_000L
    }
}
