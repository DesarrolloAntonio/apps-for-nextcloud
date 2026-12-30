import XCTest

/// Tripbook against a real server, on an iPhone and on an iPad, with and without a connection. What is on screen comes
/// from the database of the device, so each test also asks the server, on its own, what it has.
///
/// Everything is made by each test, starts with `TripbookServer.prefix` and is deleted at the end.
final class TripbookUITest: BaseUITest {

    private var server: TripbookServer!
    /// Two runs do not find what the other has left.
    private let mark = String(Int(Date().timeIntervalSince1970) % 1_000_000)
    private let serverTimeout: TimeInterval = 60

    override func setUpWithError() throws {
        try super.setUpWithError()
        try XCTSkipIf(!E2ETestConfig.isConfigured, "E2E credentials not configured")
        server = TripbookServer()
        try server.clean()
    }

    override func tearDownWithError() throws {
        app?.terminate()
        try? server?.clean()
        try super.tearDownWithError()
    }

    // MARK: - Helpers

    private func name(_ text: String) -> String { "\(TripbookServer.prefix)\(text)_\(mark)" }

    private func element(_ identifier: String) -> XCUIElement {
        app.descendants(matching: .any).matching(identifier: identifier).firstMatch
    }

    @discardableResult
    private func find(_ identifier: String, timeout: TimeInterval? = nil, line: UInt = #line) -> XCUIElement {
        let found = element(identifier)
        let isThere = found.waitForExistence(timeout: timeout ?? longTimeout)
        XCTAssert(isThere, "There is no \(identifier) on screen", line: line)
        return found
    }

    private func write(_ text: String, in identifier: String, line: UInt = #line) {
        let field = find(identifier, line: line)
        field.tap()
        field.typeText(text)
    }

    private func isShown(_ text: String, timeout: TimeInterval? = nil) -> Bool {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
            .waitForExistence(timeout: timeout ?? longTimeout)
    }

    /// Asks the server until it says so, or until it has had its time.
    private func waitForServer(_ what: String, line: UInt = #line, _ condition: () throws -> Bool) {
        let limit = Date().addingTimeInterval(serverTimeout)
        while Date() < limit {
            if (try? condition()) == true { return }
            Thread.sleep(forTimeInterval: 1.5)
        }
        XCTFail("It did not happen: \(what)", line: line)
    }

    /// There, where everything is stays in view beside the rest, and what is new is in a menu.
    private var isPad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    private func openTripbook() {
        find("home_tile_tripbook").tap()
        waitForTheList()
    }

    /// With nothing on top of it.
    private func waitForTheList(line: UInt = #line) {
        find(isPad ? "tb_add" : "tb_new_place", line: line)
    }

    private func startNew(_ what: String) {
        if isPad { find("tb_add").tap() }
        find("tb_new_\(what)").tap()
    }

    private func goBack() {
        // The first one of an iPad leaves Tripbook.
        let bars = app.navigationBars.buttons
        (isPad ? bars["BackButton"].firstMatch : bars.firstMatch).tap()
    }

    /// Where an iPad has what an iPhone has in its tabs.
    private func openSection(_ tab: String, _ row: String) {
        guard isPad else {
            find(tab).tap()
            return
        }
        let place = app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", row)).firstMatch
        XCTAssert(place.waitForExistence(timeout: longTimeout), "There is no \(row) in the sidebar")
        place.tap()
    }

    private func openCollections() { openSection("tb_tab_collections", "All collections") }

    /// A picture to look at: no test can tell a map from a grey square.
    private func keep(_ screenshot: XCUIScreenshot, as name: String) {
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    private func openTrips() {
        openSection("tb_tab_trips", "All trips")
        if !isPad { find("tb_new_trip") }
    }

    /// The sheet of the questions closes by itself with the last one.
    private func closeWhatIsLeft() {
        waitFor(mediumWait)
        let close = app.buttons["Close"].firstMatch
        if close.exists { close.tap() }
        waitForTheList()
    }

    /// Another process, as after closing the app: nothing of the one before is left in memory.
    private func relaunch(offline: Bool) {
        if offline { goOffline() } else { goOnline() }
        find("home_tile_tripbook")
    }

    // MARK: - With a connection

    func testAPlaceMadeHereReachesTheServer() throws {
        launchAppAuthenticated()
        openTripbook()
        startNew("place")
        write(name("Place"), in: "tb_place_name")
        // Written and not confirmed: it is saved too.
        app.swipeUp()
        write("lake", in: "tb_place_tag")
        find("tb_place_save").tap()
        XCTAssert(isShown(name("Place")), "It is not in the list")
        waitForServer("the server has the place with its tag") {
            let place = try self.server.row("places", named: self.name("Place"))
            return (place?["tags"] as? [String]) == ["lake"]
        }
    }

    func testLeavingAFormWithSomethingWrittenAsks() throws {
        launchAppAuthenticated()
        openTripbook()
        startNew("place")
        write(name("Never"), in: "tb_place_name")
        app.buttons["Close"].firstMatch.tap()
        let discard = app.buttons["Discard"].firstMatch
        XCTAssert(discard.waitForExistence(timeout: timeout), "It does not ask")
        app.buttons["Keep editing"].firstMatch.tap()
        XCTAssertEqual(find("tb_place_name").value as? String, name("Never"))
        app.buttons["Close"].firstMatch.tap()
        XCTAssert(discard.waitForExistence(timeout: timeout))
        discard.tap()
        waitForTheList()
        XCTAssertNil(try server.row("places", named: name("Never")))
    }

    func testAPlaceIsDeletedOnTheServerToo() throws {
        let id = try server.add("place", ["name": name("Deleted")])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout).tap()
        find("tb_place_menu").tap()
        find("tb_place_delete").tap()
        find("tb_place_delete_confirm").tap()
        waitForTheList()
        XCTAssertFalse(element("tb_place_\(id)").exists)
        waitForServer("the server deletes it") { try self.server.row("places", id: id) == nil }
    }

