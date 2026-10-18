import BackgroundTasks
import ComposeApp
import Foundation

/// Sube lo que quedó sin red sin tener que abrir cada sección.
///
/// Toda la lógica está en Kotlin (`SyncAllPendingChangesUseCase`, compartido con Android); aquí
/// sólo se decide **cuándo**, que es lo que cambia entre plataformas. Android lo hace con
/// WorkManager; iOS no tiene nada equivalente que garantice la ejecución, así que son dos vías:
///
/// 1. **Al volver a primer plano** (`syncNow`). Es la que manda: siempre se ejecuta.
/// 2. **En segundo plano** con `BGTaskScheduler` (`scheduleIfPending`), pidiendo red. iOS decide
///    si y cuándo la lanza —puede tardar horas o no llegar—, así que es un extra, no la garantía.
enum PendingSyncCoordinator {

    /// Tiene que coincidir con `BGTaskSchedulerPermittedIdentifiers` del Info.plist.
    static let taskIdentifier = "com.desarrollodroide.nextcloudapps.pendingSync"

    /// Registra la tarea de segundo plano. Apple exige hacerlo antes de acabar el arranque, así que
    /// va en el `init` de la app, después de `doInitKoin()`.
    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: taskIdentifier, using: nil) { task in
            guard let task = task as? BGProcessingTask else {
                task.setTaskCompleted(success: false)
                return
            }
            handle(task)
        }
    }

    /// Al volver a primer plano: sube lo pendiente de todos los módulos.
    ///
    /// Antes, lo que se guardó desde la extensión de compartir pasa a Room para que suba con lo
    /// demás; después, se refrescan los destinos que enseña la hoja (ver `ShareExtensionBridge`).
    static func syncNow() {
        Task {
            await ShareExtensionBridge.importQueue()
            defer { Task { await ShareExtensionBridge.refreshDestinations() } }
            do {
                let synced = try await KoinIOSHelperKt.koinHelper.syncAllPendingChanges()
                if synced.intValue > 0 {
                    debugLog("⬆️ [PendingSync] Subidos \(synced.intValue) cambios al volver a primer plano")
                }
            } catch {
                debugLog("⬆️ [PendingSync] Fallo al subir pendientes: \(error)")
            }
        }
    }

    /// Al irse a segundo plano: si queda algo sin subir, se pide a iOS que lo intente con red.
    static func scheduleIfPending() {
        Task {
            // Irse a segundo plano es justo cuando se va a compartir desde otra app.
            await ShareExtensionBridge.refreshDestinations()
            let pending = (try? await KoinIOSHelperKt.koinHelper.pendingChangesCount())?.intValue ?? 0
            guard pending > 0 else { return }
            let request = BGProcessingTaskRequest(identifier: taskIdentifier)
            request.requiresNetworkConnectivity = true
            do {
                try BGTaskScheduler.shared.submit(request)
                debugLog("⬆️ [PendingSync] Programada subida en segundo plano (\(pending) pendientes)")
            } catch {
                // En el simulador `submit` siempre falla (no hay tareas de segundo plano): no pasa
                // nada, la subida se hará al volver a primer plano.
                debugLog("⬆️ [PendingSync] No se pudo programar: \(error)")
            }
        }
    }

    private static func handle(_ task: BGProcessingTask) {
        let work = Task {
            do {
                await ShareExtensionBridge.importQueue()
                _ = try await KoinIOSHelperKt.koinHelper.syncAllPendingChanges()
                task.setTaskCompleted(success: true)
            } catch {
                task.setTaskCompleted(success: false)
            }
        }
        // iOS avisa antes de cortar la tarea: se cancela y queda para la próxima.
        task.expirationHandler = { work.cancel() }
    }
}
