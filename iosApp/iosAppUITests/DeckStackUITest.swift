import XCTest

/// E2E UI tests for Deck stacks on iOS.
/// Equivalent to Android's StackE2ETest.
///
/// Uses a dedicated "stack_tests" board. If it doesn't exist, it will be
/// created automatically before each test.
///
/// Run with:
/// Xcode > Product > Test (Cmd+U)
/// Or select individual test and click the diamond icon.
final class DeckStackUITest: BaseUITest {

    // MARK: - Constants

    private let testBoardName = "stack_tests"
    private let testStackPrefix = "UITEST_STK_"

    // MARK: - Helpers

    /// Generates a unique stack name for tests.
    private func generateStackName() -> String {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(6)
        return "\(testStackPrefix)\(suffix)"
    }

    /// Ensures the "stack_tests" board exists (creates if missing), then opens it.
    private func ensureTestBoardAndOpen() {
        // Check if board exists in the list
        if !app.staticTexts[testBoardName].waitForExistence(timeout: 3) {
            // Create the board
            let addButton = app.buttons["plus"]
            XCTAssert(addButton.waitForExistence(timeout: timeout), "Add board button should exist")
            addButton.tap()
            waitFor(shortWait)

            let nameField = app.textFields["Enter board name"]
            XCTAssert(nameField.waitForExistence(timeout: timeout), "Board name field should exist")
            nameField.tap()
            nameField.typeText(testBoardName)

            app.buttons["Create"].tap()
            waitFor(longWait)

            XCTAssert(
                app.staticTexts[testBoardName].waitForExistence(timeout: longTimeout),
                "Test board '\(testBoardName)' should appear after creation"
            )
        }

        // Open the board
        openBoard(testBoardName)
    }

    /// Taps the FAB button to open the Add Stack sheet.
    private func tapAddStackFAB() {
        // The FAB uses Image(systemName: "plus.rectangle.portrait")
        let fab = app.buttons["plus.rectangle.portrait"]
        if fab.waitForExistence(timeout: timeout) {
            fab.tap()
        } else {
            // Fallback: try finding any button with "plus" that's not the board create button
            let plusButtons = app.buttons.matching(identifier: "plus")
            if plusButtons.count > 0 {
                plusButtons.element(boundBy: 0).tap()
            } else {
                XCTFail("Could not find Add Stack FAB button")
            }
        }
        waitFor(shortWait)
    }

