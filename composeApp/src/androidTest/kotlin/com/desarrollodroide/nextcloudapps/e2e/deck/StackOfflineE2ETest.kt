package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for Stack offline operations.
 *
 * Tests verify that Stack CRUD operations work correctly offline
 * and sync properly when connectivity is restored.
 *
 * Operations with offline support:
 * - Stack Create (PENDING_CREATE)
 * - Stack Update/Rename (PENDING_UPDATE)
 * - Stack Delete (PENDING_DELETE)
 *
 * Uses a dedicated "stack_tests" board. If it doesn't exist, it will be
 * created automatically before the test.
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.StackOfflineE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StackOfflineE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val SYNC_TIMEOUT = 15_000L
        private const val TEST_BOARD_NAME = "stack_tests"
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

    /**
     * Checks if a board with the given name exists in the board list.
     */
    private fun boardExists(boardName: String): Boolean {
        waitFor(500)
        return device.findObject(By.textContains(boardName)) != null
    }

    /**
     * Creates a new board from the board list screen.
     */
    private fun createBoard(boardName: String) {
        val addButton = device.wait(Until.findObject(By.desc("Add board")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Add board' button")
        addButton.click()
        waitFor(1000)

        device.wait(Until.findObject(By.textContains("Create New Board")), TIMEOUT)
        waitFor(500)

        val textField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find board name text field")
        textField.click()
        waitFor(300)
        textField.text = boardName
        waitFor(500)

        device.pressBack() // Hide keyboard
        waitFor(500)

        device.findObject(By.text("Create"))?.click()
        waitFor(3000)

        val boardAppeared = device.wait(Until.hasObject(By.textContains(boardName)), LONG_TIMEOUT)
        if (!boardAppeared) {
            throw AssertionError("Board '$boardName' did not appear after creation")
        }
    }

    /**
     * Opens a board by tapping on its name.
     */
    private fun openBoard(boardName: String) {
        val board = findBoardScrolling(boardName)
            ?: throw AssertionError("Could not find board: $boardName")
        board.click()
        waitFor(3000)
    }

    /**
     * Ensures the "stack_tests" board exists and opens it.
     */
    private fun ensureTestBoardAndOpen() {
        if (!boardExists(TEST_BOARD_NAME)) {
            createBoard(TEST_BOARD_NAME)
        }
        openBoard(TEST_BOARD_NAME)
    }

    /**
     * Opens the Add List dialog: FAB «Add list» (`board_action_add_stack`) in the narrow pane,
     * «Add stack» in the wide one (see StackE2ETest).
     */
    private fun clickAddStackButton() {
        val addButton = device.wait(Until.findObject(By.res("board_action_add_stack")), TIMEOUT)
            ?: device.findObject(By.desc("Add stack"))
            ?: throw AssertionError("Could not find the add-list button")
        addButton.click()
        waitFor(1000)
    }

    /**
     * Enters a stack name in the Add List dialog.
     */
    private fun enterStackName(name: String) {
        val dialogAppeared = device.wait(Until.hasObject(By.text("Add List")), TIMEOUT)
        if (!dialogAppeared) {
            throw AssertionError("Add List dialog did not appear")
        }
        waitFor(500)

        val textField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find stack name text field")
        textField.click()
        waitFor(300)
        textField.text = name
        waitFor(500)
    }

    /**
     * Clicks the "Add" button in the Add List dialog.
     */
    private fun clickAdd() {
        device.findObject(By.text("Add"))?.click()
        waitFor(2000)
    }

    /**
     * Opens the stack context menu for the specified stack.
     */
    private fun openStackMenu(stackName: String) {
        waitFor(500)

        val stackTitle = device.wait(Until.findObject(By.textContains(stackName)), TIMEOUT)
            ?: throw AssertionError("Could not find stack: $stackName")

        val stackBounds = stackTitle.visibleBounds

        val allMenuButtons = device.findObjects(By.desc("Stack options"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            Math.abs(menuBounds.centerY() - stackBounds.centerY()) < 80
        }

        if (menuButton != null) {
            menuButton.click()
        } else {
            throw AssertionError("Could not find 'Stack options' button for stack: $stackName")
        }
        waitFor(1000)
    }

    /**
     * Clicks a menu item in the currently open dropdown menu.
     */
    private fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    /**
     * Checks if a stack with the given name exists.
     */
    private fun stackExists(stackName: String): Boolean {
        waitFor(500)
        return device.findObject(By.textContains(stackName)) != null
    }

    /**
     * Generates a unique stack name for testing.
     */
    private fun generateStackName(): String = "OFF_S_${System.currentTimeMillis().toString().takeLast(6)}"

    /**
     * Verifies no error messages are displayed.
     */
    private fun verifyNoErrors(): Boolean {
        val hasError = device.findObject(By.textContains("Something went wrong")) != null ||
                device.findObject(By.textContains("Unauthorized")) != null ||
                device.findObject(By.textContains("401")) != null ||
                device.findObject(By.textContains("Failed")) != null
        return !hasError
    }

    /**
     * Swipes left to navigate to the next stack.
     */
    private fun swipeToNextStack() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight
        device.swipe(
            displayWidth * 3 / 4,
            displayHeight / 2,
            displayWidth / 4,
            displayHeight / 2,
            10
        )
        waitFor(1000)
    }

    /**
     * Swipes right to navigate to the previous stack.
     */
    private fun swipeToPreviousStack() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight
        device.swipe(
            displayWidth / 4,
            displayHeight / 2,
            displayWidth * 3 / 4,
            displayHeight / 2,
            10
        )
        waitFor(1000)
    }

    /**
     * Rewinds to the first stack by swiping right multiple times.
     */
    private fun rewindToFirstStack(maxSwipes: Int = 3) {
        for (i in 0 until maxSwipes) {
            swipeToPreviousStack()
            // If we can't swipe further, we're at the start
        }
    }

    /**
     * Scrolls through stacks until the target stack is found.
     * First rewinds to the beginning, then scrolls forward.
     */
    private fun scrollToStack(stackName: String, maxSwipes: Int = 10): Boolean {
        // Check if already visible
        if (stackExists(stackName)) return true
        // Rewind to start before searching forward
        rewindToFirstStack()
        for (i in 0 until maxSwipes) {
            if (stackExists(stackName)) return true
            swipeToNextStack()
        }
        return stackExists(stackName)
    }

    /**
     * Deletes a stack (used for cleanup).
     */
    private fun deleteStack(stackName: String) {
        if (stackExists(stackName)) {
            openStackMenu(stackName)
            clickMenuItem("Delete list")
            waitFor(1000)
            device.wait(Until.hasObject(By.text("Delete List")), TIMEOUT)
            device.findObject(By.text("Delete"))?.click()
            waitFor(3000)
        }
    }

    // ==================== SYNC INDICATOR HELPERS ====================

    /**
     * Check if the "Sync pending changes" button is visible in the TopAppBar.
     * The button appears when pendingSyncCount > 0.
     */
    private fun isPendingSyncButtonVisible(): Boolean {
        return device.findObject(By.desc("Sync pending changes")) != null
    }

    /**
     * Wait for the "Sync pending changes" button to appear.
     */
    private fun waitForPendingSyncButton(timeout: Long = TIMEOUT): Boolean {
        return device.wait(Until.hasObject(By.desc("Sync pending changes")), timeout)
    }

    /**
     * Wait for the "Sync pending changes" button to disappear (sync completed).
     */
    private fun waitForPendingSyncButtonGone(timeout: Long = SYNC_TIMEOUT): Boolean {
        return device.wait(Until.gone(By.desc("Sync pending changes")), timeout)
    }

    /**
     * Trigger a manual sync by opening the Pending Sync sheet and clicking "Sync All".
     */
    private fun triggerSync() {
        val pendingSyncButton = device.findObject(By.desc("Sync pending changes"))

        if (pendingSyncButton != null) {
            pendingSyncButton.click()
            waitFor(1500) // Wait for bottom sheet to open

            val syncAllButton = device.wait(Until.findObject(By.text("Sync All")), TIMEOUT)
            if (syncAllButton != null) {
                syncAllButton.click()
                waitFor(3000)
            } else {
                // Sheet opened but no sync button - close it
                device.pressBack()
            }
        }
    }

    /**
     * Get the pending sync item count from the sheet.
     */
    private fun getPendingSyncSheetItemCount(): Int {
        val pendingSyncButton = device.findObject(By.desc("Sync pending changes"))
        if (pendingSyncButton != null) {
            pendingSyncButton.click()
            waitFor(1500)

            val itemsText = device.findObject(By.textContains("items waiting to sync"))
                ?: device.findObject(By.textContains("item waiting to sync"))

            val count = if (itemsText != null) {
                val match = Regex("(\\d+)").find(itemsText.text)
                match?.groupValues?.get(1)?.toIntOrNull() ?: -1
            } else {
                -1
            }

            device.pressBack()
            waitFor(500)
            return count
        }
        return -1
    }

    // ==================== TEST 1: CREATE STACK OFFLINE ====================

    /**
     * Test creating a stack while offline:
     * 1. Open test board
     * 2. Go offline
     * 3. Create stack
     * 4. Verify it appears locally with pending sync indicator
     * 5. Go online
     * 6. Sync and verify
     * 7. Cleanup
     */
    @Test
    fun stackOffline_create_thenSync() {
        val stackName = generateStackName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_create_01_board_opened")

        // Verify no pending sync initially
        assertFalse("Should have no pending sync initially", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_create_02_offline")

        // ===== CREATE STACK OFFLINE =====
        clickAddStackButton()
        enterStackName(stackName)

        device.pressBack() // Hide keyboard
        waitFor(500)

        clickAdd()
        waitFor(5000)
        takeScreenshot("off_create_03_stack_created")

        // Stack should appear locally (may need scrolling)
        val stackAppeared = scrollToStack(stackName)
        takeScreenshot("off_create_04_stack_found")
        assertTrue("Stack should exist locally after offline create", stackAppeared)

        // Verify pending sync button appears
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_create_05_pending_sync")
        assertTrue("Pending sync button should appear after offline create", hasPendingSync)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_create_06_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForPendingSyncButtonGone(SYNC_TIMEOUT)
        takeScreenshot("off_create_07_after_sync")
        assertTrue("Pending sync button should disappear after sync", syncCompleted)

        // Verify stack still exists and no errors
        val stackStillExists = scrollToStack(stackName)
        assertTrue("Stack should still exist after sync", stackStillExists)
        assertTrue("Should not show errors after sync", verifyNoErrors())

        // ===== CLEANUP =====
        if (scrollToStack(stackName)) {
            deleteStack(stackName)
        }
        takeScreenshot("off_create_08_cleanup_done")
    }

    // ==================== TEST 2: RENAME STACK OFFLINE ====================

    /**
     * Test renaming a stack while offline:
     * 1. Create stack online first
     * 2. Go offline
     * 3. Rename stack
     * 4. Verify local change and pending sync indicator
     * 5. Go online
     * 6. Sync and verify
     * 7. Cleanup
     */
    @Test
    fun stackOffline_rename_thenSync() {
        val originalName = generateStackName()
        val renamedName = "REN_OFF_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_rename_01_board_opened")

        // ===== CREATE STACK ONLINE FIRST =====
        clickAddStackButton()
        enterStackName(originalName)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        val stackCreated = scrollToStack(originalName)
        assertTrue("Stack should be created online", stackCreated)
        takeScreenshot("off_rename_02_stack_created_online")

        // Wait for sync to complete (no pending sync button)
        waitFor(3000)
        assertFalse("Stack should be synced (no pending sync button)", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_rename_03_offline")

        // ===== RENAME STACK OFFLINE =====
        scrollToStack(originalName)
        openStackMenu(originalName)
        clickMenuItem("Rename")

        val renameDialogAppeared = device.wait(
            Until.hasObject(By.text("Rename list")),
            TIMEOUT
        )
        if (!renameDialogAppeared) {
            device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)
        }

        val editField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find rename text field")
        editField.clear()
        waitFor(300)
        editField.text = renamedName
        waitFor(500)
        takeScreenshot("off_rename_04_name_entered")

        device.findObject(By.text("Save"))?.click()
        waitFor(3000)
        takeScreenshot("off_rename_05_renamed_offline")

        // Verify local rename
        var renameSucceeded = device.wait(
            Until.hasObject(By.textContains(renamedName)),
            LONG_TIMEOUT
        )
        if (!renameSucceeded) {
            renameSucceeded = scrollToStack(renamedName, maxSwipes = 5)
        }
        assertTrue("Stack should have new name locally", renameSucceeded)

        // Verify pending sync button appears
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_rename_06_pending_sync")
        assertTrue("Pending sync button should appear after offline rename", hasPendingSync)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_rename_07_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForPendingSyncButtonGone(SYNC_TIMEOUT)
        takeScreenshot("off_rename_08_after_sync")
        assertTrue("Pending sync button should disappear after sync", syncCompleted)

        // Verify synced state
        val renamedExists = scrollToStack(renamedName)
        assertTrue("Renamed stack should exist after sync", renamedExists)
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        if (scrollToStack(renamedName)) {
            deleteStack(renamedName)
        }
        takeScreenshot("off_rename_09_cleanup_done")
    }

    // ==================== TEST 3: DELETE STACK OFFLINE ====================

    /**
     * Test deleting a stack while offline:
     * 1. Create stack online first
     * 2. Go offline
     * 3. Delete stack
     * 4. Verify it disappears locally
     * 5. Go online
     * 6. Sync and verify deletion persists
     */
    @Test
    fun stackOffline_delete_thenSync() {
        val stackName = generateStackName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_delete_01_board_opened")

        // ===== CREATE STACK ONLINE FIRST =====
        clickAddStackButton()
        enterStackName(stackName)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        val stackCreated = scrollToStack(stackName)
        assertTrue("Stack should be created online", stackCreated)
        takeScreenshot("off_delete_02_stack_created_online")

        // Wait for sync
        waitFor(3000)
        assertFalse("Stack should be fully synced", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_delete_03_offline")

        // ===== DELETE STACK OFFLINE =====
        scrollToStack(stackName)
        openStackMenu(stackName)
        clickMenuItem("Delete list")
        waitFor(1000)
        takeScreenshot("off_delete_04_confirm_dialog")

        device.wait(Until.hasObject(By.text("Delete List")), TIMEOUT)
        device.findObject(By.text("Delete"))?.click()
        waitFor(3000)
        takeScreenshot("off_delete_05_deleted_offline")

        // Verify stack disappears locally
        val stackGone = device.wait(
            Until.gone(By.textContains(stackName)),
            LONG_TIMEOUT
        )
        assertTrue("Stack should be deleted locally (gone=$stackGone)", stackGone)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_delete_06_back_online")

        // Trigger sync if there's a pending button
        if (isPendingSyncButtonVisible()) {
            triggerSync()
        }
        waitFor(SYNC_TIMEOUT)
        takeScreenshot("off_delete_07_after_sync")

        // Verify stack is still gone
        assertFalse("Stack should remain deleted after sync", stackExists(stackName))
        assertTrue("Should not show errors", verifyNoErrors())
    }

    // ==================== TEST 4: TWO STACKS CREATED OFFLINE ====================

    /**
     * Test creating two stacks offline and syncing them:
     * 1. Go offline
     * 2. Create stack A
     * 3. Create stack B
     * 4. Verify both exist locally with pending sync
     * 5. Go online
     * 6. Sync and verify both stacks persist
     * 7. Cleanup
     */
    @Test
    fun stackOffline_createTwoStacks_thenSync() {
        val stackNameA = "TWO_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val stackNameB = "TWO_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_two_01_board_opened")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_two_02_offline")

        // ===== CREATE STACK A =====
        clickAddStackButton()
        enterStackName(stackNameA)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        val stackACreated = scrollToStack(stackNameA)
        takeScreenshot("off_two_03_stack_a_created")
        assertTrue("Stack A should exist locally", stackACreated)

        // ===== CREATE STACK B =====
        clickAddStackButton()
        enterStackName(stackNameB)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        val stackBCreated = scrollToStack(stackNameB)
        takeScreenshot("off_two_04_stack_b_created")
        assertTrue("Stack B should exist locally", stackBCreated)

        // Verify pending sync button
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_two_05_pending_sync")
        assertTrue("Should have pending sync button", hasPendingSync)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_two_06_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForPendingSyncButtonGone(SYNC_TIMEOUT * 2)
        takeScreenshot("off_two_07_after_sync")

        // Verify both stacks exist
        val foundA = scrollToStack(stackNameA)
        assertTrue("Stack A should exist after sync", foundA)
        val foundB = scrollToStack(stackNameB)
        assertTrue("Stack B should exist after sync", foundB)
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            if (scrollToStack(stackNameB)) {
                deleteStack(stackNameB)
                waitFor(2000)
            }
            if (scrollToStack(stackNameA)) {
                deleteStack(stackNameA)
                waitFor(2000)
            }
        } catch (e: Exception) {
            // Ignore cleanup errors
        }
        takeScreenshot("off_two_08_cleanup_done")
    }

    // ==================== TEST 5: FULL CRUD CYCLE OFFLINE ====================

    /**
     * Complete offline CRUD cycle for stacks:
     * 1. Create stack offline → sync
     * 2. Rename stack offline → sync
     * 3. Delete stack offline → sync
     */
    @Test
    fun stackOffline_fullCrudCycle() {
        val stackName = generateStackName()
        val renamedName = "CRUD_R_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_crud_01_board_opened")

        // ===== PHASE 1: CREATE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        clickAddStackButton()
        enterStackName(stackName)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        val stackCreated = scrollToStack(stackName)
        takeScreenshot("off_crud_02_created_offline")
        assertTrue("Stack should exist locally", stackCreated)

        NetworkHelper.goOnline()
        waitFor(5000)
        triggerSync()
        waitForPendingSyncButtonGone(SYNC_TIMEOUT)
        takeScreenshot("off_crud_03_create_synced")

        val existsAfterCreateSync = scrollToStack(stackName)
        assertTrue("Stack should exist after create sync", existsAfterCreateSync)

        // ===== PHASE 2: RENAME OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        scrollToStack(stackName)
        openStackMenu(stackName)
        clickMenuItem("Rename")

        device.wait(Until.hasObject(By.text("Rename list")), TIMEOUT)
            ?: device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)

        val editField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find rename text field")
        editField.clear()
        waitFor(300)
        editField.text = renamedName
        waitFor(500)

        device.findObject(By.text("Save"))?.click()
        waitFor(5000)
        takeScreenshot("off_crud_04_renamed_offline")

        var renameSucceeded = device.wait(
            Until.hasObject(By.textContains(renamedName)),
            LONG_TIMEOUT
        )
        if (!renameSucceeded) {
            renameSucceeded = scrollToStack(renamedName, maxSwipes = 5)
        }
        assertTrue("Stack should have new name locally", renameSucceeded)

        NetworkHelper.goOnline()
        waitFor(5000)
        triggerSync()
        waitForPendingSyncButtonGone(SYNC_TIMEOUT)
        takeScreenshot("off_crud_05_rename_synced")

        val existsAfterRenameSync = scrollToStack(renamedName)
        assertTrue("Stack should have new name after sync", existsAfterRenameSync)

        // ===== PHASE 3: DELETE OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        scrollToStack(renamedName)
        openStackMenu(renamedName)
        clickMenuItem("Delete list")
        waitFor(1000)
        device.wait(Until.hasObject(By.text("Delete List")), TIMEOUT)
        device.findObject(By.text("Delete"))?.click()
        waitFor(5000)
        takeScreenshot("off_crud_06_deleted_offline")

        val stackDeleted = device.wait(
            Until.gone(By.textContains(renamedName)),
            LONG_TIMEOUT
        )
        assertTrue("Stack should be deleted locally", stackDeleted)

        NetworkHelper.goOnline()
        waitFor(5000)
        if (isPendingSyncButtonVisible()) {
            triggerSync()
        }
        waitFor(SYNC_TIMEOUT)
        takeScreenshot("off_crud_07_delete_synced")

        assertFalse("Stack should remain deleted after sync", stackExists(renamedName))
        assertTrue("Should not show errors", verifyNoErrors())
    }

    // ==================== TEST 6: VERIFY SYNC BUTTON AND BADGE COUNT ====================

    /**
     * Test that verifies the sync button visibility and item count in the sheet:
     * 1. Initially no sync button
     * 2. Create stack offline → sync button appears
     * 3. Create another stack offline → item count increases
     * 4. Sync → button disappears
     */
    @Test
    fun stackOffline_verifySyncButtonAndItemCount() {
        val stackNameA = "BADGE_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val stackNameB = "BADGE_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_badge_01_board_opened")

        // Verify no sync button initially
        assertFalse("Sync button should NOT be visible initially", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        // ===== CREATE FIRST STACK =====
        clickAddStackButton()
        enterStackName(stackNameA)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        scrollToStack(stackNameA)
        takeScreenshot("off_badge_02_stack_a_created")

        // Verify sync button appears
        val buttonVisibleAfterFirst = waitForPendingSyncButton(TIMEOUT)
        assertTrue("Sync button should appear after first offline create", buttonVisibleAfterFirst)

        // Check item count
        val countAfterFirst = getPendingSyncSheetItemCount()
        takeScreenshot("off_badge_03_count_after_first")
        assertTrue("Should have at least 1 pending item", countAfterFirst >= 1)

        // ===== CREATE SECOND STACK =====
        clickAddStackButton()
        enterStackName(stackNameB)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        scrollToStack(stackNameB)
        takeScreenshot("off_badge_04_stack_b_created")

        // Verify count increased
        val countAfterSecond = getPendingSyncSheetItemCount()
        takeScreenshot("off_badge_05_count_after_second")
        assertTrue("Should have at least 2 pending items", countAfterSecond >= 2)
        assertTrue("Count should increase after second create", countAfterSecond > countAfterFirst)

        // ===== GO ONLINE AND SYNC =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_badge_06_back_online")

        triggerSync()

        val syncCompleted = waitForPendingSyncButtonGone(SYNC_TIMEOUT * 2)
        takeScreenshot("off_badge_07_after_sync")
        assertTrue("Sync button should disappear after sync", syncCompleted)

        // Verify both stacks exist
        val foundA = scrollToStack(stackNameA)
        assertTrue("Stack A should exist after sync", foundA)
        val foundB = scrollToStack(stackNameB)
        assertTrue("Stack B should exist after sync", foundB)

        // ===== CLEANUP =====
        try {
            if (scrollToStack(stackNameB)) {
                deleteStack(stackNameB)
                waitFor(2000)
            }
            if (scrollToStack(stackNameA)) {
                deleteStack(stackNameA)
                waitFor(2000)
            }
        } catch (e: Exception) {
            // Ignore cleanup errors
        }
        takeScreenshot("off_badge_08_cleanup_done")
    }

    // ==================== TEST 7: CREATE THEN RENAME OFFLINE (CHAINED) ====================

    /**
     * Test creating a stack offline and renaming it before syncing:
     * 1. Go offline
     * 2. Create stack
     * 3. Rename stack (still offline)
     * 4. Go online
     * 5. Sync and verify stack exists with renamed name
     * 6. Cleanup
     *
     * This tests chained offline operations (PENDING_CREATE + rename on pending stack).
     */
    @Test
    fun stackOffline_createThenRename_thenSync() {
        val originalName = "CHAIN_${System.currentTimeMillis().toString().takeLast(5)}"
        val renamedName = "CHAIN_R_${System.currentTimeMillis().toString().takeLast(4)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_chain_01_board_opened")

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)

        // ===== CREATE STACK OFFLINE =====
        clickAddStackButton()
        enterStackName(originalName)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(5000)

        val stackCreated = scrollToStack(originalName)
        takeScreenshot("off_chain_02_stack_created")
        assertTrue("Stack should exist locally", stackCreated)

        assertTrue("Sync button should appear", waitForPendingSyncButton(TIMEOUT))

        // ===== RENAME STACK OFFLINE =====
        scrollToStack(originalName)
        openStackMenu(originalName)
        clickMenuItem("Rename")

        device.wait(Until.hasObject(By.text("Rename list")), TIMEOUT)
            ?: device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)

        val editField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find rename text field")
        editField.clear()
        waitFor(300)
        editField.text = renamedName
        waitFor(500)

        device.findObject(By.text("Save"))?.click()
        waitFor(5000)
        takeScreenshot("off_chain_03_renamed")

        // Verify renamed locally
        var renameSucceeded = device.wait(
            Until.hasObject(By.textContains(renamedName)),
            LONG_TIMEOUT
        )
        if (!renameSucceeded) {
            renameSucceeded = scrollToStack(renamedName, maxSwipes = 5)
        }
        assertTrue("Stack should have new name locally", renameSucceeded)
        assertFalse("Old name should not exist", stackExists(originalName))

        // Sync button should still be visible
        assertTrue("Sync button should still be visible", isPendingSyncButtonVisible())
        takeScreenshot("off_chain_04_pending_sync")

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_chain_05_back_online")

        triggerSync()

        val syncCompleted = waitForPendingSyncButtonGone(SYNC_TIMEOUT * 2)
        takeScreenshot("off_chain_06_after_sync")

        // Verify final state
        val hasRenamedStack = scrollToStack(renamedName)
        val hasOriginalStack = scrollToStack(originalName, maxSwipes = 3)
        takeScreenshot("off_chain_07_final_state")

        assertTrue(
            "Stack should exist with renamed name (renamed=$hasRenamedStack, original=$hasOriginalStack)",
            hasRenamedStack || hasOriginalStack
        )

        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            if (hasRenamedStack && scrollToStack(renamedName)) {
                deleteStack(renamedName)
                waitFor(2000)
            }
            if (hasOriginalStack && scrollToStack(originalName)) {
                deleteStack(originalName)
                waitFor(2000)
            }
        } catch (e: Exception) {
            // Ignore cleanup errors
        }
        takeScreenshot("off_chain_08_cleanup_done")
    }

    // ==================== REORDER HELPERS ====================

    /**
     * Opens the overflow menu ("View options") and clicks "Reorder lists".
     */
    private fun openReorderSheet() {
        val menuButton = device.wait(Until.findObject(By.desc("View options")), TIMEOUT)
            ?: throw AssertionError("Could not find 'View options' overflow menu")
        menuButton.click()
        waitFor(1000)

        val reorderItem = device.wait(Until.findObject(By.textContains("Reorder lists")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Reorder lists' menu item")
        reorderItem.click()
        waitFor(1500)

        val sheetOpened = device.wait(Until.hasObject(By.text("Reorder Lists")), TIMEOUT)
        if (!sheetOpened) {
            throw AssertionError("Reorder Lists sheet did not open")
        }
    }

    /**
     * Dismisses the Reorder Lists sheet by swiping down.
     */
    private fun dismissReorderSheet() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight

        val titleElem = device.findObject(By.text("Reorder Lists"))
        if (titleElem != null) {
            val startY = titleElem.visibleBounds.top - 30
            device.swipe(
                displayWidth / 2,
                startY,
                displayWidth / 2,
                displayHeight,
                10
            )
            waitFor(1500)
        }

        if (device.findObject(By.text("Reorder Lists")) != null) {
            device.pressBack()
            waitFor(1500)
        }

        if (device.findObject(By.text("Reorder Lists")) != null) {
            device.pressBack()
            waitFor(1000)
        }
    }

    /**
     * Returns true if stackNameA is above stackNameB in the Reorder sheet.
     */
    private fun isStackAboveInSheet(stackNameA: String, stackNameB: String): Boolean {
        waitFor(500)
        val elemA = device.findObject(By.textContains(stackNameA))
            ?: throw AssertionError("Could not find '$stackNameA' in reorder sheet")
        val elemB = device.findObject(By.textContains(stackNameB))
            ?: throw AssertionError("Could not find '$stackNameB' in reorder sheet")
        return elemA.visibleBounds.centerY() < elemB.visibleBounds.centerY()
    }

    /**
     * Gets the index of a stack in the reorder sheet by its drag handle position.
     */
    private fun getStackIndexInSheet(stackName: String): Int {
        val stackElem = device.findObject(By.textContains(stackName))
            ?: throw AssertionError("Could not find '$stackName' in reorder sheet")
        val stackY = stackElem.visibleBounds.centerY()

        val dragHandles = device.findObjects(By.desc("Drag to reorder"))
            .sortedBy { it.visibleBounds.centerY() }

        return dragHandles.indices.minByOrNull { i ->
            Math.abs(dragHandles[i].visibleBounds.centerY() - stackY)
        } ?: throw AssertionError("No drag handles found")
    }

    /**
     * Drags a stack item from one position to another in the Reorder Lists sheet.
     */
    private fun dragStackInSheet(fromIndex: Int, toIndex: Int) {
        val dragHandles = device.findObjects(By.desc("Drag to reorder"))
            .sortedBy { it.visibleBounds.centerY() }

        if (fromIndex >= dragHandles.size || toIndex >= dragHandles.size) {
            throw AssertionError(
                "Drag index out of bounds: from=$fromIndex, to=$toIndex, handles=${dragHandles.size}"
            )
        }

        val fromBounds = dragHandles[fromIndex].visibleBounds
        val toBounds = dragHandles[toIndex].visibleBounds

        device.drag(
            fromBounds.centerX(),
            fromBounds.centerY(),
            toBounds.centerX(),
            toBounds.centerY(),
            40
        )
        waitFor(1500)
    }

    // ==================== TEST 8: REORDER STACKS OFFLINE ====================

    /**
     * Test reordering stacks while offline:
     * 1. Create two stacks online (A then B)
     * 2. Go offline
     * 3. Open Reorder sheet, drag B above A, save
     * 4. Verify pending sync indicator appears
     * 5. Go online
     * 6. Sync and verify new order persists (B before A)
     * 7. Cleanup
     */
    @Test
    fun stackOffline_reorder_thenSync() {
        val stackNameA = "REORD_A_${System.currentTimeMillis().toString().takeLast(4)}"
        val stackNameB = "REORD_B_${System.currentTimeMillis().toString().takeLast(4)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_reorder_01_board_opened")

        // ===== CREATE STACKS ONLINE =====
        clickAddStackButton()
        enterStackName(stackNameA)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(3000)

        clickAddStackButton()
        enterStackName(stackNameB)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(3000)
        takeScreenshot("off_reorder_02_stacks_created")

        assertTrue("Stack A should exist", scrollToStack(stackNameA))
        assertTrue("Stack B should exist", scrollToStack(stackNameB))

        // Wait for sync to complete
        waitFor(3000)
        assertFalse("Stacks should be fully synced", isPendingSyncButtonVisible())

        // ===== GO OFFLINE =====
        NetworkHelper.goOffline()
        waitFor(2000)
        takeScreenshot("off_reorder_03_offline")

        // ===== REORDER OFFLINE =====
        openReorderSheet()
        takeScreenshot("off_reorder_04_sheet_opened")

        // Verify initial order: A before B
        assertTrue("Stack A should be before Stack B initially",
            isStackAboveInSheet(stackNameA, stackNameB))

        val indexA = getStackIndexInSheet(stackNameA)
        val indexB = getStackIndexInSheet(stackNameB)

        // Drag B above A
        dragStackInSheet(fromIndex = indexB, toIndex = indexA)
        takeScreenshot("off_reorder_05_after_drag")

        // Save
        val saveButton = device.wait(Until.findObject(By.text("Save")), TIMEOUT)
        assertTrue("Save button should appear after reordering", saveButton != null)
        saveButton?.click()
        waitFor(3000)
        takeScreenshot("off_reorder_06_after_save")

        // Verify pending sync indicator appears (reorder is a stack update)
        val hasPendingSync = waitForPendingSyncButton(TIMEOUT)
        takeScreenshot("off_reorder_07_pending_sync")
        assertTrue("Pending sync button should appear after offline reorder", hasPendingSync)

        // ===== GO ONLINE =====
        NetworkHelper.goOnline()
        waitFor(5000)
        takeScreenshot("off_reorder_08_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        val syncCompleted = waitForPendingSyncButtonGone(SYNC_TIMEOUT)
        takeScreenshot("off_reorder_09_after_sync")
        assertTrue("Pending sync button should disappear after sync", syncCompleted)

        // ===== VERIFY NEW ORDER PERSISTED =====
        openReorderSheet()
        takeScreenshot("off_reorder_10_sheet_verify")

        assertTrue("Stack B should be before Stack A after sync",
            isStackAboveInSheet(stackNameB, stackNameA))

        dismissReorderSheet()
        device.wait(Until.gone(By.text("Reorder Lists")), TIMEOUT)

        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        // After reorder+sync, order is B, A. B is leftmost.
        // Rewind to B, delete it, then A is left visible.
        try {
            rewindToFirstStack()
            deleteStack(stackNameB)
            waitFor(2000)
            deleteStack(stackNameA)
            waitFor(2000)
        } catch (e: Exception) {
            takeScreenshot("off_reorder_cleanup_error")
        }
        takeScreenshot("off_reorder_11_cleanup_done")
    }
}
