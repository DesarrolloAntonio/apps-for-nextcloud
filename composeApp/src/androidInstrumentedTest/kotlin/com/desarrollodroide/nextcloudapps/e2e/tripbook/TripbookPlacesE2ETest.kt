package com.desarrollodroide.nextcloudapps.e2e.tripbook

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The places of Tripbook against a real server. */
class TripbookPlacesE2ETest : TripbookE2EBase() {

    private fun field(id: String, name: String): String? =
        TripbookFixture.onServer(id)?.get(name)?.jsonPrimitive?.contentOrNull

    /** Not a test: leaves the library of the screenshots in the account, when it is asked for. */
    @Test
    fun whatIsInTheMenuOfACardReachesTheServerWithoutOpeningThePlace() {
        val lakes = TripbookFixture.createCollection("QA_Lakes")
        val place = TripbookFixture.createPlace(PlaceDraft(name = "QA_Bled", latitude = 46.3636, longitude = 14.0938))
        openTripbook()
        find("tb_place_menu_$place").click()
        find("tb_card_visited").click()
        waitFor("the server has it as visited") {
            TripbookFixture.onServer(place)?.get("status")?.jsonPrimitive?.contentOrNull == "visited"
        }

        find("tb_place_menu_$place").click()
        find("tb_card_collections").click()
        findText("QA_Lakes").click()
        waitFor("it is in the collection") { TripbookFixture.place(place).collectionIds == listOf(lakes) }
        findText("QA_Lakes").click()
        waitFor("and out of it") { TripbookFixture.place(place).collectionIds.isEmpty() }
        device.pressBack()

        find("tb_place_menu_$place").click()
        find("tb_card_map").click()
        find("tb_map_all")
        findText("QA_Bled").click()
        // And from the place that was opened there.
        find("tb_place_menu").click()
        find("tb_place_show_on_map").click()
        find("tb_map_all")
        findText("QA_Bled")
    }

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
    fun aCollectionFarDownOpensAndTheListIsStillThereWhenComingBack() {
        val ids = (10..39).map { TripbookFixture.createCollection("QA_Col_$it") }
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Inside", collectionIds = listOf(ids.last())))
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Outside"))
        val last = By.res("tb_collection_${ids.last()}")
        openTripbook()
        find("tb_tab_collections").click()
        find("tb_collection_${ids.first()}")
        // To the very end: one that is under the bar of the tabs cannot be tapped. Nor does a drag start on that bar.
        repeat(8) { find("tb_collections").apply { setGestureMarginPercentage(0.2f) }.scroll(Direction.DOWN, 0.6f) }
        find("tb_collection_${ids.last()}").click()
        findText("QA_Inside")
        assertNull("a place of no collection is in it", device.findObject(By.text("QA_Outside")))
        device.pressBack()
        assertNotNull("the list went back to its start", waitFresh(last, 5_000))
        assertNull(device.findObject(By.res("tb_collection_${ids.first()}")))
        device.findObject(By.clazz("android.widget.EditText")).text = "qa_cól_10"
        find("tb_collection_${ids.first()}")
        assertTrue("the others are still there", isGone(last))
    }

    @Test
    fun theLongDescriptionOfACollectionIsReadWholeWithATap() {
        val id = TripbookFixture.createCollection("QA_Asturias")
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Inside", collectionIds = listOf(id)))
        val description = "A collection of places in the north. ".repeat(8) + "The end"
        TripbookFixture.changeElsewhere("collection", id, mapOf("description" to description))
        openTripbook()
        find("tb_tab_collections").click()
        find("tb_collection_$id").click()
        val places = findText("QA_Inside").visibleBounds.top
        assertTrue("the places start too far down", places < device.displayHeight * 2 / 3)
        find("tb_collection_description").click()
        waitFor("the rest is read") { findText("QA_Inside").visibleBounds.top > places }
    }