    func testAPlaceIsChangedAndVisited() throws {
        let id = try server.add("place", ["name": name("Old"), "description": "notes"])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout).tap()
        find("tb_place_visited").tap()
        find("tb_place_edit").tap()
        write("_new", in: "tb_place_name")
        find("tb_place_save").tap()
        waitForServer("the server has the name and the visit, and the rest as it was") {
            let place = try self.server.row("places", id: id)
            return (place?["name"] as? String)?.contains("_new") == true && place?["status"] as? String == "visited"
                && place?["description"] as? String == "notes"
        }
    }

    func testTheCoverOfTheNextAdventuresOpensItsPlaceAndTheListIsLeftAsItWas() throws {
        let visited = try server.add("place", ["name": name("Visited"), "status": "visited"])
        for (position, place) in ["First", "Second"].enumerated() {
            try server.addPhoto(place: try server.add("place", ["name": name(place)]), position: position)
        }
        launchAppAuthenticated()
        openTripbook()
        let card = find("tb_next_adventures", timeout: serverTimeout)
        Thread.sleep(forTimeInterval: 4)
        keep(app.screenshot(), as: "adventures_1")
        Thread.sleep(forTimeInterval: 5)
        keep(app.screenshot(), as: "adventures_2")
        card.swipeRight()
        keep(app.screenshot(), as: "adventures_swiped")
        card.tap()
        find("tb_place_edit")
        keep(app.screenshot(), as: "adventures_place")
        goBack()
        find("tb_next_adventures")
        find("tb_place_\(visited)")
    }

    func testWhatIsNewOnTheServerIsThereWhenComingBackToTheApp() throws {
        launchAppAuthenticated()
        openTripbook()
        // Until the first sync is over, or it would be the one that brings it.
        Thread.sleep(forTimeInterval: 12)
        let id = try server.add("place", ["name": name("Meanwhile")])
        XCTAssertFalse(element("tb_place_\(id)").waitForExistence(timeout: 4), "It arrived without coming back")
        XCUIDevice.shared.press(.home)
        Thread.sleep(forTimeInterval: 3)
        app.activate()
        find("tb_place_\(id)", timeout: serverTimeout)
    }

    func testACollectionOpensFromItsListAndGoesBackToIt() throws {
        try XCTSkipIf(isPad, "It does not open on top of its list")
        let lakes = try server.add("collection", ["name": name("Ávila lakes")])
        let other = try server.add("collection", ["name": name("Other")])
        let inside = try server.add("place", ["name": name("Inside"), "latitude": 40.66, "longitude": -4.7])
        let outside = try server.add("place", ["name": name("Outside")])
        try server.add("membership", ["placeId": inside, "collectionId": lakes])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(outside)", timeout: serverTimeout)
        openCollections()
        find("tb_collection_\(other)", timeout: serverTimeout)
        keep(app.screenshot(), as: "collections")
        find("tb_collections_view").tap()
        find("tb_collection_\(other)")
        Thread.sleep(forTimeInterval: 2)
        keep(app.screenshot(), as: "collections_grid")
        find("tb_collections_view").tap()
        let search = app.searchFields.firstMatch
        if !search.exists { app.swipeDown() }
        search.tap()
        search.typeText("avila lak")
        XCTAssert(element("tb_collection_\(other)").waitForNonExistence(timeout: longTimeout))
        find("tb_collection_\(lakes)").tap()
        find("tb_place_\(inside)")
        XCTAssertFalse(element("tb_place_\(outside)").exists, "A place of no collection is in it")
        keep(app.screenshot(), as: "collection_open")
        find("tb_collection_menu").tap()
        find("tb_collection_map").tap()
        find("tb_map_all")
        Thread.sleep(forTimeInterval: 4)
        keep(app.screenshot(), as: "collection_map")
        goBack()
        find("tb_place_\(inside)")
        goBack()
        find("tb_collection_\(lakes)")
    }

    func testATaskOfTheNotesIsReadWithItsStyleAndTicked() throws {
        let notes = "- [ ] Book **the tower**\n- [ ] Look at [the map](https://example.com)"
        let id = try server.add("place", ["name": name("Task"), "description": notes])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout).tap()
        app.swipeUp()
        // The marks of the text are not shown.
        let plain = app.buttons["Book the tower"].firstMatch
        XCTAssert(plain.waitForExistence(timeout: longTimeout))
        let box = app.buttons["Look at the map"].firstMatch
        XCTAssert(box.exists)
        keep(app.screenshot(), as: "task")

        plain.tap()
        waitForServer("only the first box changes on the server") {
            try self.server.row("places", id: id)?["description"] as? String
                == "- [x] Book **the tower**\n- [ ] Look at [the map](https://example.com)"
        }
        // The link opens instead of ticking its task.
        let words = app.staticTexts["Look at the map"].firstMatch
        words.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: 80, dy: words.frame.height / 2)).tap()
        let safari = XCUIApplication(bundleIdentifier: "com.apple.mobilesafari")
        XCTAssert(safari.wait(for: .runningForeground, timeout: longTimeout), "The link does not open")
        app.activate()
        // While it comes back it is not where it seems.
        waitFor(mediumWait)
        box.tap()
        waitForServer("and then the second one") {
            try self.server.row("places", id: id)?["description"] as? String
                == notes.replacingOccurrences(of: "[ ]", with: "[x]")
        }
    }

    func testTheNoteOfADayReachesTheServer() throws {
        let trip = try server.add("trip", ["name": name("Days"), "startDate": "2026-07-10", "endDate": "2026-07-11"])
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        find("tb_day_note_1").tap()
        write("Ferry at nine", in: "tb_note")
        find("tb_note_save").tap()
        XCTAssert(isShown("Ferry at nine"))
        waitForServer("the server has the note in its day") {
            let notes = try self.server.row("trips", id: trip)?["dayNotes"] as? [String: String]
            return notes == ["2026-07-10": "Ferry at nine"]
        }
    }

    func testAStopNearAPlaceAsksWhetherItIsThatPlace() throws {
        try server.add("place", ["name": name("Bled"), "latitude": 46.3636, "longitude": 14.0938])
        let trip = try server.add("trip", ["name": name("Slovenia"), "startDate": "2026-07-10", "endDate": "2026-07-11"])
        let stops: [(String, String, Double, Double)] = [
            ("2026-07-10", "By the lake", 46.3640, 14.0940), ("2026-07-10", "Radovljica", 46.3444, 14.1744),
            ("2026-07-11", "Bohinj", 46.2833, 13.8860), ("2026-07-11", "Kobarid", 46.2476, 13.5790)
        ]
        let ids = try stops.map { date, name, latitude, longitude in
            try server.add("stop", ["tripId": trip, "date": date, "name": name, "latitude": latitude, "longitude": longitude])
        }
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        find("tb_day_1").tap()
        XCTAssert(isShown("Is this stop your place “\(name("Bled"))”?"))
        XCTAssert(isShown("If it is, it will be marked as visited."))
        app.buttons["Yes, it is"].firstMatch.tap()
        waitForServer("the server has the answer") {
            try self.server.row("stops", id: ids[0])?["match"] as? String == "confirmed"
        }
        XCTAssertEqual(try server.row("places", named: name("Bled"))?["status"] as? String, "visited")
    }

    func testTheDistanceAndTheTagsAreChangedInTheSettings() throws {
        let before = try server.settings()["matchRadiusM"] as? Int ?? 300
        defer { try? server.setSettings(["matchRadiusM": before]) }
        let place = try server.add("place", ["name": name("Tagged"), "tags": ["ios-old"]])
        launchAppAuthenticated()
        openTripbook()
        find("tb_settings").tap()
        let field = find("tb_match_radius")
        app.swipeUp()
        // At its end, or what is after the cursor would stay.
        field.coordinate(withNormalizedOffset: CGVector(dx: 0.98, dy: 0.5)).tap()
        if isPad {
            for _ in 0..<5 { app.keys["delete"].firstMatch.tap() }
            for key in ["4", "5", "0"] { app.keys[key].firstMatch.tap() }
        } else {
            field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: 5) + "450")
        }
        // On an iPad the sheet goes down with the keyboard.
        waitFor(mediumWait)
        find("tb_match_radius_save").tap()
        waitForServer("the server has the distance") { try self.server.settings()["matchRadiusM"] as? Int == 450 }

        app.swipeUp()
        find("tb_manage_tags").tap()
        find("tb_edit_tag_iosold").tap()
        let tag = app.alerts.textFields.firstMatch
        XCTAssert(tag.waitForExistence(timeout: longTimeout))
        tag.tap()
        tag.typeText("er")
        app.alerts.buttons["Save"].firstMatch.tap()
        waitForServer("the place has the new name") {
            try self.server.row("places", id: place)?["tags"] as? [String] == ["ios-older"]
        }
    }

    func testTheTripsAreSeenOnAMapAndAddedUp() throws {
        let trip = try server.add("trip", ["name": name("Sum"), "startDate": "2026-07-10", "endDate": "2026-07-12"])
        for (day, latitude) in [("2026-07-10", 46.36), ("2026-07-12", 46.24)] {
            try server.add("stop", ["tripId": trip, "date": day, "name": "Stop", "latitude": latitude, "longitude": 14.09])
        }
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout)
        find("tb_trips_view_map").tap()
        // Another trip may start near it: then the two are in the same pin.
        let pin = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", name("Sum"))).firstMatch
        XCTAssert(pin.waitForExistence(timeout: longTimeout), "The trip is not on the map")
        pin.tap()
        find("tb_trips_map_card_\(trip)")
        keep(app.screenshot(), as: "trips_map")
        goBack()
        find("tb_trips_view_summary").tap()
        find("tb_summary_totals")
        keep(app.screenshot(), as: "trips_summary")
        find("tb_ranked_\(trip)").tap()
        find("tb_trip")
    }

    /// A stop with photos has one above its place, so there has to be room for it under the days.
    func testTheHighestStopOfTheMapHasRoomForItsPhotoBelowTheBars() throws {
        let trip = try server.add("trip", ["name": name("South"), "startDate": "2026-07-10", "endDate": "2026-07-11"])
        for (day, stop, latitude) in [("2026-07-10", "Northern", 47.8), ("2026-07-11", "Southern", 45.0)] {
            try server.add("stop", ["tripId": trip, "date": day, "name": stop, "latitude": latitude, "longitude": 13.05])
        }
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        find("tb_trip_map").tap()
        waitFor(longWait)
        keep(app.screenshot(), as: "trip_map_whole")
        let days = find("tb_day_all").frame
        let pin = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Northern'")).firstMatch
        XCTAssert(pin.waitForExistence(timeout: longTimeout), "The stop is not on the map")
        XCTAssertGreaterThanOrEqual(pin.frame.midY - 60, days.maxY, "Its photo would be under the days")
    }

    func testWhatIsInTheMenuOfACardReachesTheServerWithoutOpeningThePlace() throws {
        let lakes = try server.add("collection", ["name": name("Lakes")])
        let place = try server.add("place", ["name": name("Bled"), "latitude": 46.3636, "longitude": 14.0938])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_menu_\(place)", timeout: serverTimeout).tap()
        find("tb_card_visited").tap()
        waitForServer("the server has it as visited") {
            try self.server.row("places", id: place)?["status"] as? String == "visited"
        }

        find("tb_place_menu_\(place)").tap()
        find("tb_card_collections").tap()
        find("tb_pick_\(lakes)").tap()
        waitForServer("it is in the collection") {
            try self.server.rows("memberships").contains {
                $0["placeId"] as? String == place && $0["collectionId"] as? String == lakes
            }
        }
        app.buttons["Close"].firstMatch.tap()

        find("tb_place_menu_\(place)").tap()
        find("tb_card_map").tap()
        find("tb_map_all")
        XCTAssert(isShown(name("Bled")))
    }

    func testAStopIsSavedAsAPlaceUnlinkedAndJoinedWithTheNextOne() throws {
        let trip = try server.add("trip", ["name": name("Stops"), "startDate": "2026-07-10", "endDate": "2026-07-10"])
        // The place gets the name of its stop, and only what has the name of the tests is deleted after them.
        let ids = try [name("First"), name("Second")].enumerated().map { index, stop in
            try server.add("stop", [
                "tripId": trip, "date": "2026-07-10", "name": stop, "position": index,
                "latitude": 47.5 + Double(index), "longitude": 13.6
            ])
        }
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        find("tb_stop_menu_1").tap()
        find("tb_stop_save_as_place").tap()
        find("tb_place_save").tap()
        waitForServer("the stop is at the new place") {
            let stop = try self.server.row("stops", id: ids[0])
            guard stop?["match"] as? String == "confirmed", let place = stop?["placeId"] as? String else { return false }
            return try self.server.row("places", id: place)?["status"] as? String == "visited"
        }

        find("tb_stop_menu_1").tap()
        find("tb_stop_forget_place").tap()
        waitForServer("the server has forgotten it") { try self.server.row("stops", id: ids[0])?["match"] as? String == nil }

        find("tb_stop_menu_1").tap()
        app.buttons["Join with the next stop"].firstMatch.tap()
        waitForServer("the second one has come into it") { try self.server.row("stops", id: ids[1]) == nil }
        XCTAssertNotNil(try server.row("stops", id: ids[0]))
    }

    func testALinkOpensTheTripUntilItIsTakenAway() throws {
        let trip = try server.add("trip", ["name": name("Shared"), "startDate": "2026-07-10", "endDate": "2026-07-11"])
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        find("tb_trip_share").tap()
        find("tb_share_create", timeout: serverTimeout).tap()
        let link = find("tb_share_url", timeout: serverTimeout)
        let url = try XCTUnwrap(URL(string: (link.value as? String).flatMap { $0.isEmpty ? nil : $0 } ?? link.label))
        XCTAssertEqual(server.status(of: url), 200)
        find("tb_share_stop").tap()
        app.alerts.buttons["Stop sharing"].firstMatch.tap()
        find("tb_share_create", timeout: serverTimeout)
        XCTAssertEqual(server.status(of: url), 404)
    }

    func testAPlaceDeletedElsewhereWhileItWasChangedHereIsAsked() throws {
        let id = try server.add("place", ["name": name("Gone")])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout).tap()
        try server.delete("place", id: id)
        find("tb_star_4").tap()
        waitFor(longWait * 2)
        goBack()
        find("tb_attention", timeout: serverTimeout).tap()
        // The ones of the runs that were cut are here too.
        while app.buttons["Discard my change"].firstMatch.waitForExistence(timeout: timeout) {
            app.buttons["Discard my change"].firstMatch.tap()
            waitFor(mediumWait)
        }
        closeWhatIsLeft()
        XCTAssert(element("tb_attention").waitForNonExistence(timeout: longTimeout), "It still asks")
        XCTAssertFalse(element("tb_place_\(id)").exists)
        XCTAssertNil(try server.row("places", id: id))
    }

    /// The server works it out on its own, every few minutes.
    func testTheDriveFromHomeIsShown() throws {
        let before = try server.home()
        try server.setHome(["lat": 47.8095, "lon": 13.0550, "label": "Salzburg"])
        defer { try? server.setHome(before) }
        let id = try server.add("place", ["name": name("Drive"), "latitude": 47.5622, "longitude": 13.6493])
        let limit = Date().addingTimeInterval(8 * 60)
        while try server.rows("travel").first(where: { $0["placeId"] as? String == id })?["durationS"] as? Int == nil {
            XCTAssertLessThan(Date(), limit, "The server did not work it out")
            Thread.sleep(forTimeInterval: 10)
        }
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout).tap()
        XCTAssert(isShown("km"), "The distance is not on screen")
        keep(app.screenshot(), as: "place_drive")
    }

    func testTheHomeIsLookedForByItsAddressAndRemovingItAsks() throws {
        let before = try server.home()
        try server.setHome(nil)
        defer { try? server.setHome(before) }
        launchAppAuthenticated()
        openTripbook()
        find("tb_filters").tap()
        find("tb_show_places")
        XCTAssertFalse(app.staticTexts["Drive time from home"].exists, "There are no drive times without a home")
        app.swipeDown(velocity: .fast)
        find("tb_settings").tap()
        write("Salzburg, Austria\n", in: "tb_home_address")
        find("tb_location_0", timeout: serverTimeout).tap()
        waitForServer("it has the home that was looked for") {
            (try self.server.home()?["label"] as? String)?.contains("Salzburg") == true
        }
        find("tb_remove_home", timeout: serverTimeout)
        Thread.sleep(forTimeInterval: 3)
        keep(app.screenshot(), as: "settings_home")
        find("tb_remove_home").tap()
        app.alerts.buttons["Cancel"].firstMatch.tap()
        XCTAssertNotNil(try server.home(), "It went away without a yes")
        find("tb_remove_home").tap()
        app.alerts.buttons["Remove home"].firstMatch.tap()
        waitForServer("there is no home") { try self.server.home() == nil }
    }

    func testTheLongDescriptionOfACollectionIsReadWholeWithATap() throws {
        let text = String(repeating: "A collection of places in the north. ", count: 8) + "The end"
        let id = try server.add("collection", ["name": name("Asturias"), "description": text])
        let inside = try server.add("place", ["name": name("Inside")])
        try server.add("membership", ["placeId": inside, "collectionId": id])
        launchAppAuthenticated()
        openTripbook()
        openCollections()
        find("tb_collection_\(id)", timeout: serverTimeout).tap()
        let top = find("tb_place_\(inside)").frame.minY
        keep(app.screenshot(), as: "description_short")
        find("tb_collection_description").tap()
        Thread.sleep(forTimeInterval: 1)
        keep(app.screenshot(), as: "description_whole")
        XCTAssertGreaterThan(find("tb_place_\(inside)").frame.minY, top, "The rest is not in view")
    }

    func testATagWrittenInTwoWaysIsOneAndTheOnesLessUsedAreUnderSeeAll() throws {
        let rare = (10..<25).map { "ios qa rare \($0)" }
        let hyphen = try server.add("place", ["name": name("Hyphen"), "tags": ["ios-qa-pretty-town"] + rare])
        let space = try server.add("place", ["name": name("Space"), "tags": ["iOS QA pretty town", "ios qa rare 24"]])
        let other = try server.add("place", ["name": name("Other")])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(other)", timeout: serverTimeout)
        find("tb_filters").tap()
        find("tb_filter_tag_iosqaprettytown").tap()
        XCTAssertFalse(element("tb_filter_tag_iosqarare23").exists, "One that is hardly used is in the filters")
        keep(app.screenshot(), as: "tags_filters")
        find("tb_all_tags").tap()
        find("tb_tag_iosqaprettytown")
        keep(app.screenshot(), as: "tags_all")
        app.searchFields.firstMatch.tap()
        app.typeText("RARE-23")
        find("tb_tag_iosqarare23").tap()
        if isPad {
            app.navigationBars["Tags"].buttons["Close"].firstMatch.tap()
        } else {
            // The first one closes the search, and the second one the sheet.
            for _ in 0..<2 {
                app.navigationBars.element(boundBy: app.navigationBars.count - 1).buttons.firstMatch.tap()
                Thread.sleep(forTimeInterval: 1)
            }
        }
        keep(app.screenshot(), as: "tags_chosen")
        // Chosen, so it is at hand now.
        find("tb_filter_tag_iosqarare23").tap()
        find("tb_show_places").tap()
        find("tb_place_\(hyphen)")
        find("tb_place_\(space)")
        XCTAssertFalse(element("tb_place_\(other)").exists, "One without the tag is there")
    }

    func testAPlaceDeletedElsewhereWhileItsFormIsOpenIsTold() throws {
        let id = try server.add("place", ["name": name("Form")])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout)
        app.terminate()
        try server.delete("place", id: id)
        // With the network so slow, the app finds out when the form has been open for a while.
        app.launchArguments = ["--simulate-slow-network"] + Self.inEnglish
        app.launch()
        openTripbook()
        find("tb_place_\(id)").tap()
        find("tb_place_edit").tap()
        write("_mine", in: "tb_place_name")
        XCTAssert(isShown("This has been deleted on another device", timeout: serverTimeout), "It does not say so")
        XCTAssert((find("tb_place_name").value as? String)?.contains("_mine") == true, "What was written is lost")
        keep(app.screenshot(), as: "form_deleted")
    }

    func testTheFormsCanBeUsedWithTheLargestText() throws {
        let trip = try server.add("trip", ["name": name("Large"), "startDate": "2026-07-10", "endDate": "2026-07-10"])
        launchAppAuthenticated()
        app.terminate()
        app.launchArguments = Self.inEnglish
            + ["-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"]
        app.launch()
        openTripbook()
        keep(app.screenshot(), as: "large_places")
        startNew("place")
        write(name("Big"), in: "tb_place_name")
        for part in 1...4 {
            keep(app.screenshot(), as: "large_place_form\(part)")
            app.swipeUp()
        }
        // One that is wider than its row pushes the whole form out of the screen.
        let chip = find("tb_choose_collections")
        XCTAssert(chip.exists)
        XCTAssertLessThanOrEqual(chip.frame.width, app.frame.width - 32, "It does not fit between the margins")
        XCTAssert(find("tb_place_save").isHittable)
        find("tb_place_save").tap()
        XCTAssert(isShown(name("Big")))
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        keep(app.screenshot(), as: "large_trip")
        let add = element("tb_add_stop_1")
        for _ in 0..<6 where !(add.exists && add.isHittable) { app.swipeUp() }
        add.tap()
        keep(app.screenshot(), as: "large_stop_form")
        XCTAssert(find("tb_stop_save").isHittable)
    }

    // MARK: - Without a connection

    func testATripDeletedOfflineGoesWithItsStops() throws {
        let trip = try server.add("trip", ["name": name("Deleted"), "startDate": "2026-07-10", "endDate": "2026-07-10"])
        let stop = try server.add("stop", ["tripId": trip, "name": "First", "date": "2026-07-10"])
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout)
        relaunch(offline: true)
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)").tap()
        find("tb_trip_menu").tap()
        find("tb_trip_delete").tap()
        find("tb_trip_delete_confirm").tap()
        XCTAssert(element("tb_trip_menu").waitForNonExistence(timeout: longTimeout), "The trip is still open")
        XCTAssertFalse(element("tb_trip_\(trip)").exists)
        XCTAssertNotNil(try server.row("trips", id: trip), "It is not offline")
        relaunch(offline: false)
        waitForServer("the server deletes the trip and its stop") {
            try self.server.row("trips", id: trip) == nil && self.server.row("stops", id: stop) == nil
        }
    }

    /// The map comes from the device: the offline mode of the tests cuts it too.
    func testATripKeptOnTheDeviceHasItsMapOffline() throws {
        let trip = try server.add("trip", ["name": name("Kept"), "startDate": "2026-07-10", "endDate": "2026-07-10"])
        try server.add("stop", [
            "tripId": trip, "name": "Hallstatt", "date": "2026-07-10", "latitude": 47.5622, "longitude": 13.6493
        ])
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        find("tb_trip_menu").tap()
        find("tb_trip_download").tap()
        find("tb_download_ready", timeout: 240)
        relaunch(offline: true)
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)").tap()
        find("tb_download_ready")
        find("tb_trip_map").tap()
        waitFor(longWait * 2)
        keep(app.screenshot(), as: "trip_map_offline")
    }

    func testWhatIsMadeOfflineSurvivesClosingTheAppAndGoesUpLater() throws {
        launchAppAuthenticated()
        openTripbook()
        relaunch(offline: true)
        openTripbook()
        startNew("place")
        write(name("Offline"), in: "tb_place_name")
        find("tb_place_save").tap()
        XCTAssert(isShown(name("Offline")))

        openTrips()
        startNew("trip")
        write(name("Trip"), in: "tb_trip_name")
        find("tb_trip_save").tap()
        XCTAssert(app.buttons["Add stop"].firstMatch.waitForExistence(timeout: longTimeout), "The trip did not open")
        app.buttons["Add stop"].firstMatch.tap()
        find("tb_stop_place").tap()
        let choice = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", name("Offline"))).firstMatch
        XCTAssert(choice.waitForExistence(timeout: longTimeout), "The new place cannot be chosen")
        choice.tap()
        find("tb_stop_save").tap()
        find("tb_stop_1")
        XCTAssertNil(try server.row("trips", named: name("Trip")), "It is not offline")

        // Closed and opened again, still without a connection.
        relaunch(offline: true)
        openTripbook()
        XCTAssert(isShown(name("Offline")), "The place is lost")
        openTrips()
        XCTAssert(isShown(name("Trip")), "The trip is lost")

        // With a connection it goes up from Home, without opening Tripbook.
        relaunch(offline: false)
        waitForServer("the stop is on the server, in its trip and at its place") {
            guard let trip = try self.server.row("trips", named: self.name("Trip"))?["id"] as? String,
                  let place = try self.server.row("places", named: self.name("Offline")) else { return false }
            let stop = try self.server.rows("stops").first { $0["tripId"] as? String == trip }
            return stop?["placeId"] as? String == place["id"] as? String && place["status"] as? String == "visited"
        }
    }

    func testAChangeOfHereAndAnotherOfTheWebAreBothKept() throws {
        let id = try server.add("place", ["name": name("Both")])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout)
        relaunch(offline: true)
        openTripbook()
        find("tb_place_\(id)").tap()
        find("tb_star_4").tap()
        try server.change("place", id: id, ["link": "https://example.com/web"])
        relaunch(offline: false)
        waitForServer("the server has both") {
            let place = try self.server.row("places", id: id)
            return place?["rating"] as? Int == 4 && place?["link"] as? String == "https://example.com/web"
        }
        openTripbook()
        // Another run that was cut can have left a question, but none is about this place.
        if element("tb_attention").waitForExistence(timeout: 5) {
            element("tb_attention").tap()
            XCTAssert(app.buttons["Close"].firstMatch.waitForExistence(timeout: longTimeout))
            XCTAssertFalse(app.staticTexts[name("Both")].exists, "There is nothing to ask about")
        }
    }

    func testTheSameTextChangedOnBothSidesIsAsked() throws {
        let id = try aClash()
        app.buttons["Keep both"].firstMatch.tap()
        waitForServer("the server has both") {
            let text = try self.server.row("places", id: id)?["description"] as? String ?? ""
            return text.contains("WEB") && text.contains("HERE")
        }
    }

    func testTheTextOfTheServerIsKeptOnlyAfterConfirming() throws {
        let id = try aClash()
        app.buttons["Keep server"].firstMatch.tap()
        let confirm = app.buttons["Delete mine"].firstMatch
        XCTAssert(confirm.waitForExistence(timeout: longTimeout), "It deletes what was written here without asking")
        confirm.tap()
        let question = app.buttons["Keep server"].firstMatch
        XCTAssert(question.waitForNonExistence(timeout: longTimeout), "The question is still there")
        closeWhatIsLeft()
        find("tb_place_\(id)").tap()
        XCTAssert(isShown("WEB"))
        XCTAssertFalse(isShown("HERE", timeout: 2))
        XCTAssertEqual(try server.row("places", id: id)?["description"] as? String, "WEB")
    }

    /// The notes of a place written here without a connection and on the web, with the question open.
    private func aClash() throws -> String {
        let id = try server.add("place", ["name": name("Clash"), "description": "before"])
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(id)", timeout: serverTimeout)
        relaunch(offline: true)
        openTripbook()
        find("tb_place_\(id)").tap()
        app.swipeUp()
        find("tb_edit_notes").tap()
        let editor = app.textViews.firstMatch
        XCTAssert(editor.waitForExistence(timeout: longTimeout))
        editor.tap()
        editor.typeText("HERE")
        app.buttons["Save"].firstMatch.tap()
        try server.change("place", id: id, ["description": "WEB"])
        relaunch(offline: false)
        openTripbook()
        find("tb_attention", timeout: serverTimeout)
        let onServer = try server.row("places", id: id)?["description"] as? String
        XCTAssertEqual(onServer, "WEB", "Nothing is decided for the user")
        element("tb_attention").tap()
        XCTAssert(isShown("WEB"))
        XCTAssert(isShown("HERE"))
        return id
    }

    /// The large one has never been downloaded. The one of the list has, and it is better than nothing.
    func testAPhotoSeenInTheListOpensOffline() throws {
        let place = try server.add("place", ["name": name("Photos")])
        try server.addPhoto(place: place, position: 0)
        try server.addPhoto(place: place, position: 1)
        launchAppAuthenticated()
        openTripbook()
        find("tb_place_\(place)", timeout: serverTimeout)
        waitFor(longWait * 2)
        relaunch(offline: true)
        openTripbook()
        find("tb_place_\(place)").tap()
        app.buttons["Photo of \(name("Photos"))"].firstMatch.tap()
        find("tb_photo_menu")
        let photo = app.images["Photo of \(name("Photos"))"].firstMatch
        XCTAssert(photo.waitForExistence(timeout: longTimeout), "The photo of the list is not seen")
        // Nobody has seen the second one yet: it says so. It is ready before it is on screen.
        let missing = app.staticTexts["This photo cannot be loaded now."].firstMatch
        XCTAssertFalse(missing.isHittable)
        app.swipeLeft()
        XCTAssert(missing.waitForExistence(timeout: longTimeout))
        waitFor(mediumWait)
        XCTAssert(missing.isHittable)
    }

    func testATripThatWasSeenOpensOffline() throws {
        let trip = try server.add("trip", ["name": name("Seen"), "startDate": "2026-07-10", "endDate": "2026-07-11"])
        try server.add("stop", [
            "tripId": trip, "name": "Salzburg", "date": "2026-07-10", "latitude": 47.7981, "longitude": 13.0465
        ])
        try server.add("stop", [
            "tripId": trip, "name": "Hallstatt", "date": "2026-07-11", "latitude": 47.5622, "longitude": 13.6493
        ])
        launchAppAuthenticated()
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)", timeout: serverTimeout).tap()
        XCTAssert(isShown("by road", timeout: serverTimeout), "The server did not work out the way")
        relaunch(offline: true)
        openTripbook()
        openTrips()
        find("tb_trip_\(trip)").tap()
        XCTAssert(isShown("by road"), "The way by road is not kept")
        XCTAssert(isShown("Salzburg"))
        XCTAssertFalse(element("tb_gone").exists)
    }
}

