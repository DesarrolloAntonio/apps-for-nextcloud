import XCTest

/// The tasks against a real server: what is done here has to be there, and the other way around.
final class TasksUITest: BaseUITest {
    /// One list for all the tests: the server only lets a few be made each hour.
    private static let server = TasksServer()
    private static var isListMade = false
    private var server: TasksServer { Self.server }

    override func setUpWithError() throws {
        try super.setUpWithError()
        try XCTSkipUnless(E2ETestConfig.isConfigured, "No test account")
        if !Self.isListMade {
            try server.makeList()
            Self.isListMade = true
        }
    }

    override class func tearDown() {
        if isListMade {
            XCTAssertNoThrow(try server.deleteList())
            isListMade = false
        }
        super.tearDown()
    }

    // MARK: - Tests

    func testNewTask_isDoneAndTakenBack_onTheServerToo() throws {
        launchAppAuthenticated()
        openList()

        addTask("qa bread #food")
        let mark = mark(of: "qa bread")
        XCTAssert(mark.waitForExistence(timeout: timeout), "The new task is not in its list")
        try server.waitForTask(with: "SUMMARY:qa bread", "CATEGORIES:food")

        mark.tap()
        let undo = app.buttons["tasks_undo"]
        XCTAssert(undo.waitForExistence(timeout: 5), "It cannot be taken back")
        undo.tap()
        XCTAssert(mark.waitForExistence(timeout: 5))
        XCTAssertEqual(mark.value as? String, "Not done")

        mark.tap()
        try server.waitForTask(with: "SUMMARY:qa bread", "STATUS:COMPLETED")
    }

    func testRepeatingTask_goesOnToItsNextDate() throws {
        try server.put("qa-repeat", "qa plants", lines: ["DUE;VALUE=DATE:20260105", "RRULE:FREQ=WEEKLY"])
        launchAppAuthenticated()
        openList()

        let mark = mark(of: "qa plants")
        XCTAssert(mark.waitForExistence(timeout: longTimeout), "The task of the server did not come")
        mark.tap()
        let notice = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH 'Done. Next one:'")).firstMatch
        XCTAssert(notice.waitForExistence(timeout: 5), "It does not say that there is another time")
        try server.waitForTask(with: "SUMMARY:qa plants", "DUE;VALUE=DATE:20260112", "RRULE:FREQ=WEEKLY")
    }

    func testWrittenOffline_goesUpWithTheNextConnection() throws {
        // With the list already on the device.
        launchAppAuthenticated()
        openList()

        goOffline()
        openList()
        addTask("qa offline")
        XCTAssert(mark(of: "qa offline").waitForExistence(timeout: timeout))
        XCTAssert(waitForText("Not uploaded yet"), "It does not say that it is not on the server")
        XCTAssertFalse(try server.tasks().contains { $0.contains("qa offline") }, "There was a connection")

        goOnline()
        try server.waitForTask(with: "SUMMARY:qa offline", timeout: 60)
    }

    func testDetail_changesOnlyWhatIsTouched() throws {
        try server.put(
            "qa-detail", "qa call",
            lines: ["PRIORITY:3", "X-OTHER-APP:keep me", "DESCRIPTION:- [ ] first\\n- [ ] second"]
        )
        launchAppAuthenticated()
        openList()
        openTask("qa call")

        // The date, with the calendar.
        let addDue = app.buttons["task_add_due"]
        XCTAssert(addDue.waitForExistence(timeout: timeout), "The task did not open")
        addDue.tap()
        XCTAssert(app.buttons["tasks_save_dates"].waitForExistence(timeout: timeout))
        app.buttons["Tomorrow"].firstMatch.tap()
        app.buttons["tasks_save_dates"].tap()
        // A box of the notes.
        let box = app.buttons["first"]
        XCTAssert(box.waitForExistence(timeout: timeout), "The notes have no boxes to tick")
        box.tap()

        let tomorrow = Calendar.current.date(byAdding: .day, value: 1, to: .now)!
        let day = tomorrow.formatted(.verbatim(
            "\(year: .defaultDigits)\(month: .twoDigits)\(day: .twoDigits)", timeZone: .current,
            calendar: .init(identifier: .gregorian)
        ))
        try server.waitForTask(
            with: "SUMMARY:qa call", "DUE;VALUE=DATE:\(day)", "PRIORITY:3", "X-OTHER-APP:keep me",
            "DESCRIPTION:- [x] first\\n- [ ] second"
        )
    }

    func testTitle_isWrittenOnItself_andTheKeyOnlyFinishes() throws {
        try server.put("qa-title", "qa bread and milk")
        launchAppAuthenticated()
        openList()
        openTask("qa bread and milk")

        let title = app.descendants(matching: .any)["task_title"].firstMatch
        XCTAssert(title.waitForExistence(timeout: timeout), "The task did not open")
        // The cursor goes in the middle of the text, where a new line would cut it in two.
        title.coordinate(withNormalizedOffset: CGVector(dx: 0.3, dy: 0.5)).tap()
        title.typeText("X\n")
        waitFor(shortWait)
        let written = title.value as? String ?? ""
        XCTAssertEqual(written.filter { $0 != "X" }, "qa bread and milk", "The key to finish is in the title")
        XCTAssertFalse(app.keyboards.firstMatch.exists, "The key did not finish")
        try server.waitForTask(with: "UID:qa-title", "SUMMARY:\(written)")
    }

