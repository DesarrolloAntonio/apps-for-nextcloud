import SwiftUI

struct CardSection<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            content
        }
        .padding(18)
        .frame(maxWidth: .infinity, alignment: .leading)
        // El `CardPanel` del lienzo: cristal y radio grande, la misma superficie que los grupos
        // del resto de la app.
        .mistCard(radius: MistScheme.cardRadius)
    }
}
