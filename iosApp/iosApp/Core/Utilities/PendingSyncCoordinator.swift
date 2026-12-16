import BackgroundTasks
import ComposeApp
import Foundation
import os

/// Uploads what was left without network, without having to open each section.
///
/// All the logic is in Kotlin (`SyncAllPendingChangesUseCase`, shared with Android); here we only
/// decide **when**, which is what differs between platforms. Android uses WorkManager; iOS has
/// nothing equivalent that guarantees execution, so there are two paths:
///
/// 1. **On returning to the foreground** (`syncNow`). This is the one that counts: it always runs.
/// 2. **In the background** with `BGTaskScheduler` (`scheduleIfPending`), asking for network. iOS
///    decides whether and when to launch it (it may take hours or never come), so it is an extra,
///    not the guarantee.
enum PendingSyncCoordinator {

    /// Must match `BGTaskSchedulerPermittedIdentifiers` in Info.plist.
    static let taskIdentifier = "com.desarrollodroide.nextcloudapps.pendingSync"

    /// Registers the background task. Apple requires doing it before launch finishes, so it goes in
    /// the app's `init`, after `doInitKoin()`.
    static func register() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: taskIdentifier, using: nil) { task in
            guard let task = task as? BGProcessingTask else {
                task.setTaskCompleted(success: false)
                return
            }
            handle(task)
        }
    }

    /// On returning to the foreground: uploads what is pending in all modules.
    ///
    /// First, whatever was saved from the share extension moves into Room so it uploads with the rest;
    /// then the destinations shown by the sheet are refreshed (see `ShareExtensionBridge`).
    static func syncNow() {
        Task {
            await ShareExtensionBridge.importQueue()
            defer { Task { await ShareExtensionBridge.refreshDestinations() } }
            do {
                let synced = try await KoinIOSHelperKt.koinHelper.syncAllPendingChanges()
                if synced.intValue > 0 {
                    debugLog("⬆️ [PendingSync] Uploaded \(synced.intValue) changes on returning to the foreground")
                }
            } catch {
                debugLog("⬆️ [PendingSync] Failed to upload pending changes: \(error)")
            }
        }
    }

    /// On going to the background: if anything is left to upload, ask iOS to try it with network.
    static func scheduleIfPending() {
        Task {
            // Going to the background is exactly when the user shares from another app.
            await ShareExtensionBridge.refreshDestinations()
            let pending = (try? await KoinIOSHelperKt.koinHelper.pendingChangesCount())?.intValue ?? 0
            guard pending > 0 else { return }
            let request = BGProcessingTaskRequest(identifier: taskIdentifier)
            request.requiresNetworkConnectivity = true
            do {
                try BGTaskScheduler.shared.submit(request)
                debugLog("⬆️ [PendingSync] Scheduled background upload (\(pending) pending)")
            } catch {
                // In the simulator `submit` always fails (there are no background tasks): nothing happens, the
                // upload will run on returning to the foreground.
                debugLog("⬆️ [PendingSync] Could not schedule: \(error)")
            }
        }
    }

    private static func handle(_ task: BGProcessingTask) {
        // The upload and the warning from iOS can end at the same time, and the task is only answered once.
        let isAnswered = OSAllocatedUnfairLock(initialState: false)
        let complete = { (success: Bool) in
            let isFirst = isAnswered.withLock { answered -> Bool in
                defer { answered = true }
                return !answered
            }
            if isFirst { task.setTaskCompleted(success: success) }
        }

        // iOS warns before cutting the task and closes an app that does not answer. The upload cannot be stopped from
        // here, because cancelling a Swift `Task` does not reach the Kotlin coroutine: it stays suspended with the
        // app, and what has not gone up is still in the queue for the next time.
        task.expirationHandler = { complete(false) }

        Task {
            do {
                await ShareExtensionBridge.importQueue()
                _ = try await KoinIOSHelperKt.koinHelper.syncAllPendingChanges()
                complete(true)
            } catch {
                complete(false)
            }
        }
    }
}
