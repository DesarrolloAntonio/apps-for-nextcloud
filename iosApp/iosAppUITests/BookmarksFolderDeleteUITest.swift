import XCTest

/// Deleting a **subfolder** from the Bookmarks sidebar (iOS side).
///
/// ## Why it exists
///
/// A user reported that deleting a folder that is **inside another one** "doesn't work". On Android the same
/// operation works end to end: `DELETE /folder/{id}` is sent and the folder disappears from the server. So if
/// there is a bug, it is on iOS.
///
/// No test covered this.
///
/// ## What it checks, and why
///
/// The concrete suspect is the ⋮ menu: on iOS the whole row is a `Button` and the menu is a `Menu` **inside its
/// label** (`BookmarksSidebarRows.swift`). That nesting is the classic case where the outer button swallows the
/// tap. It is mitigated with `.buttonStyle(.borderless)`, which usually is enough, but it is the first thing to
/// rule out. That is why the test does **not** use a long press: it uses the visible ⋮, like a person would.
///
/// The oracle is double on purpose: the row must disappear from the screen **and** the server must no longer
/// return it. The first alone would pass if the UI hid the row without deleting anything; the second alone
/// cannot tell "the app deleted it" from "`tearDown` deleted it".
///
/// The folder is created through the API on every run (`QA_SUB_DEL_<n>`), so the test can be repeated and does
/// not depend on anyone leaving data prepared in the account.
final class BookmarksFolderDeleteUITest: BaseUITest {

    /// Parent folder of the test account.
    private let parentFolderId = 6
    private var childFolderId: Int?
    private var childTitle = ""

    private var apiBase: String {
        var base = E2ETestConfig.serverUrl
        if base.hasSuffix("/") { base = String(base.dropLast()) }
        return "\(base)/index.php/apps/bookmarks/public/rest/v2"
    }

    private var authHeader: String {
        let raw = "\(E2ETestConfig.username):\(E2ETestConfig.appPassword)"
        return "Basic \(Data(raw.utf8).base64EncodedString())"
    }

