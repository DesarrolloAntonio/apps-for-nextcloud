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
 * Tests 1-7, 10, 12: read-only tests. Each seeds its OWN column `QA_E2E_CardDetail_<n>` on
 * "filter_tests" through the Deck API with six cards of known configuration (see
 * `openSeededColumn`). Test 11 reads the seeded "Card With Image" of the "view options" column.
 * Tests 8-9, 13 and the system-back one: modification tests. Each creates its OWN column
 * `QA_E2E_CardDetail_<n>` on "card_tests" through the Deck API, works only inside it and deletes it
 * in tearDown (see [DeckTestApi]).
 *
 * Board: "filter_tests" — "view options": "Card With Image" [has attachment].
 *
 *
 * Board setup: see E2E_SERVER_SETUP.md
 *
 * Run with:
 * ./gradlew :composeApp:connectedAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.desarrollodroide.nextcloudapps.e2e.deck.CardDetailE2ETest
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CardDetailE2ETest : CardDetailE2EBase() {

    companion object {
        private const val FILTER_BOARD = "filter_tests"
        private const val CARD_BOARD = "card_tests"

        /** Cards of the seeded own column on `filter_tests` (see [openSeededColumn]). */
        private const val SIMPLE = "Det Simple"
        private const val BUG = "Det Bug"
        private const val BOTH_LABELS = "Det Both Labels"
        private const val ASSIGNED = "Det Assigned"
        private const val WITH_DUE = "Det With Due"
        private const val DONE = "Det Done"
    }

    /**
     * For tests that only READ the detail: an own column `QA_E2E_CardDetail_<n>` on
     * `filter_tests` (where the Bug/Feature labels are), seeded through the API with six cards of
     * known configuration and deleted in `tearDown`.
     *
     * The tests don't read the shared "main" column (11 cards, also used by `FilterE2ETest` and
     * `CardAttributesE2ETest`): leftovers from another suite would change its content, and in such a
     * long column the card's ⋮ was searched for by scrolling and went stale (StaleObject).
     */
    private fun openSeededColumn() {
        val col = createOwnColumns(FILTER_BOARD).first()
        val b = col.boardId
        val s = col.id
        val bug = DeckTestApi.labelId(b, "Bug")
        DeckTestApi.createCard(b, s, SIMPLE, order = 0)
        DeckTestApi.createCard(b, s, BUG, order = 1).also { DeckTestApi.assignLabel(b, s, it, bug) }
        DeckTestApi.createCard(b, s, BOTH_LABELS, order = 2).also {
            DeckTestApi.assignLabel(b, s, it, bug)
            DeckTestApi.assignLabel(b, s, it, DeckTestApi.labelId(b, "Feature"))
        }
        DeckTestApi.createCard(b, s, ASSIGNED, order = 3).also {
            DeckTestApi.assignUser(b, s, it, E2ETestConfig.username)
        }
        DeckTestApi.createCard(b, s, WITH_DUE, order = 4, duedate = "2026-02-11T10:34:22+00:00")
        DeckTestApi.createCard(b, s, DONE, order = 5).also { DeckTestApi.markDone(b, s, it, DONE) }

        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        requireColumnShown()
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

    /**
     * Creates the test's own column on `card_tests` through the API (before launching the app),
     * opens the board and brings the column into view. Cards created by the test go there and are
     * deleted with it in `tearDown`, whatever happens: no stray `DETAIL_*` cards are left in `stack1`
     * (see [DeckTestApi]).
     */
    private fun openOwnColumn() {
        createOwnColumns(CARD_BOARD)
        launchAppAuthenticated()
        navigateToBoard(CARD_BOARD)
        requireColumnShown()
    }

    /** Creates a card in the own column and fails if it doesn't show up there. */
    private fun createCard(cardName: String) = createCardInColumn(cardName)

    // ==================== READ-ONLY TESTS (filter_tests board) ====================

    /**
     * Closes the card with the **system Back** and opens the same one again.
     *
     * The internal NavHost used to handle Back without telling whoever stores the open card, so the
     * second attempt set the same id and nothing opened. `openCardDetail` fails with its own
     * message if the detail doesn't appear.
     */
    @Test
    fun cardDetail_closedWithSystemBack_opensAgain() {
        // Column with a single card (the one the test creates): in "filter_tests" the 11-card column
        // did not scroll back to the top and the test never reached its first check.
        openOwnColumn()
        val cardName = generateCardName()
        createCard(cardName)

        openCardDetail(cardName)
        device.pressBack()
        assertTrue(
            "System Back should return to the board",
            device.wait(Until.gone(By.res("card_tab_details")), TIMEOUT)
        )

        openCardDetail(cardName)
        closeCardDetail()
    }

    /**
     * Test 1: Open card detail from board view.
     * Tap on card → detail opens with title, back button, tabs.
     */
    @Test
    fun cardDetail_opensFromBoard() {
        openSeededColumn()

        openCardDetail(SIMPLE)

        // Verify back button
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible", backButton)

        // Verify tabs exist
        val detailsTab = device.findObject(By.res("card_tab_details"))
        assertNotNull("Details tab should be visible", detailsTab)

        val filesTab = device.findObject(By.res("card_tab_files"))
        assertNotNull("Files tab should be visible", filesTab)

        closeCardDetail()
    }

    /**
     * Test 2: Navigate between all 4 tabs and verify each tab's content.
     * Details → Labels visible, Attachments → "No attachments yet",
     * Comments → "No comments yet", Activity → "Recent activity".
     */
    @Test
    fun cardDetail_navigateTabs() {
        openSeededColumn()

        openCardDetail(SIMPLE)

        // Details tab (default) — verify key sections
        val detailsTab = device.findObject(By.res("card_tab_details"))
        assertNotNull("Details tab should exist", detailsTab)
        // "Active Simple" has nothing, so its attributes are chips, not rows: the labels one is
        // the one that opens its dialog.
        assertTrue(
            "Labels chip should be visible",
            findResScrollingUp("card_attr_add_labels")
        )

        // Files tab — verify empty state
        selectTab("Files")
        // With a network timeout: the tab asks the server for attachments before drawing the empty state.
        assertTrue("'No attachments yet' should be visible", waitForText("No attachments yet", 20_000))

        // Comments tab — verify empty state
        selectTab("Comments")
        val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
        assertNotNull("'No comments yet' should be visible", noComments)
        val commentInput = device.findObject(By.res("card_comment_input"))
        assertNotNull("Comment input should be visible", commentInput)

        // Activity tab — verify activity section
        selectTab("Activity")
        val activityHeader = device.wait(Until.findObject(By.text("Recent activity")), TIMEOUT)
        assertNotNull("'Recent activity' should be visible", activityHeader)

        // Back to Details
        selectTab("Details")
        waitFor(500)
        assertTrue(
            "Labels chip should still be visible in Details tab",
            findResScrollingUp("card_attr_add_labels")
        )

        closeCardDetail()
    }

    /**
     * Test 3: Card with label shows label chip in Details tab.
     * Open BUG → Bug label chip visible.
     */
    @Test
    fun cardDetail_showsLabels() {
        openSeededColumn()

        openCardDetail(BUG)

        // Verify Bug label is visible in the detail
        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))

        closeCardDetail()
    }

    /**
     * Test 4: Card with multiple labels shows all label chips.
     * Open BOTH_LABELS → Bug + Feature labels visible.
     */
    @Test
    fun cardDetail_showsMultipleLabels() {
        openSeededColumn()

        openCardDetail(BOTH_LABELS)

        assertTrue("Bug label should be visible", findTextWithScroll("Bug"))
        assertTrue("Feature label should be visible", findTextWithScroll("Feature"))

        closeCardDetail()
    }

    /**
     * Test 5: Card with assigned user shows user info.
     * Open ASSIGNED → the configured test username should be visible.
     */
    @Test
    fun cardDetail_showsAssignedUser() {
        openSeededColumn()

        openCardDetail(ASSIGNED)

        assertTrue(
            "Assigned user should be visible",
            findTextContainsWithScroll(E2ETestConfig.username)
        )

        closeCardDetail()
    }

    /**
     * Test 6: Card with due date shows the date.
     * Open WITH_DUE → date text visible.
     */
    @Test
    fun cardDetail_showsDueDate() {
        openSeededColumn()

        openCardDetail(WITH_DUE)

        // Due date is 2026-02-11 — look for formatted date
        assertTrue(
            "Due date should be visible",
            findTextContainsWithScroll("2026")
        )

        closeCardDetail()
    }

    /**
     * Test 7: Done card shows "Completed" status.
     * Open DONE → "Completed" text visible.
     */
    @Test
    fun cardDetail_showsCompletedStatus() {
        openSeededColumn()

        openCardDetailWithScroll(DONE)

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
        openOwnColumn()

        val cardName = generateCardName()
        createCard(cardName)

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

        // With a timeout and WITHOUT scrolling. Marking as done is a server round-trip: it takes about
        // eight seconds by hand, so a fixed 3 000 ms was too short. And `findTextWithScroll` would
        // scroll the page and leave the button off screen just as its label changed.
        assertTrue(
            "'Completed' should be visible after marking done",
            waitForText("Completed", timeoutMs = 20_000)
        )

        // Unmarking means pressing the SAME button again, which now reads "Completed". There is no
        // separate X ("Unmark as done"): the main action is a split button above the tabs and it
        // toggles, instead of living inside the Details tab.
        val unmarkButton = device.wait(Until.findObject(By.text("Completed")), TIMEOUT)
            ?: throw AssertionError("Could not find 'Completed' button to unmark")
        unmarkButton.click()

        assertTrue(
            "'Mark as done' should be visible after unmarking",
            waitForText("Mark as done", timeoutMs = 20_000)
        )

        closeCardDetail()
    }

    /**
     * Test 9: Edit description.
     * Create temp card → open detail → edit description → save → close → reopen → verify persisted.
     */
    @Test
    fun cardDetail_editDescription() {
        openOwnColumn()

        val cardName = generateCardName()
        val testDescription = "E2Edesc${System.currentTimeMillis().toString().takeLast(6)}"
        createCard(cardName)

        openCardDetail(cardName)

        // Scroll to description section
        findTextWithScroll("Description")

        // The pencil of the "Description" ROW (same height as the label), checking that it enters
        // edit mode (the pencil becomes "Save") before going on.
        //
        // ⚠️ On this screen the accessibility tree the test sees goes STALE after the tap: the
        // screenshot shows edit mode and `findObject` still sees "Edit" and the empty text (a
        // `uiautomator dump` from the shell does see the change). So the UiAutomation cache is cleared
        // before each lookup that depends on the change. Without this, the retry would "tap Edit" again
        // (which was already ✓ Save) and leave edit mode.
        val descriptionLabel = device.wait(Until.findObject(By.text("Description")), TIMEOUT)
            ?: throw AssertionError("The Description section is not visible")
        val y = descriptionLabel.visibleBounds.centerY()
        val editButton = device.findObjects(By.desc("Edit")).firstOrNull {
            Math.abs(it.visibleBounds.centerY() - y) < 80
        } ?: throw AssertionError("Could not find Edit button for description")
        editButton.click()
        assertTrue(
            "The description should enter edit mode when the pencil is tapped",
            waitFresh(By.desc("Save")) != null
        )

        // By tag: the screen's "first EditText" is the card TITLE (header), and that is how the
        // description ended up typed into the title.
        val descField = waitFresh(By.res("card_description_input")) ?: run {
            takeScreenshot("desc_field_missing")
            throw AssertionError("Could not find description text field (card_description_input)")
        }
        descField.click()
        waitFor(500)
        typeTextViaShell(testDescription)
        waitFor(500)

        // WITHOUT Back: with a half-written description Back doesn't hide the keyboard, it opens
        // "Discard changes?". The ✓ is in the section header, above the keyboard, so it is tapped
        // directly.

        // Click save button (checkmark icon, contentDescription "Save")
        val saveButton = waitFresh(By.desc("Save")) ?: run {
            takeScreenshot("desc_save_missing")
            throw AssertionError("Could not find Save button")
        }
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
    }

    // ==================== NAVIGATION TEST ====================

    /**
     * Test 10: Back navigation from card detail.
     * Open card detail → press back → board view restored.
     */
    @Test
    fun cardDetail_backNavigation() {
        openSeededColumn()

        openCardDetail(SIMPLE)

        // Verify we're in card detail
        val backButton = device.findObject(By.desc("Back"))
        assertNotNull("Back button should be visible in card detail", backButton)

        // Press back
        closeCardDetail()

        // Verify board view is restored — card should be visible in the list again
        val cardInList = device.wait(Until.findObject(By.text(SIMPLE)), TIMEOUT)
        assertNotNull("Card should be visible in board view after back", cardInList)
    }

    // ==================== ATTACHMENTS & COMMENTS TESTS ====================

    /**
     * Test 11: Card with attachment shows it in Attachments tab.
     * Swipe to "view options" stack → open "Card With Image" → Attachments tab → file visible.
     */
    @Test
    fun cardDetail_showsAttachment() {
        // Reads the seeded card "Card With Image" of the "view options" column (nobody writes to it).
        // No own column: uploading an attachment through the API would leave a file in Files.
        // The search happens INSIDE that column; blindly swiping "to the next one" would look for the
        // ⋮ on the whole screen.
        val boardId = DeckTestApi.boardId(FILTER_BOARD)
        activeColumn = DeckTestApi.stacks(boardId).keys.first { it.trim() == "view options" }
        launchAppAuthenticated()
        navigateToBoard(FILTER_BOARD)
        requireColumnShown()

        val card = waitInColumn(By.text("Card With Image"), timeoutMs = TIMEOUT)
        assertNotNull("'Card With Image' should be visible in view options stack", card)
        openCardDetail("Card With Image")

        // Go to Attachments tab
        selectTab("Files")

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
     * Open SIMPLE → Comments tab → "No comments yet" + input field visible.
     */
    @Test
    fun cardDetail_commentsEmptyState() {
        openSeededColumn()

        openCardDetail(SIMPLE)

        // Go to Comments tab
        selectTab("Comments")

        // Verify empty state
        val noComments = device.wait(Until.findObject(By.text("No comments yet")), TIMEOUT)
        assertNotNull("'No comments yet' should be visible", noComments)

        // Verify comment input field is present
        val commentInput = device.findObject(By.res("card_comment_input"))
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
        openOwnColumn()

        val cardName = generateCardName()
        val commentText = "E2E test comment ${System.currentTimeMillis()}"
        createCard(cardName)

        openCardDetail(cardName)

        // Go to Comments tab
        selectTab("Comments")
        waitFor(1000)

        // The empty state doesn't show until the tab has finished asking the server for comments, which
        // takes the same ~8 s as the other round-trips. With the 5 s `TIMEOUT` it was checked while
        // still loading.
        assertTrue(
            "'No comments yet' should be visible initially",
            waitForText("No comments yet", timeoutMs = 20_000)
        )

        // Find comment input and type text
        // By tag, NOT "the first EditText": the detail has TWO text fields (the card title in the
        // header is a `BasicTextField`) and the first one is that. Otherwise the comment ends up typed
        // into the title and cards named "E2E test comment <timestamp>" are left in `card_tests`.
        val commentField = device.wait(
            Until.findObject(By.res("card_comment_input")),
            TIMEOUT
        ) ?: throw AssertionError("Could not find comment input field (card_comment_input)")
        commentField.click()
        waitFor(300)
        commentField.text = commentText
        waitFor(500)

        // Click send
        val sendButton = device.wait(Until.findObject(By.desc("Send")), TIMEOUT)
            ?: throw AssertionError("Could not find Send button")
        sendButton.click()

        // With a timeout and WITHOUT scrolling: posting the comment goes to the server and takes about
        // six seconds. `findTextContainsWithScroll` would also scroll the page up to three times, and
        // the comment's delete icon would end up off screen, giving a misleading "Could not find
        // Delete button on comment".
        assertTrue(
            "Comment text should be visible after sending",
            waitForTextContains(commentText)
        )

        // Verify "No comments yet" is gone. With a timeout: `waitForTextContains` finds the comment
        // text already in the FIELD, before the send returns from the server, and at that moment the
        // empty state is still there.
        assertTrue(
            "'No comments yet' should be hidden after adding a comment",
            device.wait(Until.gone(By.text("No comments yet")), 20_000)
        )

        // Careful! "Delete" is also the description of Gboard's delete key, and the keyboard is still
        // open after sending: `By.desc("Delete")` would tap the KEY and the dialog would never show.
        // The search is limited to the app package.
        val commentDeleteSelector = By.desc("Delete").pkg(
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.packageName
        )
        // Delete the comment. With a long timeout: the comment row has just arrived from the server
        // and its actions take a bit longer to be in the tree than its text.
        val limite = System.currentTimeMillis() + 20_000
        var deleteButton = device.findObject(commentDeleteSelector)
        while (deleteButton == null && System.currentTimeMillis() < limite) {
            device.waitForIdle(500)
            deleteButton = device.findObject(commentDeleteSelector)
        }
        if (deleteButton == null) {
            takeScreenshot("comment_delete_not_found")
            throw AssertionError("Could not find Delete button on comment")
        }
        // Wait for confirmation dialog to appear (title: "Delete comment"). Retried: the comment row
        // is redrawn when the server response arrives (the optimistic one is replaced by the real
        // one) and a tap at that moment lands on the old row.
        var dialogTitle: androidx.test.uiautomator.UiObject2? = null
        repeat(3) {
            if (dialogTitle != null) return@repeat
            try {
                (device.findObject(commentDeleteSelector) ?: deleteButton).click()
            } catch (e: androidx.test.uiautomator.StaleObjectException) {
                // searched again on the next loop
            }
            dialogTitle = device.wait(Until.findObject(By.text("Delete comment")), 5_000)
        }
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
    }
}
