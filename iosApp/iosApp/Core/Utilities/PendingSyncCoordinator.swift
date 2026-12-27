import BackgroundTasks
import ComposeApp
import Foundation
import os
import UIKit

/// Uploads what was left without network, without having to open each section.
///
/// All the logic is in Kotlin (`SyncAllPendingChangesUseCase`, shared with Android); here we only
/// decide **when**, which is what differs between platforms. Android uses WorkManager; iOS has
/// nothing equivalent that guarantees execution, so there are three paths:
///
/// 1. **On returning to the foreground** (`syncNow`). This is the one that counts: it always runs.
/// 2. **On leaving the app** (`uploadOnLeaving`), in the seconds iOS gives before suspending it.
/// 3. **In the background** with `BGTaskScheduler`, asking for network, for what is left after that. iOS
///    decides whether and when to launch it (it may take hours or never come), so it is an extra,
///    not the guarantee.
enum PendingSyncCoordinator {

    /// Must match `BGTaskSchedulerPermittedIdentifiers` in Info.plist.
    static let taskIdentifier = "com.desarrollodroide.nextcloudapps.pendingSync"

    /// How many background uploads there have been since the app was last open. On disk, because iOS usually starts the
    /// app only for one of them.
    private static let attemptsKey = "pendingSync.backgroundUploads"

    /// It is not known how many changes are left: the upload did not finish, or they could not be counted.
    private static let unknown: Int32 = -1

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
        // Only here: a background upload can also start the app.
        UserDefaults.standard.removeObject(forKey: attemptsKey)
        Task {
            await ShareExtensionBridge.importQueue()
            await upload(when: "on returning to the foreground")
            await ShareExtensionBridge.refreshDestinations()
        }
    }

    /// On going to the background: uploads what is left while iOS still lets the app run. What cannot go up now, such
    /// as without network, is left for a background task.
    @MainActor
    static func uploadOnLeaving() {
        // Before anything else: without asking for time, iOS suspends the app in a few seconds, maybe halfway.
        let time = BackgroundTime(name: "pendingSync")
        Task {
            defer { time.end() }
            // Going to the background is exactly when the user shares from another app.
            await ShareExtensionBridge.refreshDestinations()
            let pending = (try? await KoinIOSHelperKt.koinHelper.pendingChangesCount())?.int32Value ?? unknown
            guard pending != 0 else { return }

            // The task is asked for first, in case the time ends in the middle of the upload.
            requestBackgroundUpload()
            if await upload(when: "on leaving the app") == 0 {
                BGTaskScheduler.shared.cancel(taskRequestWithIdentifier: taskIdentifier)
            }
        }
    }

    /// Uploads everything and returns how many changes are still waiting.
    @discardableResult
    private static func upload(when: String) async -> Int32 {
        do {
            let outcome = try await KoinIOSHelperKt.koinHelper.syncAllPendingChanges()
            if outcome.synced > 0 || outcome.stillWaiting > 0 {
                debugLog("⬆️ [PendingSync] Uploaded \(outcome.synced) changes \(when), \(outcome.stillWaiting) left")
            }
            return outcome.stillWaiting
        } catch {
            debugLog("⬆️ [PendingSync] Failed to upload pending changes \(when): \(error)")
            return unknown
        }
    }

    /// Asks iOS for a background upload with network. It replaces the one that was already asked for.
    private static func requestBackgroundUpload(after delay: TimeInterval = 0) {
        let request = BGProcessingTaskRequest(identifier: taskIdentifier)
        request.requiresNetworkConnectivity = true
        if delay > 0 { request.earliestBeginDate = Date(timeIntervalSinceNow: delay) }
        do {
            try BGTaskScheduler.shared.submit(request)
            debugLog("⬆️ [PendingSync] Asked for a background upload")
        } catch {
            // In the simulator `submit` always fails (there are no background tasks): nothing happens, the
            // upload will run on returning to the foreground.
            debugLog("⬆️ [PendingSync] Could not ask for a background upload: \(error)")
        }
    }

    private static func handle(_ task: BGProcessingTask) {
        let attempts = UserDefaults.standard.integer(forKey: attemptsKey) + 1
        UserDefaults.standard.set(attempts, forKey: attemptsKey)

        // The upload and the warning from iOS can end at the same time, and the task is only answered once.
        let isAnswered = OSAllocatedUnfairLock(initialState: false)
        let answer = { (stillWaiting: Int32) in
            let isFirst = isAnswered.withLock { answered -> Bool in
                defer { answered = true }
                return !answered
            }
            guard isFirst else { return }
            // The next one has to be asked for before answering this one.
            if BackgroundUploadRetryKt.needsAnotherBackgroundUpload(
                stillWaiting: stillWaiting,
                attemptsMade: Int32(attempts)
            ) {
                requestBackgroundUpload(after: 15 * 60)
            }
            task.setTaskCompleted(success: stillWaiting == 0)
        }

        // iOS warns before cutting the task and closes an app that does not answer. The upload cannot be stopped from
        // here, because cancelling a Swift `Task` does not reach the Kotlin coroutine: it stays suspended with the
        // app, and what has not gone up is still in the queue for the next time.
        task.expirationHandler = { answer(unknown) }

        Task {
            await ShareExtensionBridge.importQueue()
            answer(await upload(when: "in the background"))
        }
    }
}

/// The time iOS gives to finish something after leaving the app. It is given back once: when the work ends, or when iOS
/// asks for it, because it closes an app that does not.
@MainActor
private final class BackgroundTime {
    private var id = UIBackgroundTaskIdentifier.invalid

    init(name: String) {
        id = UIApplication.shared.beginBackgroundTask(withName: name) { [weak self] in self?.end() }
    }

    func end() {
        guard id != .invalid else { return }
        UIApplication.shared.endBackgroundTask(id)
        id = .invalid
    }
}
