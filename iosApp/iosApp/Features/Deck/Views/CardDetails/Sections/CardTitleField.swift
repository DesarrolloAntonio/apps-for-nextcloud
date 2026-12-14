import SwiftUI
import ComposeApp

/// The card's title, **editable in place**.
///
/// The title used to live only in the navigation bar, so from the card detail you could change the
/// colour, the date and the labels, but not the one thing you most often want to change: its name.
/// Renaming meant going back to the board and finding the ⋯ of the card.
///
/// It saves when "done" is tapped on the keyboard, when focus is lost and when leaving the screen,
/// never on every keystroke: each save is a PUT to the server.
struct CardTitleField: View {
    /// The **raw** title. Not the resolved one: saving the resolved title of a link card would wipe
    /// the URL.
    let title: String
    /// What is shown when it can't be edited (link card or archived).
    let resolvedTitle: String
    let isEditable: Bool
    let onCommit: (String) -> Void

    @State private var draft: String = ""
    @FocusState private var isFocused: Bool

    var body: some View {
        Group {
            if isEditable {
                // `axis: .vertical`: a long title wraps onto several lines. With the single-line `TextField` it
                // was cut off and you had to move the cursor to read all of it.
                TextField("Card title", text: $draft, axis: .vertical)
                    .font(.title3.weight(.semibold))
                    .textInputAutocapitalization(.sentences)
                    .submitLabel(.done)
                    .focused($isFocused)
                    // With `axis: .vertical` Return doesn't trigger `onSubmit`: it inserts a line break. A title
                    // has no line breaks, so Return is treated as "done": removing focus already saves (see
                    // `onChange(of: isFocused)`). It also covers pasted text containing line breaks.
                    .onChange(of: draft) { _, newDraft in
                        guard newDraft.contains(where: \.isNewline) else { return }
                        // Spaces, not deletion: a pasted "one⏎two" must not become "onetwo". The space left by a
                        // trailing Return is trimmed by `commit()`.
                        draft = String(newDraft.map { $0.isNewline ? " " : $0 })
                        isFocused = false
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: 10)
                            .fill(isFocused ? Color(.secondarySystemBackground) : Color.clear)
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 10)
                            .stroke(Color.accentColor.opacity(isFocused ? 0.6 : 0), lineWidth: 1)
                    )
                    .animation(.easeInOut(duration: 0.15), value: isFocused)
                    .padding(.horizontal, -10)
            } else {
                Text(resolvedTitle)
                    .font(.title3.weight(.semibold))
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .onAppear { draft = title }
        // If the card changes from outside (sync, another screen) the field refreshes, except while
        // typing, which would overwrite what was typed.
        .onChange(of: title) { _, newTitle in
            if !isFocused { draft = newTitle }
        }
        .onChange(of: isFocused) { _, focused in
            if !focused { commit() }
        }
        // The system "back" doesn't remove focus before tearing the view down: without this, leaving
        // with the keyboard open swallowed the change.
        .onDisappear { commit() }
    }

    private func commit() {
        let trimmed = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        // The server doesn't accept an empty title: go back to the previous one.
        guard !trimmed.isEmpty else {
            draft = title
            return
        }
        guard trimmed != title else {
            draft = trimmed
            return
        }
        onCommit(trimmed)
    }
}
