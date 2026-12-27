import SwiftUI
import ComposeApp

/// The changes that could not go up on their own. Nothing is lost while they wait here.
struct AttentionSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var model: TripbookViewModelWrapper
    @State private var waiting: ConflictAnswer<Int64>?
    /// The error is the one of the last that was tried, not of all.
    @State private var triedRef: Int64?

    var body: some View {
        let state = model.state
        NavigationStack {
            List {
                Section { } header: {
                    Text("Nothing is lost: your version stays here until you decide.")
                        .font(.subheadline)
                        .textCase(nil)
                        .frame(maxWidth: .infinity)
                        .multilineTextAlignment(.center)
                }
                ForEach(state.attention, id: \.ref) { item in
                    Section {
                        header(item)
                        if triedRef == item.ref, state.answeringRef == nil, let error = state.answerError {
                            SwiftUI.Label(error.localized, systemImage: "exclamationmark.triangle.fill")
                                .foregroundStyle(MistScheme.current(colorScheme).error)
                                .font(.subheadline)
                        }
                        if item.kind == .conflict {
                            ConflictChoice(
                                mine: item.fields.text(\.mine),
                                server: item.fields.text(\.server),
                                isResolving: state.answeringRef?.int64Value == item.ref,
                                canKeepBoth: item.canKeepBoth
                            ) { waiting = ConflictAnswer(id: item.ref, option: $0) }
                        } else {
                            problem(item)
                        }
                    }
                }
            }
            .mistList()
            .navigationTitle(String(localized: "\(state.attention.count) changes need you"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseItem { dismiss() } }
            .conflictConfirmation($waiting) { ref, option in
                guard let item = state.attention.first(where: { $0.ref == ref }) else { return }
                switch option {
                case .mine: answer(item, .mine)
                case .server: answer(item, .server)
                case .both: answer(item, .both)
                }
            }
        }
        .onChange(of: state.attention.isEmpty) { _, isEmpty in if isEmpty { dismiss() } }
    }

    private func answer(_ item: TripbookAttention, _ answer: AttentionAnswer) {
        triedRef = item.ref
        model.viewModel.answer(attention: item, answer: answer)
    }

    private func header(_ item: TripbookAttention) -> some View {
        HStack(spacing: 12) {
            MistIconTile(
                systemImage: item.kind == .conflict ? "pencil" : "icloud.slash",
                accent: item.kind == .conflict ? .sage : .rose
            )
            VStack(alignment: .leading, spacing: 1) {
                Text(item.title).font(.headline)
                if let reason = item.reason {
                    Text(reason).font(.footnote).foregroundStyle(.secondary)
                }
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityIdentifier("tb_attention_\(item.ref)")
    }

    @ViewBuilder
    private func problem(_ item: TripbookAttention) -> some View {
        if !item.fields.isEmpty {
            Text(item.fields.text(\.mine)).font(.subheadline)
        }
        if model.state.answeringRef?.int64Value == item.ref {
            ProgressView()
        } else {
            if item.kind != .deletedElsewhere {
                Button("Try again") { answer(item, .retry) }
            } else if item.thing != .photo {
                // Of a photo only its caption is here, and not the image to make it again with.
                Button("Create it again") { answer(item, .createAgain) }
            }
            Button("Discard my change", role: .destructive) { answer(item, .discard) }
        }
    }
}

private extension TripbookAttention {
    var title: String {
        if !name.isBlank { return name }
        return thing == .stop ? String(localized: "Stop") : String(localized: "No name")
    }

    var reason: String? {
        switch kind {
        case .deletedElsewhere: return String(localized: "It was deleted on another device while you were changing it here.")
        case .refused: return String(localized: "The server didn't accept this change.")
        case .stuck: return String(localized: "The server has failed several times with this change.")
        default: return nil
        }
    }
}

private extension Array where Element == AttentionField {
    /// The text on its own when there is only one. With several, each one after the name of its field.
    func text(_ value: (AttentionField) -> String) -> String {
        if count == 1, let single = first, single.day == nil { return value(single) }
        return map { "\($0.name): \(value($0))" }.joined(separator: "\n")
    }
}

private extension AttentionField {
    var name: String {
        if let day { return TripDate.text(day) }
        switch field {
        case "name": return String(localized: "Name")
        case "description", "note", "notes", "dayNotes": return TripbookText.notes
        case "caption": return String(localized: "Caption")
        case "locationText", "latitude", "longitude": return String(localized: "Location")
        case "category": return String(localized: "Category")
        case "status": return String(localized: "Status")
        case "rating": return String(localized: "Rating")
        case "link", "sourceUrl": return String(localized: "Link")
        case "tags": return String(localized: "Tags")
        case "startDate": return String(localized: "Starts")
        case "endDate": return String(localized: "Ends")
        case "date": return String(localized: "Date")
        default: return field
        }
    }
}
