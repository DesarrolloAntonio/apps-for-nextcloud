import XCTest

/// Upcoming cards on iOS: twin of `UpcomingCardsMenuE2ETest` (Android).
///
/// 1. The list brings in cards. Without a fetch of its own, the screen would only show what is already in
///    Room, which on a fresh install is nothing.
/// 2. The ⋯ opens a menu with the actions the web offers, except *Move/copy card*, which iOS does not have
///    (it needs a board and stack picker).
final class UpcomingCardsMenuUITest: BaseUITest {

    private func openUpcoming() {
        let deck = app.buttons["home_tile_deck"]
        XCTAssertTrue(deck.waitForExistence(timeout: timeout), "The Deck tile is not visible on Home")
        deck.tap()

        let upcoming = app.buttons["deck_upcoming_entry"]
        XCTAssertTrue(
            upcoming.waitForExistence(timeout: timeout),
            "The 'Upcoming cards' entry is not visible in the board list"
        )
        upcoming.tap()
    }

    func testUpcoming_bringsCardsAndTheirMenuHasTheWebActions() {
        launchAppAuthenticated()
        openUpcoming()

        // 1) The test account has cards with a due date.
        let menuButton = app.buttons["deck_card_menu"].firstMatch
        XCTAssertTrue(
            menuButton.waitForExistence(timeout: 30),
            "Upcoming cards did not draw any card. If the empty state shows, the screen " +
            "is only showing what was already in Room."
        )

        // 2) The menu opens and has what the web has. The element is the whole row, whose center opens the card: the
        // three dots are at its end.
        menuButton.coordinate(withNormalizedOffset: CGVector(dx: 0.95, dy: 0.5)).tap()

        for label in ["Card details", "Edit title", "Mark as done", "Archive card", "Delete card"] {
            XCTAssertTrue(
                app.buttons[label].waitForExistence(timeout: 3),
                "The card menu does not have \"\(label)\", which the web does"
            )
        }
        // "Assign to me" or "Unassign myself", depending on whether it is assigned.
        XCTAssertTrue(
            app.buttons["Assign to me"].exists || app.buttons["Unassign myself"].exists,
            "The menu has neither \"Assign to me\" nor \"Unassign myself\""
        )
    }
}
