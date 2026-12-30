import SwiftUI

/// Places its views one after another and wraps to the next line when they do not fit: labels, pills.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8
    /// Between two lines. `nil` = the same.
    var lineSpacing: CGFloat? = nil

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        flow(in: proposal.width ?? .infinity, subviews).size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let result = flow(in: bounds.width, subviews)
        for (index, subview) in subviews.enumerated() {
            subview.place(
                at: CGPoint(
                    x: bounds.minX + result.positions[index].x,
                    y: bounds.minY + result.positions[index].y
                ),
                proposal: result.proposals[index]
            )
        }
    }

    private func flow(in width: CGFloat, _ subviews: Subviews) -> FlowResult {
        FlowResult(in: width, subviews: subviews, spacing: spacing, lineSpacing: lineSpacing ?? spacing)
    }

    struct FlowResult {
        var size: CGSize = .zero
        var positions: [CGPoint] = []
        /// What each one is told it has. Only the ones that do not fit in a whole line have less than they want.
        var proposals: [ProposedViewSize] = []

        /// When they are placed the width is the one that was asked for, and it may come back a hair narrower.
        private static let tolerance: CGFloat = 0.5

        init(in maxWidth: CGFloat, subviews: Subviews, spacing: CGFloat, lineSpacing: CGFloat) {
            var x: CGFloat = 0
            var y: CGFloat = 0
            var rowHeight: CGFloat = 0

            for subview in subviews {
                var size = subview.sizeThatFits(.unspecified)
                var proposal = ProposedViewSize.unspecified
                // One that is wider than a whole line takes the line and no more, or it would push everything around it
                // out of the screen.
                if size.width > maxWidth + Self.tolerance {
                    proposal = ProposedViewSize(width: maxWidth, height: nil)
                    size = subview.sizeThatFits(proposal)
                    size.width = min(size.width, maxWidth)
                }
                if x + size.width > maxWidth + Self.tolerance && x > 0 {
                    x = 0
                    y += rowHeight + lineSpacing
                    rowHeight = 0
                }
                positions.append(CGPoint(x: x, y: y))
                proposals.append(proposal)
                rowHeight = max(rowHeight, size.height)
                self.size.width = max(self.size.width, x + size.width)
                x += size.width + spacing
            }
            self.size.height = y + rowHeight
        }
    }
}
