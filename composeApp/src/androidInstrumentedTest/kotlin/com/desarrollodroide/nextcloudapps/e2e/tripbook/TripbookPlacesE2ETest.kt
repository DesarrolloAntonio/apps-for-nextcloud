package com.desarrollodroide.nextcloudapps.e2e.tripbook

import androidx.test.uiautomator.By
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The places of Tripbook against a real server. */
class TripbookPlacesE2ETest : TripbookE2EBase() {

    private fun field(id: String, name: String): String? =
        TripbookFixture.onServer(id)?.get(name)?.jsonPrimitive?.contentOrNull

    /** Not a test: leaves the library of the screenshots in the account, when it is asked for. */
    @Test
    fun seedTheDemoLibrary() {
        assumeTrue(argument("tripbook_seed") != null)
        TripbookFixture.createLibrary()
        TripbookFixture.createTrips()
    }

    @Test
    fun aPlaceMadeHereReachesTheServer() {
        openTripbook()
        find("tb_new_place").click()
        find("tb_place_name").text = "QA_Hallstatt"
        find("tb_category_place").click()
        find("tb_place_save").click()
        assertNotNull("it is not in the list", waitFresh(By.text("QA_Hallstatt"), TIMEOUT))
        val id = TripbookFixture.placeId("QA_Hallstatt")
        waitFor("the place is on the server") { TripbookFixture.onServer(id) != null }
        assertEquals("place", field(id, "category"))
    }

    @Test
    fun aNameIsAskedForBeforeSaving() {
        openTripbook()
        find("tb_new_place").click()
        find("tb_place_save").click()
        assertEquals("Give the place a name", find("tb_place_error").text)
    }

    @Test
    fun visitedAndRatingReachTheServer() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Salzburg"))
        openPlace(id)
        find("tb_place_visited").click()
        find("tb_star_4").click()
        waitFor("the server has both changes") { field(id, "status") == "visited" && field(id, "rating") == "4" }
    }

    @Test
    fun whatIsWrittenWithoutAConnectionGoesUpWhenItComesBack() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Bled"))
        openTripbook()
        find("tb_place_$id")
        NetworkHelper.goOffline()
        find("tb_place_$id").click()
        find("tb_place_visited").click()
        device.pressBack()
        assertNotNull("it is not marked here", waitFresh(By.text("Visited 1"), TIMEOUT))
        NetworkHelper.goOnline()
        waitFor("the server has the change") { runCatching { field(id, "status") == "visited" }.getOrDefault(false) }
    }

    @Test
    fun aTaskOfTheNotesIsReadWithItsStyleAndTicked() {
        val notes = "- [ ] Book **the tower** and [read](https://example.com)"
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Task", description = notes))
        openPlace(id)
        // The marks of the text are not shown.
        findText("Book the tower and read")
        // The other one that can be ticked, above, is whether the place has been visited.
        device.findObjects(By.checkable(true)).last().click()
        waitFor("only the box changes on the server") {
            TripbookFixture.onServer(id)?.get("description")?.jsonPrimitive?.contentOrNull == notes.replace("[ ]", "[x]")
        }
    }

    @Test
    fun aPlaceIsDeletedOnTheServerToo() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Prague"))
        openPlace(id)
        find("tb_place_menu").click()
        find("tb_place_delete").click()
        find("tb_place_delete_confirm").click()
        find("tb_new_place")
        assertNull(device.findObject(By.text("QA_Prague")))
        waitFor("the server deletes it") { TripbookFixture.onServer(id) == null }
    }

    @Test
    fun theSameTextChangedInTwoPlacesAsksWhichOneStays() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Rhine", description = "Before"))
        openTripbook()
        find("tb_place_$id")
        TripbookFixture.changeElsewhere("place", id, mapOf("description" to "Written on the web"))
        TripbookFixture.editHere(id, "Written here")
        TripbookFixture.sync()
        find("tb_attention")
        device.findObject(By.text("See them")).click()
        assertNotNull(waitFresh(By.textContains("Written on the web"), TIMEOUT))
        assertNotNull(device.findObject(By.textContains("Written here")))
        assertEquals("nothing is decided for the user", "Written on the web", field(id, "description"))
    }

    @Test
    fun theStatusChipsFilterTheList() {
        TripbookFixture.createPlace(PlaceDraft(name = "QA_One", status = PlaceStatus.VISITED))
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Two"))
        openTripbook()
        find("tb_chip_visited").click()
        assertNotNull(waitFresh(By.text("QA_One"), TIMEOUT))
        isGone(By.text("QA_Two"))
        assertNull(device.findObject(By.text("QA_Two")))
    }
}
