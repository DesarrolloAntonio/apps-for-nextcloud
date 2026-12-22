import SwiftUI

/// The sheet's state: what is shared, where to and how. Same behaviour as the three Android sheets:
/// the last destination used comes selected, "New" / "Add to" in Deck and Notes, and the page title
/// if only a URL arrives.
@MainActor
final class ShareSheetModel: ObservableObject {
    let shared: SharedContent
    let destinations: ShareStore.Destinations?
    let targets: [ShareStore.Target]

    @Published var target: ShareStore.Target
    @Published var appending = false
    @Published var title: String
    @Published var text: String
    @Published var boardId: Int?
    @Published var stackId: Int?
    @Published var cardId: Int?
    @Published var category: String
    @Published var noteId: Int?
    @Published var folderId: Int
    @Published var error: String?

    private var titleEdited = false

    init(shared: SharedContent, destinations: ShareStore.Destinations?) {
        self.shared = shared
        self.destinations = destinations
        targets = ShareStore.Target.allCases.filter(ShareStore.isEnabled)
        let lastTarget = ShareStore.lastString("target").flatMap(ShareStore.Target.init(rawValue:))
        // Without a URL there is no possible bookmark: it opens on the next active destination.
        let usable = targets.filter { $0 != .bookmarks || shared.url != nil }
        target = lastTarget.flatMap { usable.contains($0) ? $0 : nil } ?? usable.first ?? .notes
        title = shared.suggestedTitle
        text = shared.body

        let boards = destinations?.boards ?? []
        boardId = ShareStore.lastInt("deck.board").flatMap { id in boards.contains { $0.id == id } ? id : nil }
            ?? boards.first?.id
        let categories = destinations?.categories ?? []
        category = ShareStore.lastString("notes.category").flatMap { categories.contains($0) ? $0 : nil } ?? ""
        let folders = destinations?.folders ?? []
        folderId = ShareStore.lastInt("bookmarks.folder").flatMap { id in folders.contains { $0.id == id } ? id : nil }
            ?? -1
        stackId = nil
        selectStack(preferred: ShareStore.lastInt("deck.stack"))
        selectNote()

        if shared.subject == nil, shared.textWithoutURL.isEmpty, let url = shared.url {
            Task {
                guard let fetched = await LinkTitle.fetch(url), !titleEdited else { return }
                title = fetched
            }
        }
    }

    // MARK: - Lists

    var board: ShareStore.Board? { destinations?.boards.first { $0.id == boardId } }
    var stacks: [ShareStore.Stack] { board?.stacks ?? [] }
    var cards: [ShareStore.Ref] { stacks.first { $0.id == stackId }?.cards ?? [] }
    var notesInCategory: [ShareStore.NoteRef] { destinations?.notes.filter { $0.category == category } ?? [] }

    func titleChanged() { titleEdited = true }

    func boardChanged() {
        selectStack(preferred: nil)
    }

    func stackChanged() {
        cardId = cards.first?.id
    }

    func categoryChanged() {
        selectNote()
    }

    private func selectStack(preferred: Int?) {
        stackId = preferred.flatMap { id in stacks.contains { $0.id == id } ? id : nil } ?? stacks.first?.id
        cardId = cards.first?.id
    }

    private func selectNote() {
        noteId = notesInCategory.first?.id
    }

    // MARK: - Save

    var supportsAppend: Bool { target == .deck || target == .notes }

    var canSave: Bool {
        guard destinations != nil else { return false }
        switch target {
        case .deck:
            return appending
                ? cardId != nil && !text.trimmed.isEmpty
                : stackId != nil && !title.trimmed.isEmpty
        case .notes:
            return appending ? noteId != nil && !text.trimmed.isEmpty : !(title.trimmed.isEmpty && text.trimmed.isEmpty)
        case .bookmarks:
            return shared.url != nil
        }
    }

    /// Leaves it in the App Group queue; the app uploads it when it returns to the foreground.
    func save() -> Bool {
        guard let destinations, canSave else { return false }
        let append = supportsAppend && appending
        var item = ShareStore.QueueItem(account: destinations.account, target: target.rawValue)
        item.append = append
        switch target {
        case .deck:
            item.title = String(title.trimmed.prefix(255))
            item.text = text
            item.boardId = boardId
            item.stackId = stackId
            item.cardId = append ? cardId : nil
            ShareStore.remember("deck.board", boardId)
            ShareStore.remember("deck.stack", stackId)
        case .notes:
            item.title = title.trimmed
            item.text = text
            item.category = category
            item.noteId = append ? noteId : nil
            ShareStore.remember("notes.category", category)
        case .bookmarks:
            item.url = shared.url
            item.title = title.trimmed
            item.folderId = folderId
            ShareStore.remember("bookmarks.folder", folderId)
        }
        do {
            try ShareStore.enqueue(item)
            ShareStore.remember("target", target.rawValue)
            return true
        } catch {
            self.error = String(localized: "Couldn't save it: \(error.localizedDescription)")
            return false
        }
    }
}

struct ShareSheetView: View {
    @ObservedObject var model: ShareSheetModel
    let onDone: () -> Void
    @State private var saved = false