    private func request(_ method: String, _ path: String, body: String? = nil) -> [String: Any]? {
        guard let url = URL(string: "\(apiBase)\(path)") else { return nil }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue(authHeader, forHTTPHeaderField: "Authorization")
        req.setValue("true", forHTTPHeaderField: "OCS-APIRequest")
        if let body {
            req.setValue("application/x-www-form-urlencoded", forHTTPHeaderField: "Content-Type")
            req.httpBody = body.data(using: .utf8)
        }
        var result: [String: Any]?
        let done = DispatchSemaphore(value: 0)
        URLSession.shared.dataTask(with: req) { data, _, _ in
            if let data { result = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] }
            done.signal()
        }.resume()
        _ = done.wait(timeout: .now() + 30)
        return result
    }

    override func setUpWithError() throws {
        try super.setUpWithError()
        XCTAssertTrue(E2ETestConfig.isConfigured, "E2E credentials not configured")
        childTitle = "QA_SUB_DEL_\(Int(Date().timeIntervalSince1970) % 100000)"
        let created = request("POST", "/folder", body: "title=\(childTitle)&parent_folder=\(parentFolderId)")
        let item = created?["item"] as? [String: Any]
        childFolderId = item?["id"] as? Int
        XCTAssertNotNil(childFolderId, "Could not create the test subfolder through the API")
    }

    override func tearDownWithError() throws {
        // If the test failed the folder is still there: clean it up so no junk is left in the account.
        if let id = childFolderId { _ = request("DELETE", "/folder/\(id)") }
        try super.tearDownWithError()
    }

    /// Does the server still return the subfolder?
    private func existsOnServer(_ id: Int) -> Bool {
        guard let root = request("GET", "/folder"), let data = root["data"] as? [[String: Any]] else {
            return false
        }
        func walk(_ items: [[String: Any]]) -> Bool {
            for f in items {
                if (f["id"] as? Int) == id { return true }
                if let kids = f["children"] as? [[String: Any]], walk(kids) { return true }
            }
            return false
        }
        return walk(data)
    }

    /// Which folder rows XCUITest sees right now. It goes in the failure message: a bare "not found"
    /// without saying what IS there forces another full run to find out.
    /// How many folder rows there are right now. Tells whether a parent is expanded.
    private func folderRowCount() -> Int {
        app.descendants(matching: .any)
            .matching(NSPredicate(format: "identifier BEGINSWITH 'bm_folder_row_'"))
            .count
    }

    private func visibleFolderRows() -> String {
        let all = app.descendants(matching: .any)
            .matching(NSPredicate(format: "identifier BEGINSWITH 'bm_folder_row_'"))
        return (0..<min(all.count, 20))
            .map { all.element(boundBy: $0).identifier }
            .joined(separator: ", ")
    }

    func testBookmarks_borrarUnaSubcarpetaDesdeLaBarraLateral() throws {
        let childId = try XCTUnwrap(childFolderId)

        launchAppAuthenticated()

        // The tile is a Button in SwiftUI, but it is looked up with any type: the
        // identifier is on the container and XCUITest exposes it depending on the button style.
        let bookmarks = app.descendants(matching: .any)["home_tile_bookmarks"].firstMatch
        XCTAssertTrue(bookmarks.waitForExistence(timeout: timeout), "The Bookmarks tile is not visible")
        // Existing is not enough: on the iPhone the grid is still being laid out and the first `tap()`
        // gets lost ("Failed to not hittable"). Wait until it is really tappable.
        let hittable = NSPredicate(format: "isHittable == true")
        expectation(for: hittable, evaluatedWith: bookmarks)
        waitForExpectations(timeout: timeout)
        bookmarks.tap()

        // Expand the parent folder so the child appears.
        let chevron = app.buttons["bm_folder_chevron_\(parentFolderId)"]
        XCTAssertTrue(
            chevron.waitForExistence(timeout: longTimeout),
            "The parent folder's expand control is not visible (bm_folder_chevron_\(parentFolderId))"
        )
        // How many root folders there are before expanding: the reference to know whether it expanded.
        let raices = folderRowCount()

        // The child is rendered right under the parent, which is on screen: there is no need to scroll to find
        // it. What is needed is to **wait**, because the folder is created through the API milliseconds before
        // launch and the app first draws its local copy of the tree. Expanding is retried in case a refresh
        // collapses the parent again.
        //
        // Checked by hand in the iPhone simulator: creating a folder on the server and relaunching the app shows
        // it, so this is a wait and not an app bug.
        let row = app.buttons["bm_folder_row_\(childId)"]

        // First: make sure the parent ends up EXPANDED. The earlier attempt retried "if the child is missing,
        // tap the chevron", and since the child was never there it **toggled** expand/collapse every five
        // seconds, so it was closed half of the time. It is checked by the number of folder rows: with only the
        // roots, it is collapsed.
        var attempts = 0
        while folderRowCount() <= raices && attempts < 4 {
            // Tap by COORDINATE, not with a plain `tap()`. On the iPhone the chevron is a button inside the row's
            // `Button` and XCUITest did not manage to activate it: the test spent minutes "expanding" without the
            // parent ever opening, while the same tap by pixels (idb) does open it. On the iPad `tap()` was enough.
            if chevron.exists {
                chevron.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
            }
            _ = app.buttons["bm_folder_row_\(childId)"].waitForExistence(timeout: 4)
            attempts += 1
        }

        // Now just wait, without touching the chevron again: the folder is created through the API
        // milliseconds before launch and the app first draws its local copy of the tree.
        // Checked by hand in the simulator: creating a folder on the server and relaunching the app shows it,
        // so this is a wait and not an app bug.
        if !row.waitForExistence(timeout: 30) {
            // Relaunch the app. Checked by hand in the simulator: creating a folder on the server and **reopening**
            // the app shows it. On launch the app first draws its local copy of the tree and refreshes afterwards,
            // and the folder is created seconds before the first launch, so sometimes it misses that first refresh.
            app.terminate()
            app.launch()
            let bookmarks2 = app.descendants(matching: .any)["home_tile_bookmarks"].firstMatch
            _ = bookmarks2.waitForExistence(timeout: timeout)
            expectation(for: NSPredicate(format: "isHittable == true"), evaluatedWith: bookmarks2)
            waitForExpectations(timeout: timeout)
            bookmarks2.tap()
            _ = chevron.waitForExistence(timeout: longTimeout)
            var reintentos = 0
            let base = folderRowCount()
            while folderRowCount() <= base && reintentos < 4 {
                if chevron.exists {
                    chevron.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
                }
                _ = row.waitForExistence(timeout: 4)
                reintentos += 1
            }
            _ = row.waitForExistence(timeout: 60)
        }

        XCTAssertTrue(
            row.waitForExistence(timeout: timeout),
            "Subfolder '\(childTitle)' does not appear under its parent or when scrolling the list. " +
                "Visible folder rows: \(visibleFolderRows())\n" +
                "Tree:\n\(String(app.debugDescription.prefix(3000)))"
        )

        // The visible ⋮, not the long press: it is what a person uses, and it is exactly the control under
        // suspicion.
        let menu = app.buttons["bm_folder_menu_\(childId)"]
        XCTAssertTrue(menu.waitForExistence(timeout: timeout), "The subfolder has no ⋮ menu")
        menu.tap()

        let delete = app.buttons["Delete"]
        XCTAssertTrue(
            delete.waitForExistence(timeout: timeout),
            "The ⋮ menu of a subfolder does not offer «Delete». If the folder were not yours this is " +
                "expected (only «Details»), but this one was just created by the test itself."
        )
        delete.tap()

        // The confirm button says what really happens: the folder goes to the trash.
        let confirm = app.alerts.buttons["Move to trash"]
        XCTAssertTrue(confirm.waitForExistence(timeout: timeout), "The confirmation dialog does not show")
        confirm.tap()

        XCTAssertTrue(
            row.waitForNonExistence(timeout: longTimeout),
            "The subfolder row is still in the sidebar after confirming the deletion"
        )
        XCTAssertFalse(
            existsOnServer(childId),
            "The app removed the folder from the screen but the server still returns it"
        )
        childFolderId = nil // already deleted: keep tearDown from deleting it again
    }
}
