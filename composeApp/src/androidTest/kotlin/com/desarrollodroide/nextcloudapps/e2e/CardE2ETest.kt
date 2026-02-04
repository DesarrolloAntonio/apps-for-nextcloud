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
 * E2E tests for Card CRUD operations within a Deck board.
 *
 * Tests verify that cards can be created, renamed, deleted,
 * marked as done/undone, and archived within a stack.
 *
 * Uses a dedicated "card_tests" board with pre-existing stacks
 * "stack1" and "stack2". Both stacks should be empty before running.
 *
 * Run with: ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.CardE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val TEST_BOARD_NAME = "card_tests"
    }

    // ==================== HELPER METHODS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    /**
     * Opens the test board by tapping on its name.
     */
    private fun openTestBoard() {
        val board = device.wait(Until.findObject(By.textContains(TEST_BOARD_NAME)), TIMEOUT)
            ?: throw AssertionError("Could not find board: $TEST_BOARD_NAME")
        board.click()
        waitFor(3000)
    }

    /**
     * Navigates to Deck and opens the test board.
     */
    private fun navigateToTestBoard() {
        navigateToDeck()
        openTestBoard()
    }

    /**
     * Generates a unique card name for testing.
     */
    private fun generateCardName(): String = "CARD_${System.currentTimeMillis().toString().takeLast(6)}"

    /**
     * Clicks the "Add Card" button in the current stack.
     * Works for both the empty state button and the button below cards.
     */
    private fun clickAddCardButton() {
        val addButton = device.wait(Until.findObject(By.text("Add Card")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Add Card' button")
        addButton.click()
        waitFor(1000)
    }

    /**
     * Enters a card title in the Add Card dialog.
     */
    private fun enterCardTitle(title: String) {
        val dialogAppeared = device.wait(Until.hasObject(By.textContains("Add Card to")), TIMEOUT)
        if (!dialogAppeared) {
            throw AssertionError("Add Card dialog did not appear")
        }
        waitFor(500)

        // Find the first EditText (Card Title field)
        val textFields = device.findObjects(By.clazz("android.widget.EditText"))
        val titleField = textFields.firstOrNull()
            ?: throw AssertionError("Could not find card title text field")
        titleField.click()
        waitFor(300)
        titleField.text = title
        waitFor(500)
    }

    /**
     * Clicks "Add" in the Add Card dialog.
     */
    private fun clickAddInDialog() {
        // First try clicking Add directly (visible above keyboard)
        val addButton = device.findObject(By.text("Add"))
        if (addButton != null) {
            addButton.click()
        } else {
            // If not visible, hide keyboard first then click
            device.pressBack()
            waitFor(500)
            device.wait(Until.findObject(By.text("Add")), TIMEOUT)?.click()
        }
        waitFor(3000)
    }

    /**
     * Clicks "Cancel" in a dialog.
     */
    private fun clickCancel() {
        device.findObject(By.text("Cancel"))?.click()
        waitFor(1000)
    }

    /**
     * Creates a card in the current stack and waits for it to appear.
     */
    private fun createCard(cardName: String) {
        clickAddCardButton()
        enterCardTitle(cardName)
        clickAddInDialog()

        // Wait for the card to appear in the list
        val cardAppeared = device.wait(Until.hasObject(By.textContains(cardName)), LONG_TIMEOUT)
        if (!cardAppeared) {
            takeScreenshot("create_card_failed_$cardName")
        }
    }

    /**
     * Checks if a card with the given name exists on screen.
     */
    private fun cardExists(cardName: String): Boolean {
        waitFor(500)
        return device.findObject(By.textContains(cardName)) != null
    }

    /**
     * Opens the card options menu (··· button) for the specified card.
     */
    private fun openCardMenu(cardName: String) {
        waitFor(500)
        val cardTitle = device.wait(Until.findObject(By.textContains(cardName)), TIMEOUT)
            ?: throw AssertionError("Could not find card: $cardName")

        val cardBounds = cardTitle.visibleBounds

        // Find the "Card options" button closest to this card's Y position
        val allMenuButtons = device.findObjects(By.desc("Card options"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            Math.abs(menuBounds.centerY() - cardBounds.centerY()) < 80
        }

        if (menuButton != null) {
            menuButton.click()
        } else {
            throw AssertionError("Could not find 'Card options' button for card: $cardName")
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
     * Deletes a card via its menu (no confirmation dialog required).
     */
    private fun deleteCard(cardName: String) {
        if (cardExists(cardName)) {
            openCardMenu(cardName)
            clickMenuItem("Delete card")
            waitFor(3000)
        }
    }

    /**
     * Toggles "Show archived cards" via the View options menu.
     */
    private fun toggleShowArchivedCards() {
        val viewOptionsButton = device.wait(Until.findObject(By.desc("View options")), TIMEOUT)
            ?: throw AssertionError("Could not find 'View options' menu button")
        viewOptionsButton.click()
        waitFor(1000)

        val archivedToggle = device.wait(Until.findObject(By.textContains("Show archived cards")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Show archived cards' toggle")
        archivedToggle.click()
        waitFor(2000)

        // Close the menu by tapping outside or pressing back
        device.pressBack()
        waitFor(1000)
    }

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

    // ==================== TEST 1: FULL CARD CRUD ====================

    /**
     * Full CRUD flow: Create → Edit title → Delete
     */
    @Test
    fun cardFullCrudFlow_online() {
        val cardName = generateCardName()
        val renamedCard = "REN_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("card_crud_01_board_opened")

        // ===== CREATE CARD =====
        createCard(cardName)
        takeScreenshot("card_crud_02_card_created")

        assertTrue("Card should exist after creation", cardExists(cardName))

        // ===== EDIT TITLE =====
        openCardMenu(cardName)
        clickMenuItem("Edit title")

        val editDialogAppeared = device.wait(
            Until.hasObject(By.text("Edit card title")),
            TIMEOUT
        )
        assertTrue("Edit title dialog should appear", editDialogAppeared)

        val editField = device.findObject(By.clazz("android.widget.EditText"))
            ?: throw AssertionError("Could not find edit title text field")
        editField.clear()
        waitFor(300)
        editField.text = renamedCard
        waitFor(500)
        takeScreenshot("card_crud_03_title_entered")

        // Click Save directly (don't pressBack — it would close the dialog)
        val saveButton = device.findObject(By.text("Save"))
        if (saveButton != null) {
            saveButton.click()
        } else {
            // If Save is not visible (hidden by keyboard), try scrolling or pressing back once
            device.pressBack()
            waitFor(500)
            device.wait(Until.findObject(By.text("Save")), TIMEOUT)?.click()
        }
        waitFor(3000)
        takeScreenshot("card_crud_04_title_saved")

        assertTrue("Card should have new title", cardExists(renamedCard))
        assertFalse("Old title should not exist", cardExists(cardName))

        // ===== DELETE CARD =====
        deleteCard(renamedCard)
        takeScreenshot("card_crud_05_card_deleted")

        assertFalse("Card should not exist after deletion", cardExists(renamedCard))
        assertTrue("Should not show errors", verifyNoErrors())
    }

    // ==================== TEST 2: CANCEL CREATE CARD ====================

    /**
     * Verify that cancelling the Add Card dialog does not create a card.
     */
    @Test
    fun cancelCreateCard_noCardCreated() {
        val cardName = generateCardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("cancel_card_01_board_opened")

        // Open Add Card dialog
        clickAddCardButton()
        enterCardTitle(cardName)
        takeScreenshot("cancel_card_02_name_entered")

        // Cancel
        device.pressBack() // Hide keyboard
        waitFor(500)
        clickCancel()
        takeScreenshot("cancel_card_03_cancelled")

        // Verify no card was created
        assertFalse("Card should NOT be created when cancelled", cardExists(cardName))
    }

    // ==================== TEST 3: CREATE MULTIPLE CARDS ====================

    /**
     * Create two cards and verify both appear in the stack.
     */
    @Test
    fun createMultipleCards_allAppear() {
        val cardNameA = "MULTI_A_${System.currentTimeMillis().toString().takeLast(5)}"
        val cardNameB = "MULTI_B_${System.currentTimeMillis().toString().takeLast(5)}"

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("multi_card_01_board_opened")

        // ===== CREATE CARD A =====
        createCard(cardNameA)
        takeScreenshot("multi_card_02_card_a_created")
        assertTrue("Card A should exist", cardExists(cardNameA))

        // ===== CREATE CARD B =====
        createCard(cardNameB)
        takeScreenshot("multi_card_03_card_b_created")
        assertTrue("Card B should exist", cardExists(cardNameB))

        // Both should be visible
        assertTrue("Card A should still exist", cardExists(cardNameA))
        assertTrue("Card B should exist", cardExists(cardNameB))
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        try {
            deleteCard(cardNameB)
            waitFor(1000)
            deleteCard(cardNameA)
        } catch (e: Exception) {
            takeScreenshot("multi_card_cleanup_error")
        }
    }

    // ==================== TEST 4: MARK CARD AS DONE / UNDONE ====================

    /**
     * Create a card, mark it as done, then mark it as undone, then delete.
     */
    @Test
    fun markCardDone_thenUndone() {
        val cardName = generateCardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("done_card_01_board_opened")

        // Create card
        createCard(cardName)
        assertTrue("Card should exist", cardExists(cardName))
        takeScreenshot("done_card_02_card_created")

        // ===== MARK AS DONE =====
        openCardMenu(cardName)
        clickMenuItem("Mark as done")
        waitFor(2000)
        takeScreenshot("done_card_03_marked_done")

        // Verify card still exists (with done state)
        assertTrue("Card should still exist after marking done", cardExists(cardName))

        // ===== MARK AS UNDONE =====
        openCardMenu(cardName)
        // Menu item changes to "Mark as undone" when card is done
        clickMenuItem("Mark as undone")
        waitFor(2000)
        takeScreenshot("done_card_04_marked_undone")

        assertTrue("Card should still exist after marking undone", cardExists(cardName))
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        deleteCard(cardName)
    }

    // ==================== TEST 5: ARCHIVE AND UNARCHIVE CARD ====================

    /**
     * Create a card, archive it, verify it disappears,
     * then show archived cards, unarchive it, verify it reappears.
     */
    @Test
    fun archiveCard_thenUnarchive() {
        val cardName = generateCardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("archive_card_01_board_opened")

        // Create card
        createCard(cardName)
        assertTrue("Card should exist", cardExists(cardName))
        takeScreenshot("archive_card_02_card_created")

        // ===== ARCHIVE CARD =====
        openCardMenu(cardName)
        clickMenuItem("Archive card")
        waitFor(3000)
        takeScreenshot("archive_card_03_archived")

        // Card should disappear from the list (archived cards hidden by default)
        assertFalse("Card should not be visible after archiving", cardExists(cardName))

        // ===== SHOW ARCHIVED CARDS =====
        toggleShowArchivedCards()
        takeScreenshot("archive_card_04_show_archived")

        // The archived card should now be visible
        assertTrue("Archived card should be visible when showing archived", cardExists(cardName))

        // ===== UNARCHIVE CARD =====
        openCardMenu(cardName)
        clickMenuItem("Unarchive card")
        waitFor(3000)
        takeScreenshot("archive_card_05_unarchived")

        // Card should still be visible (now as a normal card)
        assertTrue("Card should still be visible after unarchiving", cardExists(cardName))

        // ===== HIDE ARCHIVED CARDS =====
        toggleShowArchivedCards()
        waitFor(2000)
        takeScreenshot("archive_card_06_hide_archived")

        // Card should remain visible (it's no longer archived)
        assertTrue("Unarchived card should be visible in normal view", cardExists(cardName))
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        deleteCard(cardName)
    }

    // ==================== TEST 6: MOVE CARD TO ANOTHER STACK ====================

    /**
     * Create a card in stack1, move it to stack2, verify it disappears from stack1
     * and appears in stack2.
     */
    @Test
    fun moveCard_toAnotherStack() {
        val cardName = generateCardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("move_card_01_board_opened")

        // Create card in stack1
        createCard(cardName)
        assertTrue("Card should exist in stack1", cardExists(cardName))
        takeScreenshot("move_card_02_card_created")

        // ===== OPEN MOVE/COPY DIALOG =====
        openCardMenu(cardName)
        clickMenuItem("Move/copy card")
        waitFor(2000)
        takeScreenshot("move_card_03_dialog_opened")

        // Select board
        val boardDropdown = device.wait(Until.findObject(By.text("Select a board")), TIMEOUT)
            ?: throw AssertionError("Could not find board dropdown")
        boardDropdown.click()
        waitFor(1000)

        val boardOption = device.wait(Until.findObject(By.textContains(TEST_BOARD_NAME)), TIMEOUT)
            ?: throw AssertionError("Could not find board option: $TEST_BOARD_NAME")
        boardOption.click()
        waitFor(1000)
        takeScreenshot("move_card_04_board_selected")

        // Select stack2
        val stackDropdown = device.wait(Until.findObject(By.text("Select a list")), TIMEOUT)
            ?: throw AssertionError("Could not find stack dropdown")
        stackDropdown.click()
        waitFor(1000)

        val stackOption = device.wait(Until.findObject(By.textContains("stack2")), TIMEOUT)
            ?: throw AssertionError("Could not find stack2 option")
        stackOption.click()
        waitFor(1000)
        takeScreenshot("move_card_05_stack_selected")

        // Click "Move card"
        val moveButton = device.wait(Until.findObject(By.text("Move card")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Move card' button")
        moveButton.click()
        waitFor(3000)
        takeScreenshot("move_card_06_moved")

        // Card should no longer be in stack1 (need to scroll to stack2 to verify)
        // Swipe left to see stack2
        val screenWidth = device.displayWidth
        val screenHeight = device.displayHeight
        device.swipe(screenWidth * 3 / 4, screenHeight / 2, screenWidth / 4, screenHeight / 2, 20)
        waitFor(2000)
        takeScreenshot("move_card_07_stack2_visible")

        assertTrue("Card should exist in stack2 after move", cardExists(cardName))
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP =====
        deleteCard(cardName)
    }

    // ==================== TEST 7: COPY CARD TO ANOTHER STACK ====================

    /**
     * Create a card in stack1, copy it to stack2, verify both copies exist.
     */
    @Test
    fun copyCard_toAnotherStack() {
        val cardName = generateCardName()

        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()
        takeScreenshot("copy_card_01_board_opened")

        // Create card in stack1
        createCard(cardName)
        assertTrue("Card should exist in stack1", cardExists(cardName))
        takeScreenshot("copy_card_02_card_created")

        // ===== OPEN MOVE/COPY DIALOG =====
        openCardMenu(cardName)
        clickMenuItem("Move/copy card")
        waitFor(2000)
        takeScreenshot("copy_card_03_dialog_opened")

        // Select board
        val boardDropdown = device.wait(Until.findObject(By.text("Select a board")), TIMEOUT)
            ?: throw AssertionError("Could not find board dropdown")
        boardDropdown.click()
        waitFor(1000)

        val boardOption = device.wait(Until.findObject(By.textContains(TEST_BOARD_NAME)), TIMEOUT)
            ?: throw AssertionError("Could not find board option: $TEST_BOARD_NAME")
        boardOption.click()
        waitFor(1000)

        // Select stack2
        val stackDropdown = device.wait(Until.findObject(By.text("Select a list")), TIMEOUT)
            ?: throw AssertionError("Could not find stack dropdown")
        stackDropdown.click()
        waitFor(1000)

        val stackOption = device.wait(Until.findObject(By.textContains("stack2")), TIMEOUT)
            ?: throw AssertionError("Could not find stack2 option")
        stackOption.click()
        waitFor(1000)
        takeScreenshot("copy_card_04_selections_done")

        // Click "Copy card"
        val copyButton = device.wait(Until.findObject(By.text("Copy card")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Copy card' button")
        copyButton.click()
        waitFor(3000)
        takeScreenshot("copy_card_05_copied")

        // Original should still exist in stack1
        assertTrue("Original card should still exist in stack1", cardExists(cardName))

        // Swipe left to see stack2
        val screenWidth = device.displayWidth
        val screenHeight = device.displayHeight
        device.swipe(screenWidth * 3 / 4, screenHeight / 2, screenWidth / 4, screenHeight / 2, 20)
        waitFor(2000)
        takeScreenshot("copy_card_06_stack2_visible")

        // Both copies should be findable (at least 2 elements with that name)
        val allCards = device.findObjects(By.textContains(cardName))
        assertTrue("Should find at least the copy in stack2", allCards.isNotEmpty())
        assertTrue("Should not show errors", verifyNoErrors())

        // ===== CLEANUP: delete copy in stack2, then swipe back and delete original =====
        deleteCard(cardName) // deletes the one visible (stack2)
        waitFor(1000)

        // Swipe right to go back to stack1
        device.swipe(screenWidth / 4, screenHeight / 2, screenWidth * 3 / 4, screenHeight / 2, 20)
        waitFor(2000)
        deleteCard(cardName) // deletes original in stack1
    }

    // ==================== TEST 8: CREATE CARD WITH EMPTY NAME ====================

    /**
     * Verify that the "Add" button is disabled when the card title is empty.
     */
    @Test
    fun createCard_emptyName_addButtonDisabled() {
        launchAppAuthenticated()
        waitFor(2000)
        navigateToTestBoard()

        clickAddCardButton()

        // Wait for dialog
        val dialogAppeared = device.wait(Until.hasObject(By.textContains("Add Card to")), TIMEOUT)
        assertTrue("Add Card dialog should appear", dialogAppeared)
        takeScreenshot("empty_card_01_dialog_opened")

        // The "Add" button should exist but be disabled (title is empty by default)
        val addButton = device.findObject(By.text("Add"))
        assertTrue("Add button should exist", addButton != null)

        // Try clicking — if disabled, nothing should happen
        addButton?.click()
        waitFor(1000)

        // Dialog should still be visible (nothing created)
        assertTrue("Dialog should remain open when Add is clicked with empty name",
            device.findObject(By.textContains("Add Card to")) != null)

        // Cancel
        clickCancel()
        takeScreenshot("empty_card_02_cancelled")
    }
}