    /// Enters a stack name in the Add Stack or Rename Stack sheet.
    private func enterStackName(_ name: String) {
        let nameField = app.textFields["Enter list name"]
        XCTAssert(
            nameField.waitForExistence(timeout: timeout),
            "Stack name field should be visible"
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

    /// Taps the "Cancel" button in any sheet.
    private func tapCancel() {
        let cancelButton = app.buttons["Cancel"]
        if cancelButton.waitForExistence(timeout: 3) {
            cancelButton.tap()
            waitFor(shortWait)
        }
    }

    /// Taps the "Save" button in Rename/Reorder sheets.
    private func tapSave() {
        let saveButton = app.buttons["Save"]
        XCTAssert(
            saveButton.waitForExistence(timeout: timeout),
            "Save button should be visible"
        )
        saveButton.tap()
        waitFor(longWait)
    }

    /// Opens the stack context menu by tapping the ellipsis Menu button
    /// using the unique accessibilityIdentifier for each stack.
    private func openStackMenu(_ stackName: String) {
        let stackText = app.staticTexts[stackName]
        XCTAssert(
            stackText.waitForExistence(timeout: timeout),
            "Stack '\(stackName)' should be visible"
        )

        // Use the unique accessibilityIdentifier for the stack menu
        let menuButton = app.buttons["stack_menu_\(stackName)"]
        if menuButton.waitForExistence(timeout: timeout) {
            scrollBoardUntilOnScreen(menuButton)
            menuButton.tap()
        } else {
            // Fallback: long-press on the stack text
            stackText.press(forDuration: 1.5)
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

    /// Checks if a stack with the given name exists on screen.
    private func stackExists(_ stackName: String) -> Bool {
        return app.staticTexts[stackName].waitForExistence(timeout: 3)
    }

    /// Checks if a stack exists. Only scrolls if explicitly needed.
    /// Returns true if found.
    private func scrollToStack(_ stackName: String, maxSwipes: Int = 5, shouldScroll: Bool = false) -> Bool {
        let stackText = app.staticTexts[stackName]

        // Check if already visible (wait a bit for it to appear)
        if stackText.waitForExistence(timeout: 3) { return true }

        // Don't scroll unless explicitly requested
        if !shouldScroll { return false }

        // Try a single swipe left (stack might be to the right)
        app.swipeLeft()
        waitFor(0.5)
        if stackText.exists { return true }

        // Swipe right to go back to beginning and search
        for _ in 0..<3 {
            app.swipeRight()
            waitFor(0.5)
        }

        // Now swipe left to search
        for _ in 0..<maxSwipes {
            if stackText.exists { return true }
            app.swipeLeft()
            waitFor(0.5)
        }

        return stackText.exists
    }

    /// Creates a stack with the given name. Must be inside a board workspace.
    private func createStack(_ name: String) {
        tapAddStackFAB()
        enterStackName(name)
        tapCreate()
    }

    /// Deletes a stack by opening its menu and tapping "Delete list".
    private func deleteStack(_ stackName: String) {
        guard scrollToStack(stackName, shouldScroll: true) else { return }
        waitFor(shortWait) // Wait for UI to settle after scrolling
        openStackMenu(stackName)
        if app.buttons["Delete list"].waitForExistence(timeout: 3) {
            app.buttons["Delete list"].tap()
            confirmDeletion()
            waitFor(longWait)
        }
    }

    /// Opens the "Reorder lists" sheet from the view options menu.
    private func openReorderStacksSheet() {
        // Use specific identifier for the view options menu button
        let menuButton = app.buttons["view_options_menu"]
        XCTAssert(
            menuButton.waitForExistence(timeout: timeout),
            "View options menu should exist"
        )
        menuButton.tap()
        waitFor(shortWait)

        // Tap "Reorder lists" menu item
        let reorderItem = app.buttons["Reorder lists"]
        XCTAssert(
            reorderItem.waitForExistence(timeout: timeout),
            "'Reorder Stacks' menu item should be visible"
        )
        reorderItem.tap()
        waitFor(mediumWait)

        // Verify sheet opened
        XCTAssert(
            app.staticTexts["Reorder lists"].waitForExistence(timeout: timeout),
            "Reorder Stacks sheet should be visible"
        )
    }

    /// Checks if stack A appears above stack B in the reorder sheet
    /// by comparing their Y coordinates.
    /// Finds the texts in the sheet (higher Y position since sheet is at bottom of screen).
    private func isStackAboveInSheet(_ stackNameA: String, _ stackNameB: String) -> Bool {
        // Find all texts with these names and pick the ones in the sheet (higher Y)
        let allTextsA = app.staticTexts.matching(identifier: stackNameA).allElementsBoundByIndex
        let allTextsB = app.staticTexts.matching(identifier: stackNameB).allElementsBoundByIndex

        var textA: XCUIElement?
        var textB: XCUIElement?

        // Find the text with highest Y (in the sheet)
        for text in allTextsA where text.exists {
            if textA == nil || text.frame.midY > textA!.frame.midY {
                textA = text
            }
        }
        for text in allTextsB where text.exists {
            if textB == nil || text.frame.midY > textB!.frame.midY {
                textB = text
            }
        }

        guard let elemA = textA, let elemB = textB else {
            XCTFail("Both stacks must be visible in the reorder sheet")
            return false
        }

        // In the sheet, lower Y = higher in the list (closer to top)
        return elemA.frame.midY < elemB.frame.midY
    }

    // MARK: - Tests

    // MARK: Test 1: Full Stack CRUD Flow

    /// Complete stack lifecycle: Create → Rename → Delete
    func testStackFullCrudFlow_online() {
        let stackName = generateStackName()
        let renamedName = "REN_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        // ===== CREATE =====
        tapAddStackFAB()

        XCTAssert(
            waitForText("New list"),
            "New Stack sheet should appear"
        )

        enterStackName(stackName)
        tapCreate()

        // Scroll to find the new stack
        XCTAssert(
            scrollToStack(stackName),
            "Stack '\(stackName)' should appear after creation"
        )
        takeScreenshot("stack_crud_created")

        // ===== RENAME =====
        openStackMenu(stackName)
        tapMenuItem("Rename")

        // Wait for rename sheet
        XCTAssert(
            waitForText("Rename list"),
            "Rename Stack sheet should appear"
        )

        // Clear existing name and type new one
        let nameField = app.textFields["Enter list name"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Name field should exist")
        nameField.clearAndTypeText(renamedName)

        tapSave()

        // Verify renamed stack appears
        XCTAssert(
            scrollToStack(renamedName),
            "Renamed stack '\(renamedName)' should appear"
        )
        takeScreenshot("stack_crud_renamed")

        // ===== DELETE =====
        openStackMenu(renamedName)
        tapMenuItem("Delete list")
        confirmDeletion()
        waitFor(longWait)

        // Verify stack is gone
        XCTAssertFalse(
            stackExists(renamedName),
            "Stack '\(renamedName)' should be deleted"
        )
        takeScreenshot("stack_crud_deleted")
    }

    // MARK: Test 2: Cancel Create Stack

    /// Cancelling the Add Stack sheet does not create a stack.
    func testCancelCreateStack_noStackCreated() {
        let stackName = generateStackName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        tapAddStackFAB()
        enterStackName(stackName)

        // Cancel
        tapCancel()
        waitFor(mediumWait)

        // Verify stack was NOT created
        XCTAssertFalse(
            app.staticTexts[stackName].exists,
            "Cancelled stack should NOT appear"
        )
    }

    // MARK: Test 3: Create Multiple Stacks

    /// Create two stacks and verify both appear.
    func testCreateMultipleStacks_allAppear() {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(5)
        let stackNameA = "MULTI_A_\(suffix)"
        let stackNameB = "MULTI_B_\(suffix)"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        // Create stack A
        createStack(stackNameA)
        XCTAssert(scrollToStack(stackNameA), "Stack A should exist")
        takeScreenshot("multi_stack_a_created")

        // Create stack B
        createStack(stackNameB)
        XCTAssert(scrollToStack(stackNameB), "Stack B should exist")
        takeScreenshot("multi_stack_b_created")

        // Verify both still exist
        XCTAssert(scrollToStack(stackNameA), "Stack A should still exist")
        XCTAssert(scrollToStack(stackNameB), "Stack B should still exist")

        // Cleanup
        deleteStack(stackNameA)
        deleteStack(stackNameB)
    }

    // MARK: Test 4: Empty Name — Create Button Disabled

    /// The Create button should be disabled when stack name is empty.
    func testCreateStack_emptyName_createButtonDisabled() {
        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        tapAddStackFAB()

        // Verify the sheet appeared
        XCTAssert(
            waitForText("New list"),
            "New Stack sheet should appear"
        )

        // The name field is empty by default → Create should be disabled
        let createButton = app.buttons["Create"]
        XCTAssert(createButton.waitForExistence(timeout: timeout), "Create button should exist")
        XCTAssertFalse(createButton.isEnabled, "Create button should be disabled when name is empty")

        // Try tapping it — sheet should stay open
        createButton.tap()
        waitFor(shortWait)

        XCTAssert(
            app.staticTexts["New list"].exists,
            "Sheet should remain open when tapping disabled Create"
        )

        // Cleanup
        tapCancel()
    }

    // MARK: Test 5: Delete Stack — Immediate Removal

    /// Deleting a stack via menu removes it immediately (no confirmation on iOS).
    func testDeleteStack_stackRemoved() {
        let stackName = generateStackName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        // Create a stack
        createStack(stackName)
        XCTAssert(scrollToStack(stackName), "Stack should exist after creation")
        takeScreenshot("delete_stack_created")

        // Delete it
        openStackMenu(stackName)
        tapMenuItem("Delete list")
        confirmDeletion()
        waitFor(longWait)

        // Verify gone
        XCTAssertFalse(
            stackExists(stackName),
            "Stack should be removed after deletion"
        )
        takeScreenshot("delete_stack_removed")
    }

    // MARK: Test 6: Reorder Stacks — Drag and Save

    /// Reorder stacks: drag B above A, save, verify new order persists.
    func testReorderStacks_dragAndSave_orderChanges() {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(4)
        let stackNameA = "ORDER_A_\(suffix)"
        let stackNameB = "ORDER_B_\(suffix)"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        // Create A then B (A should be first)
        createStack(stackNameA)
        XCTAssert(scrollToStack(stackNameA), "Stack A should exist")

        createStack(stackNameB)
        XCTAssert(scrollToStack(stackNameB), "Stack B should exist")
        takeScreenshot("reorder_stacks_created")

        // Open reorder sheet
        openReorderStacksSheet()
        takeScreenshot("reorder_sheet_opened")

        // Verify both visible in sheet
        XCTAssert(app.staticTexts[stackNameA].exists, "Stack A should be in reorder sheet")
        XCTAssert(app.staticTexts[stackNameB].exists, "Stack B should be in reorder sheet")

        // Verify initial order: A above B
        XCTAssert(
            isStackAboveInSheet(stackNameA, stackNameB),
            "Stack A should be above Stack B initially"
        )

        // Drag B above A using the reorder handles (three lines icon on the right)
        // In iOS List with EditMode, we need to drag the reorder control
        // Find the cells in the sheet and use coordinate-based dragging
        let allTextsB = app.staticTexts.matching(identifier: stackNameB).allElementsBoundByIndex
        let allTextsA = app.staticTexts.matching(identifier: stackNameA).allElementsBoundByIndex

        // Find the texts in the sheet (higher Y position since sheet is at bottom)
        var textB: XCUIElement?
        var textA: XCUIElement?

        for text in allTextsB where text.exists {
            if textB == nil || text.frame.midY > textB!.frame.midY {
                textB = text
            }
        }
        for text in allTextsA where text.exists {
            if textA == nil || text.frame.midY > textA!.frame.midY {
                textA = text
            }
        }

        if let tB = textB, let tA = textA {
            // Get the right side of each row where the reorder handle is
            let handleBX = tB.frame.maxX + 60 // Handle is to the right of the text
            let handleBY = tB.frame.midY
            let handleAY = tA.frame.midY

            // Use coordinate-based drag from handle B to above handle A
            let startPoint = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: handleBX, dy: handleBY))
            let endPoint = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: handleBX, dy: handleAY - 20))

            startPoint.press(forDuration: 0.5, thenDragTo: endPoint)
            waitFor(mediumWait)
        }
        takeScreenshot("reorder_after_drag")

        // Save
        tapSave()
        takeScreenshot("reorder_after_save")

        // Reopen sheet to verify new order persisted
        openReorderStacksSheet()
        takeScreenshot("reorder_sheet_reopened")

        XCTAssert(
            isStackAboveInSheet(stackNameB, stackNameA),
            "Stack B should now be above Stack A after reorder"
        )

        // Close sheet
        tapCancel()
        waitFor(shortWait)

        // Cleanup (after reorder, B is first/left, A is second/right - delete A first since it's on the right)
        deleteStack(stackNameB)
        deleteStack(stackNameA)
    }

    // MARK: Test 7: Reorder Stacks — Dismiss Without Save

    /// Reorder stacks but dismiss without saving — original order is preserved.
    func testReorderStacks_dismissWithoutSave_orderPreserved() {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(4)
        let stackNameA = "NOSAVE_A_\(suffix)"
        let stackNameB = "NOSAVE_B_\(suffix)"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()

        // Create A then B
        createStack(stackNameA)
        XCTAssert(scrollToStack(stackNameA), "Stack A should exist")

        createStack(stackNameB)
        XCTAssert(scrollToStack(stackNameB), "Stack B should exist")

        // Open reorder sheet
        openReorderStacksSheet()

        // Verify initial order
        XCTAssert(
            isStackAboveInSheet(stackNameA, stackNameB),
            "Stack A should be above Stack B initially"
        )

        // Drag B above A using the reorder handles
        let allTextsB = app.staticTexts.matching(identifier: stackNameB).allElementsBoundByIndex
        let allTextsA = app.staticTexts.matching(identifier: stackNameA).allElementsBoundByIndex

        var textB: XCUIElement?
        var textA: XCUIElement?

        for text in allTextsB where text.exists {
            if textB == nil || text.frame.midY > textB!.frame.midY {
                textB = text
            }
        }
        for text in allTextsA where text.exists {
            if textA == nil || text.frame.midY > textA!.frame.midY {
                textA = text
            }
        }

        if let tB = textB, let tA = textA {
            let handleBX = tB.frame.maxX + 60
            let handleBY = tB.frame.midY
            let handleAY = tA.frame.midY

            let startPoint = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: handleBX, dy: handleBY))
            let endPoint = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: handleBX, dy: handleAY - 20))

            startPoint.press(forDuration: 0.5, thenDragTo: endPoint)
            waitFor(mediumWait)
        }
        takeScreenshot("nosave_after_drag")

        // Dismiss WITHOUT saving — tap Cancel
        tapCancel()
        waitFor(mediumWait)

        // Reopen sheet to verify original order is preserved
        openReorderStacksSheet()
        takeScreenshot("nosave_sheet_reopened")

        XCTAssert(
            isStackAboveInSheet(stackNameA, stackNameB),
            "Stack A should STILL be above Stack B after dismiss without save"
        )

        // Close sheet
        tapCancel()
        waitFor(shortWait)

        // Cleanup (A is on left, B is on right - delete A first since it's visible after closing sheet)
        deleteStack(stackNameA)
        deleteStack(stackNameB)
    }
}
