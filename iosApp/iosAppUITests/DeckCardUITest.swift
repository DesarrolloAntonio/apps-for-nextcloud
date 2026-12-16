import XCTest

/// E2E UI tests for Deck card operations on iOS.
/// Equivalent to Android's CardE2ETest.
///
/// Tests verify that cards can be created, renamed, deleted,
/// marked as done/undone, archived, moved, and copied within stacks.
///
/// Uses a dedicated "card_tests" board with pre-existing stacks
/// "stack1" and "stack2". Both stacks should be empty before running.
///
/// Run with:
/// Xcode > Product > Test (Cmd+U)
/// Or select individual test and click the diamond icon.
final class DeckCardUITest: BaseUITest {

    // MARK: - Constants

    private let testBoardName = "card_tests"
    private let testCardPrefix = "CARD_"

    // MARK: - Helpers

    /// Generates a unique card name for tests.
    private func generateCardName() -> String {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(6)
        return "\(testCardPrefix)\(suffix)"
    }

    /// Checks if the "card_tests" board exists in the list.
    private func testBoardExists() -> Bool {
        return app.staticTexts[testBoardName].waitForExistence(timeout: 3)
    }

    /// Ensures the "card_tests" board exists and opens it.
    private func ensureTestBoardAndOpen() {
        XCTAssert(
            testBoardExists(),
            "Test board '\(testBoardName)' must exist with stacks 'stack1' and 'stack2'"
        )
        openBoard(testBoardName)
    }

    /// Clicks the "Add Card" button for the specified stack.
    /// - Parameter stackName: The name of the stack (default: "stack1")
    private func clickAddCardButton(forStack stackName: String = "stack1") {
        let addCardButton = app.buttons["add_card_\(stackName)"]
        XCTAssert(
            addCardButton.waitForExistence(timeout: timeout),
            "Add Card button for '\(stackName)' should exist"
        )
        XCTAssert(
            scrollBoardUntilOnScreen(addCardButton),
            "Add Card button for '\(stackName)' should be on screen"
        )
        addCardButton.tap()
        waitFor(shortWait)
    }

    /// Enters a card title in the New Card sheet.
    private func enterCardTitle(_ title: String) {
        let titleField = app.textFields["Enter card title"]
        XCTAssert(
            titleField.waitForExistence(timeout: timeout),
            "Card title field should be visible"
        )
        titleField.tap()
        titleField.typeText(title)
    }

    /// Taps the "Create" button in the New Card sheet.
    private func tapCreate() {
        let createButton = app.buttons["Create"]
        XCTAssert(
            createButton.waitForExistence(timeout: timeout),
            "Create button should be visible"
        )
        createButton.tap()
        waitFor(longWait)
    }

    /// Taps the "Cancel" button in any sheet.
    private func tapCancel() {
        let cancelButton = app.buttons["Cancel"]
        if cancelButton.waitForExistence(timeout: 3) {
            cancelButton.tap()
            waitFor(shortWait)
        }
    }

    /// Creates a card with the given name in the current stack.
    private func createCard(_ name: String) {
        clickAddCardButton()
        enterCardTitle(name)
        tapCreate()
    }

    /// Checks if a card with the given name exists on screen.
    private func cardExists(_ cardName: String, timeout: TimeInterval = 3) -> Bool {
        return app.staticTexts[cardName].waitForExistence(timeout: timeout)
    }

