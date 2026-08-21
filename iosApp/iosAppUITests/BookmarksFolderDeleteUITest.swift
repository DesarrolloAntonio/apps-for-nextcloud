import XCTest

/// `FLD-05` (lado iOS) — borrar una **subcarpeta** desde la barra lateral de Bookmarks.
///
/// ## Por qué existe
///
/// Lo reportó el usuario el 2026-08-20: fue a borrar una carpeta que está **dentro de otra** y «no
/// hay manera». En Android la misma operación funciona de punta a punta —comprobado en el emulador
/// el mismo día: `DELETE /folder/{id}` sale y la carpeta desaparece del servidor—, así que el fallo,
/// si lo hay, es de iOS.
///
/// Ningún test cubría esto. `FLD-05` estaba en `docs/testplans/BOOKMARKS.md` marcado ⬜, como otros
/// 347 escenarios de los cinco planes.
///
/// ## Qué mira, y por qué así
///
/// La sospecha concreta es el ⋮: en iOS la fila entera es un `Button` y el menú es un `Menu`
/// **dentro de su label** (`BookmarksSidebarRows.swift`). Ese anidamiento es el caso clásico en el
/// que el botón de fuera se traga el toque; está mitigado con `.buttonStyle(.borderless)`, que
/// suele bastar, pero es lo primero que hay que descartar. Por eso el test **no** usa la pulsación
/// larga: usa el ⋮ visible, que es lo que usa una persona.
///
/// El oráculo es doble a propósito: que la fila desaparezca de la pantalla **y** que el servidor ya
/// no la devuelva. Sólo lo primero pasaría igual si la UI la ocultara sin borrar nada; sólo lo
/// segundo no distingue «lo borró la app» de «lo borró el `tearDown`».
///
/// La carpeta se crea por API en cada ejecución (`QA_SUB_DEL_<n>`), así que el test se puede
/// repetir y no depende de que nadie deje datos preparados en la cuenta.
final class BookmarksFolderDeleteUITest: BaseUITest {

