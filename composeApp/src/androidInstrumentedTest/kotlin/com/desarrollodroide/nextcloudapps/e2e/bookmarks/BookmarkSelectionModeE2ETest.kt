package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Selection mode: enter, select all and leave.
 *
 * It is a **mode**, not an action: the screen changes behaviour and it must be possible to go back.
 * The failures it hides are not "the button does nothing" but "I entered and cannot leave" or "I
 * left and the selection is still set inside", so each test also checks the **return to the previous
 * state**, not only the way in.
 *
 * No destructive bulk action (delete, move) is run: that touches real account data and needs its
 * own `QA_` fixture. Only the mode is covered here.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkSelectionModeE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"
        const val BULK_BAR = "bm_bulk_bar"

        val ROW: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_\\d+")
        val CHECKBOX: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_checkbox_\\d+")
    }

    private fun openAll() {
        assertNotNull(
            "The Bookmarks tile is not visible on Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()
        assertNotNull(
            "The 'All bookmarks' filter is not visible",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()
    }

    private fun waitForRows(): Int {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW)).isEmpty()) {
            waitFor(500)
        }
        return device.findObjects(By.res(ROW)).size
    }

    /** Enters selection mode with a long press on the first row. */
    private fun enterSelection() {
        val rows = waitForRows()
        assertTrue("The list brought no bookmarks; the test account has 9", rows > 0)

        // `longClick` on the object just looked up: between the wait and the gesture the list
        // recomposes when loading ends and the reference goes stale.
        device.findObject(By.res(ROW))?.longClick()

        assertNotNull(
            "The long press did not open the selection bar ($BULK_BAR)",
            device.wait(Until.findObject(By.res(BULK_BAR)), TIMEOUT)
        )
    }

    @Test
    fun longPress_entersSelectionModeAndCanLeave() {
        launchAppAuthenticated()
        openAll()
        enterSelection()
        takeScreenshot("bm_selection_mode")

        // The checkboxes only exist inside the mode: they show the mode is active, and the bar
        // appearing is not enough.
        assertTrue(
            "In selection mode each row should have a checkbox, and there are none",
            device.findObjects(By.res(CHECKBOX)).isNotEmpty()
        )

        assertNotNull(
            "The selection bar offers no cancel",
            device.wait(Until.findObject(By.res("bm_bulk_cancel")), TIMEOUT)
        )
        device.findObject(By.res("bm_bulk_cancel"))?.click()
        waitFor(800)

        // The way back, which is the half that really breaks.
        assertFalse(
            "After cancelling, the selection bar is still on screen",
            device.findObjects(By.res(BULK_BAR)).isNotEmpty()
        )
        assertFalse(
            "After cancelling the checkboxes remain: the mode was only half left",
            device.findObjects(By.res(CHECKBOX)).isNotEmpty()
        )
        assertTrue(
            "After cancelling the list has no rows",
            device.findObjects(By.res(ROW)).isNotEmpty()
        )
    }

    @Test
    fun selectAll_checksAllVisibleRows() {
        launchAppAuthenticated()
        openAll()
        enterSelection()

        assertNotNull(
            "The selection bar offers no 'select all'",
            device.wait(Until.findObject(By.res("bm_bulk_select_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_bulk_select_all"))?.click()
        waitFor(1_000)
        takeScreenshot("bm_select_all")

        val checkboxes = device.findObjects(By.res(CHECKBOX))
        assertTrue("After 'select all' there are no checkboxes on screen", checkboxes.isNotEmpty())
        // The oracle is the state of the checkboxes, not whether the button could be pressed: without
        // this the test would pass even if "select all" selected nothing.
        val unchecked = checkboxes.count { !it.isChecked }
        assertTrue(
            "After 'select all' $unchecked visible checkboxes are still unchecked",
            unchecked == 0
        )
    }
}