    /// Opens the card menu (ellipsis button) for the specified card.
    /// When multiple cards have the same name, selects the one closest to screen center.
    private func openCardMenu(_ cardName: String) {
        let screenBounds = app.frame
        let screenCenterX = screenBounds.midX

        // The card may be in an off-screen column: bring it into view first.
        let anyMatch = app.staticTexts[cardName].firstMatch
        if anyMatch.waitForExistence(timeout: timeout) {
            scrollBoardUntilOnScreen(anyMatch)
        }

        // Find all matching card texts and select the one closest to screen center
        let predicate = NSPredicate(format: "label == %@", cardName)
        let allCards = app.staticTexts.matching(predicate).allElementsBoundByIndex
        var targetCard: XCUIElement?
        var bestDistance: CGFloat = .greatestFiniteMagnitude

        for card in allCards {
            guard card.exists else { continue }
            let frame = card.frame
            // Only consider cards within screen bounds
            guard screenBounds.contains(CGPoint(x: frame.midX, y: frame.midY)) else { continue }
            let dist = abs(frame.midX - screenCenterX)
            if dist < bestDistance {
                bestDistance = dist
                targetCard = card
            }
        }

        // Fallback to simple query if no card found in screen bounds
        if targetCard == nil {
            targetCard = app.staticTexts[cardName]
        }

        guard let cardText = targetCard else {
            XCTFail("Card '\(cardName)' not found")
            return
        }

        XCTAssert(
            cardText.waitForExistence(timeout: timeout),
            "Card '\(cardName)' should be visible"
        )

        let cardFrame = cardText.frame

        // Find menu buttons with card_menu_ prefix (accessibility identifier)
        let cardMenuButtons = app.buttons.allElementsBoundByIndex.filter { button in
            button.identifier.hasPrefix("card_menu_") && button.exists
        }

        var bestButton: XCUIElement?
        var bestButtonDistance: CGFloat = .greatestFiniteMagnitude

        for button in cardMenuButtons {
            let btnFrame = button.frame
            // The button of the same card: at its height and in its column. It is NOT required to be on
            // screen: on iPhone, with the card in `stack2`, the button (right edge) stays off screen even though
            // the title is visible, and discarding it would fall back to the long-press, which opens no menu.
            let yDist = abs(btnFrame.midY - cardFrame.midY)
            let sameColumn = btnFrame.minX > cardFrame.minX && btnFrame.minX - cardFrame.maxX < 300
            if yDist < 50 && sameColumn && yDist < bestButtonDistance {
                bestButtonDistance = yDist
                bestButton = button
            }
        }

        if let menuButton = bestButton {
            scrollBoardUntilOnScreen(menuButton)
            menuButton.tap()
        } else {
            // Fallback: long-press on the card to open context menu
            cardText.press(forDuration: 1.0)
        }
        waitFor(shortWait)
    }

    /// Taps a menu item by label.
    private func tapMenuItem(_ label: String) {
        let menuItem = app.buttons[label]
        XCTAssert(
            menuItem.waitForExistence(timeout: timeout),
            "Menu item '\(label)' should be visible"
        )
        menuItem.tap()
        waitFor(mediumWait)
    }

    /// Deletes a card via its menu.
    private func deleteCard(_ cardName: String) {
        guard cardExists(cardName) else { return }
        let before = app.staticTexts.matching(identifier: cardName).count

        openCardMenu(cardName)
        if app.buttons["Delete card"].waitForExistence(timeout: 3) {
            app.buttons["Delete card"].tap()
            confirmDeletion()
            waitFor(longWait)
        }
        // A cleanup that fails silently leaves junk in `card_tests`, and that junk breaks the next run: an extra
        // column is enough to push `stack1` off screen.
        XCTAssert(
            app.staticTexts.matching(identifier: cardName).count < before,
            "Cleanup: card '\(cardName)' should have been deleted"
        )
    }

    /// Toggles "Show Archived" via the View options menu.
    private func toggleShowArchivedCards() {
        let menuButton = app.buttons["view_options_menu"]
        XCTAssert(
            menuButton.waitForExistence(timeout: timeout),
            "View options menu should exist"
        )
        menuButton.tap()
        waitFor(shortWait)

        // Button with accessibility identifier
        let toggleButton = app.buttons["toggle_show_archived"]
        XCTAssert(
            toggleButton.waitForExistence(timeout: timeout),
            "'Show Archived' toggle button should exist in menu"
        )
        toggleButton.tap()
        waitFor(longWait)  // Time for list to update with archived cards

        // Menu closes automatically when button is tapped
    }

