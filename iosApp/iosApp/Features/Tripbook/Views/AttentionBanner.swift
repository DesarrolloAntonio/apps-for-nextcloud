import SwiftUI

/// Leads to the changes that wait for the user, from the top of the lists.
struct AttentionBanner: View {
    let count: Int
    let onTap: () -> Void

    var body: some View {
        MistGroup {
            MistRow(
                title: String(localized: "\(count) changes need you"),
                systemImage: "exclamationmark.arrow.triangle.2.circlepath",
                accent: .gold,
                isLast: true,
                action: onTap
            ) { MistDisclosure() }
        }
        .accessibilityIdentifier("tb_attention")
    }
}
