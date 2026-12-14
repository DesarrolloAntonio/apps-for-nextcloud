import SwiftUI

struct CardSection<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            content
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        // The design's `CardPanel`: glass and a large radius, the same surface as the groups in the
        // rest of the app.
        .mistCard(radius: MistScheme.cardRadius)
    }
}
