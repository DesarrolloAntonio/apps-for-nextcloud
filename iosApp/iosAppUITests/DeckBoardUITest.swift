import XCTest

/// E2E UI tests for Deck boards on iOS.
/// Equivalent to Android's BoardE2ETest.
///
/// Run with:
/// Xcode > Product > Test (Cmd+U)
/// Or select individual test and click the diamond icon.
final class DeckBoardUITest: BaseUITest {

    // MARK: - Constants

    private let testBoardPrefix = "UITEST_"

    // MARK: - Helpers

    /// Generates a unique board name for tests.
    private func generateBoardName() -> String {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(6)
        return "\(testBoardPrefix)\(suffix)"
    }

    /// Opens the create board sheet by tapping the "+" button.
    private func tapCreateBoardButton() {
        let addButton = app.buttons["plus"]
        XCTAssert(
            addButton.waitForExistence(timeout: timeout),
            "Create board button (+) should be visible"
        )
        addButton.tap()
        waitFor(shortWait)
    }

    /// Enters a board name in the create board sheet.
    private func enterBoardName(_ name: String) {
        let nameField = app.textFields["Enter board name"]
        XCTAssert(
            nameField.waitForExistence(timeout: timeout),
            "Board name field should be visible"
        )
        nameField.tap()
        nameField.typeText(name)
    }

    /// Taps the "Create" button in the sheet.
    private func tapCreate() {
        let createButton = app.buttons["Create"]
        XCTAssert(
            createButton.waitForExistence(timeout: timeout),
            "Create button should be visible"
        )
        createButton.tap()
        waitFor(longWait)
    }

    /// Taps the "Cancel" button in a sheet.
    private func tapCancel() {
        let cancelButton = app.buttons["Cancel"]
        if cancelButton.waitForExistence(timeout: 3) {
            cancelButton.tap()
            waitFor(shortWait)
        }
    }

