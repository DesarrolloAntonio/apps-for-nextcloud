import SwiftUI

/// What to do with something that changed on the device and on the server at the same time.
enum ConflictOption {
    case mine, server, both
}

/// An option chosen for one of the conflicts of a list.
struct ConflictAnswer<ID> {
    let id: ID
    let option: ConflictOption
}

/// The two versions of something that changed on both sides, and the buttons to choose. They are rows, to go in a
/// `Section` with the name of the thing.
///
/// BOTH versions: choosing from the title alone would be blind, and this can destroy text. For the same reason what is
/// chosen goes through `conflictConfirmation` before it is done.
struct ConflictChoice: View {
    let mine: String
    let server: String
    /// The answer is on its way. Without a sign of it the user can't tell whether the tap did anything.
    let isResolving: Bool
    /// `false` where there cannot be two copies of the same thing.
    var canKeepBoth: Bool = true
    let onChoose: (ConflictOption) -> Void

    var body: some View {
        ConflictVersion(label: String(localized: "Yours"), text: mine)
        ConflictVersion(label: String(localized: "Server"), text: server)

        if isResolving {
            HStack(spacing: 8) {
                ProgressView()
                Text("Resolving…").foregroundStyle(.secondary)
            }
        } else {
            Button("Keep mine") { onChoose(.mine) }
            Button("Keep server") { onChoose(.server) }
            if canKeepBoth {
                Button("Keep both") { onChoose(.both) }
            }
        }
    }
}

/// A glimpse of one of the two conflicting versions. Truncated: it is for deciding, not reading.
private struct ConflictVersion: View {
    let label: String
    let text: String

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(.caption)
                .foregroundStyle(.tint)
            Text(text.isEmpty ? String(localized: "(empty)") : text)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(4)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

extension View {
    /// Does what was chosen in a `ConflictChoice`. "Keep mine" and "Keep server" delete the other version and can't be
    /// undone, so they ask first; "Keep both" destroys nothing. It goes on the whole list, not on each row.
    func conflictConfirmation<ID>(
        _ waiting: Binding<ConflictAnswer<ID>?>,
        onResolve: @escaping (ID, ConflictOption) -> Void
    ) -> some View {
        modifier(ConflictConfirmation(waiting: waiting, onResolve: onResolve))
    }
}

private struct ConflictConfirmation<ID>: ViewModifier {
    @Binding var waiting: ConflictAnswer<ID>?
    let onResolve: (ID, ConflictOption) -> Void

    func body(content: Content) -> some View {
        content
            .onChange(of: waiting?.option) { _, option in
                if option == .both { resolve() }
            }
            .confirmationDialog(
                "Keeping yours deletes the server version. This can't be undone.",
                isPresented: isAsking(about: .mine),
                titleVisibility: .visible
            ) {
                Button("Delete server version", role: .destructive) { resolve() }
                Button("Cancel", role: .cancel) { waiting = nil }
            }
            .confirmationDialog(
                "Keeping the server version deletes yours. This can't be undone.",
                isPresented: isAsking(about: .server),
                titleVisibility: .visible
            ) {
                Button("Delete mine", role: .destructive) { resolve() }
                Button("Cancel", role: .cancel) { waiting = nil }
            }
    }

    private func isAsking(about option: ConflictOption) -> Binding<Bool> {
        Binding(get: { waiting?.option == option }, set: { if !$0 { waiting = nil } })
    }

    private func resolve() {
        guard let waiting else { return }
        self.waiting = nil
        onResolve(waiting.id, waiting.option)
    }
}
