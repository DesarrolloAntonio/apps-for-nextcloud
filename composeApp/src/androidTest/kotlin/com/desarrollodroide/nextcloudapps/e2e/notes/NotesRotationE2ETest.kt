package com.desarrollodroide.nextcloudapps.e2e.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotating with Notes open.
 *
 * In portrait the phone has one pane and the Compact style puts the EDITOR in the detail pane; in
 * landscape there are two and that same pane is the LIST. When rotating to portrait, the list
 * destination was still set and the pane drew the editor without a note: "Select a note" full
 * screen, with no bar (on tablet and on phone).
 *
 * The second test is the pair: closing a note and rotating has to leave you on the list, not out of
 * Notes. It passes with and without the fix, and fails if the fix pops one destination too many.
 *
 * Notes has no `testTag`: elements are selected by text and description.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NotesRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LOAD_TIMEOUT = 60_000L
        val LIST = By.text("Search notes...")
        val PLACEHOLDER = By.text("Select a note")
        val HOME = By.text("Welcome back!")
    }

    @After
    fun backToPortrait() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    /** Enters Notes in portrait and waits for the list to be loaded. */
    private fun openNotes() {
        device.setOrientationNatural()
        launchAppAuthenticated()
        assertNotNull("The Notes tile is not visible", device.wait(Until.findObject(By.text("Notes")), TIMEOUT))
        device.findObject(By.text("Notes"))?.click()
        assertTrue("The note list did not load", device.wait(Until.hasObject(LIST), LOAD_TIMEOUT))
    }

    @Test
    fun rotatingThereAndBack_leavesTheNoteList() {
        openNotes()
        device.setOrientationLeft()
        waitFor(2_500)
        device.setOrientationNatural()
        waitFor(2_500)
        takeScreenshot("notes_rotation_there_and_back")

        assertFalse("After rotating, Notes stays on \"Select a note\" full screen", device.hasObject(PLACEHOLDER))
        assertTrue("After rotating the note list is not visible", device.hasObject(LIST))
    }

    @Test
    fun rotatingAfterClosingANote_doesNotLeaveNotes() {
        openNotes()
        device.setOrientationLeft()
        waitFor(2_500)

        // Open the first note and close it with the editor arrow (which saves).
        // `QA_Note`, not `QA_`: the sidebar has the category "QA_Cat" and tapping it opens nothing.
        val row = device.wait(Until.findObject(By.textStartsWith("QA_Note")), LOAD_TIMEOUT)
        assertNotNull("There is no QA_Note note in the list (test fixtures)", row)
        row!!.click()
        assertTrue("The editor did not open", device.wait(Until.hasObject(By.desc("Save note")), TIMEOUT))
        // With system Back, not with the arrow: in landscape there are TWO desc="Back" (the Notes
        // screen's and the editor's) and `findObject` takes the first, which leaves Notes. The
        // editor captures Back and saves just like its arrow.
        device.pressBack()
        assertTrue("The editor did not close", device.wait(Until.gone(By.desc("Save note")), TIMEOUT))

        device.setOrientationNatural()
        waitFor(2_500)
        takeScreenshot("notes_rotation_after_closing_note")

        assertFalse("Rotating after closing a note takes you out of Notes to the home screen", device.hasObject(HOME))
        assertTrue("After rotating the note list is not visible", device.hasObject(LIST))
    }
}
