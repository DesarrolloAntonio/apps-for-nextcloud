package com.desarrollodroide.nextcloudapps.e2e.tripbook

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tripbook without a connection. What is on screen comes from the database of the device, and what is written there
 * goes up by itself when the connection is back: each test looks at the three of them.
 */
class TripbookOfflineE2ETest : TripbookE2EBase() {

    override fun tearDown() {
        NetworkHelper.goOnline()
        super.tearDown()
    }

    private fun field(id: String, name: String, type: String = "places"): String? =
        TripbookFixture.onServer(id, type)?.get(name)?.jsonPrimitive?.contentOrNull

    /** The upload starts by itself: nobody touches the app nor asks for a sync. */
    private fun waitForServer(what: String, condition: () -> Boolean) =
        waitFor(what, UPLOAD_TIMEOUT) { runCatching(condition).getOrDefault(false) }

    @Test
    fun aTripWithAStopAtANewPlaceIsMadeWithoutAConnection() {
        TripbookFixture.sync()
        NetworkHelper.goOffline()
        openTripbook()
        find("tb_new_place").click()
        find("tb_place_name").text = "QA_Offline place"
        find("tb_place_save").click()
        findText("QA_Offline place")
        val place = TripbookFixture.placeId("QA_Offline place")

        find("tb_tab_trips").click()
        find("tb_new_trip").click()
        find("tb_trip_name").text = "QA_Offline trip"
        find("tb_trip_save").click()
        find("tb_trip")
        findText("Add stop").click()
        find("tb_stop_place").click()
        find("tb_choose_$place").click()
        find("tb_stop_save").click()
        find("tb_stop_1")
        val trip = TripbookFixture.tripId("QA_Offline trip")
        val stop = TripbookFixture.trip(trip).stops.single()
        assertEquals("the database has the stop at the place", place, stop.place?.id)
        assertTrue("nothing waits to go up", TripbookFixture.pending() > 0)

        NetworkHelper.goOnline()
        waitForServer("the stop is on the server, in its trip and at its place") {
            field(stop.id, "tripId", "stops") == trip && field(stop.id, "placeId", "stops") == place
        }
        assertEquals("QA_Offline trip", field(trip, "name", "trips"))
        assertEquals("being there visits it", "visited", field(place, "status"))
        waitFor("nothing waits any more") { TripbookFixture.pending() == 0 }
    }

    @Test
    fun aChangeOfHereAndAnotherOfTheWebAreBothKept() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Both", tags = listOf("lake")))
        openPlace(id)
        TripbookFixture.changeElsewhere("place", id, mapOf("link" to "https://example.com/web"))
        NetworkHelper.goOffline()
        find("tb_star_4").click()
        waitFor("the database has the rating") { TripbookFixture.place(id).place.rating == 4 }
        assertNull("the app cannot know of it yet", TripbookFixture.place(id).place.link)