    /// Opens the context menu for a board by tapping the ellipsis Menu button
    /// closest to the board name text.
    private func openBoardMenu(_ boardName: String) {
        let boardText = app.staticTexts[boardName]
        XCTAssert(
            boardText.waitForExistence(timeout: timeout),
            "Board '\(boardName)' should be visible"
        )

        let boardFrame = boardText.frame

        // Find all ellipsis-style menu buttons and pick the one closest to the board row
        let candidates = app.buttons.allElementsBoundByIndex.filter { button in
            let label = button.label.lowercased()
            return label == "more" || label == "ellipsis" || label.contains("menu")
        }

        // Pick the button on the same row (closest Y) and to the right of the board name
        var bestButton: XCUIElement?
        var bestDistance: CGFloat = .greatestFiniteMagnitude

        for button in candidates {
            guard button.exists && button.isHittable else { continue }
            let btnFrame = button.frame
            let yDist = abs(btnFrame.midY - boardFrame.midY)
            if yDist < 40 && btnFrame.midX > boardFrame.midX && yDist < bestDistance {
                bestDistance = yDist
                bestButton = button
            }
        }

        if let menuButton = bestButton {
            menuButton.tap()
        } else {
            // Fallback: long-press on the board text
            boardText.press(forDuration: 1.5)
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

    /// Deletes a board by name (best-effort cleanup).
    private func deleteBoard(_ boardName: String) {
        guard app.staticTexts[boardName].waitForExistence(timeout: 3) else { return }
        openBoardMenu(boardName)
        if app.buttons["Delete board"].waitForExistence(timeout: 3) {
            app.buttons["Delete board"].tap()
            confirmBoardDeletion()
            waitFor(longWait)
        }
    }

    /// Scrolls down to find a board by name.
    private func findBoardWithScroll(_ boardName: String, maxScrolls: Int = 5) -> Bool {
        if app.staticTexts[boardName].exists { return true }
        for _ in 0..<maxScrolls {
            app.swipeUp()
            waitFor(0.5)
            if app.staticTexts[boardName].exists { return true }
        }
        return app.staticTexts[boardName].exists
    }

    /// Scrolls the board list to its end.
    private func scrollToEnd(swipes: Int = 3) {
        for _ in 0..<swipes {
            app.swipeUp()
            waitFor(0.5)
        }
    }

    /// Closes any open sheet by tapping Cancel, Close, or the back chevron.
    private func closeSheet() {
        if app.buttons["Cancel"].waitForExistence(timeout: 2) {
            app.buttons["Cancel"].tap()
        } else if app.buttons["Close"].waitForExistence(timeout: 1) {
            app.buttons["Close"].tap()
        } else if app.buttons["chevron.left"].waitForExistence(timeout: 1) {
            app.buttons["chevron.left"].tap()
        } else {
            // Swipe down to dismiss
            app.swipeDown()
        }
        waitFor(shortWait)
    }

    // MARK: - Tests

    /// Test 1: Board list shows boards after login.
    /// Login → Deck → board list is visible with at least one board.
    func testBoardList_showsBoards() {
        launchAppAuthenticated()
        navigateToDeck()

        // Verify we're on the boards screen
        XCTAssert(
            waitForText("Boards"),
            "Boards title should be visible"
        )

        // Verify "Upcoming cards" section exists
        XCTAssert(
            waitForText("Upcoming cards"),
            "Upcoming cards section should be visible"
        )
    }

    /// Test 2: Create a new board.
    /// Login → Deck → tap "+" → enter name → tap Create → board appears in list.
    func testCreateBoard() {
        launchAppAuthenticated()
        navigateToDeck()

        let boardName = generateBoardName()

        // Open create sheet
        tapCreateBoardButton()

        // Verify sheet appeared
        XCTAssert(
            waitForText("New Board"),
            "Create board sheet should appear"
        )

        // Enter board name
        enterBoardName(boardName)

        // Tap Create
        tapCreate()

        // Verify board appears in the list
        XCTAssert(
            app.staticTexts[boardName].waitForExistence(timeout: longTimeout),
            "New board '\(boardName)' should appear in the list"
        )

        // Cleanup
        deleteBoard(boardName)
    }

    /// Test 3: Cancel creating a board — no board is created.
    /// Login → Deck → tap "+" → enter name → tap Cancel → board does NOT appear.
    func testCancelCreateBoard() {
        launchAppAuthenticated()
        navigateToDeck()

        let boardName = generateBoardName()

        // Open create sheet
        tapCreateBoardButton()

        // Enter board name
        enterBoardName(boardName)

        // Cancel
        tapCancel()

        // Verify board does NOT exist
        waitFor(mediumWait)
        XCTAssertFalse(
            app.staticTexts[boardName].exists,
            "Cancelled board should NOT appear in the list"
        )
    }

    /// Test 4: Full board CRUD lifecycle.
    /// Create → Show details → Rename → Clone → Archive → Unarchive → Delete both.
    func testBoardFullCrudFlow_online() {
        let boardName = generateBoardName()
        let renamedName = "REN_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        launchAppAuthenticated()
        navigateToDeck()
        takeScreenshot("crud_01_board_list")

        // ===== 1. CREATE BOARD =====
        tapCreateBoardButton()
        enterBoardName(boardName)
        tapCreate()

        XCTAssert(
            app.staticTexts[boardName].waitForExistence(timeout: longTimeout),
            "Board '\(boardName)' should appear after creation"
        )
        takeScreenshot("crud_02_board_created")

        // ===== 2. SHOW DETAILS =====
        openBoardMenu(boardName)
        tapMenuItem("Show details")

        // Verify details sheet appeared (it shows the board title as navigation title)
        XCTAssert(
            app.staticTexts[boardName].waitForExistence(timeout: timeout),
            "Board details sheet should show board name"
        )

        // Verify some details content is visible (Share tab is default)
        let hasDetailsContent = app.staticTexts["Board owner"].waitForExistence(timeout: timeout)
            || app.staticTexts["Share board with a user, group or team"].waitForExistence(timeout: timeout)
        XCTAssert(hasDetailsContent, "Board details should show share content")
        takeScreenshot("crud_03_details_shown")

        // Close details sheet
        closeSheet()
        waitFor(mediumWait)

        // ===== 3. RENAME BOARD =====
        openBoardMenu(boardName)
        tapMenuItem("Edit board")

        // Verify edit sheet appeared
        XCTAssert(
            waitForText("Edit Board"),
            "Edit Board sheet should appear"
        )

        // Clear and type new name
        let nameField = app.textFields["Enter board name"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Name field should exist")
        nameField.clearAndTypeText(renamedName)

        // Save
        let saveButton = app.buttons["Save"]
        XCTAssert(saveButton.waitForExistence(timeout: timeout), "Save button should exist")
        saveButton.tap()
        waitFor(longWait)

        // Verify renamed board appears
        XCTAssert(
            app.staticTexts[renamedName].waitForExistence(timeout: longTimeout),
            "Renamed board '\(renamedName)' should appear"
        )
        takeScreenshot("crud_04_board_renamed")

        // ===== 4. CLONE BOARD =====
        openBoardMenu(renamedName)
        tapMenuItem("Clone board")

        // Verify clone sheet appeared
        XCTAssert(
            waitForText("Clone Board"),
            "Clone Board sheet should appear"
        )

        // Click Clone button
        let cloneButton = app.buttons["Clone"]
        XCTAssert(cloneButton.waitForExistence(timeout: timeout), "Clone button should exist")
        cloneButton.tap()

        // The cloned board name is "original (copy)" — search by contains
        let cloneText = app.staticTexts.containing(NSPredicate(format: "label CONTAINS[c] 'copy'"))
        XCTAssert(
            cloneText.element.waitForExistence(timeout: longTimeout),
            "Cloned board with 'copy' should appear"
        )
        takeScreenshot("crud_05_board_cloned")

        // ===== 5. ARCHIVE THE CLONE =====
        // Find the clone board name dynamically
        let cloneBoardName = app.staticTexts.containing(NSPredicate(format: "label CONTAINS[c] 'copy'")).element.label
        openBoardMenu(cloneBoardName)
        tapMenuItem("Archive board")
        waitFor(longWait)

        // Original board should still be visible
        XCTAssert(
            app.staticTexts[renamedName].waitForExistence(timeout: timeout),
            "Original board should still be visible after archiving clone"
        )
        takeScreenshot("crud_06_clone_archived")

        // Expand the archived boards. Since the Mist redesign the header reads "Archived (N)" and
        // has a Show/Hide button; there's no "Archived" text to tap any more.
        // The header is the last thing in the list and starts out under the floating search bar,
        // which takes the tap: scroll to the end first, and again after expanding.
        let archivedToggle = app.buttons["deck_archived_toggle"]
        XCTAssert(
            archivedToggle.waitForExistence(timeout: timeout),
            "Archived section should appear after archiving the clone"
        )
        scrollToEnd()
        if !app.staticTexts[cloneBoardName].exists {
            archivedToggle.tap()
            waitFor(mediumWait)
        }
        scrollToEnd()
        takeScreenshot("crud_07_archived_expanded")

        // ===== 6. UNARCHIVE THE CLONE =====
        XCTAssert(
            findBoardWithScroll(cloneBoardName),
            "Clone should be visible in archived section"
        )

        openBoardMenu(cloneBoardName)
        tapMenuItem("Unarchive board")
        waitFor(longWait)

        // Clone should be back in active section
        XCTAssert(
            app.staticTexts[cloneBoardName].waitForExistence(timeout: longTimeout),
            "Clone should be back after unarchive"
        )
        takeScreenshot("crud_08_clone_unarchived")

        // ===== 7. DELETE BOTH BOARDS =====
        cleanupCrudBoards(originalName: renamedName, cloneName: cloneBoardName)
    }

    /// Best-effort cleanup for the CRUD test: deletes both the original and clone boards.
    private func cleanupCrudBoards(originalName: String, cloneName: String? = nil) {
        // Try to close any open sheet first
        if app.buttons["Cancel"].exists { app.buttons["Cancel"].tap(); waitFor(shortWait) }
        if app.buttons["chevron.left"].exists { app.buttons["chevron.left"].tap(); waitFor(shortWait) }

        // Navigate back to board list if inside a board
        if !app.staticTexts["Boards"].waitForExistence(timeout: 3) {
            tapBack()
            waitFor(mediumWait)
        }

        // Delete the original
        deleteBoard(originalName)
        waitFor(shortWait)

        // Delete the clone
        if let clone = cloneName, app.staticTexts[clone].waitForExistence(timeout: 3) {
            deleteBoard(clone)
        }
        waitFor(shortWait)

        takeScreenshot("crud_09_cleanup_done")

        // Verify original is gone
        XCTAssertFalse(
            app.staticTexts[originalName].exists,
            "Original board should be deleted"
        )
    }
}
