import SwiftUI
import UniformTypeIdentifiers
import ComposeApp

/// A lightweight transferable wrapper for Card drag & drop operations.
/// Only contains the IDs needed to identify and move the card.
struct TransferableCard: Codable, Transferable, Equatable {
    let cardId: Int32
    let stackId: Int32
    let title: String

    /// Create from a ComposeApp.Card
    init(from card: Card) {
        self.cardId = card.id
        self.stackId = card.stackId
        self.title = card.title
    }

    init(cardId: Int32, stackId: Int32, title: String) {
        self.cardId = cardId
        self.stackId = stackId
        self.title = title
    }

    static var transferRepresentation: some TransferRepresentation {
        CodableRepresentation(contentType: .deckCard)
    }
}

// MARK: - Custom UTType for Deck Cards

extension UTType {
    /// Custom UTType for Deck card drag & drop
    static var deckCard: UTType {
        UTType(exportedAs: "com.desarrollodroide.nextcloudapps.deck.card")
    }
}
