import XCTest

/// `DECK-UPCOMING-01` y `ABS-05c` en iOS — gemelo de `UpcomingCardsMenuE2ETest` (Android).
///
/// Cubre las dos mitades de la misma pantalla:
///
/// 1. **Que la lista traiga tarjetas.** `DECK-UPCOMING-01`: la pantalla sólo observaba Room y las
///    tarjetas sólo entraban al abrir cada tablero, así que en instalación nueva decía «no tienes
///    nada» teniendo tres vencidas. El arreglo está en el ViewModel **compartido**, o sea que iOS
///    lo hereda — y este test es lo que lo demuestra en vez de suponerlo.
/// 2. **Que el ⋯ abra menú.** iOS no tenía ninguno; Android pintaba uno muerto.
///
/// *Move/copy card* no se exige: en iOS todavía no está (necesita selector de tablero y pila) y se
/// ha preferido no ofrecerla a ofrecerla muerta. Hueco anotado en `docs/testplans/DECK.md`.
final class UpcomingCardsMenuUITest: BaseUITest {

    private func openUpcoming() {
        let deck = app.buttons["home_tile_deck"]
        XCTAssertTrue(deck.waitForExistence(timeout: timeout), "No se ve la baldosa de Deck en Home")
        deck.tap()

        let upcoming = app.buttons["deck_upcoming_entry"]
        XCTAssertTrue(
            upcoming.waitForExistence(timeout: timeout),
            "No se ve la entrada de 'Upcoming cards' en la lista de tableros"
        )
        upcoming.tap()
    }

    func testUpcoming_traeTarjetasYSuMenuTieneLasAccionesDeLaWeb() {
        launchAppAuthenticated()
        openUpcoming()

        // 1) DECK-UPCOMING-01 — la cuenta de pruebas tiene tarjetas con fecha (vistas en la web).
        let menuButton = app.buttons["deck_card_menu"].firstMatch
        XCTAssertTrue(
            menuButton.waitForExistence(timeout: 30),
            "Upcoming cards no pintó ninguna tarjeta. Si sale el estado vacío, es DECK-UPCOMING-01: " +
            "la pantalla está enseñando sólo lo que ya había en Room."
        )

        // 2) ABS-05c — el menú abre y trae lo que trae la web.
        menuButton.tap()

        for label in ["Card details", "Edit title", "Mark as done", "Archive card", "Delete card"] {
            XCTAssertTrue(
                app.buttons[label].waitForExistence(timeout: 3),
                "El menú de la tarjeta no trae «\(label)», que la web sí tiene"
            )
        }
        // «Assign to me» o «Unassign myself», según esté asignada o no.
        XCTAssertTrue(
            app.buttons["Assign to me"].exists || app.buttons["Unassign myself"].exists,
            "El menú no trae ni «Assign to me» ni «Unassign myself»"
        )
    }
}
