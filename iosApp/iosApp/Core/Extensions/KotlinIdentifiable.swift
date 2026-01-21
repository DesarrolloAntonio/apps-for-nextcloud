import SwiftUI
import ComposeApp

// MARK: - Kotlin Model Identifiable Conformances

/// Centralized Identifiable conformances for Kotlin models.
/// This avoids duplicating @retroactive extensions across multiple files.

// MARK: - Deck Models

extension Board: @retroactive Identifiable {
    public typealias ID = Int32
}

extension Card: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

extension Stack: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

// MARK: - Bookmarks Models

extension Bookmark: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

extension Folder: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

// MARK: - News Models

extension NewsFeed: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

extension NewsFolder: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

extension NewsItem: @retroactive Identifiable {
    // Kotlin's 'id' property satisfies Identifiable requirement
}

// MARK: - Primitive Type Extensions

extension Int32: @retroactive Identifiable {
    public var id: Int32 { self }
}

extension Int64: @retroactive Identifiable {
    public var id: Int64 { self }
}

// Note: Kotlin classes (like ComposeApp.Label) already inherit from NSObject
// which provides Hashable conformance automatically. No need to add manual
// Hashable implementations for Kotlin models.
