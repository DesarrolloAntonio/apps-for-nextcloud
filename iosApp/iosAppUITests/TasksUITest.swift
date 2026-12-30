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

    /// One by one, and each one is looked for in the file of the task.
    func testDetail_everythingItCanHave_isChangedFromIt() throws {
        try server.put("qa-whole", "qa whole", lines: ["DUE;VALUE=DATE:20270104", "X-OTHER-APP:keep me"])
        launchAppAuthenticated()
        openList()
        openTask("qa whole")

        add("repeat")
        app.segmentedControls.buttons["Month"].tap()
        tap("tasks_repeat_save")
        try server.waitForTask(with: "UID:qa-whole", "RRULE:FREQ=MONTHLY")

        add("reminder")
        tap("tasks_reminder_\(24 * 60 - 9 * 60)")
        tap("tasks_reminders_save")
        try server.waitForTask(with: "UID:qa-whole", "TRIGGER;RELATED=END:-PT15H", "ACTION:DISPLAY")

        add("location")
        write("Calle Mayor 1", in: "tasks_line")
        tap("tasks_line_save")
        add("url")
        write("example.com", in: "tasks_line")
        tap("tasks_line_save")
        try server.waitForTask(with: "UID:qa-whole", "LOCATION:Calle Mayor 1", "URL:example.com")

        add("status")
        app.buttons["In progress"].firstMatch.tap()
        add("access")
        app.buttons["It is not seen"].firstMatch.tap()
        try server.waitForTask(with: "UID:qa-whole", "STATUS:IN-PROCESS", "CLASS:PRIVATE", "X-OTHER-APP:keep me")
    }

    func testMenuOfARow_pinsPutsInsideAndDuplicates() throws {
        try server.put("qa-inner", "qa inner")
        try server.put("qa-outer", "qa outer")
        launchAppAuthenticated()
        openList()

        choose("task_pin", for: "qa inner")
        try server.waitForTask(with: "UID:qa-inner", "X-PINNED:true")
        app.buttons["Mark as important: qa inner"].firstMatch.tap()
        try server.waitForTask(with: "UID:qa-inner", "PRIORITY:1")

        choose("task_put_inside", for: "qa inner")
        let parent = app.buttons.matching(
            NSPredicate(format: "identifier BEGINSWITH 'tasks_parent_' AND label BEGINSWITH 'qa outer'")
        ).firstMatch
        XCTAssert(parent.waitForExistence(timeout: timeout), "It cannot go inside the other one")
        parent.tap()
        try server.waitForTask(with: "UID:qa-inner", "RELATED-TO:qa-outer")

        choose("task_duplicate", for: "qa outer")
        // With what it has inside.
        try waitUntil(30) { try server.tasks().filter { $0.contains("SUMMARY:qa inner") }.count > 1 }
        XCTAssertEqual(try server.tasks().filter { $0.contains("SUMMARY:qa inner") }.count, 2)
        XCTAssertEqual(try server.tasks().filter { $0.contains("SUMMARY:qa outer") }.count, 2)
    }

    func testLinesPasted_areATaskEach() throws {
        launchAppAuthenticated()
        openList()
        app.buttons["tasks_new_task"].tap()
        let title = app.descendants(matching: .any)["tasks_new_task_title"].firstMatch
        XCTAssert(title.waitForExistence(timeout: timeout))
        UIPasteboard.general.string = "- qa trip\n    - qa tickets\n- qa garden"
        title.press(forDuration: 1.2)
        let paste = app.menuItems["Paste"].firstMatch
        XCTAssert(paste.waitForExistence(timeout: timeout), "It cannot be pasted")
        paste.tap()
        let allow = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons["Allow Paste"]
        if allow.waitForExistence(timeout: 3) { allow.tap() }
        XCTAssert(app.buttons["tasks_add"].label.contains("3"), "It does not say that there are three")
        app.buttons["tasks_add"].tap()

        try server.waitForTask(with: "SUMMARY:qa tickets", "RELATED-TO:")
        try server.waitForTask(with: "SUMMARY:qa garden")
    }

    func testOptions_trashAndSharing_open() throws {
        try server.put("qa-bin", "qa bin")
        launchAppAuthenticated()
        openList()
        openTask("qa bin")
        app.buttons["task_more"].tap()
        app.buttons["task_delete"].tap()
        // It does not go until it cannot be taken back.
        try waitUntil(40) { try !server.tasks().contains { $0.contains("UID:qa-bin") } }

        app.buttons["tasks_list_menu"].firstMatch.tap()
        tap("tasks_share_list")
        XCTAssert(waitForText("Only you see it"), "It does not say who sees the list")
        tap("tasks_close")

        if app.navigationBars.buttons["BackButton"].exists { goBack() }
        let trash = app.buttons["tasks_trash"]
        for _ in 0..<6 where !isOnScreen(trash) { app.swipeUp() }
        trash.tap()
        let restore = app.buttons["Restore qa bin"].firstMatch
        XCTAssert(restore.waitForExistence(timeout: longTimeout), "What was deleted is not in the bin")
        restore.tap()
        try server.waitForTask(with: "UID:qa-bin")
    }

    /// The same things, now to leave the task without them.
    func testDetail_whatItHas_isTakenAwayFromIt() throws {
        try server.put("qa-less", "qa less", lines: [
            "DUE;VALUE=DATE:20270105", "RRULE:FREQ=WEEKLY", "LOCATION:Calle Mayor 1", "X-OTHER-APP:keep me",
            "BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:x", "TRIGGER;RELATED=END:-PT15H", "END:VALARM"
        ])
        launchAppAuthenticated()
        openList()
        openTask("qa less")

        tap("task_repeat")
        tap("tasks_repeat_stop")
        try server.waitForTask("qa-less", without: "RRULE")
        tap("task_reminders")
        let remove = app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Remove '")).firstMatch
        XCTAssert(remove.waitForExistence(timeout: timeout), "The reminder cannot be removed")
        remove.tap()
        tap("tasks_reminders_save")
        try server.waitForTask("qa-less", without: "BEGIN:VALARM")
        tap("task_due")
        tap("tasks_remove_date")
        tap("tasks_save_dates")
        try server.waitForTask("qa-less", without: "DUE")
        try server.waitForTask(with: "UID:qa-less", "LOCATION:Calle Mayor 1", "X-OTHER-APP:keep me")
    }

    func testTags_areWritten_andTheListIsFilteredByThem() throws {
        try server.put("qa-tagged", "qa tagged")
        try server.put("qa-plain", "qa plain", lines: ["CATEGORIES:qaworkshop"])
        launchAppAuthenticated()
        openList()
        openTask("qa tagged")
        add("tags")
        write("qahome", in: "tasks_new_tag")
        tap("tasks_save_tags")
        try server.waitForTask(with: "UID:qa-tagged", "CATEGORIES:qahome")
        if app.navigationBars.buttons["BackButton"].exists { goBack() }

        tap("tasks_sort")
        let filter = app.buttons["Filter by tags"]
        XCTAssert(filter.waitForExistence(timeout: timeout), "The tags are not in the menu of the order")
        XCTAssert(app.buttons["Descending"].isHittable, "The whole menu is not in view")
        filter.tap()
        tap("tasks_filter_qahome")
        tap("tasks_close")
        XCTAssert(row("qa tagged").waitForExistence(timeout: timeout))
        XCTAssertFalse(row("qa plain").exists, "The ones without the tag are seen too")
    }

    /// What can be said of who sees it, and what the other one can really do each time.
    func testSharing_toRead_thenToWrite_thenNotAtAll() throws {
        try XCTSkipUnless(E2ETestConfig.hasSharingAccounts, "There is no other test account")
        launchAppAuthenticated()
        openList()
        app.buttons["tasks_list_menu"].firstMatch.tap()
        tap("tasks_share_list")
        write(E2ETestConfig.accountB.username, in: "tasks_share_search")
        tap("tasks_share_found_0")
        waitUntil(20) { server.isShared() }
        XCTAssert(server.isShared(), "The other one does not see it")
        XCTAssertFalse(app.staticTexts["Nobody with that name"].waitForExistence(timeout: 2), "It still looks for them")
        XCTAssertFalse(server.putAsTheOther("qa-theirs", "qa theirs"), "It was only to read")

        let canEdit = app.switches["Can edit"].firstMatch
        XCTAssert(canEdit.waitForExistence(timeout: timeout), "It cannot be let to edit")
        canEdit.switches.firstMatch.exists ? canEdit.switches.firstMatch.tap() : canEdit.tap()
        var isWritten = false
        waitUntil(20) {
            isWritten = server.putAsTheOther("qa-theirs", "qa theirs")
            return isWritten
        }
        XCTAssert(isWritten, "The other one cannot write")

        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Stop sharing with'")).firstMatch.tap()
        waitUntil(20) { !server.isShared() }
        XCTAssertFalse(server.isShared(), "The other one still sees it")
        XCTAssert(waitForText("Only you see it"))
    }

    func testList_isEdited_andOneOfItsTasksGoesForGood() throws {
        try server.put("qa-never", "qa never")
        launchAppAuthenticated()
        openList()
        app.buttons["tasks_list_menu"].firstMatch.tap()
        tap("tasks_edit_list")
        write(" new", in: "tasks_list_name")
        tap("tasks_create_list")
        try waitUntil(20) { try server.nameOfList() != server.listName }
        // It still begins with the same: the rest of the tests find it.
        XCTAssertEqual(try server.nameOfList(), server.listName + " new")

        choose("task_delete", for: "qa never")
        try waitUntil(40) { try !server.tasks().contains { $0.contains("UID:qa-never") } }
        if app.navigationBars.buttons["BackButton"].exists { goBack() }
        let trash = app.buttons["tasks_trash"]
        for _ in 0..<6 where !isOnScreen(trash) { app.swipeUp() }
        trash.tap()
        let delete = app.buttons["Delete qa never for good"].firstMatch
        XCTAssert(delete.waitForExistence(timeout: longTimeout), "What was deleted is not in the bin")
        delete.tap()
        app.alerts.buttons["Delete"].firstMatch.tap()
        XCTAssert(delete.waitForNonExistence(timeout: longTimeout), "It is still in the bin")
    }

    func testExport_asksWhereToKeepTheFile() throws {
        try server.put("qa-file", "qa file")
        launchAppAuthenticated()
        openList()
        choose("task_export", for: "qa file")
        let save = app.buttons["Move"].exists ? app.buttons["Move"] : app.buttons["Save"]
        XCTAssert(save.waitForExistence(timeout: longTimeout), "It does not ask where to keep it")
        let name = NSPredicate(format: "value CONTAINS 'qa file' OR label CONTAINS 'qa file'")
        XCTAssert(app.descendants(matching: .any).matching(name).firstMatch.exists, "It has another name")
    }

    // MARK: - Steps

    /// Looks each second, `times` at most: what it is about is checked afterwards.
    private func waitUntil(_ times: Int, _ condition: () throws -> Bool) rethrows {
        for _ in 0..<times {
            if try condition() { return }
            waitFor(1)
        }
    }

    /// Goes down until it is in view: what is far below in a list is not made until it is near.
    private func reach(_ element: XCUIElement, _ name: String) {
        if !element.waitForExistence(timeout: 6) {
            for _ in 0..<6 where !element.exists { app.swipeUp() }
        }
        XCTAssert(element.waitForExistence(timeout: longTimeout), "There is no '\(name)' on screen")
        for _ in 0..<6 where !isOnScreen(element) { app.swipeUp() }
    }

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
        reach(row(title), title)
        row(title).tap()
        XCTAssert(app.descendants(matching: .any)["task_title"].waitForExistence(timeout: timeout), "It did not open")
    }

    /// Touches the button that puts something the open task does not have.
    private func add(_ what: String) {
        let button = app.buttons["task_add_\(what)"].firstMatch
        XCTAssert(button.waitForExistence(timeout: timeout), "There is no way to add \(what)")
        for _ in 0..<4 where !isOnScreen(button) { app.swipeUp() }
        button.tap()
        waitFor(shortWait)
    }

    private func tap(_ identifier: String) {
        let button = app.descendants(matching: .any)[identifier].firstMatch
        reach(button, identifier)
        button.tap()
        waitFor(shortWait)
    }

    private func write(_ text: String, in identifier: String) {
        let field = app.descendants(matching: .any)[identifier].firstMatch
        XCTAssert(field.waitForExistence(timeout: timeout), "There is no \(identifier)")
        field.tap()
        field.typeText(text)
    }

    private func choose(_ action: String, for title: String) {
        reach(row(title), title)
        row(title).press(forDuration: 1.2)
        tap(action)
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
