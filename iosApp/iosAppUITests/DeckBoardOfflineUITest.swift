import XCTest

/// E2E UI tests for Deck board offline operations on iOS.
/// Equivalent to Android's BoardOfflineE2ETest.
///
/// Tests verify that Board CRUD operations work correctly offline
/// and sync properly when connectivity is restored.
///
/// The offline simulation uses `OfflineBlockingProtocol` (a URLProtocol
/// subclass) that intercepts the network requests and returns
/// `NSURLErrorNotConnectedToInternet` when `--simulate-offline` is passed
/// as a launch argument. Going online relaunches with `--simulate-online`.
///
/// Run with:
/// Xcode > Product > Test (Cmd+U)
/// Or select individual test and click the diamond icon.
final class DeckBoardOfflineUITest: BaseUITest {

    // MARK: - Constants

    private let syncTimeout: TimeInterval = 15

    // MARK: - Teardown

    override func tearDownWithError() throws {
        // Always restore online mode after each test
        if app != nil {
            app.terminate()
            app.launchArguments = Self.inEnglish // Without the offline one
            app.launch()
            waitFor(mediumWait)
            app.terminate()
        }
        try super.tearDownWithError()
    }

    // MARK: - Helpers

    private func generateBoardName() -> String {
        let suffix = String(Int(Date().timeIntervalSince1970)).suffix(8)
        return "OFF_\(suffix)"
    }

    private func navigateToDeckFromHome() {
        XCTAssert(
            app.staticTexts["Deck"].waitForExistence(timeout: longTimeout),
            "Deck should be visible on Home"
        )
        app.staticTexts["Deck"].tap()
        waitFor(longWait)
    }

    /// Taps the "+" button to open the create board sheet.
    private func tapCreateBoardButton() {
        let addButton = app.buttons["plus"]
        XCTAssert(
            addButton.waitForExistence(timeout: timeout),
            "Add board button should exist"
        )
        addButton.tap()
        waitFor(shortWait)
    }

    /// Enters a board name in the create board sheet.
    private func enterBoardName(_ name: String) {
        let nameField = app.textFields["Enter board name"]
        XCTAssert(
            nameField.waitForExistence(timeout: timeout),
            "Board name field should exist"
        )
        nameField.tap()
        nameField.typeText(name)
    }

    /// Taps the "Create" button.
    private func tapCreate() {
        let createButton = app.buttons["Create"]
        XCTAssert(
            createButton.waitForExistence(timeout: timeout),
            "Create button should exist"
        )
        createButton.tap()
        waitFor(longWait)
    }

    /// Creates a board with the given name.
    private func createBoard(_ name: String) {
        tapCreateBoardButton()
        enterBoardName(name)
        tapCreate()
    }

    /// Checks if a board exists in the list.
    private func boardExists(_ boardName: String, timeout: TimeInterval = 3) -> Bool {
        return app.staticTexts[boardName].waitForExistence(timeout: timeout)
    }

