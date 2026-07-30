import SwiftUI
import UIKit

/// ¿Toca la interfaz de iPad (barra lateral + panel de detalle) o la de iPhone?
///
/// **No basta con `horizontalSizeClass == .regular`.** Un iPhone Plus o Pro Max **en horizontal**
/// también reporta `.regular`, y ahí la app entera cambiaba de forma al girar el teléfono: la
/// sección pasaba de estar apilada en el `NavigationStack` de la Home a presentarse en un
/// `fullScreenCover` con `NavigationSplitView`. El síntoma que se veía era que, en horizontal, el
/// botón de volver de una sección no volvía a la lista de esa sección sino a la Home de la app —
/// porque ese botón cierra el cover, que en horizontal era toda la sección.
///
/// Se piden las **dos** cosas:
///
/// - `userInterfaceIdiom == .pad` — un iPhone nunca usa la interfaz de dos paneles, gire como gire.
/// - `horizontalSizeClass == .regular` — un iPad **sí** vuelve a la de un panel cuando la app está
///   en una ventana estrecha de Split View o Slide Over, que es lo correcto: ahí no cabe.
func isPadLayout(_ horizontalSizeClass: UserInterfaceSizeClass?) -> Bool {
    UIDevice.current.userInterfaceIdiom == .pad && horizontalSizeClass == .regular
}
