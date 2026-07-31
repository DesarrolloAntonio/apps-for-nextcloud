import SwiftUI

/// IOS-63 — el color de acento, accesible sin arrastrar el `ThemeManager` hasta cada vista.
///
/// Fuera de News todo llevaba `Color.nextcloudBlue` a mano, así que el selector de Ajustes no se
/// notaba en ningún sitio. Se resuelve **por el entorno** y no por `ThemeManager.shared` a
/// propósito: una lectura estática daría el color correcto pero no invalidaría las vistas ya
/// pintadas, y cambiar el acento en Ajustes no repintaría nada hasta salir y volver a entrar.
/// (Ese fallo estaba vivo en `FolderRowView` y `FeedRowView`, que leían del singleton — y encima
/// de una instancia distinta a la `@StateObject` de la App.)
///
/// Dos vías, según lo que necesite el sitio:
/// - **`ShapeStyle`**, que es el caso normal: `.foregroundStyle(.tint)`. El `.tint(...)` va puesto
///   una sola vez en la raíz, así que no hace falta declarar nada en la vista.
/// - **un `Color` de verdad** (opacidades, degradados, ternarios, parámetros por defecto):
///   `@Environment(\.appAccent) private var accent`.
private struct AppAccentKey: EnvironmentKey {
    /// El azul de marca: exactamente lo que se pintaba antes de que esto existiera, para que una
    /// vista que se quede fuera del entorno no cambie de aspecto.
    static let defaultValue: Color = AppColors.nextcloudBlue
}

extension EnvironmentValues {
    /// Color de acento elegido por el usuario en Ajustes.
    var appAccent: Color {
        get { self[AppAccentKey.self] }
        set { self[AppAccentKey.self] = newValue }
    }
}
