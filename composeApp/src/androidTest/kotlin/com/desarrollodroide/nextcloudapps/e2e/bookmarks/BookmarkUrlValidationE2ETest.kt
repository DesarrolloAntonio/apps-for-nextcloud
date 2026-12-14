package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The URL saved from the "Bookmark Details" sheet and from "Add Bookmark".
 *
 * The edit dialog validated the URL, but the sheet has its own "Save Changes" and used to send what
 * was typed as is. With "qa example" the sheet left edit mode (the typed text was lost) and the list
 * behind it was replaced by "Something went wrong / Failed to update bookmark: Invalid URL format".
 *
 * "Add Bookmark" had its own validator (a dot was enough): "qa example dos" came out as "https://qa
 * example dos", the app said "Bookmark created" and the server rejected it ("Invalid URL"), so it
 * stayed pending forever without ever arriving.
 *
 * The sheet is a `ModalBottomSheet` (own root, no reachable `testTag`s): it is found by text.
 * Neither test changes the server: the first never gets to save and the second saves the same URL
 * without the scheme, which once completed is the one it already had.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkUrlValidationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        val ROW_MENU: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_menu_\\d+")
        const val ERROR = "Failed to update bookmark"
    }

    /** Opens the first bookmark's sheet in edit mode and returns the URL field. */
    private fun openSheetEditing(): UiObject2 {
        launchAppAuthenticated()
        assertNotNull(device.wait(Until.findObject(By.res("home_tile_bookmarks")), TIMEOUT))
        device.findObject(By.res("home_tile_bookmarks"))?.click()
        assertNotNull(device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT))
        device.findObject(By.res("bm_filter_all"))?.click()
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW_MENU)).isEmpty()) {
            waitFor(500)
        }
        // On a fresh install the list recomposes several times while the first sync arrives, and the
        // tap on the ⋮ can land on a row that is no longer there.
        for (attempt in 1..3) {
            device.findObject(By.res(ROW_MENU))?.click()
            if (device.wait(Until.hasObject(By.res("bm_action_details")), 4_000)) break
        }
        assertNotNull("The bookmark menu did not open", device.wait(Until.findObject(By.res("bm_action_details")), TIMEOUT))
        device.findObject(By.res("bm_action_details"))?.click()
        assertNotNull("The sheet did not open", device.wait(Until.findObject(By.desc("Edit")), TIMEOUT))
        device.findObject(By.desc("Edit"))?.click()
        val field = device.wait(
            Until.findObject(By.clazz("android.widget.EditText").textStartsWith("http")),
            TIMEOUT
        )
        assertNotNull("The sheet URL field is not visible in edit mode", field)
        return field!!
    }

    /**
     * `UiObject2.setText` does not work on the sheet fields (tapping raises the keyboard and the sheet
     * recomposes): the text is deleted and typed with the keyboard, as a person would.
     */
    private fun replaceText(field: UiObject2, text: String) {
        val length = field.text.length
        field.click()
        waitFor(500)
        device.executeShellCommand("input keyevent KEYCODE_MOVE_END")
        device.executeShellCommand("input keyevent " + List(length + 5) { "KEYCODE_DEL" }.joinToString(" "))
        device.executeShellCommand("input text " + text.replace(" ", "%s"))
        assertTrue(
            "The field did not accept '$text': the test would prove nothing",
            device.wait(Until.hasObject(By.clazz("android.widget.EditText").text(text)), 3_000)
        )
    }

    private fun pressSave() {
        repeat(3) {
            device.findObject(By.text("Save Changes"))?.let { it.click(); return }
            device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 3, 20)
            waitFor(500)
        }
        throw AssertionError("\"Save Changes\" not found in the sheet")
    }

    @Test
    fun sheet_invalidUrl_staysEditingWithWhatWasTyped() {
        replaceText(openSheetEditing(), "qa example")
        pressSave()
        waitFor(2_000)
        takeScreenshot("bm_sheet_invalid_url")

        assertTrue(
            "The sheet left edit mode and the typed text was lost",
            device.hasObject(By.clazz("android.widget.EditText").text("qa example"))
        )
    }

    @Test
    fun sheet_urlWithoutScheme_isCompletedAndSaved() {
        // The pair: without it, a sheet that never saved would pass the test above.
        val field = openSheetEditing()
        val original = field.text
        val withoutScheme = original.substringAfter("://")
        replaceText(field, withoutScheme)
        pressSave()
        waitFor(2_000)
        takeScreenshot("bm_sheet_url_without_scheme")

        assertFalse("The sheet is still in edit mode after saving a valid URL", device.hasObject(By.text("Save Changes")))
        // The error does not show in the sheet but in the list behind it, which the sheet covers: close it.
        device.pressBack()
        waitFor(1_500)
        takeScreenshot("bm_sheet_url_without_scheme_list")
        assertFalse("'$withoutScheme' was not completed with the scheme: '$ERROR'", device.hasObject(By.textContains(ERROR)))
    }

    @Test
    fun create_urlWithSpaces_dialogStaysOpenWithWhatWasTyped() {
        // No pair that really creates: it would create a bookmark in the test account. That a good URL
        // is accepted is covered by `EditBookmarkUrlTest` on the same function, `normalizeUrl`.
        launchAppAuthenticated()
        assertNotNull(device.wait(Until.findObject(By.res("home_tile_bookmarks")), TIMEOUT))
        device.findObject(By.res("home_tile_bookmarks"))?.click()
        assertNotNull(device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT))
        device.findObject(By.res("bm_filter_all"))?.click()
        assertNotNull("The FAB is not visible", device.wait(Until.findObject(By.res("bm_fab_add")), TIMEOUT))
        device.findObject(By.res("bm_fab_add"))?.click()

        val field = device.wait(Until.findObject(By.res("bm_dlg_create_bookmark_url")), TIMEOUT)
        assertNotNull("\"Add Bookmark\" did not open", field)
        replaceText(field!!, "qa example dos")
        device.findObject(By.text("Add"))?.click()
        waitFor(2_000)
        takeScreenshot("bm_create_url_with_spaces")

        assertTrue(
            "\"Add Bookmark\" accepted a URL with spaces: the server rejects it and it stays pending",
            device.hasObject(By.res("bm_dlg_create_bookmark_url").text("qa example dos"))
        )
        device.findObject(By.res("bm_dlg_create_bookmark_cancel"))?.click()
    }
}
