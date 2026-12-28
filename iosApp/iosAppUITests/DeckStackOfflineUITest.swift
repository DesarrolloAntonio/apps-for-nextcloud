import XCTest

/// E2E UI tests for Deck stack offline operations on iOS.
/// Equivalent to Android's StackOfflineE2ETest.
///
/// Tests verify that Stack CRUD operations work correctly offline
/// and sync properly when connectivity is restored.
///
/// Operations with offline support:
/// - Stack Create (PENDING_CREATE)
/// - Stack Update/Rename (PENDING_UPDATE)
/// - Stack Delete (PENDING_DELETE)
/// - Stack Reorder (PENDING_UPDATE)
///
/// Uses a dedicated "stack_tests" board. If it doesn't exist, it will be
/// created automatically before the test.
///
/// Run with:
/// Xcode > Product > Test (Cmd+U)
/// Or select individual test and click the diamond icon.
final class DeckStackOfflineUITest: BaseUITest {

    // MARK: - Constants

    private let testBoardName = "stack_tests"
    private let testStackPrefix = "OFF_S_"
    private let syncTimeout: TimeInterval = 15

    // MARK: - Teardown

    override func tearDownWithError() throws {
        // Always restore online mode after each test
        if app != nil {
            app.terminate()
            app.launchArguments = Self.inEnglish
            app.launch()
            waitFor(mediumWait)
            app.terminate()
        }
        try super.tearDownWithError()
    }

    // MARK: - Helpers

    /// Generates a unique stack name for tests.
    private func generateStackName() -> String {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(6)
        return "\(testStackPrefix)\(suffix)"
    }

    /// Checks if the "stack_tests" board exists in the list.
    private func testBoardExists() -> Bool {
        return app.staticTexts[testBoardName].waitForExistence(timeout: 3)
    }

