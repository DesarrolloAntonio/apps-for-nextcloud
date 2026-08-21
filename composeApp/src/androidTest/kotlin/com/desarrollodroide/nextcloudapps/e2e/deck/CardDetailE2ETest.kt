package com.desarrollodroide.nextcloudapps.e2e.deck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E tests for the Card Detail screen in Deck.
 *
 * Tests 1-7, 10-12: Read-only tests using "filter_tests" board (known card configurations).
 * Tests 8-9, 13: Modification tests using "card_tests" board (create temporary card, test, cleanup).
 *
 * Board: "filter_tests" stacks:
 * - "main": 11 cards (Active Simple, Active Bug, Active Both Labels, Active Assigned, etc.)
 * - "view options": 3 cards (Card With Image [has attachment], Archived Simple, Archived With Image)
 *
 * Board: "card_tests" stacks:
 * - "stack1": empty (tests create/delete temporary cards)
 *
 * Board setup: see E2E_SERVER_SETUP.md
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardDetailE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardDetailE2ETest : BaseE2ETest() {

    companion object {
        private const val TIMEOUT = 5_000L
        private const val LONG_TIMEOUT = 10_000L
        private const val FILTER_BOARD = "filter_tests"
        private const val CARD_BOARD = "card_tests"
    }

    // ==================== NAVIGATION HELPERS ====================

    private fun navigateToDeck() {
        val deckButton = device.wait(Until.findObject(By.textContains("Deck")), TIMEOUT)
        deckButton?.click()
        waitFor(3000)
    }

    private fun openBoard(boardName: String) {
        val board = findBoardScrolling(boardName)
            ?: throw AssertionError("Could not find board: $boardName")
        board.click()
        waitFor(3000)
    }

    private fun navigateToBoard(boardName: String) {
        navigateToDeck()
        openBoard(boardName)
    }

    // ==================== CARD DETAIL HELPERS ====================

    /**
     * Opens a card detail via the card options menu → "Card details".
     * Direct tap on the card doesn't work with UIAutomator because compose-reorderable's
     * dragAfterLongPress gesture handler intercepts the pointer events.
     */
    private fun openCardDetail(cardName: String) {
        openCardMenu(cardName)
        clickMenuItem("Card details")
        waitFor(2000)
    }

    /**
     * Opens a card detail, scrolling down the card list if needed.
     * Use this for cards that may be below the viewport (e.g. "Done Simple" at position 9).
     */
    private fun openCardDetailWithScroll(cardName: String, maxScrolls: Int = 5) {
        if (device.findObject(By.text(cardName)) != null) {
            openCardDetail(cardName)
            return
        }
        for (i in 0 until maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.text(cardName)) != null) {
                openCardDetail(cardName)
                return
            }
        }
        throw AssertionError("Could not find card: $cardName after scrolling")
    }

    /**
     * Closes the card detail by tapping the back button.
     */
    private fun closeCardDetail() {
        val backButton = device.wait(Until.findObject(By.desc("Back")), TIMEOUT)
            ?: throw AssertionError("Could not find Back button")
        backButton.click()
        waitFor(1500)
    }

    /**
     * Selects a tab in the card detail screen by contentDescription.
     */
    private fun selectTab(tabName: String) {
        val tab = device.wait(Until.findObject(By.desc(tabName)), TIMEOUT)
            ?: throw AssertionError("Could not find tab: $tabName")
        tab.click()
        waitFor(1500)
    }

    /**
     * Scrolls down in the card detail screen.
     */
    private fun scrollDownInDetail() {
        val displayHeight = device.displayHeight
        val displayWidth = device.displayWidth
        device.swipe(
            displayWidth / 2,
            displayHeight * 3 / 4,
            displayWidth / 2,
            displayHeight / 4,
            10
        )
        waitFor(500)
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
        waitFor(1500)
    }

    /**
     * Checks if text is visible on screen, scrolling down if needed.
     */
    private fun findTextWithScroll(text: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.text(text)) != null) return true
        for (i in 0 until maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.text(text)) != null) return true
        }
        return false
    }

    /**
     * Checks if text containing a substring is visible, scrolling if needed.
     */
    private fun findTextContainsWithScroll(text: String, maxScrolls: Int = 3): Boolean {
        if (device.findObject(By.textContains(text)) != null) return true
        for (i in 0 until maxScrolls) {
            scrollDownInDetail()
            if (device.findObject(By.textContains(text)) != null) return true
        }
        return false
    }

    // ==================== TEXT INPUT HELPERS ====================

    /**
     * Types text into a focused Compose BasicTextField using ADB shell `input text`.
     * BasicTextField doesn't respond to UIAutomator's .text setter,
     * so we inject keystrokes at the system level.
     * Spaces are encoded as %s for the `input text` command.
     */
    private fun typeTextViaShell(text: String) {
        // `input text` doesn't support spaces directly — encode them as %s
        val escaped = text.replace(" ", "%s")
        device.executeShellCommand("input text $escaped")
        waitFor(500)
    }

    // ==================== CARD CRUD HELPERS (for card_tests board) ====================

    private fun generateCardName(): String = "DETAIL_${System.currentTimeMillis().toString().takeLast(6)}"

    private fun clickAddCardButton() {
        val addButton = device.wait(Until.findObject(By.text("Add Card")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Add Card' button")
        addButton.click()
        waitFor(1000)
    }

    private fun enterCardTitle(title: String) {
        val dialogAppeared = device.wait(Until.hasObject(By.textContains("Add Card to")), TIMEOUT)
        if (!dialogAppeared) throw AssertionError("Add Card dialog did not appear")
        waitFor(500)
        val textFields = device.findObjects(By.clazz("android.widget.EditText"))
        val titleField = textFields.firstOrNull()
            ?: throw AssertionError("Could not find card title text field")
        titleField.click()
        waitFor(300)
        titleField.text = title
        waitFor(500)
    }

    private fun clickAddInDialog() {
        val addButton = device.findObject(By.text("Add"))
        if (addButton != null) {
            addButton.click()
        } else {
            device.pressBack()
            waitFor(500)
            device.wait(Until.findObject(By.text("Add")), TIMEOUT)?.click()
        }
        waitFor(3000)
    }

    private fun createCard(cardName: String) {
        clickAddCardButton()
        enterCardTitle(cardName)
        clickAddInDialog()
        val cardAppeared = device.wait(Until.hasObject(By.text(cardName)), LONG_TIMEOUT)
        if (!cardAppeared) takeScreenshot("create_card_failed_$cardName")
    }

    private fun openCardMenu(cardName: String) {
        waitFor(500)
        // Baja la lista antes de rendirse: la columna de la pila es perezosa y una tarjeta por
        // debajo del borde no existe en el árbol. Ver README §1.4.
        val cardTitle = findScrolling(By.text(cardName))
            ?: throw AssertionError("Could not find card: $cardName ni bajando la lista")
        val cardBounds = cardTitle.visibleBounds
        val allMenuButtons = device.findObjects(By.desc("Card options"))
        val menuButton = allMenuButtons.firstOrNull { menuBtn ->
            val menuBounds = menuBtn.visibleBounds
            Math.abs(menuBounds.centerY() - cardBounds.centerY()) < 80
        } ?: throw AssertionError("Could not find 'Card options' button for card: $cardName")
        menuButton.click()
        waitFor(1000)
    }

    private fun clickMenuItem(menuText: String) {
        device.wait(Until.findObject(By.textContains(menuText)), TIMEOUT)?.click()
        waitFor(1000)
    }

    private fun deleteCard(cardName: String) {
        try {
            // If we're still inside card detail, go back to board view
            for (i in 0 until 3) {
                if (device.findObject(By.desc("Back")) != null &&
                    device.findObject(By.desc("Details")) != null
                ) {
                    device.pressBack()
                    waitFor(1000)
                } else break
            }
            waitFor(500)
            if (device.findObject(By.text(cardName)) != null) {
                openCardMenu(cardName)
                clickMenuItem("Delete card")
                waitFor(3000)
            }
        } catch (e: Throwable) {
            // Cleanup best-effort
        }
    }

    // ==================== READ-ONLY TESTS (filter_tests board) ====================

    /**
     * Test 1: Open card detail from board view.
     * Tap on card → detail opens with title, back button, tabs.
     */
    @Test
    fun cardDetail_opensFromBoard() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Verify back button
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible", backButton)

        // Verify tabs exist
        val detailsTab = device.findObject(By.desc("Details"))
        assertNotNull("Details tab should be visible", detailsTab)

        val attachmentsTab = device.findObject(By.desc("Attachments"))
        assertNotNull("Attachments tab should be visible", attachmentsTab)

        closeCardDetail()
    }

    /**
     * Test 2: Navigate between all 4 tabs and verify each tab's content.
     * Details → Labels visible, Attachments → "No attachments yet",
     * Comments → "No comments yet", Activity → "Recent activity".
     */
    @Test
    fun cardDetail_navigateTabs() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Details tab (default) — verify key sections
        val detailsTab = device.findObject(By.desc("Details"))
        assertNotNull("Details tab should exist", detailsTab)
        assertTrue("Labels section should be visible", findTextWithScroll("Labels"))

        // Attachments tab — verify empty state
        selectTab("Attachments")
        val noAttachments = device.wait(Until.findObject(By.text("No attachments yet")), TIMEOUT)
        assertNotNull("'No attachments yet' should be visible", noAttachments)

        // Comments tab — verify empty state
        selectTab("Comments")
        val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
        assertNotNull("'No comments yet' should be visible", noComments)
        val commentInput = device.findObject(By.textContains("Write a comment"))
        assertNotNull("Comment input should be visible", commentInput)

        // Activity tab — verify activity section
        selectTab("Activity")
        val activityHeader = device.wait(Until.findObject(By.text("Recent activity")), TIMEOUT)
        assertNotNull("'Recent activity' should be visible", activityHeader)

        // Back to Details
        selectTab("Details")
        waitFor(500)
        assertTrue("Labels should still be visible in Details tab", findTextWithScroll("Labels"))

        closeCardDetail()
    }

    /**
     * Test 3: Card with label shows label chip in Details tab.
     * Open "Active Bug" → Bug label chip visible.
     */
    @Test
    fun cardDetail_showsLabels() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Bug")

        // Verify Bug label is visible in the detail
        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))

        closeCardDetail()
    }

    /**
     * Test 4: Card with multiple labels shows all label chips.
     * Open "Active Both Labels" → Bug + Feature labels visible.
     */
    @Test
    fun cardDetail_showsMultipleLabels() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Both Labels")

        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))
        assertTrue("Feature label should be visible", findTextWithScroll("Feature"))

        closeCardDetail()
    }

    /**
     * Test 5: Card with assigned user shows user info.
     * Open "Active Assigned" → the configured test username should be visible.
     */
    @Test
    fun cardDetail_showsAssignedUser() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Assigned")

        assertTrue(
            "Assigned user should be visible",
            findTextContainsWithScroll(E2ETestConfig.username)
        )

        closeCardDetail()
    }

    /**
     * Test 6: Card with due date shows the date.
     * Open "Active With Due" → date text visible.
     */
    @Test
    fun cardDetail_showsDueDate() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active With Due")

        // Due date is 2026-02-11 — look for formatted date
        assertTrue(
            "Due date should be visible",
            findTextContainsWithScroll("2026")
        )

        closeCardDetail()
    }

    /**
     * Test 7: Done card shows "Completed" status.
     * Open "Done Simple" → "Completed" text visible.
     */
    @Test
    fun cardDetail_showsCompletedStatus() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetailWithScroll("Done Simple")

        assertTrue(
            "'Completed' status should be visible",
            findTextWithScroll("Completed")
        )

        closeCardDetail()
    }

    // ==================== MODIFICATION TESTS (card_tests board) ====================

    /**
     * Test 8: Mark as done and unmark.
     * Create temp card → open detail → mark as done → verify "Completed" → unmark → verify reverted.
     */
    @Test
    fun cardDetail_markDoneAndUnmark() {
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)

        val cardName = generateCardName()
        createCard(cardName)

        try {
            openCardDetail(cardName)

            // Verify "Mark as done" button exists
            assertTrue(
                "'Mark as done' button should be visible",
                findTextWithScroll("Mark as done")
            )

            // Click "Mark as done"
            val markDoneButton = device.findObject(By.text("Mark as done"))
                ?: throw AssertionError("Could not find 'Mark as done' button")
            markDoneButton.click()
            waitFor(3000)

            // Verify "Completed" text appears
            assertTrue(
                "'Completed' should be visible after marking done",
                findTextWithScroll("Completed")
            )

            // Unmark: click the X button (contentDescription "Unmark as done")
            val unmarkButton = device.wait(Until.findObject(By.desc("Unmark as done")), TIMEOUT)
                ?: throw AssertionError("Could not find 'Unmark as done' button")
            unmarkButton.click()
            waitFor(3000)

            // Verify "Mark as done" button is back (card is no longer done)
            assertTrue(
                "'Mark as done' should be visible after unmarking",
                findTextWithScroll("Mark as done")
            )

            closeCardDetail()
        } finally {
            // Cleanup: delete the temporary card
            deleteCard(cardName)
        }
    }

    /**
     * Test 9: Edit description.
     * Create temp card → open detail → edit description → save → close → reopen → verify persisted.
     */
    @Test
    fun cardDetail_editDescription() {
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)

        val cardName = generateCardName()
        val testDescription = "E2Edesc${System.currentTimeMillis().toString().takeLast(6)}"
        createCard(cardName)

        try {
            openCardDetail(cardName)

            // Scroll to description section
            findTextWithScroll("Description")

            // Click the edit button (pencil icon, contentDescription "Edit")
            val editButton = device.wait(Until.findObject(By.desc("Edit")), TIMEOUT)
                ?: throw AssertionError("Could not find Edit button for description")
            editButton.click()
            waitFor(1000)

            // Find the description text field and enter text
            // BasicTextField in Compose doesn't respond to UIAutomator's .text setter,
            // so we click the field to focus it and then paste from clipboard.
            val descField = device.wait(
                Until.findObject(By.textContains("Add a description")),
                TIMEOUT
            ) ?: device.wait(
                Until.findObject(By.clazz("android.widget.EditText")),
                TIMEOUT
            ) ?: throw AssertionError("Could not find description text field")
            descField.click()
            waitFor(500)
            typeTextViaShell(testDescription)
            waitFor(500)

            // Dismiss keyboard/autocomplete suggestions before looking for Save button
            device.pressBack()
            waitFor(500)

            // Click save button (checkmark icon, contentDescription "Save")
            val saveButton = device.wait(Until.findObject(By.desc("Save")), TIMEOUT)
                ?: throw AssertionError("Could not find Save button")
            saveButton.click()
            waitFor(5000) // Wait for async network save to complete

            // Close card detail
            closeCardDetail()
            waitFor(3000)

            // Reopen card and verify description persisted
            openCardDetail(cardName)
            waitFor(3000)

            assertTrue(
                "Description should persist after saving",
                findTextContainsWithScroll(testDescription)
            )

            closeCardDetail()
        } finally {
            // Cleanup: delete the temporary card
            deleteCard(cardName)
        }
    }

    // ==================== NAVIGATION TEST ====================

    /**
     * Test 10: Back navigation from card detail.
     * Open card detail → press back → board view restored.
     */
    @Test
    fun cardDetail_backNavigation() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Verify we're in card detail
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible in card detail", backButton)

        // Press back
        closeCardDetail()

        // Verify board view is restored — card should be visible in the list again
        val cardInList = device.wait(Until.findObject(By.text("Active Simple")), TIMEOUT)
        assertNotNull("Card should be visible in board view after back", cardInList)
    }

    // ==================== ATTACHMENTS & COMMENTS TESTS ====================

    /**
     * Test 11: Card with attachment shows it in Attachments tab.
     * Swipe to "view options" stack → open "Card With Image" → Attachments tab → file visible.
     */
    @Test
    fun cardDetail_showsAttachment() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        // Swipe to "view options" stack where "Card With Image" lives
        swipeToNextStack()

        val card = device.wait(Until.findObject(By.text("Card With Image")), TIMEOUT)
        assertNotNull("'Card With Image' should be visible in view options stack", card)
        openCardDetail("Card With Image")

        // Go to Attachments tab
        selectTab("Attachments")

        // Should NOT show empty state — file should be listed
        val noAttachments = device.findObject(By.text("No attachments yet"))
        assertTrue(
            "Should NOT show 'No attachments yet' for card with attachment",
            noAttachments == null
        )

        // "Add attachment" button should still be visible (for adding more)
        val addButton = device.wait(Until.findObject(By.text("Add attachment")), TIMEOUT)
        assertNotNull("'Add attachment' button should be visible", addButton)

        closeCardDetail()
    }

    /**
     * Test 12: Card without comments shows empty state in Comments tab.
     * Open "Active Simple" → Comments tab → "No comments yet" + input field visible.
     */
    @Test
    fun cardDetail_commentsEmptyState() {
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)

        openCardDetail("Active Simple")

        // Go to Comments tab
        selectTab("Comments")

        // Verify empty state
        val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
        assertNotNull("'No comments yet' should be visible", noComments)

        // Verify comment input field is present
        val commentInput = device.findObject(By.textContains("Write a comment"))
        assertNotNull("Comment input placeholder should be visible", commentInput)

        // Verify send button exists
        val sendButton = device.findObject(By.desc("Send"))
        assertNotNull("Send button should be visible", sendButton)

        closeCardDetail()
    }

    /**
     * Test 13: Add a comment, verify it appears, then delete it.
     * Create temp card → open detail → Comments tab → write comment → send →
     * verify comment appears → delete comment → verify empty state.
     */
    @Test
    fun cardDetail_addAndDeleteComment() {
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)

        val cardName = generateCardName()
        val commentText = "E2E test comment ${System.currentTimeMillis()}"
        createCard(cardName)

        try {
            openCardDetail(cardName)

            // Go to Comments tab
            selectTab("Comments")
            waitFor(1000)

            // Verify empty state
            val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
            assertNotNull("'No comments yet' should be visible initially", noComments)

            // Find comment input and type text
            val commentField = device.wait(
                Until.findObject(By.clazz("android.widget.EditText")),
                TIMEOUT
            ) ?: throw AssertionError("Could not find comment input field")
            commentField.click()
            waitFor(300)
            commentField.text = commentText
            waitFor(500)

            // Click send
            val sendButton = device.wait(Until.findObject(By.desc("Send")), TIMEOUT)
                ?: throw AssertionError("Could not find Send button")
            sendButton.click()
            waitFor(3000)

            // Verify comment appears in the list
            assertTrue(
                "Comment text should be visible after sending",
                findTextContainsWithScroll(commentText)
            )

            // Verify "No comments yet" is gone
            val noCommentsAfter = device.findObject(By.text("No comments yet"))
            assertTrue(
                "'No comments yet' should be hidden after adding a comment",
                noCommentsAfter == null
            )

            // Delete the comment
            val deleteButton = device.wait(Until.findObject(By.desc("Delete")), TIMEOUT)
                ?: throw AssertionError("Could not find Delete button on comment")
            deleteButton.click()
            waitFor(1000)

            // Wait for confirmation dialog to appear (title: "Delete comment")
            val dialogTitle = device.wait(
                Until.findObject(By.text("Delete comment")),
                TIMEOUT
            )
            assertNotNull("Delete confirmation dialog should appear", dialogTitle)

            // Click the "Delete" confirmation button in the dialog
            val confirmDelete = device.wait(Until.findObject(By.text("Delete")), TIMEOUT)
                ?: throw AssertionError("Could not find Delete confirmation button")
            confirmDelete.click()
            waitFor(3000)

            // Verify empty state is back
            val noCommentsRestored = device.wait(
                Until.findObject(By.text("No comments yet")),
                TIMEOUT
            )
            assertNotNull("'No comments yet' should be back after deleting comment", noCommentsRestored)

            closeCardDetail()
        } finally {
            deleteCard(cardName)
        }
    }
}