    /// Carpeta padre de la cuenta de pruebas. Ver `docs/testplans/BOOKMARKS.md` §fixture.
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
        XCTAssertTrue(E2ETestConfig.isConfigured, "Credenciales E2E sin configurar")
        childTitle = "QA_SUB_DEL_\(Int(Date().timeIntervalSince1970) % 100000)"
        let created = request("POST", "/folder", body: "title=\(childTitle)&parent_folder=\(parentFolderId)")
        let item = created?["item"] as? [String: Any]
        childFolderId = item?["id"] as? Int
        XCTAssertNotNil(childFolderId, "No se pudo crear la subcarpeta de prueba por API")
    }

    override func tearDownWithError() throws {
        // Si el test falló, la carpeta sigue ahí: se limpia para no dejar basura en la cuenta.
        if let id = childFolderId { _ = request("DELETE", "/folder/\(id)") }
        try super.tearDownWithError()
    }

    /// ¿Sigue el servidor devolviendo la subcarpeta?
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

    /// Qué filas de carpeta ve XCUITest ahora mismo. Va en el mensaje de fallo: un «no aparece»
    /// sin decir qué SÍ aparece obliga a otra ejecución entera para averiguarlo.
    /// Cuántas filas de carpeta hay ahora mismo. Sirve para saber si un padre está desplegado.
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

        // La baldosa es un Button en SwiftUI, pero se busca por cualquier tipo: el
        // identificador va en el contenedor y XCUITest lo expone según el estilo del botón.
        let bookmarks = app.descendants(matching: .any)["home_tile_bookmarks"].firstMatch
        XCTAssertTrue(bookmarks.waitForExistence(timeout: timeout), "No se ve la baldosa de Bookmarks")
        // Existir no basta: en el iPhone la rejilla todavía se está colocando y el primer `tap()`
        // se pierde («Failed to not hittable»). Se espera a que sea pulsable de verdad.
        let hittable = NSPredicate(format: "isHittable == true")
        expectation(for: hittable, evaluatedWith: bookmarks)
        waitForExpectations(timeout: timeout)
        bookmarks.tap()

        // Desplegar la carpeta padre para que aparezca la hija.
        let chevron = app.buttons["bm_folder_chevron_\(parentFolderId)"]
        XCTAssertTrue(
            chevron.waitForExistence(timeout: longTimeout),
            "No se ve el desplegable de la carpeta padre (bm_folder_chevron_\(parentFolderId))"
        )
        // Cuántas carpetas raíz hay antes de desplegar: la referencia para saber si se desplegó.
        let raices = folderRowCount()

        // La hija se renderiza justo debajo del padre, que está a la vista: no hay que buscarla
        // desplazándose. Lo que sí hay que hacer es **esperar**, porque la carpeta se crea por API
        // milisegundos antes de arrancar y la app pinta primero su copia local del árbol. Se
        // reintenta desplegando, por si un refresco vuelve a plegar el padre.
        //
        // Comprobado a mano en el simulador de iPhone (2026-08-20): crear una carpeta en el
        // servidor y relanzar la app la enseña — o sea que esto es espera, no un fallo de la app.
        let row = app.buttons["bm_folder_row_\(childId)"]

        // Primero: asegurarse de que el padre queda DESPLEGADO. El intento anterior reintentaba
        // «si no está la hija, pulsa el chevron», y como la hija nunca estaba, lo que hacía era
        // **alternar** desplegar/plegar cada cinco segundos: la mitad del tiempo estaba cerrado.
        // Se comprueba por el número de filas de carpeta: con sólo las raíces, está plegado.
        var intentos = 0
        while folderRowCount() <= raices && intentos < 4 {
            // Se pulsa por COORDENADA, no con `tap()` a secas. En el iPhone el chevron es un
            // botón dentro del `Button` de la fila y XCUITest no llegaba a activarlo: el test se
            // pasó minutos «desplegando» sin que el padre se abriera nunca, mientras que el mismo
            // toque por píxeles (idb) sí lo abre. En el iPad `tap()` bastaba.
            if chevron.exists {
                chevron.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
            }
            _ = app.buttons["bm_folder_row_\(childId)"].waitForExistence(timeout: 4)
            intentos += 1
        }

        // Y ahora sólo esperar, sin volver a tocar el chevron: la carpeta se crea por API
        // milisegundos antes de arrancar y la app pinta primero su copia local del árbol.
        // Comprobado a mano en el simulador (2026-08-20): crear una carpeta en el servidor y
        // relanzar la app la enseña, así que esto es espera y no un fallo de la app.
        if !row.waitForExistence(timeout: 30) {
            // Relanzar la app. Comprobado a mano en el simulador: crear una carpeta en el servidor
            // y **volver a abrir** la app la enseña. Al arrancar, la app pinta primero su copia
            // local del árbol y refresca después, y la carpeta se crea segundos antes del primer
            // arranque, así que a veces no llega a ese primer refresco.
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
            "La subcarpeta '\(childTitle)' no aparece bajo su padre ni bajando la lista. " +
                "Filas de carpeta visibles: \(visibleFolderRows())\n" +
                "Árbol:\n\(String(app.debugDescription.prefix(3000)))"
        )

        // El ⋮ visible, no la pulsación larga: es lo que usa una persona, y es justo el control
        // del que se sospecha.
        let menu = app.buttons["bm_folder_menu_\(childId)"]
        XCTAssertTrue(menu.waitForExistence(timeout: timeout), "La subcarpeta no tiene menú ⋮")
        menu.tap()

        let delete = app.buttons["Delete"]
        XCTAssertTrue(
            delete.waitForExistence(timeout: timeout),
            "El menú ⋮ de una subcarpeta no ofrece «Delete». Si la carpeta no fuera tuya esto es " +
                "lo esperado (sólo «Details»), pero esta la acaba de crear el propio test."
        )
        delete.tap()

        // El botón de confirmar dice lo que de verdad pasa: la carpeta va a la papelera.
        let confirm = app.alerts.buttons["Move to trash"]
        XCTAssertTrue(confirm.waitForExistence(timeout: timeout), "No sale el diálogo de confirmación")
        confirm.tap()

        XCTAssertTrue(
            row.waitForNonExistence(timeout: longTimeout),
            "La fila de la subcarpeta sigue en la barra lateral después de confirmar el borrado"
        )
        XCTAssertFalse(
            existsOnServer(childId),
            "La app quitó la carpeta de la pantalla pero el servidor sigue devolviéndola"
        )
        childFolderId = nil // ya borrada: que el tearDown no intente borrarla otra vez
    }
}
