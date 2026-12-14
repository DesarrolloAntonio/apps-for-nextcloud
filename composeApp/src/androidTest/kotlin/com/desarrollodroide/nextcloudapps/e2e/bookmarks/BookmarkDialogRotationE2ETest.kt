package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotating the phone with a bookmark dialog open.
 *
 * Rotating recreates the Activity (the manifest declares no `configChanges`). "Add Bookmark" used to
 * come back **empty** (typed URL and title lost) and "Edit Bookmark" used to **close** with whatever
 * had been typed in it. The switches were already `rememberSaveable`, but the text fields and the
 * dialogs that carry a `Bookmark` were still plain `remember`.
 *
 * It saves nothing: both tests cancel the dialog. It only reads the test account.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkDialogRotationE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val ROTATION_SETTLE = 3_000L
        val ROW_MENU: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_menu_\\d+")
    }

    @After
    fun backToPortrait() {
        device.setOrientationNatural()
        device.unfreezeRotation()
    }

    private fun openAll() {
        assertNotNull(
            "The Bookmarks tile is not visible on Home",
            device.wait(Until.findObject(By.res("home_tile_bookmarks")), TIMEOUT)
        )
        device.findObject(By.res("home_tile_bookmarks"))?.click()
        assertNotNull(
            "The 'All bookmarks' filter is not visible",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()
    }

    /**
     * The dialog recomposes when typing in the first field ("https:// will be added…" appears and the
     * rest moves down), so a second-field node found earlier can go stale: it is retried by looking it
     * up again.
     */
    private fun type(tag: String, text: String) {
        repeat(3) {
            val field = device.wait(Until.findObject(By.res(tag)), TIMEOUT)
            assertNotNull("The field $tag is not visible", field)
            field!!.click()
            field.text = text
            if (device.wait(Until.hasObject(By.res(tag).text(text)), 1_500)) return
        }
        assertTrue(
            "The field $tag did not accept the text before rotating: the test would prove nothing",
            device.wait(Until.hasObject(By.res(tag).text(text)), 3_000)
        )
    }

    private fun rotate() {
        device.setOrientationLeft()
        waitFor(ROTATION_SETTLE)
    }

    private fun textAfterRotating(tag: String): String? =
        device.wait(Until.findObject(By.res(tag)), TIMEOUT)?.text

    @Test
    fun createBookmark_keepsWhatWasTypedOnRotation() {
        launchAppAuthenticated()
        openAll()
        assertNotNull("The FAB is not visible", device.wait(Until.findObject(By.res("bm_fab_add")), TIMEOUT))
        device.findObject(By.res("bm_fab_add"))?.click()

        type("bm_dlg_create_bookmark_url", "qa.example.invalid/rotation")
        type("bm_dlg_create_bookmark_title", "QA_Rotation")
        rotate()
        takeScreenshot("bm_create_after_rotating")

        assertEquals(
            "The typed URL was lost on rotation",
            "qa.example.invalid/rotation",
            textAfterRotating("bm_dlg_create_bookmark_url")
        )
        assertEquals("The typed title was lost on rotation", "QA_Rotation", textAfterRotating("bm_dlg_create_bookmark_title"))

        device.findObject(By.res("bm_dlg_create_bookmark_cancel"))?.click()
    }

    // The title and not the description: in landscape the dialog has a height cap and the description
    // ends up out of view, where UiAutomator cannot find it even though the dialog is still open.
    @Test
    fun editBookmark_staysOpenWithWhatWasTypedOnRotation() {
        launchAppAuthenticated()
        openAll()
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW_MENU)).isEmpty()) {
            waitFor(500)
        }
        device.findObject(By.res(ROW_MENU))?.click()
        assertNotNull("'Edit' is not visible in the menu", device.wait(Until.findObject(By.res("bm_action_edit")), TIMEOUT))
        device.findObject(By.res("bm_action_edit"))?.click()

        type("bm_dlg_edit_bookmark_title", "QA_typed_before_rotating")
        rotate()
        takeScreenshot("bm_edit_after_rotating")

        assertEquals(
            "On rotation the edit dialog closed or came back without what was typed",
            "QA_typed_before_rotating",
            textAfterRotating("bm_dlg_edit_bookmark_title")
        )

        device.findObject(By.res("bm_dlg_edit_bookmark_cancel"))?.click()
    }
}
