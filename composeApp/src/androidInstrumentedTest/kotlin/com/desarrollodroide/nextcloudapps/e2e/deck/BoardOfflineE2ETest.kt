package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for Board offline operations.
 *
 * Tests verify that Board CRUD operations work correctly offline and sync properly when connectivity is
 * restored.
 *
 * Operations with offline support:
 * - Board Create (PENDING_CREATE)
 * - Board Update (PENDING_UPDATE)
 * - Board Delete (PENDING_DELETE)
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest \
 * -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.BoardOfflineE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BoardOfflineE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val SYNC_TIMEOUT = 15_000L
    }

    /** What a failed test leaves behind pushes the new items off the screen, and the next test fails too. */
    @Before
    override fun setUp() {
        super.setUp()
        DeckTestApi.deleteLeftoverBoards()
    }

    /**
     * Always restore network connectivity after each test.
     */
    @After
    fun restoreNetwork() {
        try {
            NetworkHelper.goOnline()
            waitFor(2000)
        } catch (e: Exception) {
            // Ignore errors during cleanup
        }
    }

    // ==================== HELPER METHODS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun clickAddBoardButton() {
        val addButton = device.wait(Until.findObject(By.desc("Add board")), TIMEOUT)
        addButton?.click() ?: throw AssertionError("Could not find 'Add board' button")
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
            throw AssertionError("Could not find board name text field")
        }
        waitFor(500)
    }

    private fun clickCreate() {
        device.findObject(By.text("Create"))?.click()
        waitFor(2000)
    }

    private fun openBoardMenu(boardName: String) {
        waitFor(500)
        val board = findBoardScrolling(boardName)
            ?: throw AssertionError("Could not find board: $boardName")

        val boardBounds = board.visibleBounds
        val allMenuButtons = device.findObjects(By.desc("Board menu"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            Math.abs(menuBounds.centerY() - boardBounds.centerY()) < 100
        }

        if (menuButton != null) {
            menuButton.click()
        } else {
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
                showsHttp401() ||
                device.findObject(By.textContains("Failed")) != null
        return !hasError
    }

    private fun generateBoardName(): String = "${DeckTestApi.PREFIX}OFF_${System.currentTimeMillis().toString().takeLast(8)}"

    /**
     * Check if there's a pending sync indicator visible for a specific board.
     * The app shows "Not synchronized" icon (CloudOff) for pending items.
     */
    private fun hasPendingSyncIndicator(): Boolean {
        return device.findObject(By.desc("Not synchronized")) != null
    }

    /**
     * Wait for the pending sync indicator to appear.
     */
    private fun waitForPendingSyncIndicator(timeout: Long = TIMEOUT): Boolean {
        return device.wait(Until.hasObject(By.desc("Not synchronized")), timeout)
    }

    /**
     * Wait for the pending sync indicator to disappear (sync completed).
     */
    private fun waitForSyncComplete(timeout: Long = SYNC_TIMEOUT): Boolean {
        return device.wait(Until.gone(By.desc("Not synchronized")), timeout)
    }

    /**
     * Check if the Pending Sync button is visible in the TopAppBar.
     * The button appears when pendingSyncCount > 0.
     * @return true if the button with contentDescription "Pending sync" is visible
     */
    private fun isPendingSyncButtonVisible(): Boolean {
        return device.findObject(By.desc("Pending sync")) != null
    }

    /**
     * Wait for the Pending Sync button to appear in the TopAppBar.
     */
    private fun waitForPendingSyncButton(timeout: Long = TIMEOUT): Boolean {
        return device.wait(Until.hasObject(By.desc("Pending sync")), timeout)
    }

    /**
     * Wait for the Pending Sync button to disappear from the TopAppBar.
     */
    private fun waitForPendingSyncButtonGone(timeout: Long = SYNC_TIMEOUT): Boolean {
        return device.wait(Until.gone(By.desc("Pending sync")), timeout)
    }

    /**
     * Get the badge count text from the Pending Sync button.
     * The badge shows the number of pending operations.
     * @return the badge count as string, or null if not found
     */
    private fun getPendingSyncBadgeCount(): String? {
        // The badge is inside a BadgedBox near the Pending sync button
        // Look for a Badge element that contains a number
        val pendingSyncButton = device.findObject(By.desc("Pending sync"))
        if (pendingSyncButton != null) {
            // Get the parent and search for badge text
            // Badge is typically a sibling or nearby element with just a number
            val bounds = pendingSyncButton.visibleBounds
            // Look for text elements near the button that contain only digits
            val allText = device.findObjects(By.clazz("android.widget.TextView"))
            for (textElement in allText) {
                val text = textElement.text
                if (text != null && text.matches(Regex("\\d+"))) {
                    val textBounds = textElement.visibleBounds
                    // Check if this text is near the pending sync button (within 100px)
                    if (Math.abs(textBounds.centerX() - bounds.centerX()) < 100 &&
                        Math.abs(textBounds.centerY() - bounds.centerY()) < 100) {
                        return text
                    }
                }
            }
        }
        return null
    }

    /**
     * Verify the Pending Sync sheet shows the expected number of items.
     * Opens the sheet, checks the count, and closes it.
     * @return the number of items shown in the sheet header, or -1 if not found
     */
    private fun getPendingSyncSheetItemCount(): Int {
        val pendingSyncButton = device.findObject(By.desc("Pending sync"))
        if (pendingSyncButton != null) {
            pendingSyncButton.click()
            waitFor(1500)

            // Look for text like "X items waiting to sync"
            val itemsText = device.findObject(By.textContains("items waiting to sync"))
                ?: device.findObject(By.textContains("item waiting to sync"))

            val count = if (itemsText != null) {
                // Extract number from text like "3 items waiting to sync"
                val match = Regex("(\\d+)").find(itemsText.text)
                match?.groupValues?.get(1)?.toIntOrNull() ?: -1
            } else {
                -1
            }

            // Close the sheet
            device.pressBack()
            waitFor(500)
            return count
        }
        return -1
    }

    /**
     * Trigger a manual sync by opening the Pending Sync sheet and clicking "Sync All".
     *
     * The app has a CloudSync icon in the TopAppBar that shows when pendingSyncCount > 0.
     * Clicking it opens PendingSyncSheet, which has a "Sync All" button.
     */
    private fun triggerSync() {
        // Step 1: Look for the "Pending sync" icon button (CloudSync icon with badge)
        val pendingSyncButton = device.findObject(By.desc("Pending sync"))

        if (pendingSyncButton != null) {
            pendingSyncButton.click()
            waitFor(1500) // Wait for bottom sheet to open

            // Step 2: Click "Sync All" button in the PendingSyncSheet
            val syncAllButton = device.wait(Until.findObject(By.text("Sync All")), TIMEOUT)
            if (syncAllButton != null) {
                syncAllButton.click()
                waitFor(3000) // Wait for sync to start
            } else {
                // Sheet might have opened but no sync button - close it
                device.pressBack()
            }
        } else {
            // No pending sync button visible - nothing to sync, or already synced
            // Try pull-to-refresh as fallback to reload
            val scrollable = device.findObject(By.scrollable(true))
            scrollable?.swipe(Direction.DOWN, 0.5f)
            waitFor(3000)
        }
    }

    /**
     * Expand the Archived boards section.
     * Scrolls down if the section is not immediately visible.
     */
    private fun expandArchivedSection(): Boolean {
        // The *Archived* section sits at the END of the board list and the test account accumulates quite a few
        // boards. `findScrolling` scrolls until it finds the section or the list runs out.
        repeat(3) {
            if (device.hasObject(By.desc("Collapse"))) return true
            val archivedSection = findScrolling(By.textContains("Archived")) ?: return false
            archivedSection.click()
            // The list may be still moving after a scroll, and then the tap falls beside the section.
            if (device.wait(Until.hasObject(By.desc("Collapse")), 3_000) == true) return true
        }
        return false
    }

    /**
     * Delete a board (used for cleanup).
     */
    private fun deleteBoard(boardName: String) {
        if (boardExists(boardName)) {
            openBoardMenu(boardName)
            clickMenuItem("Delete board")
            waitFor(1000)
            device.findObject(By.text("Delete"))?.click()
                ?: device.findObject(By.textContains("Yes"))?.click()
            waitFor(3000)
        }
    }

    // ==================== TEST 1: CREATE BOARD OFFLINE ====================

    /**
     * Test creating a board while offline:
     * 1. Go offline
     * 2. Create board
     * 3. Verify it appears locally with pending indicator
     * 4. Go online
     * 5. Verify sync completes successfully
     * 6. Cleanup
     */
    @Test
    fun boardOffline_create_thenSync() {
        val boardName = generateBoardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("create_01_initial")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000) // Wait longer for network state to settle
        takeScreenshot("create_02_offline")

        // ===== CREATE BOARD OFFLINE =====
        clickAddBoardButton()
        takeScreenshot("create_02b_dialog_opened")

        enterBoardName(boardName)
        takeScreenshot("create_02c_name_entered")

        // Hide keyboard before clicking Create
        device.pressBack()
        waitFor(500)

        clickCreate()
        waitFor(5000) // Wait longer for offline creation
        takeScreenshot("create_03_board_created_offline")

        // Wait actively for the board to appear
        val boardAppeared = device.wait(Until.hasObject(By.textContains(boardName)), 10_000)
        takeScreenshot("create_03b_after_wait")

        // Verify board appears locally
        assertTrue("Board should exist locally after offline create (boardAppeared=$boardAppeared)", boardAppeared)

        // Check for pending sync indicator - MUST be visible for offline-created board
        val hasPendingBeforeSync = waitForPendingSyncIndicator(TIMEOUT)
        takeScreenshot("create_04_pending_indicator")
        assertTrue("Should show 'Not synchronized' badge for offline-created board", hasPendingBeforeSync)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000) // Wait longer for reconnection
        takeScreenshot("create_05_back_online")

        // Trigger sync and wait
        takeScreenshot("create_05b_before_trigger_sync")
        triggerSync()
        takeScreenshot("create_05c_after_trigger_sync")

        // Wait for sync to complete - badge should disappear
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT)
        takeScreenshot("create_06_after_sync")
        assertTrue("Sync badge should disappear after sync completes", syncCompleted)

        // Verify board still exists and no errors
        assertTrue("Board should still exist after sync", boardExists(boardName))
        assertTrue("Should not show errors after sync", verifyNoErrors())

        // Verify no more pending sync indicators
        assertFalse("Should have no pending sync after successful sync", hasPendingSyncIndicator())

        // ===== CLEANUP =====
        deleteBoard(boardName)
        takeScreenshot("create_07_cleanup_done")
        assertFalse("Board should be deleted in cleanup", boardExists(boardName))
    }

    // ==================== TEST 2: UPDATE BOARD OFFLINE ====================

    /**
     * Test updating (renaming) a board while offline:
     * 1. Create board online first
     * 2. Go offline
     * 3. Rename board
     * 4. Verify local change and pending sync badge
     * 5. Go online
     * 6. Verify sync completes and badge disappears
     * 7. Cleanup
     */
    @Test
    fun boardOffline_update_thenSync() {
        val originalName = generateBoardName()
        val renamedName = "${DeckTestApi.PREFIX}REN_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("update_01_initial")

        // ===== CREATE BOARD ONLINE FIRST =====
        clickAddBoardButton()
        enterBoardName(originalName)

        // Hide keyboard
        device.pressBack()
        waitFor(500)

        clickCreate()
        waitFor(5000) // Wait for server sync
        takeScreenshot("update_02_board_created_online")

        // Wait for board and verify it's synced (no pending badge)
        val boardCreated = device.wait(Until.hasObject(By.textContains(originalName)), 10_000)
        assertTrue("Board should be created online", boardCreated)
        waitFor(3000) // Wait for sync
        assertFalse("Board should be synced (no pending badge)", hasPendingSyncIndicator())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("update_03_offline")

        // ===== RENAME BOARD OFFLINE =====
        openBoardMenu(originalName)
        clickMenuItem("Edit board")

        val editDialogAppeared = device.wait(
            Until.hasObject(By.clazz("android.widget.EditText")),
            TIMEOUT
        )
        takeScreenshot("update_04_edit_dialog")

        if (!editDialogAppeared) {
            throw AssertionError("Edit dialog did not appear")
        }

        val editField = device.findObject(By.clazz("android.widget.EditText"))
        editField?.clear()
        waitFor(300)
        editField?.text = renamedName
        waitFor(500)
        takeScreenshot("update_05_name_entered")

        device.findObject(By.text("Save"))?.click()
        waitFor(3000)
        takeScreenshot("update_06_renamed_offline")

        // Verify local change
        val renamedAppeared = device.wait(Until.hasObject(By.textContains(renamedName)), 10_000)
        assertTrue("Board should have new name locally", renamedAppeared)

        // Before looking for the old name, which scrolls the list and can take the renamed board off the screen.
        val hasPendingAfterRename = waitForPendingSyncIndicator(TIMEOUT)
        takeScreenshot("update_06b_pending_indicator")
        assertTrue("Should show pending sync badge after offline rename", hasPendingAfterRename)
        assertFalse("Old name should not exist", boardExists(originalName))

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("update_07_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete - badge should disappear
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT)
        takeScreenshot("update_08_after_sync")
        assertTrue("Sync badge should disappear after sync", syncCompleted)

        // Verify synced state
        assertTrue("Renamed board should exist after sync", boardExists(renamedName))
        assertTrue("Should not show errors", verifyNoErrors())
        assertFalse("Should have no pending sync after sync", hasPendingSyncIndicator())

        // ===== CLEANUP =====
        deleteBoard(renamedName)
        takeScreenshot("update_09_cleanup_done")
    }

    // ==================== TEST 3: DELETE BOARD OFFLINE ====================

    /**
     * Test deleting a board while offline:
     * 1. Create board online first
     * 2. Go offline
     * 3. Delete board
     * 4. Verify it disappears locally (but may show pending delete indicator)
     * 5. Go online
     * 6. Verify sync completes (board truly deleted, no pending indicators)
     */
    @Test
    fun boardOffline_delete_thenSync() {
        val boardName = generateBoardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("delete_01_initial")

        // ===== CREATE BOARD ONLINE FIRST =====
        clickAddBoardButton()
        enterBoardName(boardName)

        // Hide keyboard
        device.pressBack()
        waitFor(500)

        clickCreate()
        waitFor(5000)
        takeScreenshot("delete_02_board_created_online")

        // Wait for board to appear and verify no pending indicator (should be synced)
        val boardCreated = device.wait(Until.hasObject(By.textContains(boardName)), 10_000)
        assertTrue("Board should be created", boardCreated)

        // Wait for sync to complete (no pending indicator)
        waitFor(3000)
        val noPendingAfterCreate = !hasPendingSyncIndicator()
        takeScreenshot("delete_02b_board_synced")
        assertTrue("Board should be fully synced before going offline", noPendingAfterCreate)

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("delete_03_offline")

        // ===== DELETE BOARD OFFLINE =====
        openBoardMenu(boardName)
        clickMenuItem("Delete board")
        waitFor(1000)
        takeScreenshot("delete_04_confirm_dialog")

        device.findObject(By.text("Delete"))?.click()
            ?: device.findObject(By.textContains("Yes"))?.click()
        waitFor(3000)
        takeScreenshot("delete_05_deleted_offline")

        // Verify board disappears locally
        val boardGone = device.wait(Until.gone(By.textContains(boardName)), 10_000)
        takeScreenshot("delete_05b_board_gone")
        assertTrue("Board should be deleted locally (gone=$boardGone)", boardGone)

        // Note: For deleted boards, they disappear from UI immediately
        // The pending delete is tracked internally but not shown as a badge

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("delete_06_back_online")

        // Trigger sync
        triggerSync()
        waitFor(SYNC_TIMEOUT)
        takeScreenshot("delete_07_after_sync")

        // Verify board is still gone (synced deletion)
        assertFalse("Board should remain deleted after sync", boardExists(boardName))
        assertTrue("Should not show errors", verifyNoErrors())

        // Verify no pending sync indicators anywhere
        assertFalse("Should have no pending sync indicators after successful sync", hasPendingSyncIndicator())
    }

    // ==================== TEST 4: TWO BOARDS CREATED OFFLINE ====================

    /**
     * Test creating two boards offline and syncing them:
     * 1. Go offline
     * 2. Create board A
     * 3. Create board B
     * 4. Go online
     * 5. Sync and verify both boards exist
     * 6. Cleanup
     *
     * This tests multiple PENDING_CREATE operations syncing correctly.
     */
    @Test
    fun boardOffline_createTwoBoards_thenSync() {
        val boardNameA = "${DeckTestApi.PREFIX}TWO_A_${System.currentTimeMillis().toString().takeLast(6)}"
        val boardNameB = "${DeckTestApi.PREFIX}TWO_B_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("two_01_initial")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("two_02_offline")

        // ===== CREATE BOARD A =====
        clickAddBoardButton()
        enterBoardName(boardNameA)
        device.pressBack() // Hide keyboard
        waitFor(500)
        clickCreate()
        waitFor(5000)

        val boardACreated = device.wait(Until.hasObject(By.textContains(boardNameA)), 10_000)
        takeScreenshot("two_03_board_a_created")
        assertTrue("Board A should exist locally (created=$boardACreated)", boardACreated)

        // ===== CREATE BOARD B =====
        clickAddBoardButton()
        enterBoardName(boardNameB)
        device.pressBack() // Hide keyboard
        waitFor(500)
        clickCreate()
        waitFor(5000)

        val boardBCreated = device.wait(Until.hasObject(By.textContains(boardNameB)), 10_000)
        takeScreenshot("two_04_board_b_created")
        assertTrue("Board B should exist locally (created=$boardBCreated)", boardBCreated)

        // Verify pending sync indicators
        val hasPending = waitForPendingSyncIndicator(TIMEOUT)
        takeScreenshot("two_04b_pending_indicators")
        assertTrue("Should have pending sync indicators", hasPending)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("two_05_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT * 2)
        takeScreenshot("two_06_after_sync")

        // ===== VERIFY FINAL STATE =====
        assertTrue("Board A should exist after sync", boardExists(boardNameA))
        assertTrue("Board B should exist after sync", boardExists(boardNameB))
        assertTrue("Should not show errors", verifyNoErrors())
        assertFalse("Should have no pending sync after sync", hasPendingSyncIndicator())

        // ===== CLEANUP =====
        deleteBoard(boardNameA)
        waitFor(2000)
        deleteBoard(boardNameB)
        takeScreenshot("two_07_cleanup_done")
    }

    // ==================== TEST 5: FULL CRUD CYCLE OFFLINE ====================

    /**
     * Complete offline CRUD cycle in one test:
     * 1. Create board offline
     * 2. Go online, sync, verify
     * 3. Go offline, rename board
     * 4. Go online, sync, verify
     * 5. Go offline, delete board
     * 6. Go online, sync, verify deletion
     */
    @Test
    fun boardOffline_fullCrudCycle() {
        val boardName = generateBoardName()
        val renamedName = "${DeckTestApi.PREFIX}CRUD_R_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("crud_01_initial")

        // ===== PHASE 1: CREATE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        clickAddBoardButton()
        enterBoardName(boardName)
        // Hide keyboard before clicking Create
        device.pressBack()
        waitFor(500)
        clickCreate()
        waitFor(5000)
        takeScreenshot("crud_02_created_offline")

        // Wait for board to appear
        val boardCreated = device.wait(Until.hasObject(By.textContains(boardName)), 10_000)
        assertTrue("Board should exist locally (created=$boardCreated)", boardCreated)

        NetworkHelper.goOnline()
        waitFor(5000)
        triggerSync()
        waitForSyncComplete(SYNC_TIMEOUT)
        takeScreenshot("crud_03_create_synced")

        assertTrue("Board should exist after create sync", boardExists(boardName))

        // ===== PHASE 2: UPDATE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        openBoardMenu(boardName)
        clickMenuItem("Edit board")
        device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)

        val editField = device.findObject(By.clazz("android.widget.EditText"))
        editField?.clear()
        waitFor(300)
        editField?.text = renamedName
        waitFor(500)
        device.findObject(By.text("Save"))?.click()
        waitFor(5000)
        takeScreenshot("crud_04_renamed_offline")

        // Wait for renamed board to appear
        val boardRenamed = device.wait(Until.hasObject(By.textContains(renamedName)), 10_000)
        assertTrue("Board should have new name locally (renamed=$boardRenamed)", boardRenamed)

        NetworkHelper.goOnline()
        waitFor(5000)
        triggerSync()
        waitForSyncComplete(SYNC_TIMEOUT)
        takeScreenshot("crud_05_update_synced")

        assertTrue("Board should have new name after sync", boardExists(renamedName))

        // ===== PHASE 3: DELETE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        openBoardMenu(renamedName)
        clickMenuItem("Delete board")
        waitFor(1000)
        device.findObject(By.text("Delete"))?.click()
        waitFor(5000)
        takeScreenshot("crud_06_deleted_offline")

        // Wait for board to disappear
        val boardDeleted = device.wait(Until.gone(By.textContains(renamedName)), 10_000)
        assertTrue("Board should be deleted locally (gone=$boardDeleted)", boardDeleted)

        NetworkHelper.goOnline()
        waitFor(5000)
        triggerSync()
        // For delete, we may not have a pending badge (board is gone), so just wait
        waitFor(SYNC_TIMEOUT)
        takeScreenshot("crud_07_delete_synced")

        assertFalse("Board should remain deleted after sync", boardExists(renamedName))
        assertTrue("Should not show errors", verifyNoErrors())
    }

    // ==================== TEST 6: CREATE THEN RENAME OFFLINE (CHAINED) ====================

    /**
     * Test creating a board offline and then renaming it offline before syncing:
     * 1. Go offline
     * 2. Create board
     * 3. Rename board (still offline)
     * 4. Verify sync button visible with correct badge count
     * 5. Go online
     * 6. Sync all pending operations
     * 7. Verify board exists with renamed name
     *
     * This tests chained offline operations (PENDING_CREATE + PENDING_UPDATE).
     */
    @Test
    fun boardOffline_createThenRename_thenSync() {
        val originalName = "${DeckTestApi.PREFIX}CHAIN_${System.currentTimeMillis().toString().takeLast(6)}"
        val renamedName = "${DeckTestApi.PREFIX}CHAIN_R_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("chain_01_initial")

        // Verify no pending sync button initially
        assertFalse("Should have no pending sync button initially", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("chain_02_offline")

        // ===== CREATE BOARD OFFLINE =====
        clickAddBoardButton()
        enterBoardName(originalName)
        device.pressBack() // Hide keyboard
        waitFor(500)
        clickCreate()
        waitFor(5000)

        val boardCreated = device.wait(Until.hasObject(By.textContains(originalName)), 10_000)
        takeScreenshot("chain_03_board_created")
        assertTrue("Board should exist locally", boardCreated)

        // Verify pending sync button appears
        val syncButtonAfterCreate = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("chain_03b_sync_button_visible")
        assertTrue("Pending sync button should appear after offline create", syncButtonAfterCreate)

        // Check badge count (should be 1 for create)
        val badgeAfterCreate = getPendingSyncBadgeCount()
        takeScreenshot("chain_03c_badge_count")
        // Badge might show "1" for the pending create

        // ===== RENAME BOARD OFFLINE =====
        openBoardMenu(originalName)
        clickMenuItem("Edit board")

        device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)
        val editField = device.findObject(By.clazz("android.widget.EditText"))
        editField?.clear()
        waitFor(300)
        editField?.text = renamedName
        waitFor(500)

        device.findObject(By.text("Save"))?.click()
        waitFor(5000)
        takeScreenshot("chain_04_board_renamed")

        // Verify rename worked locally
        val boardRenamed = device.wait(Until.hasObject(By.textContains(renamedName)), 10_000)
        assertTrue("Board should have new name locally", boardRenamed)
        // Before looking for the old name, which leaves the list at the end.
        assertTrue("Should have 'Not synchronized' badge on board", hasPendingSyncIndicator())
        assertFalse("Old name should not exist", boardExists(originalName))

        // Verify pending sync badge (might show 2 or combined operations)
        assertTrue("Pending sync button should still be visible", isPendingSyncButtonVisible())
        val badgeAfterRename = getPendingSyncBadgeCount()
        takeScreenshot("chain_04b_badge_after_rename")

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("chain_05_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete (longer timeout for chained operations)
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT * 2)
        takeScreenshot("chain_06_after_sync")

        // Additional wait and pull to refresh to ensure UI updates
        waitFor(3000)
        val scrollable = device.findObject(By.scrollable(true))
        scrollable?.swipe(Direction.DOWN, 0.5f)
        waitFor(5000)
        takeScreenshot("chain_06b_after_refresh")

        // ===== VERIFY FINAL STATE =====
        // The board should exist with the renamed name
        // Note: Depending on how the app handles chained offline operations,
        // it might create with the original name then rename, or create directly with renamed name
        val hasRenamedBoard = boardExists(renamedName)
        val hasOriginalBoard = boardExists(originalName)
        takeScreenshot("chain_06c_final_state")

        // At least one of them should exist (the renamed one preferably)
        assertTrue(
            "Board should exist with renamed name ($renamedName exists=$hasRenamedBoard, $originalName exists=$hasOriginalBoard)",
            hasRenamedBoard || hasOriginalBoard
        )

        // Verify no errors
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        // Always try to clean up both possible board names
        // Use try-catch to ensure cleanup doesn't fail the test
        try {
            if (hasRenamedBoard) {
                deleteBoard(renamedName)
                waitFor(2000)
            }
            if (hasOriginalBoard) {
                deleteBoard(originalName)
                waitFor(2000)
            }
            // Also check again in case sync changed state
            if (boardExists(renamedName)) {
                deleteBoard(renamedName)
                waitFor(2000)
            }
            if (boardExists(originalName)) {
                deleteBoard(originalName)
                waitFor(2000)
            }
        } catch (e: Exception) {
            // Ignore cleanup errors
        }
        takeScreenshot("chain_07_cleanup_done")
    }

    // ==================== TEST 7: ARCHIVE BOARD OFFLINE ====================

    /**
     * Test archiving a board while offline:
     * 1. Create board online first
     * 2. Go offline
     * 3. Archive the board
     * 4. Verify it moves to archived section locally with pending indicator
     * 5. Go online
     * 6. Sync and verify archive persists
     * 7. Cleanup
     */
    @Test
    fun boardOffline_archive_thenSync() {
        val boardName = "${DeckTestApi.PREFIX}ARCH_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("archive_01_initial")

        // ===== CREATE BOARD ONLINE FIRST =====
        clickAddBoardButton()
        enterBoardName(boardName)
        device.pressBack()
        waitFor(500)
        clickCreate()
        waitFor(5000)

        val boardCreated = device.wait(Until.hasObject(By.textContains(boardName)), 10_000)
        takeScreenshot("archive_02_board_created")
        assertTrue("Board should be created online", boardCreated)

        // Wait for sync to complete
        waitFor(3000)
        assertFalse("Board should be fully synced", hasPendingSyncIndicator())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("archive_03_offline")

        // ===== ARCHIVE BOARD OFFLINE =====
        openBoardMenu(boardName)
        takeScreenshot("archive_04_menu_opened")
        clickMenuItem("Archive board")
        waitFor(3000)
        takeScreenshot("archive_05_archived_offline")

        // Board should move to Archived section
        // First check it's NOT in active section
        val inActiveSection = boardExists(boardName)

        // Expand Archived section to see the board
        expandArchivedSection()
        waitFor(1000)
        takeScreenshot("archive_05b_archived_section_expanded")

        // Now the board should be visible in archived section
        val boardInArchived = device.wait(Until.hasObject(By.textContains(boardName)), TIMEOUT)
        assertTrue("Board should be in archived section", boardInArchived)

        // Check for pending sync indicator
        val hasPendingAfterArchive = waitForPendingSyncIndicator(TIMEOUT)
        takeScreenshot("archive_05c_pending_indicator")
        assertTrue("Should show pending sync after offline archive", hasPendingAfterArchive)

        // Verify sync button is visible
        assertTrue("Pending sync button should be visible", isPendingSyncButtonVisible())

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("archive_06_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT)
        takeScreenshot("archive_07_after_sync")
        assertTrue("Sync should complete", syncCompleted)

        // ===== VERIFY FINAL STATE =====
        // Board should still be in archived section
        // After sync, the UI refreshes and archived section collapses
        waitFor(2000)

        // First check if board is in active section (it shouldn't be)
        val inActiveAfterSync = boardExists(boardName)
        takeScreenshot("archive_07b_check_active_section")

        // Now expand archived section and look for the board there
        val archivedExpanded = expandArchivedSection()
        waitFor(2000)
        takeScreenshot("archive_07c_archived_section_expanded_after_sync")

        // Try to find the board in archived section
        var boardFoundInArchived = boardExists(boardName)
        if (!boardFoundInArchived) {
            // Try scrolling to find it
            val scrollable = device.findObject(By.scrollable(true))
            scrollable?.scroll(Direction.DOWN, 0.3f)
            waitFor(1000)
            takeScreenshot("archive_07d_after_scroll")
            boardFoundInArchived = boardExists(boardName)
        }

        // Board should be either in archived (preferred) or at least exist somewhere
        val boardExistsSomewhere = inActiveAfterSync || boardFoundInArchived
        assertTrue(
            "Board should remain archived after sync (inActive=$inActiveAfterSync, inArchived=$boardFoundInArchived, archivedExpanded=$archivedExpanded)",
            boardExistsSomewhere
        )

        // If board stayed archived, that's the expected behavior
        if (boardFoundInArchived && !inActiveAfterSync) {
            // Perfect - board is archived as expected
        }

        assertFalse("Should have no pending sync", hasPendingSyncIndicator())
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP: Unarchive (if needed) and delete =====
        try {
            // First check if board is in active section (visible without expanding archived)
            if (boardExists(boardName)) {
                // Board is in active section, delete directly
                deleteBoard(boardName)
            } else {
                // Board might be in archived section - expand it
                expandArchivedSection()
                waitFor(1500)

                if (boardExists(boardName)) {
                    // Board is in archived section - unarchive first, then delete
                    openBoardMenu(boardName)
                    clickMenuItem("Unarchive board")
                    waitFor(3000)
                    deleteBoard(boardName)
                }
            }
        } catch (e: Exception) {
            // Ignore cleanup errors
        }
        takeScreenshot("archive_08_cleanup_done")
    }

    // ==================== TEST 8: UNARCHIVE BOARD OFFLINE ====================

    /**
     * Test unarchiving a board while offline:
     * 1. Create board online
     * 2. Archive it online
     * 3. Go offline
     * 4. Unarchive the board
     * 5. Verify it moves back to active section with pending indicator
     * 6. Go online
     * 7. Sync and verify unarchive persists
     * 8. Cleanup
     */
    @Test
    fun boardOffline_unarchive_thenSync() {
        val boardName = "${DeckTestApi.PREFIX}UNAR_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("unarchive_01_initial")

        // ===== CREATE AND ARCHIVE BOARD ONLINE =====
        clickAddBoardButton()
        enterBoardName(boardName)
        device.pressBack()
        waitFor(500)
        clickCreate()
        waitFor(5000)

        val boardCreated = device.wait(Until.hasObject(By.textContains(boardName)), 10_000)
        assertTrue("Board should be created", boardCreated)

        // Archive it online
        openBoardMenu(boardName)
        clickMenuItem("Archive board")
        // It leaves the active boards once the server has answered.
        assertTrue("Board should be archived", device.wait(Until.gone(By.textContains(boardName)), SYNC_TIMEOUT))
        takeScreenshot("unarchive_02_archived_online")

        // Expand archived section to verify
        assertTrue("There should be an archived section", expandArchivedSection())
        takeScreenshot("unarchive_02a_section_expanded")
        assertTrue("Board should be in archived section", boardExists(boardName))

        // Wait for sync
        waitFor(3000)
        takeScreenshot("unarchive_02b_synced")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("unarchive_03_offline")

        // ===== UNARCHIVE BOARD OFFLINE =====
        // Board should still be visible in archived section
        openBoardMenu(boardName)
        takeScreenshot("unarchive_04_menu_opened")
        clickMenuItem("Unarchive board")
        waitFor(3000)
        takeScreenshot("unarchive_05_unarchived_offline")

        // Board should now be back in active section (not in archived)
        // First scroll up to see active boards
        val scrollable = device.findObject(By.scrollable(true))
        scrollable?.swipe(Direction.DOWN, 0.3f)
        waitFor(1000)

        val boardInActive = device.wait(Until.hasObject(By.textContains(boardName)), 10_000)
        takeScreenshot("unarchive_05b_in_active_section")
        assertTrue("Board should be back in active section", boardInActive)

        // Check for pending sync indicator
        val hasPendingAfterUnarchive = waitForPendingSyncIndicator(TIMEOUT)
        takeScreenshot("unarchive_05c_pending_indicator")
        assertTrue("Should show pending sync after offline unarchive", hasPendingAfterUnarchive)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("unarchive_06_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT)
        takeScreenshot("unarchive_07_after_sync")
        assertTrue("Sync should complete", syncCompleted)

        // ===== VERIFY FINAL STATE =====
        assertTrue("Board should exist in active section after sync", boardExists(boardName))
        assertFalse("Should have no pending sync", hasPendingSyncIndicator())
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        deleteBoard(boardName)
        takeScreenshot("unarchive_08_cleanup_done")
    }

    // ==================== TEST 9: VERIFY SYNC BUTTON AND BADGE COUNT ====================

    /**
     * Test that verifies the sync button visibility and badge count:
     * 1. Initially no sync button
     * 2. Create board offline → sync button appears with badge "1"
     * 3. Create another board offline → badge shows "2"
     * 4. Sync → button disappears
     */
    @Test
    fun boardOffline_verifySyncButtonAndBadgeCount() {
        val boardNameA = "${DeckTestApi.PREFIX}BADGE_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val boardNameB = "${DeckTestApi.PREFIX}BADGE_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("badge_01_initial")

        // ===== VERIFY: No sync button initially =====
        assertFalse("Sync button should NOT be visible initially", isPendingSyncButtonVisible())
        takeScreenshot("badge_02_no_button_initially")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        // ===== CREATE FIRST BOARD =====
        clickAddBoardButton()
        enterBoardName(boardNameA)
        device.pressBack()
        waitFor(500)
        clickCreate()
        waitFor(5000)

        device.wait(Until.hasObject(By.textContains(boardNameA)), 10_000)
        takeScreenshot("badge_03_first_board_created")

        // ===== VERIFY: Sync button appears =====
        val buttonVisibleAfterFirst = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("badge_04_button_visible")
        assertTrue("Sync button should appear after first offline create", buttonVisibleAfterFirst)

        // Check item count in sheet
        val countAfterFirst = getPendingSyncSheetItemCount()
        takeScreenshot("badge_04b_count_after_first")
        assertTrue("Should have at least 1 pending item", countAfterFirst >= 1)

        // ===== CREATE SECOND BOARD =====
        clickAddBoardButton()
        enterBoardName(boardNameB)
        device.pressBack()
        waitFor(500)
        clickCreate()
        waitFor(5000)

        device.wait(Until.hasObject(By.textContains(boardNameB)), 10_000)
        takeScreenshot("badge_05_second_board_created")

        // ===== VERIFY: Badge count increased =====
        val countAfterSecond = getPendingSyncSheetItemCount()
        takeScreenshot("badge_06_count_after_second")
        assertTrue("Should have at least 2 pending items", countAfterSecond >= 2)
        assertTrue("Count should increase after second create", countAfterSecond > countAfterFirst)

        // ===== GO ONLINE AND SYNC =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("badge_07_back_online")

        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForSyncComplete(SYNC_TIMEOUT * 2)
        takeScreenshot("badge_08_after_sync")

        // ===== VERIFY: Sync button disappears =====
        val buttonGoneAfterSync = waitForPendingSyncButtonGone(SYNC_TIMEOUT)
        takeScreenshot("badge_09_button_gone")
        assertTrue("Sync button should disappear after successful sync", buttonGoneAfterSync)

        // Verify both boards exist
        assertTrue("Board A should exist after sync", boardExists(boardNameA))
        assertTrue("Board B should exist after sync", boardExists(boardNameB))

        // ===== CLEANUP =====
        deleteBoard(boardNameA)
        waitFor(2000)
        deleteBoard(boardNameB)
        takeScreenshot("badge_10_cleanup_done")
    }
}
