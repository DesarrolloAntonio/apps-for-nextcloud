package com.desarrollodroide.nextcloudapps.e2e.tripbook

import androidx.test.uiautomator.By
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/** What Tripbook does with the server at hand, and what is left on the device for when it is not. */
class TripbookOnlineE2ETest : TripbookE2EBase() {

    override fun tearDown() {
        runCatching { TripbookFixture.deleteAlbum() }
        runCatching { TripbookFixture.deleteFolder() }
        super.tearDown()
    }

    @Test
    fun aTripIsMadeOutOfTheFolderOfItsPhotos() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(7))
        openTripbook()
        find("tb_tab_trips").click()
        find("tb_new_trip").click()
        find("tb_trip_name").text = "QA_From a folder"
        find("tb_import_folders").click()
        find("tb_folder_${TripbookFixture.FOLDER}").click()
        find("tb_use_folder").click()
        assertNotNull("the trip did not open", waitFresh(By.res("tb_trip"), SERVER_TIMEOUT))
        val trip = TripbookFixture.trip(TripbookFixture.tripId("QA_From a folder"))
        assertEquals("7 photos in 2 stops", 7 to 2, trip.figures.photos to trip.figures.stops)
        assertEquals("2026-07-10" to "2026-07-11", trip.firstDate to trip.lastDate)
    }

    @Test
    fun aTripIsMadeOutOfAnAlbumOfPhotos() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(6))
        assumeTrue("The server does not have the Photos app", TripbookFixture.makeAlbum(6))
        openTripbook()
        find("tb_tab_trips").click()
        find("tb_new_trip").click()
        find("tb_trip_name").text = "QA_From an album"
        find("tb_import_albums").click()
        val album = waitFresh(By.res("tb_album_${TripbookFixture.ALBUM}"), SERVER_TIMEOUT)
        checkNotNull(album) { "The album is not in the list" }.click()
        assertNotNull("the trip did not open", waitFresh(By.res("tb_trip"), SERVER_TIMEOUT))
        val trip = TripbookFixture.trip(TripbookFixture.tripId("QA_From an album"))
        assertEquals("6 photos in 2 stops", 6 to 2, trip.figures.photos to trip.figures.stops)
    }

    @Test
    fun aStopIsPartedInTwoAndJoinedAgain() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(4))
        val trip = TripbookFixture.createTrip("QA_Parted")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        assertEquals("they are of the same place", listOf(4), TripbookFixture.trip(trip).stops.map { it.photos.size })
        openTrip(trip)
        checkNotNull(waitFresh(By.descStartsWith("Photo of"), TIMEOUT)) { "There are no photos" }
        waitFor("the photos are not all on screen yet") { device.findObjects(By.descStartsWith("Photo of")).size > 1 }
        // The second one: the third says how many more there are.
        device.findObjects(By.descStartsWith("Photo of"))[1].click()
        find("tb_photo_menu").click()
        findText("Start a new stop here").click()
        waitFor("the second photo and the ones after it are another stop", SERVER_TIMEOUT) {
            TripbookFixture.trip(trip).stops.map { it.photos.size } == listOf(1, 3)
        }
        val (first, second) = TripbookFixture.trip(trip).stops.map { it.id }
        assertNotNull("the server has the new one", TripbookFixture.onServer(second, "stops"))

        device.pressBack()
        find("tb_stop_menu_2").click()
        findText("Join with the previous stop").click()
        waitFor("it is one again", SERVER_TIMEOUT) {
            TripbookFixture.trip(trip).stops.map { it.photos.size } == listOf(4)
        }
        assertNotNull(TripbookFixture.onServer(first, "stops"))
        assertNull(TripbookFixture.onServer(second, "stops"))
    }

    @Test
    fun theDistanceAndTheTagsAreChangedInTheSettings() {
        val before = TripbookFixture.library().settings.matchRadiusM
        val place = TripbookFixture.createPlace(PlaceDraft(name = "QA_Tagged", tags = listOf("qa-old", "qa-gone")))
        try {
            openTripbook()
            find("tb_settings").click()
            scrollTo("tb_match_radius_save")
            find("tb_match_radius").text = "450"
            find("tb_match_radius_save").click()
            waitFor("the server has the distance", SERVER_TIMEOUT) { TripbookFixture.library().settings.matchRadiusM == 450 }

            scrollTo("tb_manage_tags")
            find("tb_manage_tags").click()
            find("tb_edit_tag_qaold").click()
            find("tb_tag_name").text = "qa-new"
            find("tb_tag_save").click()
            find("tb_edit_tag_qagone").click()
            find("tb_tag_remove").click()
            find("tb_tag_remove_confirm").click()
            waitFor("the server has the tags", SERVER_TIMEOUT) {
                TripbookFixture.onServer(place)?.get("tags").toString() == """["qa-new"]"""
            }
        } finally {
            TripbookFixture.online { setMatchRadius(it, before) }
        }
    }

    private fun scrollTo(tag: String) {
        repeat(6) {
            if (device.findObject(By.res(tag)) != null) return
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 20)
            device.waitForIdle()
        }
    }

    @Test
    fun aStopIsSavedAsAPlaceWithItsPhotoAndUnlinked() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(2))
        val trip = TripbookFixture.createTrip("QA_Save")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        val stop = TripbookFixture.trip(trip).stops.single().id
        openTrip(trip)
        find("tb_stop_menu_1").click()
        find("tb_stop_save_as_place").click()
        find("tb_place_name").text = "QA_FromStop"
        find("tb_place_save").click()
        waitFor("the stop is at the new place", SERVER_TIMEOUT) {
            stopField(stop, "match") == "confirmed" && stopField(stop, "placeId") == TripbookFixture.placeId("QA_FromStop")
        }
        val place = TripbookFixture.placeId("QA_FromStop")
        assertEquals("visited", TripbookFixture.onServer(place)?.get("status")?.jsonPrimitive?.contentOrNull)
        waitFor("it has the photo of the stop", SERVER_TIMEOUT) { TripbookFixture.place(place).photos.size == 1 }

        findText("In your places")
        find("tb_stop_menu_1").click()
        findText("Unlink from the place").click()
        waitFor("the server has forgotten it") { stopField(stop, "match") == null }
        assertNotNull("the place stays", TripbookFixture.onServer(place))
    }

    private fun stopField(stop: String, field: String) =
        TripbookFixture.onServer(stop, "stops")?.get(field)?.jsonPrimitive?.contentOrNull

    @Test
    fun theNextStopComesIntoThisOne() {
        val trip = TripbookFixture.createTrip("QA_Next", "2026-07-10", "2026-07-10")
        val stops = listOf("First", "Second").map {
            TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-10", name = it))
        }
        openTrip(trip)
        find("tb_stop_menu_1").click()
        findText("Join with the next stop").click()
        waitFor("there is one left", SERVER_TIMEOUT) { TripbookFixture.trip(trip).stops.size == 1 }
        val left = TripbookFixture.trip(trip).stops.single().id
        assertNotNull(TripbookFixture.onServer(left, "stops"))
        assertNull(TripbookFixture.onServer((stops - left).single(), "stops"))
    }

    @Test
    fun newPhotosOfTheSameFolderAreBroughtAndTheCoverGoesBackToTheAutomaticOne() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(2))
        val trip = TripbookFixture.createTrip("QA_New")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        openTrip(trip)
        find("tb_trip_menu").click()
        find("tb_trip_new_photos").click()
        findText("There are no new photos")

        TripbookFixture.putPhoto(2, TripbookFixture.SHOTS[2])
        find("tb_trip_menu").click()
        find("tb_trip_new_photos").click()
        waitFor("the new one is here", SERVER_TIMEOUT) { TripbookFixture.trip(trip).figures.photos == 3 }

        find("tb_trip_menu").click()
        find("tb_trip_reread_photos").click()
        findText("The dates and places of the photos are up to date")

        val last = TripbookFixture.trip(trip).stops.flatMap { it.photos }.last().id
        TripbookFixture.edit { setTripCover(it, trip, last) }
        find("tb_trip_menu").click()
        find("tb_trip_automatic_cover").click()
        waitFor("it is chosen on its own again") { TripbookFixture.trip(trip).trip.coverPhotoId == null }
    }

    @Test
    fun aPhotoIsHiddenOnTheServerToo() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(2))
        val trip = TripbookFixture.createTrip("QA_Hidden")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        val photo = TripbookFixture.trip(trip).stops.single().photos.first().id
        openTrip(trip)
        checkNotNull(waitFresh(By.descStartsWith("Photo of"), TIMEOUT)) { "There are no photos" }
        // The one that loads first is the one there is first, and it may not be the first of the row.
        waitFor("the two photos are there") { device.findObjects(By.descStartsWith("Photo of")).size == 2 }
        device.findObjects(By.descStartsWith("Photo of")).minBy { it.visibleBounds.left }.click()
        find("tb_photo_menu").click()
        find("tb_photo_hide").click()
        waitFor("one is hidden here") { TripbookFixture.trip(trip).hiddenPhotos.isNotEmpty() }
        assertEquals("it is another one", listOf(photo), TripbookFixture.trip(trip).hiddenPhotos.map { it.id })
        waitFor("and on the server", SERVER_TIMEOUT) {
            val hidden = TripbookFixture.onServer(photo, "tripPhotos")?.get("hidden")
            hidden?.jsonPrimitive?.contentOrNull in listOf("true", "1")
        }
    }

    @Test
    fun theHomeOfTheUserIsKeptOnTheServer() {
        val before = TripbookFixture.home()
        try {
            TripbookFixture.setHome(null)
            openTripbook()
            find("tb_settings").click()
            find("tb_home_on_map").click()
            find("tb_use_point").click()
            waitFor("the device knows the home", SERVER_TIMEOUT) { TripbookFixture.home() != null }
            find("tb_home_address").text = "Salzburg, Austria"
            find("tb_home_search").click()
            find("tb_location_0").click()
            waitFor("it is the one that was looked for", SERVER_TIMEOUT) {
                TripbookFixture.home()?.label.orEmpty().contains("Salzburg")
            }
            find("tb_remove_home").click()
            assertNotNull("it went away without asking", TripbookFixture.home())
            find("tb_remove_home_confirm").click()
            waitFor("it is taken away", SERVER_TIMEOUT) { TripbookFixture.home() == null }
        } finally {
            TripbookFixture.setHome(before)
        }
    }

    @Test
    fun aLinkOpensTheTripWithoutAnAccountUntilItIsTakenAway() {
        val trip = TripbookFixture.createTrip("QA_Shared", "2026-07-10", "2026-07-11")
        TripbookFixture.sync()
        openTrip(trip)
        find("tb_trip_share").click()
        find("tb_share_create").click()
        val url = find("tb_share_url").text
        assertEquals(200, statusOf(url))
        find("tb_share_renew").click()
        find("tb_share_confirm").click()
        waitFor("there is another address", SERVER_TIMEOUT) { find("tb_share_url").text != url }
        assertEquals("the one before works no more", 404, statusOf(url))
        assertEquals(200, statusOf(find("tb_share_url").text))
        find("tb_share_stop").click()
        find("tb_share_confirm").click()
        find("tb_share_create")
        assertEquals(404, statusOf(url))
    }

    private fun statusOf(url: String): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        return try { connection.responseCode } finally { connection.disconnect() }
    }

    @Test
    fun anAddressIsFoundAndPutInThePlace() {
        openTripbook()
        find("tb_new_place").click()
        find("tb_place_name").text = "QA_Bled"
        find("tb_place_location").text = "Bled, Slovenia"
        find("tb_find_location").click()
        checkNotNull(waitFresh(By.res("tb_location_0"), SERVER_TIMEOUT)) { "No address was found" }.click()
        find("tb_place_save").click()
        find("tb_new_place")
        val id = TripbookFixture.placeId("QA_Bled")
        val place = TripbookFixture.library().places.first { it.id == id }.place
        assertTrue("it is not near Bled: ${place.latitude}", place.latitude!! in 46.2..46.5)
        assertTrue("it is not near Bled: ${place.longitude}", place.longitude!! in 13.9..14.3)
    }

    @Test
    fun aPhotoOfThisDeviceReachesTheServer() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Photo"))
        TripbookFixture.addPhotoHere(id)
        openTripbook()
        find("tb_place_$id")
        waitFor("the server has the image") {
            TripbookFixture.sync()
            TripbookFixture.place(id).photos.single().let { it.fileId != null && it.localPath == null }
        }
    }

    @Test
    fun aTripThatIsKeptIsSeenWithoutAConnection() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(2))
        val trip = TripbookFixture.createTrip("QA_Kept")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        openTrip(trip)
        find("tb_trip_menu").click()
        find("tb_trip_download").click()
        assertNotNull(
            "it did not end", waitFresh(By.res("tb_download_ready"), DOWNLOAD_TIMEOUT)
        )
        val photos = TripbookFixture.trip(trip).stops.flatMap { it.photos }
        assertTrue("there are no photos", photos.isNotEmpty())
        assertTrue("the images are not here", photos.all { java.io.File(it.localPath.orEmpty()).length() > 0 })
        NetworkHelper.goOffline()
        device.pressBack()
        find("tb_trip_$trip").click()
        find("tb_trip_map")
        find("tb_download_ready")
        NetworkHelper.goOnline()
        find("tb_trip_menu").click()
        find("tb_trip_remove_download").click()
        waitFor("the images are taken away") {
            TripbookFixture.trip(trip).stops.flatMap { it.photos }.all { it.localPath == null }
        }
    }

    @Test
    fun theOneWhoSaysNoToAPlaceIsNotAskedAgain() {
        TripbookFixture.putPhotos(TripbookFixture.SHOTS.take(2))
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Castle", latitude = 47.5576, longitude = 10.7498))
        val trip = TripbookFixture.createTrip("QA_No")
        TripbookFixture.sync()
        TripbookFixture.importPhotos(trip)
        val stop = TripbookFixture.trip(trip).stops.single().id
        openTrip(trip)
        findText("Is this stop your place “QA_Castle”?")
        device.findObject(By.text("No")).click()
        assertTrue(isGone(By.text("Is this stop your place “QA_Castle”?")))
        waitFor("the server has the answer") {
            TripbookFixture.onServer(stop, "stops")?.get("match")?.jsonPrimitive?.contentOrNull == "rejected"
        }
    }

    private companion object {
        /** The server reads every photo, or asks another service. */
        const val SERVER_TIMEOUT = 60_000L
        const val DOWNLOAD_TIMEOUT = 120_000L
    }
}
