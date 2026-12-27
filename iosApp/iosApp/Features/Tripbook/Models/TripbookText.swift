import Foundation

/// The words that are written the same in English as another one of the app, and that other languages say in another
/// way.
enum TripbookText {
    /// What the user writes. The other "Notes" is the name of an app.
    static let notes = String(localized: "tripbook.notes", defaultValue: "Notes")
    /// Of a trip.
    static let shared = String(localized: "tripbook.shared", defaultValue: "Shared")
    /// Not to go on looking. The other "Stop" is one of a trip.
    static let stopFillingIn = String(localized: "tripbook.stopFillingIn", defaultValue: "Stop")
}
