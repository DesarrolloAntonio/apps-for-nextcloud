package com.desarrollodroide.nextcloudapps.e2e.notes

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotating with Notes open.
 *
 * In portrait the phone has one pane and the Compact style puts the EDITOR in the detail pane; in landscape
 * there are two and that same pane is the LIST. So when rotating to portrait the list destination has to be
 * popped, or the pane would draw the editor without a note: "Select a note" full screen, with no bar.
 *
 * The second test is the pair: closing a note and rotating has to leave you on the list, not out of Notes. It
 * fails if one destination too many is popped.
 *
 * Notes has no `testTag`: elements are selected by text and description.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class NotesRotationE2ETest : NotesE2EBase() {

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
        val title = "QA_E2E_rotation_${System.currentTimeMillis() % 1_000_000}"
        createNote(title, body = "base")
        device.setOrientationLeft()
        waitFor(2_500)

        openNote(title)
        // With system Back, not with the arrow: in landscape there are TWO desc="Back" (the Notes
        // screen's and the editor's) and `findObject` takes the first, which leaves Notes. The
        // editor captures Back and saves just like its arrow.
        device.pressBack()
        assertTrue("The editor did not close", device.wait(Until.gone(By.desc("Delete note")), TIMEOUT))

        device.setOrientationNatural()
        waitFor(2_500)
        takeScreenshot("notes_rotation_after_closing_note")

        assertFalse("Rotating after closing a note takes you out of Notes to the home screen", device.hasObject(HOME))
        assertTrue("After rotating the note list is not visible", device.hasObject(LIST))

        openNote(title)
        deleteOpenNote()
    }
}
