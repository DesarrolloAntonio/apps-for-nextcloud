import SwiftUI
import ComposeApp

/// Los tres diseños de fila de Bookmarks que hay sobre la mesa, para poder compararlos en el
/// aparato sin recompilar: se cambia con
///
///     xcrun simctl spawn <udid> defaults write <bundle> bookmarkRowStyle -string editorial
///
/// **Esto es un experimento**, no arquitectura. Cuando se elija uno, se deja ese y se borra el
/// enum entero junto con las ramas que sobren.
enum BookmarkRowStyle: String, CaseIterable {
    /// Lo que hay ahora: fila plana sobre el degradado, separada por una línea. Es el lenguaje de
    /// News — sobrio, mucha densidad, cero adorno.
    case news

    /// Tarjeta con material y sombra suave. Cada marcador es un objeto con bordes propios; se lee
    /// mejor de un vistazo pero caben bastantes menos por pantalla.
    case elevated

    /// Editorial: barra de color por dominio, favicon grande, título en grande y el host en
    /// versalitas. Convierte la lista en algo más parecido a una portada que a una tabla.
    case editorial
}

/// Color estable a partir del dominio. El mismo sitio sale siempre del mismo color, así que la
/// lista se vuelve reconocible sin leer: GitHub siempre es el mismo tono, Apple otro.
///
/// Se usa el hash del host —no el de la URL entera— para que todos los enlaces de un sitio
/// compartan color, y `Color(hue:)` en vez de una paleta fija para no tener que mantener una
/// lista de dominios.
func bookmarkDomainTint(for url: String) -> Color {
    let host = URLUtils.formatForDisplay(url)
        .replacingOccurrences(of: "www.", with: "")
        .split(separator: "/").first.map(String.init) ?? url

    var hash: UInt64 = 5381
    for byte in host.utf8 {
        hash = (hash &* 33) &+ UInt64(byte)
    }
    // Se evita la franja amarillo-verdosa (0.13-0.22), que sobre blanco se lee fatal.
    let hue = Double(hash % 1000) / 1000.0
    let safeHue = (hue > 0.13 && hue < 0.22) ? hue + 0.15 : hue
    return Color(hue: safeHue, saturation: 0.62, brightness: 0.78)
}