/// The server, asked by the test and not through the app. It only touches what starts with `prefix`.
private struct TripbookServer {

    /// Not the one of the Android tests, which delete all of theirs.
    static let prefix = "IOS_QA_"

    struct Refused: LocalizedError {
        let what: String
        var errorDescription: String? { what }
    }

    /// Another device each time, or the server would take these changes for others it has already seen.
    private func push(_ mutations: [[String: Any]]) throws {
        guard !mutations.isEmpty else { return }
        let answer = try call("POST", "/sync/push", body: ["clientId": Self.newId(), "mutations": mutations])
        let results = answer["results"] as? [[String: Any]] ?? []
        let refused = results.filter { $0["status"] as? String != "applied" }
        if !refused.isEmpty { throw Refused(what: "\(refused)") }
    }

    @discardableResult
    func add(_ type: String, _ fields: [String: Any]) throws -> String {
        let id = Self.newId()
        try push([["mutationId": 1, "type": type, "id": id, "op": "upsert", "baseVersion": NSNull(), "fields": fields]])
        return id
    }

    /// The row and its image.
    func addPhoto(place: String, position: Int) throws {
        let id = try add("photo", ["placeId": place, "position": position])
        let area = CGRect(x: 0, y: 0, width: 800, height: 600)
        let image = UIGraphicsImageRenderer(bounds: area).jpegData(withCompressionQuality: 0.8) {
            // The first one is white: what is written on a photo has to be read on any.
            (position == 0 ? UIColor.white : UIColor.systemOrange).setFill()
            $0.fill(area)
        }
        _ = try call("PUT", "/photos/\(id)/content", content: image, kind: "image/jpeg")
    }

