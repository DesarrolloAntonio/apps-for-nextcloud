package com.desarrollodroide.nextcloudapps.e2e.tripbook

import androidx.test.uiautomator.By
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

/** What the user is writing: it is not lost without asking, and it does not undo what changes meanwhile. */
class TripbookUnsavedE2ETest : TripbookE2EBase() {

    override fun tearDown() {
        device.setOrientationNatural()
        device.unfreezeRotation()
        super.tearDown()
    }

    private fun aStop(): Pair<String, String> {
        val trip = TripbookFixture.createTrip("QA_Alps", "2026-07-10", "2026-07-10")
        return trip to TripbookFixture.createStop(StopDraft(tripId = trip, date = "2026-07-10", name = "First"))
    }

    private fun openStopForm(trip: String) {
        openTrip(trip)
        find("tb_stop_menu_1").click()
        findText("Edit").click()
        find("tb_stop_note")
    }

    private fun written(tag: String): String = find(tag).text.orEmpty()

    /** Outside of what is open, and under the status bar, which keeps the touches for itself. */
    private fun touchAbove(tag: String) {
        device.click(device.displayWidth / 2, find(tag).visibleBounds.top / 2)
    }

    @Test
    fun aFormThatIsLeftWithSomethingWrittenAsks() {
        val (trip, stop) = aStop()
        openStopForm(trip)
        find("tb_stop_note").text = "The boat leaves at nine"
        touchAbove("tb_stop_save")
        find("discard_keep_editing").click()
        assertEquals("The boat leaves at nine", written("tb_stop_note"))

        // The first one can be for the keyboard.
        device.pressBack()
        if (waitFresh(By.res("discard_keep_editing"), 3_000) == null) device.pressBack()
        find("discard_keep_editing").click()
        assertEquals("The boat leaves at nine", written("tb_stop_note"))

        find("tb_stop_save").click()
        isGone(By.res("tb_stop_note"))
        waitFor("the note is on the server") {
            val note = TripbookFixture.onServer(stop, "stops")?.get("note")
            note?.jsonPrimitive?.contentOrNull == "The boat leaves at nine"
        }
    }

    @Test
    fun turningTheDeviceDoesNotCloseWhatIsBeingWritten() {
        val (trip, _) = aStop()
        openStopForm(trip)
        find("tb_stop_note").text = "The boat leaves at nine"
        device.setOrientationLandscape()
        waitFor("it has turned") { device.displayWidth > device.displayHeight }
        find("tb_stop_save")
        device.setOrientationPortrait()
        waitFor("it has turned back") { device.displayWidth < device.displayHeight }
        assertEquals("The boat leaves at nine", written("tb_stop_note"))
    }

    @Test
    fun theNoteOfADayIsNotLostByTouchingOutside() {
        val (trip, _) = aStop()
        openTrip(trip)
        find("tb_day_note_1").click()
        find("tb_note").text = "It rained all day"
        touchAbove("tb_note")
        find("discard_confirm").click()
        isGone(By.res("tb_note"))
        assertEquals(null, TripbookFixture.trip(trip).days.single().note)
    }

    @Test
    fun whatIsBeingWrittenIsStillThereWhenItsTripIsDeletedOnTheWeb() {
        val (trip, _) = aStop()
        TripbookFixture.sync()
        openTrip(trip)
        find("tb_day_note_1").click()
        find("tb_note").text = "It rained all day"
        TripbookFixture.deleteElsewhere("trip", trip)
        TripbookFixture.sync()
        find("tb_deleted_while_writing")
        assertEquals("It rained all day", written("tb_note"))
        assertFalse("there is nowhere to save it", find("tb_note_save").isEnabled)
        findText("Cancel").click()
        find("discard_confirm").click()
        find("tb_gone")
    }

    @Test
    fun savingAFormKeepsWhatChangedOnTheWebWhileItWasOpen() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Rhine"))
        openPlace(id)
        find("tb_place_edit").click()
        find("tb_place_description").text = "Written here"
        TripbookFixture.changeElsewhere("place", id, mapOf("link" to "https://example.com", "status" to "visited"))
        TripbookFixture.sync()
        find("tb_place_save").click()
        waitFor("both changes are on the server") {
            val place = TripbookFixture.onServer(id)
            listOf("description", "link", "status").map { place?.get(it)?.jsonPrimitive?.contentOrNull } ==
                listOf("Written here", "https://example.com", "visited")
        }
    }

    @Test
    fun aPlaceDeletedOnTheWebWhileItIsOpenSaysSo() {
        val id = TripbookFixture.createPlace(PlaceDraft(name = "QA_Rhine"))
        openPlace(id)
        TripbookFixture.deleteElsewhere("place", id)
        TripbookFixture.sync()
        find("tb_gone")
        device.findObject(By.desc("Back")).click()
        assertNotNull(find("tb_new_place"))
    }
}
