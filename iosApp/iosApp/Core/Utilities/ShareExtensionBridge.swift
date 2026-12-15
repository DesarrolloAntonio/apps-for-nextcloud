import ComposeApp
import Foundation

/// The app side of the share extension (see `ShareShared/ShareStore.swift`).
///
/// - `importQueue`: what was saved from the sheet goes into Room through the same use cases as the
///   app (`ImportSharedItemsUseCase`), and from there the usual offline queue uploads it.
/// - `refreshDestinations`: leaves the cached boards, notes and folders in the App Group for the
///   next time the sheet opens, since it has no network or Room.
///
/// Called by `PendingSyncCoordinator`: when returning to the foreground (import, upload, refresh) and when
/// going to the background (refresh: that is exactly when the user is about to share from another app).
enum ShareExtensionBridge {

    /// One import at a time: `syncNow` and the background task both call it, and an app that
    /// is suspended midway and returns to the foreground would launch another on the same queue, giving a
    /// duplicated card or "Add to note" (the same problem `InFlightCreates` avoids in Kotlin).
    @MainActor private static var importing = false

    /// Item by item, removing each from the queue as soon as Room has it: if the app dies
    /// midway, what was already imported is not imported again on the next launch.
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
                debugLog("📤 [Share] Failed to import \(item.id): \(error)")
            }
        }
        if imported > 0 {
            debugLog("📤 [Share] Imported \(imported) items from the extension")
        }
    }

    static func refreshDestinations() async {
        do {
            let json = try await KoinIOSHelperKt.koinHelper.exportShareDestinations()
            ShareStore.writeDestinations(json: json)
        } catch {
            debugLog("📤 [Share] Failed to export the destinations: \(error)")
        }
    }

    /// On sign-out: the sheet cannot keep offering the boards of the previous account.
    static func clearDestinations() {
        ShareStore.writeDestinations(json: nil)
    }
}
