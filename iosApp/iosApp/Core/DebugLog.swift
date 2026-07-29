import Foundation

/// IOS-20: traza que **no existe** en el binario de release.
///
/// Había 34 `print()` activos siempre. `print` escribe en stdout y en el log del sistema también en
/// release, y uno de ellos volcaba la URL del Login Flow v2 **con su token** en la query; otros
/// contaban si el campo de contraseña venía vacío y qué usuario se estaba autenticando. Nada de eso
/// debe salir del dispositivo de un usuario en un informe de fallo.
///
/// `#if DEBUG` hace que en release el cuerpo se compile a nada, y `@autoclosure` evita incluso
/// construir el string (interpolar la URL ya sería trabajo, y en release ni se evalúa).
///
/// Regla: en `iosApp/` no se usa `print(...)` — se usa esto.
@inlinable
func debugLog(_ message: @autoclosure () -> String) {
    #if DEBUG
    print(message())
    #endif
}