    @Test
    fun aTagWrittenInTwoWaysIsOneAndTheOnesLessUsedAreUnderSeeAll() {
        val rare = (10..24).map { "qa rare $it" }
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Hyphen", tags = listOf("qa-pretty-town") + rare))
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Space", tags = listOf("QA pretty town", "qa rare 24")))
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Other"))
        openTripbook()
        findText("QA_Other")
        find("tb_filters").click()
        find("tb_filter_tag_qaprettytown").click()
        assertNull("one that is hardly used is in the filters", device.findObject(By.res("tb_filter_tag_qarare23")))
        find("tb_all_tags").click()
        find("tb_tag_search").text = "RARE-23"
        find("tb_tag_qarare23").click()
        find("tb_tags_done").click()
        // Chosen, so it is at hand now.
        find("tb_filter_tag_qarare23").click()
        device.pressBack()
        findText("QA_Hyphen")
        findText("QA_Space")
        assertTrue("one without the tag is there", isGone(By.text("QA_Other")))
    }

    @Test
    fun theOrderIsTurnedRoundAndTheCollectionsAreSeenWithPhotosTheNextTimeToo() {
        val lakes = TripbookFixture.createCollection("QA_Lakes")
        val first = TripbookFixture.createPlace(PlaceDraft(name = "QA_A", collectionIds = listOf(lakes)))
        val last = TripbookFixture.createPlace(PlaceDraft(name = "QA_Z"))
        TripbookFixture.addPhoto(first, 0, "")
        fun isBefore(id: String, other: String): Boolean {
            val (one, two) = listOf(id, other).map { find("tb_place_$it").visibleBounds }
            return one.top < two.top || one.top == two.top && one.left < two.left
        }
        openTripbook()
        find("tb_sort").click()
        find("tb_sort_name").click()
        waitFor("by name") { isBefore(first, last) }
        find("tb_sort").click()
        find("tb_sort_descending").click()
        waitFor("the other way round") { isBefore(last, first) }
        find("tb_tab_collections").click()
        val row = find("tb_collection_$lakes").visibleBounds.width()
        find("tb_collections_view").click()
        waitFor("a card is not as wide as the screen") { find("tb_collection_$lakes").visibleBounds.width() < row * 2 / 3 }
        openTripbook()
        waitFor("the order is still that one") { isBefore(last, first) }
        find("tb_tab_collections").click()
        assertTrue(find("tb_collection_$lakes").visibleBounds.width() < row * 2 / 3)
        // As it was, for the other tests.
        find("tb_collections_view").click()
        find("tb_tab_places").click()
        find("tb_sort").click()
        find("tb_sort_drive_time").click()
    }

    @Test
    fun aCollectionOpensWithoutTheFiltersOfThePlacesAndTheyAreThereAfterIt() {
        val lakes = TripbookFixture.createCollection("QA_Lakes")
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Inside", collectionIds = listOf(lakes)))
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Tagged", tags = listOf("qa alone")))
        openTripbook()
        findText("QA_Inside")
        find("tb_filters").click()
        find("tb_filter_tag_qaalone").click()
        device.pressBack()
        assertTrue("the filter does nothing", isGone(By.text("QA_Inside")))
        find("tb_tab_collections").click()
        find("tb_collection_$lakes").click()
        findText("QA_Inside")
        find("tb_tab_places").click()
        findText("QA_Tagged")
        assertTrue("the filter is lost", isGone(By.text("QA_Inside")))
    }

    @Test
    fun theCoverOfTheNextAdventuresOpensItsPlaceAndTheListIsLeftAsItWas() {
        TripbookFixture.createPlace(PlaceDraft(name = "QA_Visited", status = PlaceStatus.VISITED))
        repeat(2) { TripbookFixture.addPhoto(TripbookFixture.createPlace(PlaceDraft(name = "QA_Next $it")), 0, "") }
        openTripbook()
        find("tb_next_adventures").click()
        find("tb_place_detail")
        device.pressBack()
        find("tb_next_adventures")
        assertNotNull("the list has been filtered", waitFresh(By.text("QA_Visited"), TIMEOUT))
    }

    @Test
    fun whatIsNewOnTheServerIsThereWhenComingBackToTheApp() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Before"))
        openPlace(id)
        // Until the first sync is over, or it would be the one that brings it.
        waitFor(12_000)
        TripbookFixture.changeElsewhere("place", id, mapOf("name" to "QA_Meanwhile"))
        assertNull("it arrived without coming back", waitFresh(By.text("QA_Meanwhile"), 4_000))
        device.pressHome()
        waitFor(3_000)
        comeBackToTheApp()
        findText("QA_Meanwhile")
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
