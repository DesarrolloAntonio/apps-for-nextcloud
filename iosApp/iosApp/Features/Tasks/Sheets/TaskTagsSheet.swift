import SwiftUI

struct TaskTagsSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    /// The ones other tasks have, to choose from without writing them.
    let known: [String]
    /// With the ones there were when it was opened, because there may be others by now.
    let onSave: (_ tags: [String], _ from: [String]) -> Void

    @State private var from: [String]
    @State private var tags: [String]
    @State private var text = ""

    private static let maxKnown = 20

    init(tags: [String], known: [String], onSave: @escaping (_ tags: [String], _ from: [String]) -> Void) {
        _from = State(initialValue: tags)
        _tags = State(initialValue: tags)
        self.known = known
        self.onSave = onSave
    }

    private var written: String { text.trimmingCharacters(in: .whitespacesAndNewlines) }
    private var withWritten: [String] { written.isEmpty || tags.contains(written) ? tags : tags + [written] }
    private var others: [String] {
        let others = known.filter { tag in
            !tags.contains(tag) && (written.isEmpty || tag.localizedCaseInsensitiveContains(written))
        }
        return Array(others.prefix(Self.maxKnown))
    }

    var body: some View {
        let s = MistScheme.current(colorScheme)
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    HStack(spacing: 8) {
                        TextField("New tag", text: $text)
                            .submitLabel(.done)
                            .onSubmit(addWritten)
                            .accessibilityIdentifier("tasks_new_tag")
                        if !written.isEmpty {
                            Button(action: addWritten) { Image(systemName: "plus.circle.fill").font(.system(size: 22)) }
                                .accessibilityLabel("Add")
                        }
                    }
                    .padding(.horizontal, 18)
                    .frame(minHeight: 50)
                    .mistCard(radius: MistScheme.smallRadius)
                    if !tags.isEmpty {
                        FlowLayout {
                            ForEach(tags, id: \.self) { tag in
                                Button { withAnimation(.snappy) { tags.removeAll { $0 == tag } } } label: {
                                    pill(tag, icon: "xmark", ink: s.accent(.lilac).fg, sheet: s.accent(.lilac).bg)
                                }
                                .accessibilityLabel(String(localized: "Remove the tag \(tag)"))
                            }
                        }
                    }
                    if !others.isEmpty {
                        FlowLayout {
                            ForEach(others, id: \.self) { tag in
                                Button {
                                    withAnimation(.snappy) { tags.append(tag) }
                                    text = ""
                                } label: {
                                    pill(tag, icon: "plus", ink: s.secondary, sheet: s.fieldBg)
                                }
                                .accessibilityLabel(tag)
                                .accessibilityHint("Add")
                            }
                        }
                    }
                }
                .buttonStyle(.plain)
                .padding(MistScheme.pad)
            }
            .background { MistBackground() }
            .navigationTitle("Tags")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        dismiss()
                        // What is written counts, although it was not added one by one.
                        onSave(withWritten, from)
                    }
                    .accessibilityIdentifier("tasks_save_tags")
                }
            }
        }
        .presentationDetents([.medium, .large])
    }

    private func addWritten() {
        withAnimation(.snappy) { tags = withWritten }
        text = ""
    }

    private func pill(_ text: String, icon: String, ink: Color, sheet: Color) -> some View {
        HStack(spacing: 7) {
            Text(text).lineLimit(1)
            Image(systemName: icon).font(.system(size: 11, weight: .bold))
        }
        .font(.system(size: 15, weight: .medium))
        .foregroundStyle(ink)
        .padding(.horizontal, 14)
        .frame(minHeight: 36)
        .background(Capsule().fill(sheet))
        .contentShape(Capsule())
    }
}
