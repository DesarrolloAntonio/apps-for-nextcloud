package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * E2E tests for Board CRUD operations.
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest --tests "*BoardE2ETest*"
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BoardE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
    }

    /** What a failed test leaves behind pushes the new items off the screen, and the next test fails too. */
    @Before
    override fun setUp() {
        super.setUp()
        DeckTestApi.deleteLeftoverBoards()
    }

    // ==================== HELPER METHODS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun clickAddBoardButton() {
        val addButton = device.wait(Until.findObject(By.desc("Add board")), TIMEOUT)
        if (addButton != null) {
            addButton.click()
        } else {
            takeScreenshot("add_button_not_found")
            throw AssertionError("Could not find 'Add board' button")
        }
        waitFor(1000)
    }

    private fun enterBoardName(name: String) {
        device.wait(Until.findObject(By.textContains("Create New Board")), TIMEOUT)
        waitFor(500)

        val textField = device.findObject(By.clazz("android.widget.EditText"))
        if (textField != null) {
            textField.click()
            waitFor(300)
            textField.text = name
        } else {
            takeScreenshot("text_field_not_found")
            throw AssertionError("Could not find board name text field")
        }
        waitFor(500)
    }

    private fun clickCreate() {
        device.findObject(By.text("Create"))?.click()
        waitFor(2000)
    }

    private fun clickCancel() {
        device.findObject(By.text("Cancel"))?.click()
        waitFor(500)
    }

    private fun openBoardMenu(boardName: String) {
        // Wait for UI to settle
        waitFor(500)

        // Find the board by name
        val board = findBoardScrolling(boardName)

        if (board == null) {
            takeScreenshot("board_not_found_$boardName")
            throw AssertionError("Could not find board: $boardName")
        }

        // Get the bounds of the board text to find menu button in same row
        val boardBounds = board.visibleBounds

        // Find any "Board menu" button that's on the same vertical level
        val allMenuButtons = device.findObjects(By.desc("Board menu"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            // Check if menu button is roughly on the same row (within 100px vertically)
            Math.abs(menuBounds.centerY() - boardBounds.centerY()) < 100
        }

        if (menuButton != null) {
            menuButton.click()
        } else {
            // Fallback: long press on the board
            board.longClick()
        }
        waitFor(1000)
    }

    private fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    private fun boardExists(boardName: String): Boolean {
        waitFor(500)
        return findBoardScrolling(boardName) != null
    }

    private fun verifyNoErrors(): Boolean {
        val hasError = device.findObject(By.textContains("Something went wrong")) != null ||
                device.findObject(By.textContains("Unauthorized")) != null ||
                showsHttp401()
        return !hasError
    }

    private fun generateBoardName(): String = "${DeckTestApi.PREFIX}E2E_${UUID.randomUUID().toString().take(8)}"

    // ==================== ONLINE TEST: FULL BOARD CRUD FLOW ====================

    /**
     * Complete board lifecycle test:
     * 1. Create board
     * 2. Show details
     * 3. Rename board
     * 4. Clone board
     * 5. Archive board
     * 6. Unarchive board
     * 7. Delete both boards
     */
    @Test
    fun boardFullCrudFlow_online() {
        val boardName = generateBoardName()
        // Use shorter name to avoid UI truncation issues
        val renamedName = "${DeckTestApi.PREFIX}REN_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        assertTrue("Should not show errors initially", verifyNoErrors())
        takeScreenshot("01_initial_board_list")

        // ===== 1. CREATE BOARD =====
        clickAddBoardButton()
        enterBoardName(boardName)
        clickCreate()
        waitFor(3000)
        takeScreenshot("02_board_created")

        assertTrue("Board should appear after creation", boardExists(boardName))

        // ===== 2. SHOW DETAILS =====
        openBoardMenu(boardName)
        clickMenuItem("Show details")
        waitFor(1000)
        takeScreenshot("03_details_shown")

        // Verify details dialog/sheet appeared
        val detailsVisible = device.findObject(By.textContains("members")) != null ||
                device.findObject(By.textContains("Created")) != null ||
                device.findObject(By.textContains("Modified")) != null ||
                device.findObject(By.textContains(boardName)) != null

        assertTrue("Details should be visible", detailsVisible)

        // Close details by tapping outside or close button
        // Use pressBack() on phone, or find close button
        device.findObject(By.desc("Close"))?.click()
            ?: device.findObject(By.text("Close"))?.click()
            ?: device.pressBack() // On phone, this should close the sheet

        waitFor(1000)
        takeScreenshot("04_details_closed")

        // Wait for any dialog to close and verify we're back on board list
        waitFor(500)

        // ===== 3. RENAME BOARD =====
        openBoardMenu(boardName)
        clickMenuItem("Edit board")

        // Wait for edit dialog to appear
        val editDialogAppeared = device.wait(
            Until.hasObject(By.clazz("android.widget.EditText")),
            TIMEOUT
        )
        takeScreenshot("05_edit_dialog")

        if (!editDialogAppeared) {
            throw AssertionError("Edit dialog did not appear")
        }

        val editField = device.findObject(By.clazz("android.widget.EditText"))
        if (editField != null) {
            editField.clear()
            waitFor(300)
            editField.text = renamedName
            waitFor(500)
            takeScreenshot("05b_text_entered")
        } else {
            throw AssertionError("Could not find edit text field")
        }

        // Click Save and wait for dialog to close
        device.findObject(By.text("Save"))?.click()

        // Wait for the renamed board to appear (active wait)
        val renameSucceeded = device.wait(
            Until.hasObject(By.textContains(renamedName.take(14))),
            10_000
        )
        takeScreenshot("06_after_rename")

        assertTrue("Board should have new name (looking for: ${renamedName.take(14)})", renameSucceeded)

        // ===== 4. CLONE BOARD =====
        // Find the renamed board using partial match
        openBoardMenu(renamedName.take(14))
        clickMenuItem("Clone board")

        // Wait for clone dialog
        device.wait(Until.hasObject(By.text("Clone")), TIMEOUT)
        takeScreenshot("07_clone_dialog")

        // Click Clone button
        device.findObject(By.text("Clone"))?.click()
        takeScreenshot("07b_clone_clicked")

        // Wait actively for the cloned board to appear (up to 15 seconds)
        val cloneAppeared = device.wait(
            Until.hasObject(By.textContains("(copy)")),
            15_000
        )
        takeScreenshot("07c_after_clone_wait")

        // If not found, try scrolling
        if (!cloneAppeared) {
            device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.5f)
            waitFor(1000)
            takeScreenshot("07d_after_scroll")
        }

        assertTrue("Cloned board should exist", boardExists("(copy)"))

        // Use partial name for searches (first 8 chars of renamed board)
        val searchName = renamedName.take(14)

        // ===== 5. ARCHIVE THE CLONE =====
        // Archive the clone (identified by "(copy)") instead of original
        // This makes it easier to find in the archived section
        openBoardMenu("(copy)")
        clickMenuItem("Archive board")
        waitFor(2000)
        takeScreenshot("08_after_archive")

        // After archiving, the clone moves to "Archived" section
        // The original board should still be visible in active section
        assertTrue("Original board should still be visible after archiving clone", boardExists(searchName))
        takeScreenshot("08b_original_still_visible")

        // The clone is now in archived section - must expand it to see
        // First, expand the "Archived" section
        // The archived section lives at the END of the board list, and with 31 boards in the test
        // account it never fit on screen.
        val archivedSection = findScrolling(By.textContains("Archived"))
        if (archivedSection != null) {
            archivedSection.click()
            waitFor(1500)
            takeScreenshot("09_archived_section_expanded")
        } else {
            takeScreenshot("09_no_archived_section_found")
            throw AssertionError("Archived section not found")
        }

        // Now the clone should be visible
        var cloneVisibleInArchived = boardExists("(copy)")

        // If still not visible, try scrolling
        if (!cloneVisibleInArchived) {
            device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.5f)
            waitFor(1000)
            takeScreenshot("09b_after_scroll")
            cloneVisibleInArchived = boardExists("(copy)")
        }

        // ===== 6. UNARCHIVE THE CLONE =====
        assertTrue("Clone should be visible in archived section", cloneVisibleInArchived)
        openBoardMenu("(copy)")
        takeScreenshot("09c_archived_board_menu")

        // For archived boards, the menu shows "Unarchive board"
        clickMenuItem("Unarchive board")
        waitFor(2000)
        takeScreenshot("10_after_unarchive")

        // Clone should be back in active section
        assertTrue("Clone should be back after unarchive", boardExists("(copy)"))

        // ===== 7. DELETE BOARDS (cleanup) =====
        // Delete all boards that contain renamedName or "(copy)" (original + clone)
        var deleteCount = 0

        // First delete the original board
        while (boardExists(searchName) && deleteCount < 3) {
            openBoardMenu(searchName)
            clickMenuItem("Delete board")
            waitFor(1000)
            device.findObject(By.text("Delete"))?.click()
            waitFor(2000)
            deleteCount++
            takeScreenshot("11_deleted_original_$deleteCount")
        }

        // Then delete the cloned board
        deleteCount = 0
        while (boardExists("(copy)") && deleteCount < 3) {
            openBoardMenu("(copy)")
            clickMenuItem("Delete board")
            waitFor(1000)
            device.findObject(By.text("Delete"))?.click()
            waitFor(2000)
            deleteCount++
            takeScreenshot("11_deleted_clone_$deleteCount")
        }

        takeScreenshot("12_cleanup_done")
        assertFalse("Original board should be deleted", boardExists(searchName))
        assertFalse("Cloned board should be deleted", boardExists("(copy)"))
        assertTrue("Should not show errors at end", verifyNoErrors())
    }

    // ==================== OFFLINE TEST: CREATE AND SYNC ====================

    @Test
    fun boardOfflineFlow_createAndSync() {
        val boardName = generateBoardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("offline_01_initial")

        // Go offline
        NetworkHelper.goOffline()
        waitFor(1000)
        takeScreenshot("offline_02_network_off")

        // Create board while offline
        clickAddBoardButton()
        enterBoardName(boardName)
        clickCreate()
        waitFor(2000)
        takeScreenshot("offline_03_created_offline")

        // Board should appear locally
        assertTrue("Board should exist locally", boardExists(boardName))

        // Check for pending sync indicator
        val hasPendingIndicator = device.findObject(By.desc("Not synchronized")) != null ||
                device.findObject(By.textContains("pending")) != null

        takeScreenshot("offline_04_pending_indicator")

        // Go back online
        NetworkHelper.goOnline()
        waitFor(3000)
        takeScreenshot("offline_05_back_online")

        // Trigger sync if needed (pull down or sync button)
        // The app should auto-sync, but we can try to trigger it
        device.findObject(By.desc("Sync"))?.click()
            ?: device.findObject(By.textContains("Sync"))?.click()

        waitFor(5000)
        takeScreenshot("offline_06_after_sync")

        // Board should still exist and be synced
        assertTrue("Board should still exist after sync", boardExists(boardName))
        assertTrue("Should not show errors after sync", verifyNoErrors())

        // Cleanup: delete the board
        openBoardMenu(boardName)
        clickMenuItem("Delete board")
        waitFor(1000)
        device.findObject(By.text("Delete"))?.click()
            ?: device.findObject(By.textContains("Yes"))?.click()
        waitFor(2000)
    }

    // ==================== EDGE CASE: CANCEL CREATE ====================

    @Test
    fun cancelCreateBoard_noBoardCreated() {
        val boardName = generateBoardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        clickAddBoardButton()
        enterBoardName(boardName)
        takeScreenshot("cancel_01_before")

        clickCancel()
        waitFor(1000)
        takeScreenshot("cancel_02_after")

        assertFalse("Board should NOT be created when cancelled", boardExists(boardName))
    }
}
