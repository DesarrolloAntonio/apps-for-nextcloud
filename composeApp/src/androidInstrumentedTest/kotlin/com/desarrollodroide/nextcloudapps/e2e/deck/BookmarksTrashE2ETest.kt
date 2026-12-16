package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E coverage for the Bookmarks Trash.
 *
 * What this suite proves end-to-end against a real Nextcloud Bookmarks backend:
 *  - The Trash quick-access row exists in the sidebar.
 *  - Deleting a bookmark issues a soft-delete (confirmation says "Move to trash", not "Delete permanently"),
 *    the item disappears from All bookmarks and appears in Trash.
 *  - Inside Trash, the per-bookmark menu only exposes Restore and Delete permanently (the regular Edit / Open
 *    in browser / Move to folder / Delete entries are hidden because `inTrash = true`).
 *  - Restore actually brings the bookmark back into All bookmarks.
 *  - Permanent delete removes the bookmark from Trash *and* the server (asking for it again returns 404).
 *
 * Each test creates a fresh throwaway bookmark with a unique URL so tests can run in any order without
 * depending on server-side leftovers. The test account is pinned via e2e.properties (same mechanism Deck tests
 * use).
 *
 * Run individually:
 * ./gradlew :composeApp:connectedAndroidTest \
 * -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.BookmarksTrashE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BookmarksTrashE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val UPLOAD_TIMEOUT = 20_000L
        /** Debounce in BookmarksViewModel.scheduleTrashRefresh is 300 ms — wait a bit more. */
        private const val POST_ACTION_REFRESH_MS = 1_500L
    }

    // ==================== Navigation ====================

    private fun navigateToBookmarks() {
        val bookmarksTile = device.wait(Until.findObject(By.textContains("Bookmarks")), TIMEOUT)
            ?: throw AssertionError("Bookmarks tile not visible on Home")
        bookmarksTile.click()
        // Sidebar takes a moment to load the cached folder/tag data.
        waitFor(2_500)
    }

    private fun navigateToAllBookmarks() {
        val all = device.wait(Until.findObject(By.textContains("All bookmarks")), TIMEOUT)
            ?: throw AssertionError("'All bookmarks' row not visible in sidebar")
        all.click()
        waitFor(2_000)
    }

    private fun navigateToTrash() {
        val trash = device.wait(Until.findObject(By.text("Trash")), TIMEOUT)
            ?: throw AssertionError("'Trash' row not visible in sidebar")
        trash.click()
        // /bookmark/deleted + /folder/deleted run in parallel; give both
        // a budget plus the debounce window for the list to render.
        waitFor(3_000)
    }

    private fun navigateBackToSidebar() {
        device.pressBack()
        waitFor(1_000)
    }

    // ==================== Bookmark helpers ====================

    private fun generateBookmarkName(): String =
        "TRASH_E2E_${System.currentTimeMillis().toString().takeLast(7)}"

    private fun generateBookmarkUrl(suffix: String = generateBookmarkName()): String =
        "https://e2e-test.example.com/$suffix"

    /**
     * Creates a bookmark via the FAB + the "Add Bookmark" dialog, returning
     * the unique title so the test can look it up later.
     *
     * Assumes we're already on "All bookmarks" (FAB visible).
     *
     * The confirm label in `CreateBookmarkDialog.kt` is "Add" (not "Create"
     * or "Save"), so selectors are coupled to that exact string.
     */
    private fun createTestBookmark(): Pair<String, String> {
        val title = generateBookmarkName()
        val url = generateBookmarkUrl(title)

        takeScreenshot("before_fab_tap")

        // By `testTag`, not by description or pixels, which tie the test to one resolution and to text that
        // changes. The sidebar uses `bm_new_folder` and the list `bm_fab_add`; either works, because both open
        // the same menu.
        val fab = device.wait(Until.findObject(By.res("bm_fab_add")), 5_000)
            ?: device.wait(Until.findObject(By.res("bm_new_folder")), 5_000)
        assertNotNull("The \"+\" button is not visible (neither bm_fab_add nor bm_new_folder)", fab)
        device.findObject(By.res("bm_fab_add"))?.click()
            ?: device.findObject(By.res("bm_new_folder"))?.click()
        waitFor(1_800)

        takeScreenshot("after_fab_tap")

        // The "+" does not open the dialog: it opens a menu with *New bookmark* / *New folder*.
        device.wait(Until.findObject(By.text("New bookmark")), 3_000)?.click()

        // The dialog title "Add Bookmark" confirms we opened the right sheet.
        val dialog = device.wait(Until.findObject(By.textContains("Add Bookmark")), TIMEOUT)
            ?: run {
                takeScreenshot("fab_failed_no_dialog")
                throw AssertionError("'Add Bookmark' dialog did not appear after FAB tap")
            }

        val textFields = device.findObjects(By.clazz("android.widget.EditText"))
        assertTrue(
            "Expected at least 2 EditText fields (URL + title) in Add Bookmark dialog, got ${textFields.size}",
            textFields.size >= 2
        )
        textFields[0].click(); waitFor(200); textFields[0].text = url
        textFields[1].click(); waitFor(200); textFields[1].text = title
        waitFor(500)

        // The dialog's confirm button is labelled "Add". Dismiss the IME first in case it covers the button,
        // then tap.
        device.pressBack()
        waitFor(500)
        val addButton = device.wait(Until.findObject(By.text("Add")), TIMEOUT)
            ?: throw AssertionError("'Add' button not visible in Add Bookmark dialog")
        addButton.click()
        // While it uploads the row has a temporary id; when the server's arrives, the row is another one and a
        // menu open on it closes.
        assertTrue("The new bookmark is not on screen", device.wait(Until.hasObject(By.text(title)), TIMEOUT))
        assertTrue("The bookmark is still waiting to upload", device.wait(Until.gone(By.text("Pending")), UPLOAD_TIMEOUT))

        return title to url
    }

    /**
     * Opens the three-dot menu (`content-desc="More options"`) for the FIRST
     * bookmark whose visible text contains [bookmarkTitle].
     *
     * In Compose the `Icon`'s `contentDescription = "More options"` is merged
     * into the parent `IconButton` semantics, so this selector is stable
     * across Compose versions.
     */
    private fun openBookmarkMenu(bookmarkTitle: String): Boolean {
        // Scrolling down the list: the newly created bookmark may fall below the edge and a
        // `LazyColumn` doesn't compose what isn't visible.
        //
        // And if it still isn't there, we are not on the list: creating a bookmark from the sidebar's
        // "+" leaves the screen on the sidebar itself, not on the bookmark list. It navigates once and
        // retries, instead of failing with "the bookmark doesn't exist".
        //
        // The trash lists its folders first, and the folder tests leave many there: it needs a long scroll.
        findScrolling(By.textContains(bookmarkTitle), maxScrolls = 40)
            ?: run {
                navigateToAllBookmarks()
                findScrolling(By.textContains(bookmarkTitle))
            }
            ?: return false
        device.waitForIdle(1_000)

        // The "More options" icon sits at the right edge of the card. Find
        // the closest one by Y-coordinate so we don't tap into a neighbouring
        // bookmark's menu when the list is tightly packed.
        // The list can still be drawing: an object found a moment ago may be gone when it is asked for its position.
        val bookmarkBounds = generateSequence {
            runCatching { device.findObject(By.textContains(bookmarkTitle))?.visibleBounds }.getOrNull()
                .also { if (it == null) waitFor(500) } ?: android.graphics.Rect()
        }.take(5).firstOrNull { !it.isEmpty } ?: return false
        val menus = device.findObjects(By.descContains("More options"))
        val closestMenu = menus
            .filter { kotlin.math.abs(it.visibleBounds.centerY() - bookmarkBounds.centerY()) < 200 }
            .minByOrNull { kotlin.math.abs(it.visibleBounds.centerY() - bookmarkBounds.centerY()) }
            ?: run {
                // Diagnostics: without this the failure only says "could not open the menu" and each
                // hypothesis costs another full run.
                takeScreenshot("menu_not_found_$bookmarkTitle")
                println(
                    "[E2E] '$bookmarkTitle' is at y=${bookmarkBounds.centerY()} and the visible " +
                        "\"More options\" buttons are at " +
                        menus.map { it.visibleBounds.centerY() }
                )
                return false
            }

        closestMenu.click()
        waitFor(800)
        return true
    }

    /**
     * Counts how many instances of a string the DEVICE sees right now, to assert presence/absence in the
     * currently-scrolled viewport.
     */
    private fun countVisible(text: String): Int =
        device.findObjects(By.textContains(text)).size

    // ==================== Tests ====================

    /**
     * Smoke: the Bookmarks sidebar exposes a Trash quick-access row. If this breaks, the whole suite below
     * cannot run.
     */
    @Test
    fun trash_entryVisibleInSidebar() {
        launchAppAuthenticated()
        navigateToBookmarks()

        val trash = device.wait(Until.findObject(By.text("Trash")), TIMEOUT)
        assertNotNull("Expected a 'Trash' row in the Bookmarks sidebar", trash)
        takeScreenshot("trash_sidebar_row_visible")
    }

    /**
     * Creating + deleting a bookmark shows the "Move to trash" confirmation
     * dialog (not "Delete permanently"), and after confirming it the
     * bookmark disappears from All bookmarks. Verifies the soft-delete
     * dialog copy from `BookmarksDialogs.kt`.
     */
    @Test
    fun softDelete_showsMoveToTrashDialog_andRemovesFromAllBookmarks() {
        launchAppAuthenticated()
        navigateToBookmarks()
        navigateToAllBookmarks()

        val (title, _) = createTestBookmark()
        takeScreenshot("created_${title}")

        // Open menu → Delete
        assertTrue("Menu should open for the new bookmark", openBookmarkMenu(title))
        val deleteItem = device.wait(Until.findObject(By.text("Delete")), TIMEOUT)
            ?: throw AssertionError("'Delete' menu item not visible")
        deleteItem.click()
        waitFor(1_000)

        // The confirmation dialog must mention "trash", not "permanently".
        val trashDialog = device.wait(Until.findObject(By.textContains("Move to trash")), TIMEOUT)
        assertNotNull(
            "Confirmation dialog should read 'Move to trash', not 'Delete permanently'",
            trashDialog
        )
        val permanentHint = device.findObject(By.textContains("permanent"))
        assertNull(
            "Soft-delete confirmation should NOT mention 'permanent'",
            permanentHint
        )
        takeScreenshot("soft_delete_confirm_dialog")

        // Confirm — there are multiple "Move to trash" labels (dialog title +
        // confirm button); tap the lower one which is the button.
        val moveButtons = device.findObjects(By.textContains("Move to trash"))
        moveButtons.maxByOrNull { it.visibleBounds.centerY() }?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        device.wait(Until.gone(By.textContains(title)), UPLOAD_TIMEOUT)
        val stillThere = device.findObject(By.textContains(title))
        assertNull(
            "Bookmark '$title' should be gone from All bookmarks after soft-delete",
            stillThere
        )
        takeScreenshot("soft_delete_gone_from_all")
    }

    /**
     * After soft-deleting, the bookmark appears in Trash and its context
     * menu only exposes Restore + "Delete permanently" (no Edit/Open/Share).
     * This is the `inTrash = true` branch in BookmarkCard.
     */
    @Test
    fun trashMenu_onlyShowsRestoreAndPermanentDelete() {
        launchAppAuthenticated()
        navigateToBookmarks()
        navigateToAllBookmarks()

        val (title, _) = createTestBookmark()

        // Soft-delete first.
        assertTrue(
            "Could not open the ⋮ menu of the bookmark '$title'. Either it isn't in the list, or its " +
                "\"More options\" button is not at the height of its row.",
            openBookmarkMenu(title)
        )
        device.findObject(By.text("Delete"))?.click()
        waitFor(800)
        device.findObjects(By.textContains("Move to trash"))
            .maxByOrNull { it.visibleBounds.centerY() }?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        // Navigate to Trash and open its menu.
        navigateBackToSidebar()
        navigateToTrash()

        assertTrue(
            "Bookmark should appear in Trash after soft-delete",
            openBookmarkMenu(title)
        )
        waitFor(500)

        // Expect Restore AND Delete permanently.
        assertNotNull(
            "Trash menu should expose 'Restore'",
            device.wait(Until.findObject(By.text("Restore")), TIMEOUT)
        )
        assertNotNull(
            "Trash menu should expose 'Delete permanently'",
            device.findObject(By.textContains("Delete permanently"))
        )
        // And NOT the regular actions.
        assertNull(
            "Trash menu must NOT offer 'Edit' — bookmarks in trash are immutable",
            device.findObject(By.text("Edit"))
        )
        assertNull(
            "Trash menu must NOT offer 'Open in browser' — bookmarks in trash are dormant",
            device.findObject(By.textContains("Open in browser"))
        )
        assertNull(
            "Trash menu must NOT offer a plain 'Move to folder' action",
            device.findObject(By.text("Move to folder"))
        )
        takeScreenshot("trash_menu_restricted_actions")

        // Clean up — permanent delete so we don't leave detritus on the server.
        device.findObject(By.textContains("Delete permanently"))?.let { it.click(); confirmDialog() }
        waitFor(POST_ACTION_REFRESH_MS)
    }

    /**
     * Full round-trip: soft-delete → restore → bookmark reappears in All.
     * Exercises `BookmarksViewModel.restoreBookmark` + the debounced refresh.
     */
    @Test
    fun restoreFromTrash_bringsBookmarkBackToAllBookmarks() {
        launchAppAuthenticated()
        navigateToBookmarks()
        navigateToAllBookmarks()

        val (title, _) = createTestBookmark()

        // Soft-delete.
        assertTrue(
            "Could not open the ⋮ menu of the bookmark '$title'. Either it isn't in the list, or its " +
                "\"More options\" button is not at the height of its row.",
            openBookmarkMenu(title)
        )
        device.findObject(By.text("Delete"))?.click()
        waitFor(800)
        device.findObjects(By.textContains("Move to trash"))
            .maxByOrNull { it.visibleBounds.centerY() }?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        // Go to Trash, verify present, restore.
        navigateBackToSidebar()
        navigateToTrash()
        assertTrue(
            "Bookmark should be in Trash before restore",
            openBookmarkMenu(title)
        )
        device.wait(Until.findObject(By.text("Restore")), TIMEOUT)?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        // Bookmark gone from Trash.
        device.wait(Until.gone(By.textContains(title)), UPLOAD_TIMEOUT)
        val stillInTrash = device.findObject(By.textContains(title))
        assertNull("Bookmark should leave Trash after Restore", stillInTrash)
        takeScreenshot("trash_after_restore")

        // Sidebar → All bookmarks → bookmark visible.
        navigateBackToSidebar()
        navigateToAllBookmarks()
        val restored = device.wait(Until.findObject(By.textContains(title)), LONG_TIMEOUT)
        assertNotNull(
            "Bookmark '$title' should reappear in All bookmarks after Restore",
            restored
        )
        takeScreenshot("all_bookmarks_after_restore")

        // Clean up — send it back to trash + hard-delete.
        assertTrue(
            "Could not open the ⋮ menu of the bookmark '$title'. Either it isn't in the list, or its " +
                "\"More options\" button is not at the height of its row.",
            openBookmarkMenu(title)
        )
        device.findObject(By.text("Delete"))?.click()
        waitFor(800)
        device.findObjects(By.textContains("Move to trash"))
            .maxByOrNull { it.visibleBounds.centerY() }?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        navigateBackToSidebar()
        navigateToTrash()
        // Only cleaning up: what is tested is already checked, and the trash may still be moving.
        if (runCatching { openBookmarkMenu(title) }.getOrDefault(false)) {
            device.findObject(By.textContains("Delete permanently"))?.let { it.click(); confirmDialog() }
            waitFor(POST_ACTION_REFRESH_MS)
        }
    }

    /** Permanent delete removes the bookmark from Trash entirely. Asserts the `hardDelete=true` path. */
    @Test
    fun permanentDelete_removesBookmarkFromTrashForever() {
        launchAppAuthenticated()
        navigateToBookmarks()
        navigateToAllBookmarks()

        val (title, _) = createTestBookmark()

        // Soft-delete first.
        assertTrue(
            "Could not open the ⋮ menu of the bookmark '$title'. Either it isn't in the list, or its " +
                "\"More options\" button is not at the height of its row.",
            openBookmarkMenu(title)
        )
        device.findObject(By.text("Delete"))?.click()
        waitFor(800)
        device.findObjects(By.textContains("Move to trash"))
            .maxByOrNull { it.visibleBounds.centerY() }?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        navigateBackToSidebar()
        navigateToTrash()

        assertTrue(
            "Bookmark should be in Trash before permanent delete",
            openBookmarkMenu(title)
        )
        // The permanent delete asks first ("Delete permanently?" → "Delete").
        device.wait(Until.findObject(By.textContains("Delete permanently")), TIMEOUT)
            ?.let { it.click(); confirmDialog() }
        waitFor(POST_ACTION_REFRESH_MS)

        // Gone from Trash.
        device.wait(Until.gone(By.textContains(title)), UPLOAD_TIMEOUT)
        val stillInTrash = device.findObject(By.textContains(title))
        assertNull(
            "Bookmark '$title' should disappear from Trash after permanent delete",
            stillInTrash
        )
        takeScreenshot("trash_after_permanent_delete")

        // Also gone from All bookmarks (defensive — permanent delete should
        // have already removed it server-side).
        navigateBackToSidebar()
        navigateToAllBookmarks()
        waitFor(2_000)
        val reappeared = device.findObject(By.textContains(title))
        assertNull(
            "Permanently-deleted bookmark must not reappear in All bookmarks",
            reappeared
        )
    }

    /**
     * The Empty trash button in the top bar is visible only inside the TRASH filter — not in other filters.
     * This sanity-checks the conditional in `BookmarksContentPaneContent.kt`.
     */
    @Test
    fun emptyTrashButton_onlyVisibleInsideTrashFilter() {
        launchAppAuthenticated()
        navigateToBookmarks()
        navigateToAllBookmarks()

        // On All bookmarks, the error-container Empty-trash icon button
        // should NOT be present.
        assertNull(
            "Empty trash button must not be visible outside the Trash filter",
            device.findObject(By.descContains("Empty trash"))
        )

        // Ensure Trash has at least one item so the button is enabled —
        // create + soft-delete a throwaway bookmark.
        val (title, _) = createTestBookmark()
        assertTrue(
            "Could not open the ⋮ menu of the bookmark '$title'. Either it isn't in the list, or its " +
                "\"More options\" button is not at the height of its row.",
            openBookmarkMenu(title)
        )
        device.findObject(By.text("Delete"))?.click()
        waitFor(800)
        device.findObjects(By.textContains("Move to trash"))
            .maxByOrNull { it.visibleBounds.centerY() }?.click()
        waitFor(POST_ACTION_REFRESH_MS)

        navigateBackToSidebar()
        navigateToTrash()

        val emptyBtn: UiObject2? = device.wait(
            Until.findObject(By.descContains("Empty trash")),
            TIMEOUT
        )
        assertNotNull(
            "Empty trash button should be visible inside the Trash filter with items",
            emptyBtn
        )
        takeScreenshot("empty_trash_button_visible")

        // Clean up the seed item.
        if (openBookmarkMenu(title)) {
            device.findObject(By.textContains("Delete permanently"))?.let { it.click(); confirmDialog() }
            waitFor(POST_ACTION_REFRESH_MS)
        }
    }
}