    func testBoxes_tickedInARow_areAllKept() throws {
        try server.put("qa-boxes", "qa boxes", lines: ["DESCRIPTION:- [ ] one\\n- [ ] two\\n- [ ] three"])
        launchAppAuthenticated()
        openList()
        openTask("qa boxes")

        for box in ["one", "two", "three"] {
            XCTAssert(app.buttons[box].waitForExistence(timeout: timeout))
            app.buttons[box].tap()
        }
        try server.waitForTask(with: "UID:qa-boxes", "DESCRIPTION:- [x] one\\n- [x] two\\n- [x] three")
    }

    func testNotesChangedOnBothSides_areAskedAbout() throws {
        try server.put("qa-both", "qa both", lines: ["DESCRIPTION:- [ ] from the start"])
        launchAppAuthenticated()
        openList()
        openTask("qa both")
        XCTAssert(app.buttons["from the start"].waitForExistence(timeout: timeout))

        // Without a connection here, and meanwhile another device writes too.
        goOffline()
        openList()
        openTask("qa both")
        app.buttons["from the start"].tap()
        waitFor(shortWait)
        try server.put("qa-both", "qa both", lines: ["DESCRIPTION:from the other device"])

        goOnline()
        openList()
        let notice = app.buttons["tasks_problems"]
        XCTAssert(notice.waitForExistence(timeout: longTimeout), "It does not ask about the notes")
        notice.tap()
        let both = app.buttons["Keep both"]
        XCTAssert(both.waitForExistence(timeout: timeout))
        XCTAssert(app.staticTexts["from the other device"].exists, "It does not show what the server has")
        both.tap()
        XCTAssert(notice.waitForExistence(timeout: timeout) == false || !notice.isHittable, "It still asks")
        try server.waitForTask(with: "UID:qa-both", "- [x] from the start", "from the other device")
    }

    func testDeleted_hereAndSomewhereElse_closesTheTask() throws {
        try server.put("qa-gone", "qa gone")
        try server.put("qa-kept", "qa kept")
        launchAppAuthenticated()
        openList()

        // Here, and taken back.
        openTask("qa kept")
        app.buttons["task_more"].tap()
        app.buttons["task_delete"].tap()
        let undo = app.buttons["tasks_undo"]
        XCTAssert(undo.waitForExistence(timeout: 5), "It cannot be taken back")
        XCTAssert(app.buttons["tasks_new_task"].waitForExistence(timeout: 5), "The deleted task is still open")
        undo.tap()
        XCTAssert(row("qa kept").waitForExistence(timeout: 5), "It did not come back")

        // On another device, while it is open here.
        openTask("qa gone")
        try server.delete("qa-gone")
        XCUIDevice.shared.press(.home)
        waitFor(shortWait)
        app.activate()
        XCTAssert(app.buttons["tasks_new_task"].waitForExistence(timeout: longTimeout), "It is still open")
        XCTAssertFalse(row("qa gone").exists)
        XCTAssert(try server.tasks().contains { $0.contains("UID:qa-kept") })
    }

    func testLists_afterLookingAtOneOfThem_areAsBefore() throws {
        try server.put("qa-done", "qa done", lines: ["STATUS:COMPLETED", "PERCENT-COMPLETE:100"])
        launchAppAuthenticated()
        openList()
        try XCTSkipUnless(app.navigationBars.buttons["BackButton"].exists, "Only on an iPhone")
        goBack()

        // Nothing new is already done, but the lists are of everything.
        app.buttons["tasks_view_completed"].tap()
        XCTAssert(row("qa done").waitForExistence(timeout: timeout))
        XCTAssertFalse(app.buttons["tasks_new_task"].exists)
        let search = app.searchFields.firstMatch
        search.tap()
        search.typeText("done")
        waitFor(shortWait)
        app.buttons["close"].firstMatch.tap()
        goBack()
        XCTAssert(app.buttons["tasks_view_completed"].waitForExistence(timeout: 5), "The lists are not there")
        XCTAssert(app.buttons["tasks_new_task"].exists, "Nothing new can be written from the lists")
    }

    // MARK: - Steps

    private func openList() {
        let tile = app.buttons["home_tile_tasks"]
        XCTAssert(tile.waitForExistence(timeout: longTimeout), "Tasks is not on Home")
        tile.tap()
        let lists = app.buttons["tasks_tab_lists"]
        // An iPad has them always in view.
        if lists.waitForExistence(timeout: timeout) { lists.tap() }
        let list = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", server.listName)).firstMatch
        XCTAssert(list.waitForExistence(timeout: longTimeout), "The list of the test did not come")
        for _ in 0..<6 where !isOnScreen(list) { app.swipeUp() }
        list.tap()
        XCTAssert(app.buttons["tasks_new_task"].waitForExistence(timeout: timeout), "The list did not open")
    }

    private func row(_ title: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", title)).firstMatch
    }

    private func openTask(_ title: String) {
        let row = row(title)
        XCTAssert(row.waitForExistence(timeout: longTimeout), "'\(title)' did not come from the server")
        for _ in 0..<6 where !isOnScreen(row) { app.swipeUp() }
        row.tap()
        XCTAssert(app.descendants(matching: .any)["task_title"].waitForExistence(timeout: timeout), "It did not open")
    }

    private func goBack() {
        app.navigationBars.buttons["BackButton"].firstMatch.tap()
        waitFor(shortWait)
    }

    private func mark(of title: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", "Done: \(title)")).firstMatch
    }

    private func addTask(_ text: String) {
        app.buttons["tasks_new_task"].tap()
        let title = app.descendants(matching: .any)["tasks_new_task_title"].firstMatch
        XCTAssert(title.waitForExistence(timeout: timeout), "There is nowhere to write it")
        title.typeText(text)
        app.buttons["tasks_add"].tap()
    }
}
