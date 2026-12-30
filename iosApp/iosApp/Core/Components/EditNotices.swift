import SwiftUI

extension String {
    /// "Too long: 520 of 512" when it is longer than what the server takes, and `nil` when it fits. The letters are
    /// counted as Kotlin does, which is who refuses it.
    func excess(over limit: Int32?) -> String? {
        guard let limit, utf16.count > limit else { return nil }
        return String(localized: "Too long: \(utf16.count) of \(Int(limit))")
    }
}

/// Under a text that is too long. The text is not cut: what to take away is the user's to choose.
struct TooLongNotice: View {
    @Environment(\.colorScheme) private var colorScheme
    /// What `excess(over:)` says. Nothing is shown without it.
    let excess: String?

    var body: some View {
        if let excess {
            Text(excess)
                .font(.footnote.weight(.semibold))
                .monospacedDigit()
                .foregroundStyle(MistScheme.current(colorScheme).error)
                .accessibilityIdentifier("too_long")
        }
    }
}

/// Over an editor of something that is not there any more. It stays open: closing it would take what is written with
/// it.
struct DeletedElsewhereNotice: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Text("This has been deleted on another device. Copy what you want to keep.")
            .font(.subheadline)
            .foregroundStyle(s.error)
            .padding(.vertical, 12)
            .padding(.horizontal, 18)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(s.errorBg)
            .accessibilityIdentifier("tb_deleted_while_writing")
    }
}