        NetworkHelper.goOnline()
        waitForServer("the server has both") {
            field(id, "rating") == "4" && field(id, "link") == "https://example.com/web"
        }
        waitForServer("and the device too") {
            TripbookFixture.sync()
            TripbookFixture.place(id).place.let { it.rating == 4 && it.link == "https://example.com/web" }
        }
        assertNull("nothing to ask about", device.findObject(By.res("tb_attention")))
    }

    @Test
    fun aTripDeletedWithoutAConnectionGoesWithItsStops() {
        val trip = TripbookFixture.createTrip("QA_Deleted offline", "2026-07-10", "2026-07-10")
        val stop = TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-10", name = "First"))
        TripbookFixture.sync()
        openTrip(trip)
        NetworkHelper.goOffline()
        find("tb_trip_menu").click()
        find("tb_trip_delete").click()
        find("tb_trip_delete_confirm").click()
        find("tb_new_trip")
        assertTrue("it is still in the list", isGone(By.res("tb_trip_$trip")))
        assertEquals("it is still in the database", 0, TripbookFixture.ofTheTests().second.size)
        NetworkHelper.goOnline()
        waitForServer("the server deletes the trip and its stop") {
            TripbookFixture.onServer(trip, "trips") == null && TripbookFixture.onServer(stop, "stops") == null
        }
    }

    @Test
    fun whatIsMadeAndDeletedWithoutAConnectionNeverGoesUp() {
        TripbookFixture.sync()
        NetworkHelper.goOffline()
        openTripbook()
        find("tb_new_place").click()
        find("tb_place_name").text = "QA_Never"
        find("tb_place_save").click()
        findText("QA_Never")
        val id = TripbookFixture.placeId("QA_Never")
        assertTrue(TripbookFixture.pending() > 0)
        find("tb_place_$id").click()
        find("tb_place_menu").click()
        find("tb_place_delete").click()
        find("tb_place_delete_confirm").click()
        find("tb_new_place")
        assertEquals("there is nothing left to tell the server", 0, TripbookFixture.pending())
        NetworkHelper.goOnline()
        TripbookFixture.sync()
        assertNull(TripbookFixture.onServer(id))
    }

    @Test
    fun aPhotoAddedWithoutAConnectionIsSeenAndGoesUpLater() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Offline photo"))
        openPlace(id)
        NetworkHelper.goOffline()
        TripbookFixture.addPhotoHere(id)
        assertNotNull("it is not on screen", waitFresh(By.desc("Photo of QA_Offline photo"), TIMEOUT))
        assertNotNull("it is not on the device", TripbookFixture.place(id).photos.single().localPath)
        NetworkHelper.goOnline()
        waitForServer("the server has the image") {
            TripbookFixture.sync()
            TripbookFixture.place(id).photos.single().let { it.fileId != null && it.localPath == null }
        }
    }

    @Test
    fun aTripThatWasSeenOpensWithoutAConnection() {
        val trip = TripbookFixture.createTrip("QA_Seen", "2026-07-10", "2026-07-11")
        TripbookFixture.createStop(
            StopDraft(tripId = trip, date = "2026-07-10", name = "Salzburg", latitude = 47.7981, longitude = 13.0465)
        )
        TripbookFixture.createStop(
            StopDraft(tripId = trip, date = "2026-07-11", name = "Hallstatt", latitude = 47.5622, longitude = 13.6493)
        )
        TripbookFixture.sync()
        openTrip(trip)
        assertNotNull("the server did not work out the way", waitFresh(By.text("by road"), UPLOAD_TIMEOUT))
        val km = TripbookFixture.trip(trip).figures
        NetworkHelper.goOffline()
        // Another screen of the app from the start, with nothing of the one before.
        openTrip(trip)
        findText("Salzburg")
        assertNotNull("the way by road is not kept", waitFresh(By.text("by road"), TIMEOUT))
        assertEquals(km, TripbookFixture.trip(trip).figures)
        assertNull("it is not an error to be without a connection", device.findObject(By.res("tb_gone")))
    }

    @Test
    fun theTextOfTheServerComesBackWhenItIsChosen() {
        val id = aClash()
        findText("Keep server").click()
        // It deletes what was written here, so it asks first.
        assertEquals("Written here", TripbookFixture.place(id).place.description)
        findText("Delete mine").click()
        // The question is on a sheet, which covers the screen: what it leaves in the database is what tells the end.
        waitFor("the text of the server is here") {
            TripbookFixture.place(id).place.description == "Written on the web"
        }
        assertTrue("the question is still there", isGone(By.res("tb_attention")))
        TripbookFixture.sync()
        assertEquals("Written on the web", field(id, "description"))
        assertEquals(0, TripbookFixture.pending())
    }

    @Test
    fun bothTextsAreKeptWhenBothAreChosen() {
        val id = aClash()
        findText("Keep both").click()
        assertTrue("the question is still there", isGone(By.res("tb_attention")))
        waitForServer("the server has both") {
            field(id, "description").orEmpty().let { "Written on the web" in it && "Written here" in it }
        }
        assertEquals(field(id, "description"), TripbookFixture.place(id).place.description)
    }

    /** The large one has never been downloaded. The one of the list has, and it is better than nothing. */
    @Test
    fun aPhotoSeenInTheListOpensWithoutAConnection() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Photos"))
        TripbookFixture.addPhoto(id, 0, "")
        TripbookFixture.addPhoto(id, 1, "")
        TripbookFixture.sync()
        openTripbook()
        find("tb_place_$id")
        waitFor(IMAGE_TIME)
        NetworkHelper.goOffline()
        find("tb_place_$id").click()
        find("tb_place_detail")
        checkNotNull(waitFresh(By.desc("Photo of QA_Photos"), TIMEOUT)) { "There is no photo" }.click()
        find("photo_viewer")
        waitFor(IMAGE_TIME)
        assertNull("the first one is not seen", waitFresh(By.res("tb_photo_missing"), 1_000))
        // Nobody has seen the second one yet: it says so.
        find("photo_viewer").swipe(Direction.LEFT, 0.9f, 2_000)
        find("tb_photo_missing")
    }

    /** The notes of a place changed on both sides, with the question open. */
    private fun aClash(): String {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Clash", description = "Before"))
        openTripbook()
        find("tb_place_$id")
        TripbookFixture.changeElsewhere("place", id, mapOf("description" to "Written on the web"))
        TripbookFixture.editHere(id, "Written here")
        TripbookFixture.sync()
        find("tb_attention")
        findText("See them").click()
        findText("Written on the web")
        return id
    }

    /** The database of the device is a copy that can be lost: the server has all of it. */
    @Test
    fun theLibraryIsMadeAgainFromTheServer() {
        val collection = TripbookFixture.createCollection("QA_Lakes")
        val draft = PlaceDraft(
            name = "QA_Whole", description = "Notes\n- [ ] one", latitude = 46.3636, longitude = 14.0938,
            locationText = "Bled", category = "tour", rating = 4, link = "https://example.com",
            tags = listOf("lake", "village"), collectionIds = listOf(collection)
        )
        val id = TripbookFixture.createPlace(draft)
        val trip = TripbookFixture.createTrip("QA_Whole trip", "2026-07-10", "2026-07-11")
        TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-10", placeId = id))
        TripbookFixture.sync()
        TripbookFixture.sync()
        val before = TripbookFixture.ofTheTests()
        TripbookFixture.forgetEverythingHere()
        assertEquals("the database is not empty", 0, TripbookFixture.library().places.size)
        TripbookFixture.sync()
        assertEquals(before, TripbookFixture.ofTheTests())
        // Being in a trip visits it. The rest is as it was written.
        assertEquals(draft.copy(id = id, status = PlaceStatus.VISITED), TripbookFixture.place(id).toDraft())
        openTripbook()
        findText("QA_Whole")
    }

    private companion object {
        /** The system takes a moment to say that there is a connection, and the server another one. */
        const val UPLOAD_TIMEOUT = 90_000L

        /** For an image to arrive, or for the app to know that it will not. */
        const val IMAGE_TIME = 8_000L
    }
}