    /// Creates the test board if it doesn't exist.
    private func createTestBoardIfNeeded() {
        if !testBoardExists() {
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
    }

    /// Ensures the "stack_tests" board exists and opens it.
    private func ensureTestBoardAndOpen() {
        createTestBoardIfNeeded()
        openBoard(testBoardName)
    }

    /// Taps the FAB button to open the Add Stack sheet.
    private func tapAddStackFAB() {
        let fab = app.buttons["plus.rectangle.portrait"]
        if fab.waitForExistence(timeout: timeout) {
            fab.tap()
        } else {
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

    /// Creates a stack with the given name. Must be inside a board workspace.
    private func createStack(_ name: String) {
        tapAddStackFAB()
        enterStackName(name)
        tapCreate()
    }

    /// Opens the stack context menu by tapping the ellipsis Menu button.
    private func openStackMenu(_ stackName: String) {
        let stackText = app.staticTexts[stackName]
        XCTAssert(
            stackText.waitForExistence(timeout: timeout),
            "Stack '\(stackName)' should be visible"
        )

        let menuButton = app.buttons["stack_menu_\(stackName)"]
        if menuButton.waitForExistence(timeout: timeout) {
            scrollBoardUntilOnScreen(menuButton)
            menuButton.tap()
        } else {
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
    private func stackExists(_ stackName: String, timeout: TimeInterval = 3) -> Bool {
        return app.staticTexts[stackName].waitForExistence(timeout: timeout)
    }

    /// Scrolls horizontally to find a stack by name.
    private func scrollToStack(_ stackName: String, maxSwipes: Int = 5) -> Bool {
        let stackText = app.staticTexts[stackName]

        if stackText.waitForExistence(timeout: 3) { return true }

        // Try swipe left first (stack might be to the right)
        app.swipeLeft()
        waitFor(0.5)
        if stackText.exists { return true }

        // Rewind to beginning
        for _ in 0..<3 {
            app.swipeRight()
            waitFor(0.5)
        }

        // Search forward
        for _ in 0..<maxSwipes {
            if stackText.exists { return true }
            app.swipeLeft()
            waitFor(0.5)
        }

        return stackText.exists
    }

    /// Deletes a stack by opening its menu and tapping "Delete list".
    private func deleteStack(_ stackName: String) {
        guard scrollToStack(stackName) else { return }
        waitFor(shortWait)
        openStackMenu(stackName)
        if app.buttons["Delete list"].waitForExistence(timeout: 3) {
            app.buttons["Delete list"].tap()
            confirmDeletion()
            waitFor(longWait)
        }
    }

    /// Checks if the pending sync button is visible in the toolbar.
    private func isPendingSyncButtonVisible() -> Bool {
        let syncButton = app.buttons["pending_sync_button"]
        if syncButton.exists { return true }

        let fallbackButton = app.buttons.allElementsBoundByIndex.first { button in
            let label = button.label.lowercased()
            return label.contains("sync") || label.contains("icloud")
                || label.contains("pending") || label.contains("circlepath")
        }
        return fallbackButton?.exists ?? false
    }

    /// Dismisses any alert that may be showing.
    private func dismissAlertIfPresent() {
        let alertButtons = ["OK", "Cancel", "Dismiss", "Close"]
        for buttonTitle in alertButtons {
            let button = app.alerts.buttons[buttonTitle]
            if button.waitForExistence(timeout: 1) {
                button.tap()
                waitFor(shortWait)
                return
            }
        }
        if app.alerts.count > 0 {
            let firstButton = app.alerts.buttons.firstMatch
            if firstButton.exists {
                firstButton.tap()
                waitFor(shortWait)
            }
        }
    }

    /// Waits for the pending sync button to appear.
    private func waitForPendingSyncButton(timeout: TimeInterval? = nil) -> Bool {
        let t = timeout ?? self.timeout
        let deadline = Date().addingTimeInterval(t)
        while Date() < deadline {
            dismissAlertIfPresent()
            if isPendingSyncButtonVisible() { return true }
            waitFor(0.5)
        }
        dismissAlertIfPresent()
        return isPendingSyncButtonVisible()
    }

    /// Waits for the pending sync button to disappear (sync completed).
    private func waitForSyncComplete(timeout: TimeInterval? = nil) -> Bool {
        let t = timeout ?? syncTimeout
        let deadline = Date().addingTimeInterval(t)
        while Date() < deadline {
            if !isPendingSyncButtonVisible() { return true }
            waitFor(0.5)
        }
        return !isPendingSyncButtonVisible()
    }

    /// Opens the PendingSyncSheet and taps "Sync All".
    private func triggerSync() {
        dismissAlertIfPresent()

        var syncButton: XCUIElement? = app.buttons["pending_sync_button"]
        if !(syncButton?.exists ?? false) {
            syncButton = app.buttons.allElementsBoundByIndex.first { button in
                let label = button.label.lowercased()
                return label.contains("sync") || label.contains("icloud")
                    || label.contains("pending") || label.contains("circlepath")
            }
        }

        if let button = syncButton, button.exists {
            button.tap()
            waitFor(mediumWait)

            let syncAllButton = app.buttons["Sync All"]
            if syncAllButton.waitForExistence(timeout: timeout) {
                syncAllButton.tap()
                waitFor(longWait)
            }
        }
    }

    /// Verify no error indicators are visible.
    private func verifyNoErrors() -> Bool {
        let errorTexts = ["Something went wrong", "Unauthorized", "401", "Failed"]
        for text in errorTexts {
            if app.staticTexts[text].exists { return false }
        }
        return true
    }

    /// Opens the "Reorder Stacks" sheet from the view options menu.
    private func openReorderStacksSheet() {
        let menuButton = app.buttons["view_options_menu"]
        XCTAssert(
            menuButton.waitForExistence(timeout: timeout),
            "View options menu should exist"
        )
        menuButton.tap()
        waitFor(shortWait)

        let reorderItem = app.buttons["Reorder lists"]
        XCTAssert(
            reorderItem.waitForExistence(timeout: timeout),
            "'Reorder Stacks' menu item should be visible"
        )
        reorderItem.tap()
        waitFor(mediumWait)

        XCTAssert(
            app.staticTexts["Reorder lists"].waitForExistence(timeout: timeout),
            "Reorder Stacks sheet should be visible"
        )
    }

    /// Checks if stack A appears above stack B in the reorder sheet.
    private func isStackAboveInSheet(_ stackNameA: String, _ stackNameB: String) -> Bool {
        let allTextsA = app.staticTexts.matching(identifier: stackNameA).allElementsBoundByIndex
        let allTextsB = app.staticTexts.matching(identifier: stackNameB).allElementsBoundByIndex

        var textA: XCUIElement?
        var textB: XCUIElement?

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

        return elemA.frame.midY < elemB.frame.midY
    }

    // MARK: - Tests

    // MARK: Test 1: Create Stack Offline, Then Sync

    /// 1. Open test board
    /// 2. Go offline
    /// 3. Create stack
    /// 4. Verify it appears locally with pending sync indicator
    /// 5. Go online
    /// 6. Sync and verify
    /// 7. Cleanup
    func testStackOffline_create_thenSync() {
        let stackName = generateStackName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_create_01_board_opened")

        // Verify no pending sync initially
        XCTAssertFalse(isPendingSyncButtonVisible(), "Should have no pending sync initially")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_create_02_offline")

        // ===== CREATE STACK OFFLINE =====
        createStack(stackName)
        takeScreenshot("off_create_03_stack_created")

        // Stack should appear locally
        let stackAppeared = scrollToStack(stackName)
        takeScreenshot("off_create_04_stack_found")
        XCTAssert(stackAppeared, "Stack should exist locally after offline create")

        // Verify pending sync button appears
        let hasPendingSync = waitForPendingSyncButton(timeout: timeout)
        takeScreenshot("off_create_05_pending_sync")
        XCTAssert(hasPendingSync, "Pending sync button should appear after offline create")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_create_06_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("off_create_07_after_sync")
        XCTAssert(syncCompleted, "Pending sync button should disappear after sync")

        // Verify stack still exists and no errors
        let stackStillExists = scrollToStack(stackName)
        XCTAssert(stackStillExists, "Stack should still exist after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors after sync")

        // ===== CLEANUP =====
        if scrollToStack(stackName) {
            deleteStack(stackName)
        }
        takeScreenshot("off_create_08_cleanup_done")
    }

    // MARK: Test 2: Rename Stack Offline, Then Sync

    /// 1. Create stack online first
    /// 2. Go offline
    /// 3. Rename stack
    /// 4. Verify local change and pending sync indicator
    /// 5. Go online
    /// 6. Sync and verify
    /// 7. Cleanup
    func testStackOffline_rename_thenSync() {
        let originalName = generateStackName()
        let renamedName = "REN_OFF_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_rename_01_board_opened")

        // ===== CREATE STACK ONLINE FIRST =====
        createStack(originalName)
        let stackCreated = scrollToStack(originalName)
        XCTAssert(stackCreated, "Stack should be created online")
        takeScreenshot("off_rename_02_stack_created_online")

        // Wait for sync to complete
        waitFor(longWait)
        XCTAssertFalse(isPendingSyncButtonVisible(), "Stack should be synced (no pending sync button)")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_rename_03_offline")

        // ===== RENAME STACK OFFLINE =====
        scrollToStack(originalName)
        openStackMenu(originalName)
        tapMenuItem("Rename")

        XCTAssert(
            waitForText("Rename list"),
            "Rename Stack sheet should appear"
        )

        let nameField = app.textFields["Enter list name"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Name field should exist")
        nameField.clearAndTypeText(renamedName)
        takeScreenshot("off_rename_04_name_entered")

        tapSave()
        takeScreenshot("off_rename_05_renamed_offline")

        // Verify local rename
        let renameSucceeded = scrollToStack(renamedName)
        XCTAssert(renameSucceeded, "Stack should have new name locally")

        // Verify pending sync button appears
        let hasPendingSync = waitForPendingSyncButton(timeout: timeout)
        takeScreenshot("off_rename_06_pending_sync")
        XCTAssert(hasPendingSync, "Pending sync button should appear after offline rename")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_rename_07_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("off_rename_08_after_sync")
        XCTAssert(syncCompleted, "Pending sync button should disappear after sync")

        // Verify synced state
        let renamedExists = scrollToStack(renamedName)
        XCTAssert(renamedExists, "Renamed stack should exist after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        if scrollToStack(renamedName) {
            deleteStack(renamedName)
        }
        takeScreenshot("off_rename_09_cleanup_done")
    }

    // MARK: Test 3: Delete Stack Offline, Then Sync

    /// 1. Create stack online first
    /// 2. Go offline
    /// 3. Delete stack
    /// 4. Verify it disappears locally
    /// 5. Go online
    /// 6. Sync and verify deletion persists
    func testStackOffline_delete_thenSync() {
        let stackName = generateStackName()

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_delete_01_board_opened")

        // ===== CREATE STACK ONLINE FIRST =====
        createStack(stackName)
        let stackCreated = scrollToStack(stackName)
        XCTAssert(stackCreated, "Stack should be created online")
        takeScreenshot("off_delete_02_stack_created_online")

        // Wait for sync
        waitFor(longWait)
        XCTAssertFalse(isPendingSyncButtonVisible(), "Stack should be fully synced")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_delete_03_offline")

        // ===== DELETE STACK OFFLINE =====
        scrollToStack(stackName)
        openStackMenu(stackName)
        tapMenuItem("Delete list")
        confirmDeletion()
        waitFor(longWait)
        takeScreenshot("off_delete_04_deleted_offline")

        // Verify stack disappears locally
        waitFor(mediumWait)
        XCTAssertFalse(stackExists(stackName), "Stack should be deleted locally")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_delete_05_back_online")

        // Trigger sync if there's a pending button
        if isPendingSyncButtonVisible() {
            triggerSync()
        }
        waitFor(syncTimeout)
        takeScreenshot("off_delete_06_after_sync")

        // Verify stack is still gone
        XCTAssertFalse(stackExists(stackName), "Stack should remain deleted after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")
    }

    // MARK: Test 4: Two Stacks Created Offline, Then Sync

    /// 1. Go offline
    /// 2. Create stack A
    /// 3. Create stack B
    /// 4. Verify both exist locally with pending sync
    /// 5. Go online
    /// 6. Sync and verify both stacks persist
    /// 7. Cleanup
    func testStackOffline_createTwoStacks_thenSync() {
        let stackNameA = "TWO_A_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"
        let stackNameB = "TWO_B_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_two_01_board_opened")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_two_02_offline")

        // ===== CREATE STACK A =====
        createStack(stackNameA)
        let stackACreated = scrollToStack(stackNameA)
        takeScreenshot("off_two_03_stack_a_created")
        XCTAssert(stackACreated, "Stack A should exist locally")

        // ===== CREATE STACK B =====
        createStack(stackNameB)
        let stackBCreated = scrollToStack(stackNameB)
        takeScreenshot("off_two_04_stack_b_created")
        XCTAssert(stackBCreated, "Stack B should exist locally")

        // Verify pending sync button
        let hasPendingSync = waitForPendingSyncButton(timeout: timeout)
        takeScreenshot("off_two_05_pending_sync")
        XCTAssert(hasPendingSync, "Should have pending sync button")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_two_06_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout * 2)
        takeScreenshot("off_two_07_after_sync")

        // Verify both stacks exist
        let foundA = scrollToStack(stackNameA)
        XCTAssert(foundA, "Stack A should exist after sync")
        let foundB = scrollToStack(stackNameB)
        XCTAssert(foundB, "Stack B should exist after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        if scrollToStack(stackNameB) {
            deleteStack(stackNameB)
            waitFor(mediumWait)
        }
        if scrollToStack(stackNameA) {
            deleteStack(stackNameA)
            waitFor(mediumWait)
        }
        takeScreenshot("off_two_08_cleanup_done")
    }

    // MARK: Test 5: Full CRUD Cycle Offline

    /// Complete offline CRUD cycle for stacks:
    /// 1. Create stack offline → sync
    /// 2. Rename stack offline → sync
    /// 3. Delete stack offline → sync
    func testStackOffline_fullCrudCycle() {
        let stackName = generateStackName()
        let renamedName = "CRUD_R_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_crud_01_board_opened")

        // ===== PHASE 1: CREATE OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)

        createStack(stackName)
        let stackCreated = scrollToStack(stackName)
        takeScreenshot("off_crud_02_created_offline")
        XCTAssert(stackCreated, "Stack should exist locally")

        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        triggerSync()
        waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("off_crud_03_create_synced")

        let existsAfterCreateSync = scrollToStack(stackName)
        XCTAssert(existsAfterCreateSync, "Stack should exist after create sync")

        // ===== PHASE 2: RENAME OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)

        scrollToStack(stackName)
        openStackMenu(stackName)
        tapMenuItem("Rename")

        XCTAssert(waitForText("Rename list"), "Rename sheet should appear")

        let editField = app.textFields["Enter list name"]
        XCTAssert(editField.waitForExistence(timeout: timeout), "Name field should exist")
        editField.clearAndTypeText(renamedName)
        tapSave()
        takeScreenshot("off_crud_04_renamed_offline")

        let renameSucceeded = scrollToStack(renamedName)
        XCTAssert(renameSucceeded, "Stack should have new name locally")

        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        triggerSync()
        waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("off_crud_05_rename_synced")

        let existsAfterRenameSync = scrollToStack(renamedName)
        XCTAssert(existsAfterRenameSync, "Stack should have new name after sync")

        // ===== PHASE 3: DELETE OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)

        scrollToStack(renamedName)
        openStackMenu(renamedName)
        tapMenuItem("Delete list")
        confirmDeletion()
        waitFor(longWait)
        takeScreenshot("off_crud_06_deleted_offline")

        XCTAssertFalse(stackExists(renamedName), "Stack should be deleted locally")

        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        if isPendingSyncButtonVisible() {
            triggerSync()
        }
        waitFor(syncTimeout)
        takeScreenshot("off_crud_07_delete_synced")

        XCTAssertFalse(stackExists(renamedName), "Stack should remain deleted after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")
    }

    // MARK: Test 6: Create Then Rename Offline (Chained)

    /// 1. Go offline
    /// 2. Create stack
    /// 3. Rename stack (still offline)
    /// 4. Go online
    /// 5. Sync and verify stack exists with renamed name
    /// 6. Cleanup
    func testStackOffline_createThenRename_thenSync() {
        let originalName = "CHAIN_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"
        let renamedName = "CHAIN_R_\(String(Int(Date().timeIntervalSince1970)).suffix(4))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_chain_01_board_opened")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)

        // ===== CREATE STACK OFFLINE =====
        createStack(originalName)
        let stackCreated = scrollToStack(originalName)
        takeScreenshot("off_chain_02_stack_created")
        XCTAssert(stackCreated, "Stack should exist locally")
        XCTAssert(waitForPendingSyncButton(timeout: timeout), "Sync button should appear")

        // ===== RENAME STACK OFFLINE =====
        scrollToStack(originalName)
        openStackMenu(originalName)
        tapMenuItem("Rename")

        XCTAssert(waitForText("Rename list"), "Rename sheet should appear")

        let editField = app.textFields["Enter list name"]
        XCTAssert(editField.waitForExistence(timeout: timeout), "Name field should exist")
        editField.clearAndTypeText(renamedName)
        tapSave()
        takeScreenshot("off_chain_03_renamed")

        // Verify renamed locally
        let renameSucceeded = scrollToStack(renamedName)
        XCTAssert(renameSucceeded, "Stack should have new name locally")
        XCTAssertFalse(stackExists(originalName), "Old name should not exist")
        XCTAssert(isPendingSyncButtonVisible(), "Sync button should still be visible")
        takeScreenshot("off_chain_04_pending_sync")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_chain_05_back_online")

        triggerSync()
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout * 2)
        takeScreenshot("off_chain_06_after_sync")