    var body: some View {
        NavigationStack {
            Group {
                if model.destinations == nil {
                    message(String(localized: "Open Apps for Nextcloud and sign in first. Then you can save from here."))
                } else if model.targets.isEmpty {
                    message(String(localized: "Sharing is turned off for Deck, Notes and Bookmarks. Turn it on in Apps for Nextcloud › Settings."))
                } else if model.shared.isEmpty {
                    message(String(localized: "There's nothing to save."))
                } else if saved {
                    message(String(localized: "Saved. It will upload the next time you open Apps for Nextcloud."), systemImage: "checkmark.circle.fill")
                } else {
                    form
                }
            }
            .navigationTitle("Apps for Nextcloud")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(saved ? "Done" : "Cancel", action: onDone)
                }
                if !saved && model.destinations != nil && !model.targets.isEmpty {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Save") {
                            if model.save() {
                                saved = true
                                // Let the confirmation be read and close on its own.
                                Task {
                                    try? await Task.sleep(for: .seconds(1.2))
                                    onDone()
                                }
                            }
                        }
                        .disabled(!model.canSave)
                        .fontWeight(.semibold)
                    }
                }
            }
        }
    }

    private var form: some View {
        Form {
            // Both pickers together in a single row with no background: in separate sections each one adds its
            // own gap and the fields end up halfway down the screen on iPhone.
            if model.targets.count > 1 || model.supportsAppend {
                Section {
                    VStack(spacing: 10) {
                        if model.targets.count > 1 {
                            Picker("Save to", selection: $model.target) {
                                ForEach(model.targets) { target in
                                    Label(target.title, systemImage: target.systemImage).tag(target)
                                }
                            }
                        }
                        if model.supportsAppend {
                            Picker("Mode", selection: $model.appending) {
                                Text(model.target == .deck ? "New card" : "New note").tag(false)
                                Text(model.target == .deck ? "Add to card" : "Add to note").tag(true)
                            }
                        }
                    }
                    .pickerStyle(.segmented)
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
                }
            }

            switch model.target {
            case .deck: deckSections
            case .notes: notesSections
            case .bookmarks: bookmarkSections
            }

            Section {
            } footer: {
                VStack(alignment: .leading, spacing: 6) {
                    if let error = model.error {
                        Text(error).foregroundStyle(.red)
                    }
                    Text("It's saved on this device and uploads the next time you open Apps for Nextcloud.")
                }
            }
        }
        .listSectionSpacing(.compact)
    }

    // MARK: - Deck

    @ViewBuilder
    private var deckSections: some View {
        Section {
            if !model.appending {
                TextField("Title", text: $model.title)
                    .onChange(of: model.title) { _, _ in model.titleChanged() }
            }
            TextField(model.appending ? "Text to add" : "Description", text: $model.text, axis: .vertical)
                .lineLimit(2...5)
        }
        Section {
            if model.destinations?.boards.isEmpty ?? true {
                Text("No boards you can add cards to. Open Deck in the app once to load them.")
                    .foregroundStyle(.secondary)
            } else {
                Picker("Board", selection: $model.boardId) {
                    ForEach(model.destinations?.boards ?? []) { board in
                        Text(board.title).tag(Optional(board.id))
                    }
                }
                .onChange(of: model.boardId) { _, _ in model.boardChanged() }
                Picker("List", selection: $model.stackId) {
                    ForEach(model.stacks) { stack in
                        Text(stack.title).tag(Optional(stack.id))
                    }
                }
                .onChange(of: model.stackId) { _, _ in model.stackChanged() }
                if model.appending {
                    if model.cards.isEmpty {
                        Text("This list has no cards yet.").foregroundStyle(.secondary)
                    } else {
                        Picker("Card", selection: $model.cardId) {
                            ForEach(model.cards) { card in
                                Text(card.title).tag(Optional(card.id))
                            }
                        }
                    }
                }
            }
        }
    }

    // MARK: - Notes

    @ViewBuilder
    private var notesSections: some View {
        Section {
            if !model.appending {
                TextField("Title", text: $model.title)
                    .onChange(of: model.title) { _, _ in model.titleChanged() }
            }
            TextField(model.appending ? "Text to add" : "Text", text: $model.text, axis: .vertical)
                .lineLimit(2...6)
        }
        Section {
            Picker("Category", selection: $model.category) {
                Text("No category").tag("")
                ForEach(model.destinations?.categories ?? [], id: \.self) { category in
                    Text(category).tag(category)
                }
            }
            .onChange(of: model.category) { _, _ in model.categoryChanged() }
            if model.appending {
                if model.notesInCategory.isEmpty {
                    Text("No notes in this category.").foregroundStyle(.secondary)
                } else {
                    Picker("Note", selection: $model.noteId) {
                        ForEach(model.notesInCategory) { note in
                            Text(note.title.isEmpty ? String(localized: "Untitled") : note.title).tag(Optional(note.id))
                        }
                    }
                }
            }
        }
    }

    // MARK: - Bookmarks

    @ViewBuilder
    private var bookmarkSections: some View {
        Section {
            TextField("Title", text: $model.title)
                .onChange(of: model.title) { _, _ in model.titleChanged() }
            if let url = model.shared.url {
                Text(url)
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
            } else {
                Text("There's no link in what you shared.").foregroundStyle(.secondary)
            }
        }
        Section {
            Picker("Folder", selection: $model.folderId) {
                Text("No folder").tag(-1)
                ForEach(model.destinations?.folders ?? []) { folder in
                    Text(String(repeating: "    ", count: folder.depth) + folder.title).tag(folder.id)
                }
            }
        }
    }

    private func message(_ text: String, systemImage: String = "info.circle") -> some View {
        VStack(spacing: 14) {
            Image(systemName: systemImage)
                .font(.system(size: 36))
                .foregroundStyle(.tint)
            Text(text)
                .multilineTextAlignment(.center)
                .foregroundStyle(.secondary)
        }
        .padding(32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
}