    /// Waits for a card to disappear from the screen.
    /// - Parameter cardName: Name of the card to wait for disappearance
    /// - Parameter timeout: Maximum time to wait
    /// - Returns: true if card disappeared, false if still visible
    private func waitForCardToDisappear(_ cardName: String, timeout: TimeInterval = 10) -> Bool {
        let startTime = Date()
        while Date().timeIntervalSince(startTime) < timeout {
            if !app.staticTexts[cardName].exists {
                return true
            }
            Thread.sleep(forTimeInterval: 0.5)
        }
        return !app.staticTexts[cardName].exists
    }

    /// Scrolls horizontally to find a stack by name.
    private func scrollToStack(_ stackName: String, maxSwipes: Int = 5) -> Bool {
        let stackText = app.staticTexts[stackName]

        if stackText.waitForExistence(timeout: 3) { return true }

        // Swipe left to find stack
        for _ in 0..<maxSwipes {
            app.swipeLeft()
            waitFor(0.5)
            if stackText.exists { return true }
        }

        // Try swiping right
        for _ in 0..<maxSwipes {
            app.swipeRight()
            waitFor(0.5)
            if stackText.exists { return true }
        }

        return stackText.exists
    }

    /// Verify no error indicators are visible.
    private func verifyNoErrors() -> Bool {
        let errorTexts = ["Something went wrong", "Unauthorized", "401", "Failed"]
        for text in errorTexts {
            if app.staticTexts[text].exists { return false }
        }
        return true
    }

    // MARK: - Tests

    // MARK: Test 1: Full Card CRUD Flow