    func change(_ type: String, id: String, _ fields: [String: Any]) throws {
        let version = try row("\(type)s", id: id)?["version"] ?? NSNull()
        try push([["mutationId": 1, "type": type, "id": id, "op": "upsert", "baseVersion": version, "fields": fields]])
    }

    func delete(_ type: String, id: String) throws {
        let version = try row("\(type)s", id: id)?["version"] ?? NSNull()
        try push([[
            "mutationId": 1, "type": type, "id": id, "op": "delete", "baseVersion": version, "fields": [String: Any]()
        ]])
    }

    /// As somebody without an account.
    func status(of url: URL) -> Int {
        var status = 0
        let done = DispatchSemaphore(value: 0)
        URLSession(configuration: .ephemeral).dataTask(with: url) { _, response, _ in
            status = (response as? HTTPURLResponse)?.statusCode ?? 0
            done.signal()
        }.resume()
        done.wait()
        return status
    }

    /// What the server has said so far. Asking for everything each time goes past the requests that it takes in a minute.
    private final class Known {
        var cursor = 0
        var rows: [String: [String: [String: Any]]] = [:]
    }

    private static let known = Known()

    func rows(_ type: String) throws -> [[String: Any]] {
        let known = Self.known
        while true {
            let page = try call("GET", "/sync/pull?cursor=\(known.cursor)&limit=500")
            if page["reset"] as? Bool == true { known.rows = [:] }
            for (type, rows) in page["changes"] as? [String: Any] ?? [:] {
                for row in rows as? [[String: Any]] ?? [] {
                    // A drive time has the id of its place.
                    if let id = (row["id"] ?? row["placeId"]) as? String { known.rows[type, default: [:]][id] = row }
                }
            }
            for (type, ids) in page["deleted"] as? [String: Any] ?? [:] {
                for id in ids as? [String] ?? [] { known.rows[type]?[id] = nil }
            }
            guard let next = page["cursor"] as? Int, next != known.cursor else { break }
            known.cursor = next
            guard page["hasMore"] as? Bool == true else { break }
        }
        return Array(known.rows[type, default: [:]].values)
    }

