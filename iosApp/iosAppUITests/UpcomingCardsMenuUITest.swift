import XCTest

/// Upcoming cards on iOS: twin of `UpcomingCardsMenuE2ETest` (Android).
///
/// It covers the two halves of the same screen:
///
/// 1. **The list brings in cards.** The screen only observed Room and cards only entered when
///    each board was opened, so on a fresh install it said "you have nothing" with three overdue.
///    The fix is in the **shared** ViewModel, so iOS inherits it, and this test proves it
///    instead of assuming it.
/// 2. **The ⋯ opens a menu.** iOS had none; Android drew a dead one.
///
/// *Move/copy card* is not required: it is not on iOS yet (it needs a board and stack picker) and it
/// was preferred not to offer it rather than offer it dead. It stays as a parity gap.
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

    func testUpcoming_traeTarjetasYSuMenuTieneLasAccionesDeLaWeb() {
        launchAppAuthenticated()
        openUpcoming()

        // 1) The test account has cards with a due date (seen on the web).
        let menuButton = app.buttons["deck_card_menu"].firstMatch
        XCTAssertTrue(
            menuButton.waitForExistence(timeout: 30),
            "Upcoming cards did not draw any card. If the empty state shows, the screen " +
            "is only showing what was already in Room."
        )

        // 2) The menu opens and has what the web has.
        menuButton.tap()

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