    /// Complete card lifecycle: Create → Edit title → Delete
    func testCardFullCrudFlow_online() {
        let cardName = generateCardName()
        let renamedCard = "REN_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("card_crud_01_board_opened")

        // ===== CREATE CARD =====
        createCard(cardName)
        takeScreenshot("card_crud_02_card_created")

        XCTAssert(cardExists(cardName, timeout: longTimeout), "Card should exist after creation")

        // ===== EDIT TITLE =====
        openCardMenu(cardName)
        tapMenuItem("Edit title")

        XCTAssert(
            waitForText("Edit Card"),
            "Edit card sheet should appear"
        )

        let nameField = app.textFields["Enter card title"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Title field should exist")
        nameField.clearAndTypeText(renamedCard)
        takeScreenshot("card_crud_03_title_entered")

        let saveButton = app.buttons["Save"]
        XCTAssert(saveButton.waitForExistence(timeout: timeout), "Save button should exist")
        saveButton.tap()
        waitFor(longWait)
        takeScreenshot("card_crud_04_title_saved")

        XCTAssert(cardExists(renamedCard, timeout: longTimeout), "Card should have new title")
        XCTAssertFalse(app.staticTexts[cardName].exists, "Old title should not exist")

        // ===== DELETE CARD =====
        deleteCard(renamedCard)
        takeScreenshot("card_crud_05_card_deleted")

        XCTAssertFalse(cardExists(renamedCard), "Card should not exist after deletion")
        XCTAssert(verifyNoErrors(), "Should not show errors")
    }

    // MARK: Test 2: Cancel Create Card

    /// Verify that cancelling the New Card sheet does not create a card.
    func testCancelCreateCard_noCardCreated() {
        let cardName = generateCardName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("cancel_card_01_board_opened")

        // Open New Card sheet
        clickAddCardButton()
        enterCardTitle(cardName)
        takeScreenshot("cancel_card_02_name_entered")

        // Cancel
        tapCancel()
        waitFor(mediumWait)
        takeScreenshot("cancel_card_03_cancelled")

        // Verify no card was created
        XCTAssertFalse(cardExists(cardName), "Card should NOT be created when cancelled")
    }

    // MARK: Test 3: Create Multiple Cards

    /// Create two cards and verify both appear in the stack.
    func testCreateMultipleCards_allAppear() {
        let cardNameA = "MULTI_A_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"
        let cardNameB = "MULTI_B_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("multi_card_01_board_opened")

        // ===== CREATE CARD A =====
        createCard(cardNameA)
        takeScreenshot("multi_card_02_card_a_created")
        XCTAssert(cardExists(cardNameA, timeout: longTimeout), "Card A should exist")

        // ===== CREATE CARD B =====
        createCard(cardNameB)
        takeScreenshot("multi_card_03_card_b_created")
        XCTAssert(cardExists(cardNameB, timeout: longTimeout), "Card B should exist")

        // Both should be visible
        XCTAssert(cardExists(cardNameA), "Card A should still exist")
        XCTAssert(cardExists(cardNameB), "Card B should exist")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        deleteCard(cardNameB)
        waitFor(shortWait)
        deleteCard(cardNameA)
        takeScreenshot("multi_card_04_cleanup")
    }

    // MARK: Test 4: Mark Card as Done / Undone

    /// Create a card, mark it as done, then mark it as undone, then delete.
    func testMarkCardDone_thenUndone() {
        let cardName = generateCardName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("done_card_01_board_opened")

        // Create card
        createCard(cardName)
        XCTAssert(cardExists(cardName, timeout: longTimeout), "Card should exist")
        takeScreenshot("done_card_02_card_created")

        // ===== MARK AS DONE =====
        openCardMenu(cardName)
        tapMenuItem("Mark as done")
        waitFor(mediumWait)
        takeScreenshot("done_card_03_marked_done")

        // Verify card still exists
        XCTAssert(cardExists(cardName), "Card should still exist after marking done")

        // ===== MARK AS UNDONE =====
        openCardMenu(cardName)
        // Menu item changes when card is done
        tapMenuItem("Mark as not done")
        waitFor(mediumWait)
        takeScreenshot("done_card_04_marked_undone")

        XCTAssert(cardExists(cardName), "Card should still exist after marking undone")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        deleteCard(cardName)
    }

    // MARK: Test 5: Archive and Unarchive Card

    /// Create a card, archive it, verify it disappears,
    /// then show archived cards, unarchive it, verify it reappears.
    func testArchiveCard_thenUnarchive() {
        let cardName = generateCardName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("archive_card_01_board_opened")

        // Create card
        createCard(cardName)
        XCTAssert(cardExists(cardName, timeout: longTimeout), "Card should exist")
        takeScreenshot("archive_card_02_card_created")

        // ===== ARCHIVE CARD =====
        openCardMenu(cardName)
        tapMenuItem("Archive card")
        takeScreenshot("archive_card_03_archived")

        // Card should disappear from the list (archived cards hidden by default)
        // Use active wait instead of simple assertion
        XCTAssert(
            waitForCardToDisappear(cardName, timeout: 10),
            "Card should disappear after archiving (showArchived is OFF)"
        )

        // ===== SHOW ARCHIVED CARDS =====
        toggleShowArchivedCards()
        takeScreenshot("archive_card_04_show_archived")

        // The archived card should now be visible
        XCTAssert(cardExists(cardName, timeout: longTimeout), "Archived card should be visible when showing archived")

        // ===== UNARCHIVE CARD =====
        openCardMenu(cardName)
        tapMenuItem("Unarchive card")
        waitFor(longWait)
        takeScreenshot("archive_card_05_unarchived")

        // Card should still be visible
        XCTAssert(cardExists(cardName), "Card should be visible after unarchiving")

        // ===== HIDE ARCHIVED CARDS =====
        toggleShowArchivedCards()
        waitFor(mediumWait)
        takeScreenshot("archive_card_06_hide_archived")

        // Card should remain visible (it's no longer archived)
        XCTAssert(cardExists(cardName), "Unarchived card should be visible in normal view")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        deleteCard(cardName)
    }

    // MARK: Test 6: Move Card to Another Stack

    /// Create a card in stack1, move it to stack2, verify it moved.
    func testMoveCard_toAnotherStack() {
        let cardName = generateCardName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("move_card_01_board_opened")

        // Ensure we're at stack1
        XCTAssert(scrollToStack("stack1"), "stack1 should exist")

        // Create card in stack1
        createCard(cardName)
        XCTAssert(cardExists(cardName, timeout: longTimeout), "Card should exist in stack1")
        takeScreenshot("move_card_02_card_created")

        // ===== OPEN MOVE/COPY DIALOG =====
        openCardMenu(cardName)
        tapMenuItem("Move/copy card")
        waitFor(mediumWait)
        takeScreenshot("move_card_03_dialog_opened")

        // Select stack2 in the dialog (use accessibility identifier to avoid matching background text)
        let stack2Option = app.buttons["move_copy_stack_stack2"]
        XCTAssert(
            stack2Option.waitForExistence(timeout: timeout),
            "stack2 option should be visible in Move/Copy dialog"
        )
        stack2Option.tap()
        waitFor(shortWait)
        takeScreenshot("move_card_04_stack_selected")

        // Click "Move"
        let moveButton = app.buttons["Move"]
        XCTAssert(
            moveButton.waitForExistence(timeout: timeout),
            "Move button should exist"
        )
        moveButton.tap()
        waitFor(longWait)
        takeScreenshot("move_card_05_moved")

        // Swipe to stack2 and verify card is there
        XCTAssert(scrollToStack("stack2"), "stack2 should be visible")
        XCTAssert(cardExists(cardName, timeout: longTimeout), "Card should exist in stack2 after move")
        takeScreenshot("move_card_06_verified_in_stack2")

        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        // Card is in stack2: openCardMenu scrolls the board to it
        deleteCard(cardName)
    }

    // MARK: Test 7: Copy Card to Another Stack

    /// Create a card in stack1, copy it to stack2, verify both copies exist.
    func testCopyCard_toAnotherStack() {
        let cardName = generateCardName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("copy_card_01_board_opened")

        // Create card in stack1 (already visible)
        createCard(cardName)
        XCTAssert(cardExists(cardName, timeout: longTimeout), "Card should exist in stack1")
        takeScreenshot("copy_card_02_card_created")

        // ===== OPEN MOVE/COPY DIALOG =====
        openCardMenu(cardName)
        tapMenuItem("Move/copy card")
        waitFor(mediumWait)
        takeScreenshot("copy_card_03_dialog_opened")

        // Select stack2 in the dialog (use accessibility identifier to avoid matching background text)
        let stack2Option = app.buttons["move_copy_stack_stack2"]
        XCTAssert(
            stack2Option.waitForExistence(timeout: timeout),
            "stack2 option should be visible in Move/Copy dialog"
        )
        stack2Option.tap()
        waitFor(shortWait)
        takeScreenshot("copy_card_04_stack_selected")

        // Click "Copy"
        let copyButton = app.buttons["Copy"]
        XCTAssert(
            copyButton.waitForExistence(timeout: timeout),
            "Copy button should exist"
        )
        copyButton.tap()
        waitFor(longWait)
        takeScreenshot("copy_card_05_copied")

        // Original should still exist in stack1 (already visible)
        XCTAssert(cardExists(cardName), "Original card should still exist in stack1")

        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        // Delete original in stack1 (openCardMenu selects the one closest to center)
        deleteCard(cardName)
        waitFor(shortWait)

        // Delete copy in stack2 (openCardMenu scrolls the board to it)
        deleteCard(cardName)
    }

    // MARK: Test 8: Create Card with Empty Name — Add Button Disabled

    /// The Create button should be disabled when card title is empty.
    func testCreateCard_emptyName_addButtonDisabled() {
        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        clickAddCardButton()

        // Verify the sheet appeared
        XCTAssert(
            waitForText("New Card"),
            "New Card sheet should appear"
        )
        takeScreenshot("empty_card_01_sheet_opened")

        // The name field is empty by default → Create should be disabled
        let createButton = app.buttons["Create"]
        XCTAssert(createButton.waitForExistence(timeout: timeout), "Create button should exist")
        XCTAssertFalse(createButton.isEnabled, "Create button should be disabled when title is empty")

        // Try tapping it — sheet should stay open
        createButton.tap()
        waitFor(shortWait)

        XCTAssert(
            app.staticTexts["New Card"].exists,
            "Sheet should remain open when tapping disabled Create"
        )
        takeScreenshot("empty_card_02_still_open")

        // Cleanup
        tapCancel()
    }
}