    func row(_ type: String, named name: String) throws -> [String: Any]? {
        try rows(type).first { $0["name"] as? String == name }
    }

    func row(_ type: String, id: String) throws -> [String: Any]? {
        try rows(type).first { $0["id"] as? String == id }
    }

    func clean() throws {
        var mutations: [[String: Any]] = []
        for type in ["trip", "place", "collection"] {
            for row in try rows("\(type)s") where (row["name"] as? String)?.hasPrefix(Self.prefix) == true {
                mutations.append([
                    "mutationId": mutations.count + 1, "type": type, "id": row["id"] ?? "", "op": "delete",
                    "baseVersion": row["version"] ?? NSNull(), "fields": [String: Any]()
                ])
            }
        }
        try push(mutations)
    }

    func home() throws -> [String: Any]? {
        try call("GET", "/settings")["home"] as? [String: Any]
    }

    func settings() throws -> [String: Any] { try call("GET", "/settings") }

    func setSettings(_ settings: [String: Any]) throws { _ = try call("PUT", "/settings", body: settings) }

    func setHome(_ home: [String: Any]?) throws {
        _ = try call("PUT", "/settings", body: ["home": home ?? NSNull()])
    }

    private func call(_ method: String, _ path: String, body: [String: Any]? = nil) throws -> [String: Any] {
        let json = try body.map { try JSONSerialization.data(withJSONObject: $0) }
        return try call(method, path, content: json, kind: "application/json")
    }

