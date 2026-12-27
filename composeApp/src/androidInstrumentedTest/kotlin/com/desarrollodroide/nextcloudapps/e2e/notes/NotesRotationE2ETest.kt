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
 * there are two and that same pane is the LIST. So nothing done in landscape can leave a destination of the list
 * behind, or in portrait the pane would draw the editor without a note: "Select a note" full screen, with no bar.
 *
 * Closing a note and rotating is the pair: it has to leave you on the list, not out of Notes. It fails if one
 * destination too many is popped.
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
        // The rows of the sidebar. The bar of the list says "All notes", with another capital letter.
        val ALL_NOTES = By.text("All Notes")
        val FAVORITES = By.text("Favorites")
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
    fun rotatingAfterTappingFilters_leavesTheNoteList() {
        openNotes()
        device.setOrientationLeft()
        assertTrue("There is no sidebar in landscape", device.wait(Until.hasObject(ALL_NOTES), TIMEOUT))
        // The last one is "All Notes", so that the filter does not leave an empty list.
        device.findObject(FAVORITES)?.click() ?: throw AssertionError("\"Favorites\" is not in the sidebar")
        waitFor(1_000)
        device.findObject(ALL_NOTES)?.click() ?: throw AssertionError("\"All Notes\" is not in the sidebar")
        waitFor(1_000)

        device.setOrientationNatural()
        waitFor(2_500)
        takeScreenshot("notes_rotation_after_filters")

        assertFalse("The filters that were tapped leave \"Select a note\" full screen", device.hasObject(PLACEHOLDER))
        assertTrue("After rotating the note list is not visible", device.hasObject(LIST))
    }

    @Test
    fun rotatingWithANoteOpen_goesBackToTheNoteList() {
        openNotes()
        val title = "QA_E2E_rotation_${System.currentTimeMillis() % 1_000_000}"
        createNote(title, body = "base")
        device.setOrientationLeft()
        waitFor(2_500)
        openNote(title)

        device.setOrientationNatural()
        waitFor(2_500)
        device.pressBack()
        assertTrue("The editor did not close", device.wait(Until.gone(By.desc("Delete note")), TIMEOUT))
        waitFor(1_000)
        takeScreenshot("notes_rotation_with_note_open")

        assertFalse("Closing the note leaves \"Select a note\" full screen", device.hasObject(PLACEHOLDER))
        assertTrue("After closing the note its list is not visible", device.hasObject(LIST))

        openNote(title)
        deleteOpenNote()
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
