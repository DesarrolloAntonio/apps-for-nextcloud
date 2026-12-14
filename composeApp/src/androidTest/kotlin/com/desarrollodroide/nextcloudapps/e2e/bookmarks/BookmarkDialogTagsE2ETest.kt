package com.desarrollodroide.nextcloudapps.e2e.bookmarks

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Checks that the `testTag`s inside a **dialog** are visible to UiAutomator.
 *
 * ## Why this test exists and not only the feature ones
 *
 * Automating the Deck card menu showed this: a `DropdownMenu` is drawn in its **own `Popup`**, which
 * has its own composition root, so the `testTagsAsResourceId` property that `MainActivity` sets on the
 * app's Box **does not reach inside**. The `testTag`s were set, the menu looked perfect in the test
 * screenshot, and yet **all** the `By.res` lookups failed at once. That is the same symptom as a
 * missing global property, which makes it expensive to diagnose.
 *
 * An `AlertDialog` uses `Dialog`, which also opens its own root. So the ~7 Bookmarks dialogs that
 * were tagged **could be just as unreachable** without anyone knowing.
 *
 * This test is the canary: if a container with its own root shows up again without exposing the tags,
 * it fails here and not inside a feature test, where it is confused with a product bug.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarkDialogTagsE2ETest : BaseE2ETest() {

    private companion object {
        const val TIMEOUT = 10_000L
        const val HOME_TILE_BOOKMARKS = "home_tile_bookmarks"
        const val FAB = "bm_fab_add"

        /** Fields of the create-bookmark dialog, all inside the `Dialog`. */
        val DIALOG_TAGS = listOf(
            "bm_dlg_create_bookmark_url",
            "bm_dlg_create_bookmark_title",
            "bm_dlg_create_bookmark_cancel"
        )
    }

    @Test
    fun dialogTagsAreReachable() {
        launchAppAuthenticated()

        assertNotNull(
            "The Bookmarks tile is not visible on Home",
            device.wait(Until.findObject(By.res(HOME_TILE_BOOKMARKS)), TIMEOUT)
        )
        device.findObject(By.res(HOME_TILE_BOOKMARKS))?.click()

        // On a phone, entering Bookmarks shows the SIDEBAR, and the FAB lives in the content pane: a
        // filter has to be picked to reach it. On a tablet both panes coexist and this step is
        // unnecessary, but harmless.
        assertNotNull(
            "The 'All bookmarks' filter is not visible in the sidebar",
            device.wait(Until.findObject(By.res("bm_filter_all")), TIMEOUT)
        )
        device.findObject(By.res("bm_filter_all"))?.click()

        assertNotNull(
            "The add-bookmark FAB is not visible ($FAB)",
            device.wait(Until.findObject(By.res(FAB)), TIMEOUT)
        )
        device.findObject(By.res(FAB))?.click()

        val missing = DIALOG_TAGS.filter { device.wait(Until.findObject(By.res(it)), 3_000) == null }
        takeScreenshot("create_bookmark_dialog")

        assertTrue(
            "The create-bookmark dialog does not expose these identifiers: $missing. " +
                "If ALL are missing and the dialog looks fine in the screenshot, it is the Popup trap: " +
                "`Modifier.exposeTestTags()` must be applied to the dialog content.",
            missing.isEmpty()
        )
    }
}