    private func call(_ method: String, _ path: String, content: Data?, kind: String) throws -> [String: Any] {
        var base = E2ETestConfig.serverUrl
        if base.hasSuffix("/") { base.removeLast() }
        let url = try XCTUnwrap(URL(string: "\(base)/ocs/v2.php/apps/tripbook/api/v1\(path)"))
        var request = URLRequest(url: url, timeoutInterval: 30)
        request.httpMethod = method
        let login = Data("\(E2ETestConfig.username):\(E2ETestConfig.appPassword)".utf8).base64EncodedString()
        request.setValue("Basic \(login)", forHTTPHeaderField: "Authorization")
        request.setValue("true", forHTTPHeaderField: "OCS-APIRequest")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let content {
            request.httpBody = content
            request.setValue(kind, forHTTPHeaderField: "Content-Type")
        }
        var result: Result<Data, Error> = .failure(Refused(what: "no answer"))
        let done = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: request) { data, response, error in
            let status = (response as? HTTPURLResponse)?.statusCode ?? 0
            if let data, 200..<300 ~= status { result = .success(data) }
            else { result = .failure(error ?? Refused(what: "\(method) \(path): \(status)")) }
            done.signal()
        }.resume()
        done.wait()
        let json = try JSONSerialization.jsonObject(with: result.get()) as? [String: Any]
        guard let data = (json?["ocs"] as? [String: Any])?["data"] as? [String: Any] else { throw Refused(what: path) }
        return data
    }

    /// A UUID v7, which is what the server takes.
    private static func newId() -> String {
        let time = String(format: "%012llx", UInt64(Date().timeIntervalSince1970 * 1000))
        let rest = UUID().uuidString.lowercased()
        return "\(time.prefix(8))-\(time.suffix(4))-7\(rest.dropFirst(15))"
    }
}