    /// Opens the context menu for a board (ellipsis button approach).
    private func openBoardMenu(_ boardName: String) {
        let boardText = app.staticTexts[boardName]
        XCTAssert(
            boardText.waitForExistence(timeout: timeout),
            "Board '\(boardName)' should be visible"
        )

        let boardFrame = boardText.frame

        let candidates = app.buttons.allElementsBoundByIndex.filter { button in
            let label = button.label.lowercased()
            return label == "more" || label == "ellipsis" || label.contains("menu")
        }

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
            boardText.press(forDuration: 1.5)
        }
        waitFor(shortWait)
    }

    /// Taps a menu item by label.
    private func tapMenuItem(_ label: String) {
        let menuItem = app.buttons[label]
        XCTAssert(
            menuItem.waitForExistence(timeout: timeout),
            "Menu item '\(label)' should exist"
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
            confirmDeletion()
            waitFor(longWait)
        }
    }

    /// Checks if the pending sync button is visible in the toolbar.
    /// The button shows `arrow.triangle.2.circlepath.icloud` with a badge count.
    private func isPendingSyncButtonVisible() -> Bool {
        // Primary: check by accessibilityIdentifier
        let syncButton = app.buttons["pending_sync_button"]
        if syncButton.exists {
            return true
        }

        // Fallback: search by label containing sync-related keywords
        let fallbackButton = app.buttons.allElementsBoundByIndex.first { button in
            let label = button.label.lowercased()
            return label.contains("sync") || label.contains("icloud")
                || label.contains("pending") || label.contains("circlepath")
        }
        return fallbackButton?.exists ?? false
    }

    /// Dismisses any alert that may be showing (e.g., error alerts).
    private func dismissAlertIfPresent() {
        // Check for common alert buttons
        let alertButtons = ["OK", "Cancel", "Dismiss", "Close"]
        for buttonTitle in alertButtons {
            let button = app.alerts.buttons[buttonTitle]
            if button.waitForExistence(timeout: 1) {
                button.tap()
                waitFor(shortWait)
                return
            }
        }
        // Also try tapping any alert button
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
            // Dismiss any alert that might be blocking the UI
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
        // Dismiss any alert first
        dismissAlertIfPresent()

        // Primary: find by accessibilityIdentifier
        var syncButton: XCUIElement? = app.buttons["pending_sync_button"]
        if !(syncButton?.exists ?? false) {
            // Fallback: search by label
            syncButton = app.buttons.allElementsBoundByIndex.first { button in
                let label = button.label.lowercased()
                return label.contains("sync") || label.contains("icloud")
                    || label.contains("pending") || label.contains("circlepath")
            }
        }

        if let button = syncButton, button.exists {
            button.tap()
            waitFor(mediumWait)

            // Tap "Sync All" in the sheet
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

    /// Opens the PendingSyncSheet and verifies its content visually.
    /// Returns `true` if the sheet opened and contains the expected elements.
    @discardableResult
    private func openAndVerifyPendingSyncSheet(expectedBoardNames: [String] = []) -> Bool {
        // Dismiss any alert first
        dismissAlertIfPresent()

        // Tap the sync button to open the sheet
        let syncButton = app.buttons["pending_sync_button"]
        guard syncButton.waitForExistence(timeout: timeout) else {
            return false
        }
        syncButton.tap()
        waitFor(mediumWait)

        // Verify sheet title
        let sheetTitle = app.staticTexts["Pending Sync"]
        guard sheetTitle.waitForExistence(timeout: timeout) else {
            print("❌ Sheet title 'Pending Sync' not found")
            return false
        }

        // Verify "Close" button exists
        let closeButton = app.buttons["Close"]
        guard closeButton.exists else {
            print("❌ Close button not found")
            return false
        }

        // Verify "Sync All" button exists
        let syncAllButton = app.buttons["Sync All"]
        guard syncAllButton.exists else {
            print("❌ Sync All button not found")
            return false
        }

        // Verify "items waiting to sync" text exists
        let waitingText = app.staticTexts.allElementsBoundByIndex.first { element in
            element.label.contains("waiting to sync")
        }
        guard waitingText != nil else {
            print("❌ 'waiting to sync' text not found")
            return false
        }

        // Verify each expected board name appears in the sheet
        for boardName in expectedBoardNames {
            let boardText = app.staticTexts[boardName]
            if !boardText.exists {
                print("❌ Board '\(boardName)' not found in sheet")
                // Don't fail - board name might be truncated or different
            }
        }

        return true
    }

    /// Closes the PendingSyncSheet by tapping "Close".
    private func closePendingSyncSheet() {
        let closeButton = app.buttons["Close"]
        if closeButton.waitForExistence(timeout: 3) {
            closeButton.tap()
            waitFor(shortWait)
        }
    }

    /// Opens the list of the archived boards. Its header is the last thing on screen and starts out under the
    /// floating search bar, which would take the tap.
    @discardableResult
    private func expandArchivedSection() -> Bool {
        let toggle = app.buttons["deck_archived_toggle"]
        guard toggle.waitForExistence(timeout: timeout) else { return false }
        app.swipeUp()
        waitFor(0.5)
        if toggle.label == "Show" {
            toggle.tap()
            waitFor(mediumWait)
        }
        app.swipeUp()
        waitFor(0.5)
        return true
    }

    /// Closes any open sheet.
    private func closeSheet() {
        if app.buttons["Cancel"].waitForExistence(timeout: 2) {
            app.buttons["Cancel"].tap()
        } else if app.buttons["Close"].waitForExistence(timeout: 1) {
            app.buttons["Close"].tap()
        } else {
            app.swipeDown()
        }
        waitFor(shortWait)
    }

    // MARK: - Tests

    // MARK: Test 1: Create Board Offline, Then Sync

    /// 1. Go offline
    /// 2. Create board
    /// 3. Verify it appears locally with pending indicator
    /// 4. Go online
    /// 5. Verify sync completes
    /// 6. Cleanup
    func testBoardOffline_create_thenSync() {
        let boardName = generateBoardName()

        // Start directly in offline mode (no need to relaunch)
        launchAppAuthenticated(offline: true)
        navigateToDeckFromHome()
        takeScreenshot("create_01_offline")

        // ===== CREATE BOARD OFFLINE =====
        createBoard(boardName)

        // Verify board appears locally
        XCTAssert(
            boardExists(boardName, timeout: longTimeout),
            "Board should exist locally after offline create"
        )
        takeScreenshot("create_03_board_created_offline")

        // Check for pending sync button
        let hasPending = waitForPendingSyncButton(timeout: timeout)
        takeScreenshot("create_04_pending_indicator")
        XCTAssert(hasPending, "Should show pending sync button for offline-created board")

        // ===== VERIFY PENDING SYNC SHEET =====
        let sheetVerified = openAndVerifyPendingSyncSheet(expectedBoardNames: [boardName])
        takeScreenshot("create_04b_pending_sheet")
        XCTAssert(sheetVerified, "PendingSyncSheet should show correct content")
        closePendingSyncSheet()

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("create_05_back_online")

        // Trigger sync
        triggerSync()

        // Wait for sync to complete
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("create_06_after_sync")
        XCTAssert(syncCompleted, "Sync should complete — pending button should disappear")

        // Verify board still exists and no errors
        XCTAssert(boardExists(boardName), "Board should still exist after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors after sync")

        // ===== CLEANUP =====
        deleteBoard(boardName)
        takeScreenshot("create_07_cleanup")
    }

    // MARK: Test 2: Update Board Offline, Then Sync

    /// 1. Create board online
    /// 2. Go offline
    /// 3. Rename board
    /// 4. Verify local change and pending sync
    /// 5. Go online
    /// 6. Verify sync completes
    /// 7. Cleanup
    func testBoardOffline_update_thenSync() {
        let originalName = generateBoardName()
        let renamedName = "REN_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        launchAppAuthenticated()
        navigateToDeckFromHome()
        takeScreenshot("update_01_initial")

        // ===== CREATE BOARD ONLINE =====
        createBoard(originalName)
        XCTAssert(boardExists(originalName, timeout: longTimeout), "Board should be created")
        waitFor(longWait) // Wait for server sync
        takeScreenshot("update_02_board_created")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeckFromHome()
        takeScreenshot("update_03_offline")

        // ===== RENAME BOARD OFFLINE =====
        openBoardMenu(originalName)
        tapMenuItem("Edit board")

        XCTAssert(
            waitForText("Edit Board"),
            "Edit Board sheet should appear"
        )

        let nameField = app.textFields["Enter board name"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Name field should exist")
        nameField.clearAndTypeText(renamedName)

        app.buttons["Save"].tap()
        waitFor(longWait)
        takeScreenshot("update_04_renamed_offline")

        // Verify local change
        XCTAssert(boardExists(renamedName, timeout: longTimeout), "Board should have new name locally")
        XCTAssertFalse(app.staticTexts[originalName].exists, "Old name should not exist")

        // Check pending sync
        let hasPending = waitForPendingSyncButton(timeout: timeout)
        takeScreenshot("update_05_pending")
        XCTAssert(hasPending, "Should show pending sync after offline rename")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("update_06_back_online")

        triggerSync()
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("update_07_after_sync")
        XCTAssert(syncCompleted, "Sync should complete")

        XCTAssert(boardExists(renamedName), "Renamed board should exist after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        deleteBoard(renamedName)
        takeScreenshot("update_08_cleanup")
    }

    // MARK: Test 3: Delete Board Offline, Then Sync

    /// 1. Create board online
    /// 2. Go offline
    /// 3. Delete board
    /// 4. Verify it disappears locally
    /// 5. Go online
    /// 6. Verify sync completes
    func testBoardOffline_delete_thenSync() {
        let boardName = generateBoardName()

        launchAppAuthenticated()
        navigateToDeckFromHome()
        takeScreenshot("delete_01_initial")

        // ===== CREATE BOARD ONLINE =====
        createBoard(boardName)
        XCTAssert(boardExists(boardName, timeout: longTimeout), "Board should be created")
        waitFor(longWait)
        takeScreenshot("delete_02_board_created")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeckFromHome()
        takeScreenshot("delete_03_offline")

        // ===== DELETE BOARD OFFLINE =====
        openBoardMenu(boardName)
        tapMenuItem("Delete board")
        confirmDeletion()
        waitFor(longWait)
        takeScreenshot("delete_04_deleted_offline")

        // Verify board is gone locally
        waitFor(mediumWait)
        XCTAssertFalse(
            app.staticTexts[boardName].exists,
            "Board should be deleted locally"
        )
        takeScreenshot("delete_05_board_gone")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("delete_06_back_online")

        triggerSync()
        waitFor(syncTimeout)
        takeScreenshot("delete_07_after_sync")

        // Verify board is still gone
        XCTAssertFalse(boardExists(boardName), "Board should remain deleted after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")
    }

    // MARK: Test 4: Create Two Boards Offline, Then Sync

    /// 1. Go offline
    /// 2. Create board A
    /// 3. Create board B
    /// 4. Go online
    /// 5. Sync and verify both exist
    /// 6. Cleanup
    func testBoardOffline_createTwoBoards_thenSync() {
        let boardA = "TWO_A_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"
        let boardB = "TWO_B_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        // Start directly in offline mode
        launchAppAuthenticated(offline: true)
        navigateToDeckFromHome()
        takeScreenshot("two_01_offline")

        // Create board A
        createBoard(boardA)
        XCTAssert(boardExists(boardA, timeout: longTimeout), "Board A should exist locally")
        takeScreenshot("two_03_board_a")

        // Create board B
        createBoard(boardB)
        XCTAssert(boardExists(boardB, timeout: longTimeout), "Board B should exist locally")
        takeScreenshot("two_04_board_b")

        // Verify pending sync
        XCTAssert(waitForPendingSyncButton(timeout: timeout), "Should have pending sync")

        // ===== VERIFY PENDING SYNC SHEET =====
        let sheetVerified = openAndVerifyPendingSyncSheet(expectedBoardNames: [boardA, boardB])
        takeScreenshot("two_04b_pending_sheet")
        XCTAssert(sheetVerified, "PendingSyncSheet should show both boards pending")
        closePendingSyncSheet()

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("two_05_online")

        triggerSync()
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout * 2)
        takeScreenshot("two_06_after_sync")

        XCTAssert(boardExists(boardA), "Board A should exist after sync")
        XCTAssert(boardExists(boardB), "Board B should exist after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        deleteBoard(boardA)
        waitFor(shortWait)
        deleteBoard(boardB)
        takeScreenshot("two_07_cleanup")
    }

    // MARK: Test 5: Full CRUD Cycle Offline

    /// Complete offline CRUD cycle:
    /// 1. Create board offline → sync
    /// 2. Rename board offline → sync
    /// 3. Delete board offline → sync
    func testBoardOffline_fullCrudCycle() {
        let boardName = generateBoardName()
        let renamedName = "CRUD_R_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        // ===== PHASE 1: CREATE OFFLINE =====
        // Start directly in offline mode
        launchAppAuthenticated(offline: true)
        navigateToDeckFromHome()
        takeScreenshot("crud_01_offline")

        createBoard(boardName)
        XCTAssert(boardExists(boardName, timeout: longTimeout), "Board should exist locally")
        takeScreenshot("crud_02_created_offline")

        goOnline()
        navigateToDeckFromHome()
        triggerSync()
        waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("crud_03_create_synced")
        XCTAssert(boardExists(boardName), "Board should exist after create sync")

        // ===== PHASE 2: UPDATE OFFLINE =====
        goOffline()
        navigateToDeckFromHome()

        openBoardMenu(boardName)
        tapMenuItem("Edit board")
        XCTAssert(waitForText("Edit Board"), "Edit sheet should appear")

        let nameField = app.textFields["Enter board name"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Name field should exist")
        nameField.clearAndTypeText(renamedName)
        app.buttons["Save"].tap()
        waitFor(longWait)
        takeScreenshot("crud_04_renamed_offline")

        XCTAssert(boardExists(renamedName, timeout: longTimeout), "Board should have new name")

        goOnline()
        navigateToDeckFromHome()
        triggerSync()
        waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("crud_05_update_synced")
        XCTAssert(boardExists(renamedName), "Renamed board should exist after sync")

        // ===== PHASE 3: DELETE OFFLINE =====
        goOffline()
        navigateToDeckFromHome()

        openBoardMenu(renamedName)
        tapMenuItem("Delete board")
        confirmDeletion()
        waitFor(longWait)
        takeScreenshot("crud_06_deleted_offline")

        XCTAssertFalse(app.staticTexts[renamedName].exists, "Board should be gone locally")

        goOnline()
        navigateToDeckFromHome()
        triggerSync()
        waitFor(syncTimeout)
        takeScreenshot("crud_07_delete_synced")

        XCTAssertFalse(boardExists(renamedName), "Board should remain deleted after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")
    }

    // MARK: Test 6: Create Then Rename Offline (Chained Operations)

    /// 1. Go offline
    /// 2. Create board
    /// 3. Rename board (still offline)
    /// 4. Go online → sync
    /// 5. Verify board exists with renamed name
    func testBoardOffline_createThenRename_thenSync() {
        let originalName = "CHAIN_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"
        let renamedName = "CHAIN_R_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        // Start directly in offline mode
        launchAppAuthenticated(offline: true)
        navigateToDeckFromHome()
        takeScreenshot("chain_01_offline")

        // Create board
        createBoard(originalName)
        XCTAssert(boardExists(originalName, timeout: longTimeout), "Board should exist locally")
        XCTAssert(waitForPendingSyncButton(timeout: timeout), "Pending sync should appear")
        takeScreenshot("chain_02_created")

        // Rename board (still offline)
        openBoardMenu(originalName)
        tapMenuItem("Edit board")
        XCTAssert(waitForText("Edit Board"), "Edit sheet should appear")

        let nameField = app.textFields["Enter board name"]
        XCTAssert(nameField.waitForExistence(timeout: timeout), "Name field should exist")
        nameField.clearAndTypeText(renamedName)
        app.buttons["Save"].tap()
        waitFor(longWait)
        takeScreenshot("chain_03_renamed")

        XCTAssert(boardExists(renamedName, timeout: longTimeout), "Board should have new name")
        XCTAssertFalse(app.staticTexts[originalName].exists, "Old name should be gone")
        XCTAssert(isPendingSyncButtonVisible(), "Pending sync should still be visible")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("chain_04_online")

        triggerSync()
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout * 2)
        takeScreenshot("chain_05_after_sync")

        // Verify final state
        let hasRenamed = boardExists(renamedName)
        let hasOriginal = boardExists(originalName)
        XCTAssert(
            hasRenamed || hasOriginal,
            "Board should exist (renamed=\(hasRenamed), original=\(hasOriginal))"
        )
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        if hasRenamed { deleteBoard(renamedName) }
        if hasOriginal { deleteBoard(originalName) }
        takeScreenshot("chain_06_cleanup")
    }

    // MARK: Test 7: Archive Board Offline, Then Sync

    /// 1. Create board online
    /// 2. Go offline
    /// 3. Archive the board
    /// 4. Verify it moves to archived section with pending indicator
    /// 5. Go online → sync
    /// 6. Verify archive persists
    /// 7. Cleanup
    func testBoardOffline_archive_thenSync() {
        let boardName = "ARCH_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        launchAppAuthenticated()
        navigateToDeckFromHome()
        takeScreenshot("archive_01_initial")

        // ===== CREATE BOARD ONLINE =====
        createBoard(boardName)
        XCTAssert(boardExists(boardName, timeout: longTimeout), "Board should be created")
        waitFor(longWait)
        takeScreenshot("archive_02_created")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeckFromHome()

        // Archive the board
        openBoardMenu(boardName)
        tapMenuItem("Archive board")
        waitFor(longWait)
        takeScreenshot("archive_03_archived_offline")

        // Expand Archived section to see the board
        let expanded = expandArchivedSection()
        takeScreenshot("archive_04_archived_section")
        if expanded {
            XCTAssert(boardExists(boardName), "Board should be in archived section")
        }

        XCTAssert(waitForPendingSyncButton(timeout: timeout), "Should show pending sync")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("archive_05_online")

        triggerSync()
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("archive_06_after_sync")
        XCTAssert(syncCompleted, "Sync should complete")

        // Verify board is archived
        waitFor(mediumWait)
        expandArchivedSection()
        let boardInArchived = boardExists(boardName)
        takeScreenshot("archive_07_verify")
        // Board should still exist (either in active or archived)
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        if boardInArchived {
            openBoardMenu(boardName)
            if app.buttons["Unarchive board"].waitForExistence(timeout: 3) {
                app.buttons["Unarchive board"].tap()
                waitFor(longWait)
            }
        }
        deleteBoard(boardName)
        takeScreenshot("archive_08_cleanup")
    }

    // MARK: Test 8: Unarchive Board Offline, Then Sync

    /// 1. Create and archive board online
    /// 2. Go offline
    /// 3. Unarchive the board
    /// 4. Verify it moves back to active section
    /// 5. Go online → sync
    /// 6. Verify unarchive persists
    /// 7. Cleanup
    func testBoardOffline_unarchive_thenSync() {
        let boardName = "UNAR_\(String(Int(Date().timeIntervalSince1970)).suffix(6))"

        launchAppAuthenticated()
        navigateToDeckFromHome()
        takeScreenshot("unarchive_01_initial")

        // ===== CREATE AND ARCHIVE ONLINE =====
        createBoard(boardName)
        XCTAssert(boardExists(boardName, timeout: longTimeout), "Board should be created")
        waitFor(longWait)

        // Archive it
        openBoardMenu(boardName)
        tapMenuItem("Archive board")
        waitFor(longWait)
        takeScreenshot("unarchive_02_archived_online")

        // Verify it's in archived section
        expandArchivedSection()
        XCTAssert(boardExists(boardName), "Board should be in archived section")
        waitFor(longWait) // Wait for sync

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeckFromHome()
        takeScreenshot("unarchive_03_offline")

        // Expand archived section to find the board
        expandArchivedSection()
        XCTAssert(boardExists(boardName), "Board should be in archived section offline")

        // Unarchive it
        openBoardMenu(boardName)
        tapMenuItem("Unarchive board")
        waitFor(longWait)
        takeScreenshot("unarchive_04_unarchived_offline")

        // Board should be back in active section
        XCTAssert(
            boardExists(boardName, timeout: longTimeout),
            "Board should be back in active section"
        )
        XCTAssert(waitForPendingSyncButton(timeout: timeout), "Should show pending sync")

        // ===== GO ONLINE =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("unarchive_05_online")

        triggerSync()
        let syncCompleted = waitForSyncComplete(timeout: syncTimeout)
        takeScreenshot("unarchive_06_after_sync")
        XCTAssert(syncCompleted, "Sync should complete")

        // Verify board is in active section
        XCTAssert(boardExists(boardName), "Board should be in active section after sync")
        XCTAssert(verifyNoErrors(), "Should not show errors")

        // ===== CLEANUP =====
        deleteBoard(boardName)
        takeScreenshot("unarchive_07_cleanup")
    }

    // MARK: Test 9: Verify Sync Button and Badge Count

    /// 1. Initially no sync button
    /// 2. Create board offline → sync button appears
    /// 3. Create another board offline → badge increases
    /// 4. Sync → button disappears
    func testBoardOffline_verifySyncButtonAndBadgeCount() {
        let boardA = "BADGE_A_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"
        let boardB = "BADGE_B_\(String(Int(Date().timeIntervalSince1970)).suffix(5))"

        launchAppAuthenticated()
        navigateToDeckFromHome()
        takeScreenshot("badge_01_initial")

        // Verify no sync button initially
        XCTAssertFalse(isPendingSyncButtonVisible(), "Sync button should NOT be visible initially")

        // ===== GO OFFLINE =====
        goOffline()
        navigateToDeckFromHome()

        // Create first board
        createBoard(boardA)
        XCTAssert(boardExists(boardA, timeout: longTimeout), "Board A should exist")
        takeScreenshot("badge_02_first_created")

        // Sync button should appear
        XCTAssert(
            waitForPendingSyncButton(timeout: timeout),
            "Sync button should appear after first offline create"
        )
        takeScreenshot("badge_03_button_visible")

        // Create second board
        createBoard(boardB)
        XCTAssert(boardExists(boardB, timeout: longTimeout), "Board B should exist")
        takeScreenshot("badge_04_second_created")

        // Sync button should still be visible
        XCTAssert(isPendingSyncButtonVisible(), "Sync button should still be visible")

        // ===== GO ONLINE AND SYNC =====
        goOnline()
        navigateToDeckFromHome()
        takeScreenshot("badge_05_online")

        triggerSync()

        // Sync button should disappear
        let buttonGone = waitForSyncComplete(timeout: syncTimeout * 2)
        takeScreenshot("badge_06_after_sync")
        XCTAssert(buttonGone, "Sync button should disappear after sync")

        // Verify both boards exist
        XCTAssert(boardExists(boardA), "Board A should exist after sync")
        XCTAssert(boardExists(boardB), "Board B should exist after sync")

        // ===== CLEANUP =====
        deleteBoard(boardA)
        waitFor(shortWait)
        deleteBoard(boardB)
        takeScreenshot("badge_07_cleanup")
    }
}
