import SwiftUI
import ComposeApp

/// Shows `content` and, on top of it, the card opened from it.
///
/// The open card lives here and not in `content`. On iPad the detail column keeps what is pushed on top even when the
/// view that pushed it is no longer there, so choosing another board would leave the card of the previous one on
/// screen, and its changes would go to the new board.
struct CardOpener<Content: View>: View {
    /// What `content` shows. When it changes, the open card is closed.
    let paneId: Int32?
    @ViewBuilder let content: (Binding<Card?>) -> Content

    @State private var openCard: Card?

    var body: some View {
        content($openCard)
            .navigationDestination(item: $openCard) { card in
                CardDetailsView(card: card)
            }
            .onChange(of: paneId) { _, _ in openCard = nil }
    }
}
