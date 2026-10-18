import ComposeApp
import Foundation

/// La parte de la app de la extensión de compartir (ver `ShareShared/ShareStore.swift`).
///
/// - `importQueue`: lo que se guardó desde la hoja pasa a Room por los mismos casos de uso que la
///   app (`ImportSharedItemsUseCase`), y desde ahí lo sube la cola offline de siempre.
/// - `refreshDestinations`: deja en el App Group los tableros, notas y carpetas de la caché para la
///   próxima vez que se abra la hoja, que no tiene red ni Room.
///
/// Lo llama `PendingSyncCoordinator`: al volver a primer plano (importar → subir → refrescar) y al
/// irse a segundo plano (refrescar: es justo cuando el usuario va a compartir desde otra app).
enum ShareExtensionBridge {

    /// Un import a la vez: `syncNow` y la tarea de segundo plano lo llaman los dos, y una app que
    /// se suspende a mitad y vuelve a primer plano lanzaría otro sobre la misma cola → la tarjeta o
    /// el «Add to note» duplicados (el mismo fallo que `InFlightCreates` en Kotlin).
    @MainActor private static var importing = false

    /// Elemento a elemento, quitando cada uno de la cola en cuanto Room lo tiene: si la app muere a
    /// mitad, lo ya importado no se vuelve a importar al abrirla.
    @MainActor
    static func importQueue() async {
        guard !importing else { return }
        importing = true
        defer { importing = false }
        var imported = 0
        for item in ShareStore.queuedItems() {
            guard let json = ShareStore.queueJSON(of: item) else { continue }
            do {
                let done = try await KoinIOSHelperKt.koinHelper.importSharedItems(queueJson: json)
                ShareStore.removeFromQueue(ids: Set(done))
                imported += done.count
            } catch {
                debugLog("📤 [Share] Fallo al importar \(item.id): \(error)")
            }
        }
        if imported > 0 {
            debugLog("📤 [Share] Importados \(imported) elementos de la extensión")
        }
    }

    static func refreshDestinations() async {
        do {
            let json = try await KoinIOSHelperKt.koinHelper.exportShareDestinations()
            ShareStore.writeDestinations(json: json)
        } catch {
            debugLog("📤 [Share] Fallo al exportar los destinos: \(error)")
        }
    }

    /// Al cerrar sesión: la hoja no puede seguir ofreciendo los tableros de la cuenta anterior.
    static func clearDestinations() {
        ShareStore.writeDestinations(json: nil)
    }
}
