import XCTest

/// `ABS-01` (lado iOS) — Settings dice a qué **servidor** y con qué **usuario** estás conectado.
///
/// ## Por qué existe si iOS ya lo enseñaba
///
/// Porque nadie lo estaba comprobando. El hallazgo original fue de Android —ahí la sección
/// *Account* era sólo el botón de cerrar sesión—, y al catalogarlo di por hecho que iOS fallaba
/// igual. **No era cierto:** `SettingsFullView.swift` ya lo pintaba con
/// `koinHelper.getSessionInfo()`. Lo comprobé buscando `Text("…")` con literales y esa pantalla usa
/// variables, así que el barrido me dio un falso positivo.
///
/// La conclusión útil no fue «iOS también falla» sino: **la paridad Android↔iOS sólo sirve si
/// alguien la mira**, y Settings no tenía plan ni tests en ninguna de las dos plataformas. Este
/// test es la mitad que faltaba, para que la próxima vez lo diga el arnés y no una captura.
///
/// Gemelo de `SettingsAccountE2ETest` (Android), mismos identificadores.
final class SettingsAccountUITest: BaseUITest {

    /// El servidor se pinta **sin el esquema**, igual que en Android.
    ///
    /// Antes se enseñaba la URL entera con `.truncationMode(.middle)` y en un iPhone salía
    /// `https://nube....ple.ts.net:8086`: se comía el host —lo único que identifica el servidor—
    /// para dejar sitio a un `https://` que no dice nada. Por eso aquí se compara contra el host
    /// pelado y no contra `E2E_SERVER_URL` tal cual.
    private var expectedHost: String {
        var host = E2ETestConfig.serverUrl
        if host.hasPrefix("https://") { host = String(host.dropFirst("https://".count)) }
        if host.hasPrefix("http://") { host = String(host.dropFirst("http://".count)) }
        return host
    }

    private func openSettings() {
        let gear = app.buttons["home_settings"]
        XCTAssertTrue(
            gear.waitForExistence(timeout: timeout),
            "No se ve el botón de ajustes en Home (home_settings)"
        )
        gear.tap()
    }

    func testSettings_muestraElUsuarioConectado() {
        launchAppAuthenticated()
        openSettings()

        let user = app.staticTexts["set_account_user"]
        XCTAssertTrue(
            user.waitForExistence(timeout: timeout),
            "Settings no enseña ningún usuario (ABS-01)"
        )
        XCTAssertEqual(
            user.label, E2ETestConfig.username,
            "Settings enseña '\(user.label)' y la sesión es de '\(E2ETestConfig.username)'"
        )
    }

    func testSettings_muestraElServidorSinEsquemaYSinTruncar() {
        launchAppAuthenticated()
        openSettings()

        let server = app.staticTexts["set_account_server"]
        XCTAssertTrue(
            server.waitForExistence(timeout: timeout),
            "Settings no enseña ningún servidor (ABS-01)"
        )
        // `label` es el texto lógico, no el recortado en pantalla: comprobar que no lleva esquema
        // sí es fiable aquí; que quepa sin puntos suspensivos es cosa de la captura (DSN, a ojo).
        XCTAssertEqual(
            server.label, expectedHost,
            "Settings enseña '\(server.label)'; se esperaba el host pelado '\(expectedHost)'"
        )
        XCTAssertFalse(
            server.label.hasPrefix("http"),
            "El servidor se enseña con esquema; en pantalla estrecha eso se come el host"
        )
    }
}