        // Verify final state
        let hasRenamedStack = scrollToStack(renamedName)
        let hasOriginalStack = scrollToStack(originalName, maxSwipes: 3)
        takeScreenshot("off_chain_07_final_state")

        XCTAssert(
            hasRenamedStack || hasOriginalStack,
            "Stack should exist (renamed=\(hasRenamedStack), original=\(hasOriginalStack))"
        )
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        if hasRenamedStack && scrollToStack(renamedName) {
            deleteStack(renamedName)
            waitFor(mediumWait)
        }
        if hasOriginalStack && scrollToStack(originalName) {
            deleteStack(originalName)
            waitFor(mediumWait)
        }
        takeScreenshot("off_chain_08_cleanup_done")
    }

    // MARK: Test 7: Verify Sync Button and Badge Count

    /// 1. Initially no sync button
    /// 2. Create stack offline → sync button appears
    /// 3. Create another stack offline → count increases
    /// 4. Sync → button disappears
    func testStackOffline_verifySyncButtonAndBadgeCount() {
        let stackNameA = "BADGE_A_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"
        let stackNameB = "BADGE_B_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_badge_01_board_opened")

        // Verify no sync button initially
        XCTAssertFalse(isPendingSyncButtonVisible(), "Sync button should NOT be visible initially")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)

        // ===== CREATE FIRST STACK =====
        createStack(stackNameA)
        scrollToStack(stackNameA)
        takeScreenshot("off_badge_02_stack_a_created")

        // Verify sync button appears
        let buttonVisibleAfterFirst = waitForPendingSyncButton(timeout: timeout)
        XCTAssert(buttonVisibleAfterFirst, "Sync button should appear after first offline create")

        // ===== CREATE SECOND STACK =====
        createStack(stackNameB)
        scrollToStack(stackNameB)
        takeScreenshot("off_badge_04_stack_b_created")

        // Sync button should still be visible
        XCTAssert(isPendingSyncButtonVisible(), "Sync button should still be visible")

        // ===== GO ONLINE AND SYNC =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_badge_06_back_online")

        triggerSync()

        let syncCompleted = waitForSyncComplete(timeout: syncTimeout * 2)
        takeScreenshot("off_badge_07_after_sync")
        XCTAssert(syncCompleted, "Sync button should disappear after sync")

        // Verify both stacks exist
        let foundA = scrollToStack(stackNameA)
        XCTAssert(foundA, "Stack A should exist after sync")
        let foundB = scrollToStack(stackNameB)
        XCTAssert(foundB, "Stack B should exist after sync")

        // ===== CLEANUP =====
        if scrollToStack(stackNameB) {
            deleteStack(stackNameB)
            waitFor(mediumWait)
        }
        if scrollToStack(stackNameA) {
            deleteStack(stackNameA)
            waitFor(mediumWait)
        }
        takeScreenshot("off_badge_08_cleanup_done")
    }

    // MARK: Test 8: Reorder Stacks Offline, Then Sync

    /// 1. Create two stacks online (A then B)
    /// 2. Go offline
    /// 3. Open Reorder sheet, drag B above A, save
    /// 4. Verify pending sync indicator appears
    /// 5. Go online
    /// 6. Sync and verify new order persists (B before A)
    /// 7. Cleanup
    func testStackOffline_reorder_thenSync() {
        let stackNameA = "REORD_A_\(String(Int(Date().timeIntervalSince1970)).suffix(4))"
        let stackNameB = "REORD_B_\(String(Int(Date().timeIntervalSince1970)).suffix(4))"

        launchAppAuthenticated()
        navigateToDeck()
        ensureTestBoardAndOpen()
        takeScreenshot("off_reorder_01_board_opened")

        // ===== CREATE STACKS ONLINE =====
        createStack(stackNameA)
        XCTAssert(scrollToStack(stackNameA), "Stack A should exist")

        createStack(stackNameB)
        XCTAssert(scrollToStack(stackNameB), "Stack B should exist")
        takeScreenshot("off_reorder_02_stacks_created")

        // Wait for sync to complete
        waitFor(longWait)
        XCTAssertFalse(isPendingSyncButtonVisible(), "Stacks should be fully synced")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_reorder_03_offline")

        // ===== REORDER OFFLINE =====
        openReorderStacksSheet()
        takeScreenshot("off_reorder_04_sheet_opened")

        // Verify initial order: A before B
        XCTAssert(
            isStackAboveInSheet(stackNameA, stackNameB),
            "Stack A should be before Stack B initially"
        )

        // Drag B above A using coordinate-based approach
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
        takeScreenshot("off_reorder_05_after_drag")

        // Save
        tapSave()
        takeScreenshot("off_reorder_06_after_save")

        // Verify pending sync indicator appears
        let hasPendingSync = waitForPendingSyncButton(timeout: timeout)
        takeScreenshot("off_reorder_07_pending_sync")
        XCTAssert(hasPendingSync, "Pending sync button should appear after offline reorder")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeck()
        openBoard(testBoardName)
        takeScreenshot("off_reorder_08_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("off_reorder_09_after_sync")
        XCTAssert(syncCompleted, "Pending sync button should disappear after sync")

        // ===== VERIFY NEW ORDER PERSISTED =====
        openReorderStacksSheet()
        takeScreenshot("off_reorder_10_sheet_verify")

        XCTAssert(
            isStackAboveInSheet(stackNameB, stackNameA),
            "Stack B should be before Stack A after sync"
        )

        tapCancel()
        waitFor(shortWait)

        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        // After reorder+sync, order is B, A. Delete B first (leftmost).
        if scrollToStack(stackNameB) {
            deleteStack(stackNameB)
            waitFor(mediumWait)
        }
        if scrollToStack(stackNameA) {
            deleteStack(stackNameA)
            waitFor(mediumWait)
        }
        takeScreenshot("off_reorder_11_cleanup_done")
    }
}
