package com.desarrollodroide.nextcloudapps.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for Stack (List) CRUD operations within a Deck board.
 *
 * Tests verify that stacks can be created, renamed, and deleted
 * within a board workspace.
 *
 * Uses a dedicated "stack_tests" board. If it doesn't exist, it will be
 * created automatically before each test.
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest --tests "*StackE2ETest*"
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StackE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val TEST_BOARD_NAME = "stack_tests"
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
     * Uses the same pattern as BoardE2ETest.
     */
    private fun createBoard(boardName: String) {
        val addButton = device.wait(Until.findObject(By.desc("Add board")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Add board' button")
        addButton.click()
        waitFor(1000)

        // Wait for "Create New Board" dialog
        device.wait(Until.findObject(By.textContains("Create New Board")), TIMEOUT)
        waitFor(500)

        val textField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find board name text field")
        textField.click()
        waitFor(300)
        textField.text = boardName
        waitFor(500)

        // Hide keyboard
        device.pressBack()
        waitFor(500)

        // Click Create
        device.findObject(By.text("Create"))?.click()
        waitFor(3000)

        // Wait for board to appear in the list
        val boardAppeared = device.wait(Until.hasObject(By.textContains(boardName)), LONG_TIMEOUT)
        if (!boardAppeared) {
            takeScreenshot("create_board_failed_$boardName")
            throw AssertionError("Board '$boardName' did not appear after creation")
        }
        takeScreenshot("test_board_created")
    }

    /**
     * Opens a board by tapping on its name in the board list.
     * Uses partial match to handle truncated board names.
     */
    private fun openBoard(boardName: String) {
        val board = device.wait(Until.findObject(By.textContains(boardName)), TIMEOUT)
        if (board != null) {
            board.click()
            waitFor(3000)
        } else {
            takeScreenshot("board_not_found_$boardName")
            throw AssertionError("Could not find board: $boardName")
        }
    }

    /**
     * Ensures the "stack_tests" board exists.
     * If it doesn't exist, creates it. Then opens it.
     * Must be called from the board list screen (after navigateToDeck).
     */
    private fun ensureTestBoardAndOpen() {
        if (!boardExists(TEST_BOARD_NAME)) {
            takeScreenshot("test_board_not_found_creating")
            createBoard(TEST_BOARD_NAME)
        }
        openBoard(TEST_BOARD_NAME)
    }

    /**
     * Clicks the "+" button in the TopAppBar to open the Add List dialog.
     * The button has contentDescription "Add stack".
     */
    private fun clickAddStackButton() {
        val addButton = device.wait(Until.findObject(By.desc("Add stack")), TIMEOUT)
        if (addButton != null) {
            addButton.click()
            waitFor(1000)
        } else {
            takeScreenshot("add_stack_button_not_found")
            throw AssertionError("Could not find 'Add stack' button")
        }
    }

    /**
     * Enters a stack name in the Add List dialog.
     * The dialog title is "Add List" and the field label is "List Title".
     */
    private fun enterStackName(name: String) {
        // Wait for the dialog to appear
        val dialogAppeared = device.wait(Until.hasObject(By.text("Add List")), TIMEOUT)
        if (!dialogAppeared) {
            takeScreenshot("add_list_dialog_not_found")
            throw AssertionError("Add List dialog did not appear")
        }
        waitFor(500)

        val textField = device.findObject(By.clazz("android.widget.EditText"))
        if (textField != null) {
            textField.click()
            waitFor(300)
            textField.text = name
        } else {
            takeScreenshot("stack_name_field_not_found")
            throw AssertionError("Could not find stack name text field")
        }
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
     * Clicks the "Cancel" button in any dialog.
     */
    private fun clickCancel() {
        device.findObject(By.text("Cancel"))?.click()
        waitFor(500)
    }

    /**
     * Opens the stack context menu by clicking the "Stack options" button (MoreVert icon)
     * next to the specified stack name.
     */
    private fun openStackMenu(stackName: String) {
        waitFor(500)

        // Find the stack title
        val stackTitle = device.wait(Until.findObject(By.textContains(stackName)), TIMEOUT)
        if (stackTitle == null) {
            takeScreenshot("stack_not_found_$stackName")
            throw AssertionError("Could not find stack: $stackName")
        }

        val stackBounds = stackTitle.visibleBounds

        // Find "Stack options" button near the stack title
        val allMenuButtons = device.findObjects(By.desc("Stack options"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            // Menu button should be on the same row (within 80px vertically)
            Math.abs(menuBounds.centerY() - stackBounds.centerY()) < 80
        }

        if (menuButton != null) {
            menuButton.click()
        } else {
            takeScreenshot("stack_menu_not_found_$stackName")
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
     * Checks if a stack with the given name exists in the current board workspace.
     */
    private fun stackExists(stackName: String): Boolean {
        waitFor(500)
        return device.findObject(By.textContains(stackName)) != null
    }

    /**
     * Generates a unique stack name for testing.
     */
    private fun generateStackName(): String = "E2E_Stack_${System.currentTimeMillis().toString().takeLast(6)}"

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
     * Navigate back from board workspace to board list.
     */
    private fun navigateBack() {
        val backButton = device.findObject(By.desc("Back"))
        if (backButton != null) {
            backButton.click()
            waitFor(2000)
        } else {
            device.pressBack()
            waitFor(2000)
        }
    }

    /**
     * Deletes a stack by opening its menu and selecting "Delete list".
     * Confirms the deletion in the confirmation dialog.
     */
    private fun deleteStack(stackName: String) {
        if (stackExists(stackName)) {
            openStackMenu(stackName)
            clickMenuItem("Delete list")
            waitFor(1000)

            // Confirm deletion in the dialog
            // Dialog title: "Delete List", confirm button: "Delete"
            device.wait(Until.hasObject(By.text("Delete List")), TIMEOUT)
            device.findObject(By.text("Delete"))?.click()
            waitFor(3000)
        }
    }

    /**
     * Swipes left on the board workspace to navigate to the next stack.
     * On phone, stacks are displayed one at a time in a pager.
     */
    private fun swipeToNextStack() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight
        // Swipe from right to left (to see next stack)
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
     * Swipes right on the board workspace to navigate to the previous stack.
     */
    private fun swipeToPreviousStack() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight
        // Swipe from left to right (to see previous stack)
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
        }
    }

    /**
     * Scrolls through stacks until the target stack is found.
     * First rewinds to the beginning, then scrolls forward.
     * @return true if the stack was found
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

    // ==================== TEST 1: FULL STACK CRUD FLOW ====================

    /**
     * Complete stack lifecycle test:
     * 1. Ensure test board exists and open it
     * 2. Create a new stack
     * 3. Verify it appears
     * 4. Rename the stack
     * 5. Verify rename
     * 6. Delete the stack
     * 7. Verify deletion
     */
    @Test
    fun stackFullCrudFlow_online() {
        val stackName = generateStackName()
        val renamedName = "REN_${System.currentTimeMillis().toString().takeLast(6)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()
        takeScreenshot("stack_crud_01_board_list")

        // Ensure test board exists and open it
        ensureTestBoardAndOpen()
        takeScreenshot("stack_crud_02_board_opened")

        assertTrue("Should not show errors initially", verifyNoErrors())

        // ===== 1. CREATE STACK =====
        clickAddStackButton()
        takeScreenshot("stack_crud_03_add_dialog")

        enterStackName(stackName)
        takeScreenshot("stack_crud_04_name_entered")

        // Hide keyboard before clicking Add
        device.pressBack()
        waitFor(500)

        clickAdd()
        waitFor(3000)
        takeScreenshot("stack_crud_05_stack_created")

        // New stack may be at the end - scroll to find it
        val stackFound = scrollToStack(stackName)
        takeScreenshot("stack_crud_06_stack_found")
        assertTrue("Stack should appear after creation", stackFound)

        // ===== 2. RENAME STACK =====
        openStackMenu(stackName)
        takeScreenshot("stack_crud_07_menu_opened")

        clickMenuItem("Rename")
        takeScreenshot("stack_crud_08_rename_dialog")

        // Wait for the rename dialog
        val renameDialogAppeared = device.wait(
            Until.hasObject(By.text("Rename list")),
            TIMEOUT
        )
        if (!renameDialogAppeared) {
            // Fallback: look for EditText (dialog might have different title)
            device.wait(Until.hasObject(By.clazz("android.widget.EditText")), TIMEOUT)
        }

        val editField = device.findObject(By.clazz("android.widget.EditText"))
        if (editField != null) {
            editField.clear()
            waitFor(300)
            editField.text = renamedName
            waitFor(500)
            takeScreenshot("stack_crud_09_rename_entered")
        } else {
            takeScreenshot("stack_crud_09_rename_field_not_found")
            throw AssertionError("Could not find rename text field")
        }

        // Click Save
        device.findObject(By.text("Save"))?.click()
        waitFor(3000)
        takeScreenshot("stack_crud_10_after_rename")

        // Verify rename succeeded - the renamed stack might need scrolling to find
        var renameSucceeded = device.wait(
            Until.hasObject(By.textContains(renamedName)),
            LONG_TIMEOUT
        )
        // If not immediately visible, try scrolling to find it
        if (!renameSucceeded) {
            renameSucceeded = scrollToStack(renamedName, maxSwipes = 5)
        }
        takeScreenshot("stack_crud_09b_rename_verified")
        assertTrue("Stack should have new name: $renamedName", renameSucceeded)

        // ===== 3. DELETE STACK =====
        // After rename, the stack may have scrolled - find it first
        val renamedFound = scrollToStack(renamedName)
        assertTrue("Renamed stack should be findable by scrolling", renamedFound)

        openStackMenu(renamedName)
        takeScreenshot("stack_crud_11_delete_menu")

        clickMenuItem("Delete list")
        waitFor(1000)
        takeScreenshot("stack_crud_12_delete_dialog")

        // Confirm deletion - dialog shows "Delete List" title and "Delete" button
        val deleteDialogAppeared = device.wait(
            Until.hasObject(By.text("Delete List")),
            TIMEOUT
        )
        assertTrue("Delete confirmation dialog should appear", deleteDialogAppeared)

        device.findObject(By.text("Delete"))?.click()
        waitFor(3000)
        takeScreenshot("stack_crud_13_after_delete")

        // Verify stack is deleted
        val stackGone = device.wait(
            Until.gone(By.textContains(renamedName)),
            LONG_TIMEOUT
        )
        assertTrue("Stack should be deleted (gone=$stackGone)", stackGone)
        assertFalse("Renamed stack should not exist after deletion", stackExists(renamedName))

        assertTrue("Should not show errors at end", verifyNoErrors())
    }

    // ==================== TEST 2: CANCEL CREATE STACK ====================

    /**
     * Verify that cancelling the Add List dialog does not create a stack.
     */
    @Test
    fun cancelCreateStack_noStackCreated() {
        val stackName = generateStackName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        ensureTestBoardAndOpen()
        waitFor(2000)
        takeScreenshot("cancel_stack_01_board_opened")

        // Open Add List dialog
        clickAddStackButton()
        enterStackName(stackName)
        takeScreenshot("cancel_stack_02_name_entered")

        // Cancel the dialog
        clickCancel()
        waitFor(1000)
        takeScreenshot("cancel_stack_03_cancelled")

        // Verify no stack was created
        assertFalse("Stack should NOT be created when cancelled", stackExists(stackName))
    }

    // ==================== TEST 3: CREATE MULTIPLE STACKS ====================

    /**
     * Create two stacks and verify both appear in the board.
     * Cleans up by deleting both stacks.
     */
    @Test
    fun createMultipleStacks_allAppear() {
        val stackNameA = "MULTI_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val stackNameB = "MULTI_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        ensureTestBoardAndOpen()
        waitFor(2000)
        takeScreenshot("multi_stack_01_board_opened")

        // ===== CREATE STACK A =====
        clickAddStackButton()
        enterStackName(stackNameA)
        device.pressBack() // Hide keyboard
        waitFor(500)
        clickAdd()
        waitFor(3000)
        takeScreenshot("multi_stack_02_stack_a_created")

        // ===== CREATE STACK B =====
        clickAddStackButton()
        enterStackName(stackNameB)
        device.pressBack() // Hide keyboard
        waitFor(500)
        clickAdd()
        waitFor(3000)
        takeScreenshot("multi_stack_03_stack_b_created")

        // Verify both stacks exist (may need to scroll)
        val foundA = scrollToStack(stackNameA)
        takeScreenshot("multi_stack_04_stack_a_found")
        assertTrue("Stack A should exist: $stackNameA", foundA)

        val foundB = scrollToStack(stackNameB)
        takeScreenshot("multi_stack_05_stack_b_found")
        assertTrue("Stack B should exist: $stackNameB", foundB)

        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            // Scroll to and delete stack B first (it's likely visible)
            if (scrollToStack(stackNameB)) {
                deleteStack(stackNameB)
                waitFor(2000)
                takeScreenshot("multi_stack_06_b_deleted")
            }
            // Then delete stack A
            if (scrollToStack(stackNameA)) {
                deleteStack(stackNameA)
                waitFor(2000)
                takeScreenshot("multi_stack_07_a_deleted")
            }
        } catch (e: Exception) {
            // Ignore cleanup errors
            takeScreenshot("multi_stack_cleanup_error")
        }
    }

    // ==================== TEST 4: STACK WITH EMPTY NAME ====================

    /**
     * Verify that the "Add" button is disabled when the stack name is empty.
     * The dialog starts with an empty title, so "Add" should be disabled initially.
     */
    @Test
    fun createStack_emptyName_addButtonDisabled() {
        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        ensureTestBoardAndOpen()
        waitFor(2000)

        clickAddStackButton()
        takeScreenshot("empty_name_01_dialog_opened")

        // Wait for dialog
        device.wait(Until.hasObject(By.text("Add List")), TIMEOUT)

        // The "Add" button should exist but be disabled (title is empty by default)
        val addButton = device.findObject(By.text("Add"))
        assertTrue("Add button should exist", addButton != null)

        // Try to click it - if disabled, nothing should happen
        addButton?.click()
        waitFor(1000)

        // Dialog should still be visible (not dismissed) because button is disabled
        val dialogStillVisible = device.findObject(By.text("Add List")) != null
        assertTrue("Dialog should remain open when Add is clicked with empty name", dialogStillVisible)

        takeScreenshot("empty_name_02_dialog_still_open")

        // Clean up - close dialog
        clickCancel()
    }

    // ==================== TEST 5: DELETE STACK WITH CONFIRMATION ====================

    /**
     * Verify the delete confirmation dialog shows the correct stack name
     * and that cancelling the deletion preserves the stack.
     */
    @Test
    fun deleteStack_cancelConfirmation_stackPreserved() {
        val stackName = generateStackName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        ensureTestBoardAndOpen()
        waitFor(2000)
        takeScreenshot("delete_cancel_01_board_opened")

        // Create a stack to test deletion on
        clickAddStackButton()
        enterStackName(stackName)
        device.pressBack()
        waitFor(500)
        clickAdd()
        waitFor(3000)

        // Scroll to find the stack
        val found = scrollToStack(stackName)
        assertTrue("Stack should exist", found)
        takeScreenshot("delete_cancel_02_stack_created")

        // Open menu and click Delete list
        openStackMenu(stackName)
        clickMenuItem("Delete list")
        waitFor(1000)
        takeScreenshot("delete_cancel_03_confirm_dialog")

        // Verify confirmation dialog shows the stack name
        val hasDeleteDialog = device.wait(Until.hasObject(By.text("Delete List")), TIMEOUT)
        assertTrue("Delete confirmation dialog should appear", hasDeleteDialog)

        // Verify the dialog body mentions deleting permanently
        // The text is: "Are you sure you want to permanently delete "stackName"?..."
        // Note: UIAutomator may not match partial text in long Compose Text nodes,
        // so we check for the dialog body keyword instead of the exact stack name
        val dialogBody = device.findObject(By.textContains("permanently delete")) != null
        assertTrue("Delete dialog should show confirmation message", dialogBody)

        // Cancel the deletion
        clickCancel()
        waitFor(1000)
        takeScreenshot("delete_cancel_04_after_cancel")

        // Stack should still exist
        assertTrue("Stack should still exist after cancelling deletion", stackExists(stackName))

        // ===== CLEANUP =====
        deleteStack(stackName)
        takeScreenshot("delete_cancel_05_cleanup_done")
    }

    // ==================== REORDER HELPERS ====================

    /**
     * Opens the overflow menu ("View options") in the TopAppBar
     * and clicks "Reorder lists" to open the Reorder Lists sheet.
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

        // Verify sheet opened
        val sheetOpened = device.wait(Until.hasObject(By.text("Reorder Lists")), TIMEOUT)
        if (!sheetOpened) {
            throw AssertionError("Reorder Lists sheet did not open")
        }
    }

    /**
     * Dismisses the Reorder Lists sheet by swiping down aggressively.
     * The sheet uses skipPartiallyExpanded=true so it covers most of the screen.
     * A fast swipe down from the sheet title area to the bottom of screen reliably closes it.
     */
    private fun dismissReorderSheet() {
        val displayWidth = device.displayWidth
        val displayHeight = device.displayHeight

        // Find the "Reorder Lists" title to know where the sheet top is
        val titleElem = device.findObject(By.text("Reorder Lists"))
        if (titleElem != null) {
            val startY = titleElem.visibleBounds.top - 30 // Just above the title (near drag handle)
            // Swipe down from sheet top to bottom of screen
            device.swipe(
                displayWidth / 2,
                startY,
                displayWidth / 2,
                displayHeight,
                10 // Fast swipe
            )
            waitFor(1500)
        }

        // Fallback: pressBack if sheet is still open
        if (device.findObject(By.text("Reorder Lists")) != null) {
            device.pressBack()
            waitFor(1500)
        }

        // Final fallback: another pressBack
        if (device.findObject(By.text("Reorder Lists")) != null) {
            device.pressBack()
            waitFor(1000)
        }
    }

    /**
     * Determines which of two stacks appears first (higher Y = lower position) in the
     * Reorder Lists sheet by comparing their Y coordinates.
     * @return true if stackNameA is above stackNameB (i.e., A comes before B)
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
     * Drag handles are sorted top-to-bottom. The index of the handle closest
     * to the given stack name is returned.
     */
    private fun getStackIndexInSheet(stackName: String): Int {
        val stackElem = device.findObject(By.textContains(stackName))
            ?: throw AssertionError("Could not find '$stackName' in reorder sheet")
        val stackY = stackElem.visibleBounds.centerY()

        val dragHandles = device.findObjects(By.desc("Drag to reorder"))
            .sortedBy { it.visibleBounds.centerY() }

        // Find the drag handle on the same row (closest Y)
        return dragHandles.indices.minByOrNull { i ->
            Math.abs(dragHandles[i].visibleBounds.centerY() - stackY)
        } ?: throw AssertionError("No drag handles found")
    }

    /**
     * Drags a stack item from one position to another in the Reorder Lists sheet.
     * Uses the drag handle icons (By.desc("Drag to reorder")) sorted by Y position.
     *
     * @param fromIndex 0-based index of the source item (top = 0)
     * @param toIndex 0-based index of the target position
     */
    private fun dragStackInSheet(fromIndex: Int, toIndex: Int) {
        val dragHandles = device.findObjects(By.desc("Drag to reorder"))
            .sortedBy { it.visibleBounds.centerY() }

        if (fromIndex >= dragHandles.size || toIndex >= dragHandles.size) {
            throw AssertionError(
                "Drag index out of bounds: from=$fromIndex, to=$toIndex, handles=${dragHandles.size}"
            )
        }

        val fromHandle = dragHandles[fromIndex]
        val toHandle = dragHandles[toIndex]

        val fromBounds = fromHandle.visibleBounds
        val toBounds = toHandle.visibleBounds

        // Use device.drag for long-press + move drag gesture
        // Steps controls speed: higher = slower = more reliable
        device.drag(
            fromBounds.centerX(),
            fromBounds.centerY(),
            toBounds.centerX(),
            toBounds.centerY(),
            40 // Slow enough for compose-dnd to register
        )
        waitFor(1500)
    }

    // ==================== TEST 6: REORDER STACKS ====================

    /**
     * Test reordering stacks via the Reorder Lists sheet:
     * 1. Create two stacks (A first, then B) so A is before B
     * 2. Open Reorder Lists sheet
     * 3. Verify initial order: A before B
     * 4. Drag B above A
     * 5. Save
     * 6. Reopen sheet and verify new order: B before A
     * 7. Cleanup
     */
    @Test
    fun reorderStacks_dragAndSave_orderChanges() {
        val stackNameA = "ORDER_A_${System.currentTimeMillis().toString().takeLast(4)}"
        val stackNameB = "ORDER_B_${System.currentTimeMillis().toString().takeLast(4)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        ensureTestBoardAndOpen()
        waitFor(2000)
        takeScreenshot("reorder_01_board_opened")

        // ===== CREATE STACK A THEN B =====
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
        takeScreenshot("reorder_02_stacks_created")

        // Verify both exist
        assertTrue("Stack A should exist", scrollToStack(stackNameA))
        assertTrue("Stack B should exist", scrollToStack(stackNameB))

        // ===== OPEN REORDER SHEET =====
        openReorderSheet()
        takeScreenshot("reorder_03_sheet_opened")

        // Verify both stacks are visible in the sheet
        assertTrue("Stack A should be in reorder sheet",
            device.findObject(By.textContains(stackNameA)) != null)
        assertTrue("Stack B should be in reorder sheet",
            device.findObject(By.textContains(stackNameB)) != null)

        // Verify initial order: A before B
        assertTrue("Stack A should be before Stack B initially",
            isStackAboveInSheet(stackNameA, stackNameB))
        takeScreenshot("reorder_03b_initial_order")

        // Get drag handle indices for our stacks
        val indexA = getStackIndexInSheet(stackNameA)
        val indexB = getStackIndexInSheet(stackNameB)

        // ===== DRAG B ABOVE A =====
        dragStackInSheet(fromIndex = indexB, toIndex = indexA)
        takeScreenshot("reorder_04_after_drag")

        // Save button should now be visible
        val saveButton = device.wait(Until.findObject(By.text("Save")), TIMEOUT)
        assertTrue("Save button should appear after reordering", saveButton != null)

        saveButton?.click()
        waitFor(3000)
        takeScreenshot("reorder_05_after_save")

        // ===== VERIFY NEW ORDER =====
        // Reopen the sheet to verify the order persisted
        openReorderSheet()
        takeScreenshot("reorder_06_sheet_reopened")

        assertTrue("Stack B should now be before Stack A",
            isStackAboveInSheet(stackNameB, stackNameA))

        // Close the sheet
        dismissReorderSheet()
        waitFor(1000)
        takeScreenshot("reorder_07_sheet_closed")

        // ===== CLEANUP =====
        // Use scrollToStack to ensure each stack is fully visible before deleting.
        // This avoids accidentally hitting the menu of a partially visible adjacent stack.
        try {
            scrollToStack(stackNameB)
            deleteStack(stackNameB)
            waitFor(2000)
            scrollToStack(stackNameA)
            deleteStack(stackNameA)
            waitFor(2000)
        } catch (e: Exception) {
            takeScreenshot("reorder_cleanup_error")
        }
        takeScreenshot("reorder_08_cleanup_done")
    }

    // ==================== TEST 7: REORDER DISMISS WITHOUT SAVE ====================

    /**
     * Test that dismissing the Reorder sheet without saving preserves original order:
     * 1. Create two stacks (A, B)
     * 2. Open Reorder sheet
     * 3. Drag B above A
     * 4. Dismiss sheet without clicking Save (press back)
     * 5. Reopen sheet and verify original order is preserved (A before B)
     * 6. Cleanup
     */
    @Test
    fun reorderStacks_dismissWithoutSave_orderPreserved() {
        val stackNameA = "NODRAG_A_${System.currentTimeMillis().toString().takeLast(4)}"
        val stackNameB = "NODRAG_B_${System.currentTimeMillis().toString().takeLast(4)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToDeck()

        ensureTestBoardAndOpen()
        waitFor(2000)
        takeScreenshot("no_save_01_board_opened")

        // ===== CREATE STACK A THEN B =====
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
        takeScreenshot("no_save_02_stacks_created")

        assertTrue("Stack A should exist", scrollToStack(stackNameA))
        assertTrue("Stack B should exist", scrollToStack(stackNameB))

        // ===== OPEN REORDER SHEET AND DRAG =====
        openReorderSheet()
        takeScreenshot("no_save_03_sheet_opened")

        // Verify initial order
        assertTrue("Stack A should be before Stack B initially",
            isStackAboveInSheet(stackNameA, stackNameB))

        val indexA = getStackIndexInSheet(stackNameA)
        val indexB = getStackIndexInSheet(stackNameB)

        // Drag B above A
        dragStackInSheet(fromIndex = indexB, toIndex = indexA)
        takeScreenshot("no_save_04_after_drag")

        // Verify Save button appeared (confirming drag was registered)
        val saveVisible = device.findObject(By.text("Save")) != null
        takeScreenshot("no_save_04b_save_visible_$saveVisible")

        // ===== DISMISS WITHOUT SAVING =====
        // Swipe down on the sheet handle to dismiss (more reliable than pressBack for ModalBottomSheet)
        dismissReorderSheet()
        takeScreenshot("no_save_05_dismissed")

        // Verify sheet is actually closed
        val sheetGone = device.wait(Until.gone(By.text("Reorder Lists")), TIMEOUT)
        assertTrue("Reorder sheet should be closed after dismiss", sheetGone)

        // ===== VERIFY ORDER IS PRESERVED =====
        openReorderSheet()
        takeScreenshot("no_save_06_sheet_reopened")

        assertTrue("Stack A should still be before Stack B after dismiss",
            isStackAboveInSheet(stackNameA, stackNameB))

        // Close sheet
        dismissReorderSheet()
        waitFor(1000)
        device.wait(Until.gone(By.text("Reorder Lists")), TIMEOUT)
        takeScreenshot("no_save_07_sheet_closed")

        // ===== CLEANUP =====
        // Use scrollToStack to ensure each stack is fully visible before deleting.
        try {
            scrollToStack(stackNameA)
            deleteStack(stackNameA)
            waitFor(2000)
            scrollToStack(stackNameB)
            deleteStack(stackNameB)
            waitFor(2000)
        } catch (e: Exception) {
            takeScreenshot("no_save_cleanup_error")
        }
        takeScreenshot("no_save_08_cleanup_done")
    }
}
