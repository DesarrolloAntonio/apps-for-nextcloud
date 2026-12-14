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
 * The ⋮ menu of a bookmark and the dialog it leads to.
 *
 * The dialog test tags used to be unreachable: a `Dialog` opens its own composition root and did not
 * inherit `testTagsAsResourceId`. With that fixed, the second test shows the fix works on a real
 * product path, not only in the canary test.
 *
 * Everything is found by identifier: no English strings and no coordinates.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkActionsMenuE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val LIST_TIMEOUT = 25_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"

        val ROW_MENU: java.util.regex.Pattern = java.util.regex.Pattern.compile("bm_row_menu_\\d+")

        /** What the menu of a **normal** bookmark (outside the trash) offers. */
        val NORMAL_ACTIONS = listOf(
            "bm_action_details",
            "bm_action_open",
            "bm_action_edit",
            "bm_action_copy",
            "bm_action_share",
            "bm_action_move",
            "bm_action_delete"
        )

        /** They only make sense inside the trash. */
        val TRASH_ACTIONS = listOf("bm_action_restore", "bm_action_delete_forever")
    }

    /** Enters Bookmarks and opens "All bookmarks", where the normal bookmarks are. */
    private fun openAll() {
        assertNotNull(
            "The Bookmarks tile is not visible on Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()

        // On a phone you enter through the sidebar: a filter has to be picked to see the list.
        assertNotNull(
            "The 'All bookmarks' filter is not visible",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()
    }

    /** Waits for the list to bring rows and opens the ⋮ of the first one. */
    private fun openMenuOfFirst() {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT
        while (System.currentTimeMillis() < deadline && device.findObjects(By.res(ROW_MENU)).isEmpty()) {
            waitFor(500)
        }
        assertTrue(
            "The list brought no bookmark with a menu. The test account has 9, so " +
                "this is a loading failure, not a test failure.",
            device.findObjects(By.res(ROW_MENU)).isNotEmpty()
        )
        // Looked up again right before the click: the list recomposes when loading ends.
        device.findObject(By.res(ROW_MENU))?.click()
    }

    @Test
    fun bookmarkMenu_hasItsActionsAndNotTheTrashOnes() {
        launchAppAuthenticated()
        openAll()
        openMenuOfFirst()
        takeScreenshot("bm_menu_actions")

        val missing = NORMAL_ACTIONS.filter { device.wait(Until.findObject(By.res(it)), 2_000) == null }
        assertTrue("The bookmark menu is missing these actions: $missing", missing.isEmpty())

        // The negative pair: without it, a menu showing EVERYTHING would pass the test anyway.
        val extra = TRASH_ACTIONS.filter { device.findObjects(By.res(it)).isNotEmpty() }
        assertTrue(
            "Outside the trash $extra should not be offered: 'Restore' and 'Delete permanently' " +
                "only make sense on something already deleted.",
            extra.isEmpty()
        )
    }

    @Test
    fun edit_opensTheDialogAndItsFieldsAreReachable() {
        launchAppAuthenticated()
        openAll()
        openMenuOfFirst()

        assertNotNull(
            "The 'Edit' action is not visible in the menu",
            device.wait(Until.findObject(By.res("bm_action_edit")), TIMEOUT)
        )
        device.findObject(By.res("bm_action_edit"))?.click()

        val missing = listOf(
            "bm_dlg_edit_bookmark_url",
            "bm_dlg_edit_bookmark_title",
            "bm_dlg_edit_bookmark_cancel"
        ).filter { device.wait(Until.findObject(By.res(it)), 3_000) == null }
        takeScreenshot("bm_edit_dialog")

        assertTrue(
            "The edit dialog does not expose $missing. If ALL are missing and the dialog looks fine " +
                "in the screenshot, the dialog lacks `Modifier.exposeTestTags()`.",
            missing.isEmpty()
        )

        // Cancel must not leave the dialog open: the next test starts from the list.
        device.findObject(By.res("bm_dlg_edit_bookmark_cancel"))?.click()
        waitFor(800)
        assertFalse(
            "The dialog is still open after pressing Cancel",
            device.findObjects(By.res("bm_dlg_edit_bookmark_url")).isNotEmpty()
        )
    }
}
