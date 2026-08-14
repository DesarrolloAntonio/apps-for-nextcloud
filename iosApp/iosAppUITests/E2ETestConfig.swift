import Foundation

/// Configuration for E2E UI tests.
/// Credentials MUST be provided via environment variables — there are no
/// built-in defaults, and `isConfigured` returns false until all three are set.
///
/// To configure, set environment variables in your Xcode scheme:
/// Product > Scheme > Edit Scheme > Test > Arguments > Environment Variables
///   - E2E_SERVER_URL       (e.g. `https://your-nextcloud.example.com/`)
///   - E2E_USERNAME         (your Nextcloud username)
///   - E2E_APP_PASSWORD     (an app-password from Nextcloud Settings → Security)
///
/// Opcionales, sólo para los tests de carpetas compartidas:
///   - E2E_B_USERNAME / E2E_B_APP_PASSWORD   (cuenta destinataria)
///   - E2E_C_USERNAME / E2E_C_APP_PASSWORD   (cuenta ajena — control negativo)
///
/// ⚠️ Aquí **no** se lee `e2e.properties`: Xcode no lo mira. Los mismos valores hay que ponerlos a
/// mano en las variables de entorno del scheme. Es duplicación, pero el fichero es la fuente de
/// verdad — copiar de ahí.
///
/// ## Por qué tres cuentas
///
/// La app guarda **una sola sesión**, así que dueño y destinatario de una carpeta compartida no
/// caben en el mismo device: los tests emparejan simulador iOS + emulador Android, una cuenta en
/// cada uno. La cuenta C no recibe nada y existe como control negativo — sin ella, «B ve la
/// carpeta compartida» pasaría igual con un bug que se la enseñara a todo el mundo.
///
/// Plan de test: `docs/testplans/README.md` §6.
///
/// NOTE: Earlier revisions of this file shipped a real server URL, username
/// and app-password as defaults. Those were removed on 2026-04-18 (P0-8).
/// If you cloned before that date, revoke the app-password on the server and
/// scrub it from your local git history.
enum E2ETestConfig {

    /// Una cuenta de test. La contraseña es siempre un **app-password**, nunca la de la cuenta.
    struct Account {
        let username: String
        let appPassword: String

        var isConfigured: Bool { !username.isEmpty && !appPassword.isEmpty }
    }

    static let serverUrl: String =
        ProcessInfo.processInfo.environment["E2E_SERVER_URL"] ?? ""

    /// Cuenta **A** — dueña. La de siempre.
    static let accountA = Account(
        username: ProcessInfo.processInfo.environment["E2E_USERNAME"] ?? "",
        appPassword: ProcessInfo.processInfo.environment["E2E_APP_PASSWORD"] ?? ""
    )

    /// Cuenta **B** — destinataria de los shares.
    static let accountB = Account(
        username: ProcessInfo.processInfo.environment["E2E_B_USERNAME"] ?? "",
        appPassword: ProcessInfo.processInfo.environment["E2E_B_APP_PASSWORD"] ?? ""
    )

    /// Cuenta **C** — control negativo: no se le comparte nada.
    static let accountC = Account(
        username: ProcessInfo.processInfo.environment["E2E_C_USERNAME"] ?? "",
        appPassword: ProcessInfo.processInfo.environment["E2E_C_APP_PASSWORD"] ?? ""
    )

    // Alias de compatibilidad: las suites de Deck usan estos.
    static var username: String { accountA.username }
    static var appPassword: String { accountA.appPassword }

    /// `true` only when all three environment variables are present and non-empty.
    /// UI tests should `XCTSkipIf(!E2ETestConfig.isConfigured, "…")` at setup
    /// so local developers without the env vars don't run them accidentally.
    static var isConfigured: Bool {
        !serverUrl.isEmpty && accountA.isConfigured
    }

    /// Mínimo para probar compartir: dueña + destinataria. Los tests de shares deben hacer
    /// `XCTSkipIf(!hasSharingAccounts, …)` en vez de fallar cuando sólo hay una cuenta.
    static var hasSharingAccounts: Bool {
        isConfigured && accountB.isConfigured
    }

    /// Además, control negativo. Sin esto los `SHR-07`/`SHR-08` quedan **sin cubrir** — hay que
    /// anotarlo en el log de resultados, no darlos por buenos.
    static var hasNegativeControlAccount: Bool {
        hasSharingAccounts && accountC.isConfigured
    }
}
