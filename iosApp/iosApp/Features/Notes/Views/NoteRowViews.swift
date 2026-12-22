import SwiftUI
import ComposeApp

// MARK: - Note List Row

/// Compact list row for a Note. Shows title, content preview, category chip, modified date, favorite toggle.
struct NoteListRow: View {
    @Environment(\.appAccent) private var accent
    let note: Note
    let onTap: () -> Void
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void
    /// Not uploaded to the server yet.
    var isPending: Bool = false
    /// The note has a sync conflict, and the row says so, as on Android.
    var hasConflict: Bool = false

    /// Separates it from the row above inside the group. It goes on TOP, as in `BookmarkListRow`, so
    /// the first row doesn't leave a line stuck to the rounded edge.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let tint = note.favorite ? Color.yellow : accent
        return Button(action: onTap) {
            // Same anatomy as the Bookmarks row: a 40 pt plate on the left, a 15 pt semibold title, a
            // metadata line and the ⋯ with its 44 pt target. All notes live in ONE group with hairlines
            // rather than each being a loose card with space around it.
            HStack(alignment: .top, spacing: 16) {
                // `text.badge.star` for favourites: they stand out at a glance even though the star you tap
                // is the one on the right.
                Image(systemName: note.favorite ? "text.badge.star" : "note.text")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(tint)
                    .frame(width: 40, height: 40)
                    .background {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(tint.opacity(s.isDark ? 0.22 : 0.14))
                    }

                VStack(alignment: .leading, spacing: 0) {
                    Text(note.title.isEmpty ? String(localized: "Untitled") : note.title)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(s.label)
                        .lineLimit(1)

                    let preview = NoteContentUtils.preview(of: note.content)
                    if !preview.isEmpty {
                        Text(preview)
                            .font(.system(size: 13))
                            .foregroundStyle(s.secondary)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                            .padding(.top, 3)
                    }

                    HStack(spacing: 8) {
                        if hasConflict {
                            MistChip(String(localized: "Conflict"), accent: .coral)
                        } else if isPending {
                            MistChip(String(localized: "Pending"), accent: .gold)
                        }
                        if note.readonly {
                            MistChip(String(localized: "Read-only"), accent: .sky)
                        }
                        MistMetaLine(parts: [note.category, NoteContentUtils.formatTimestamp(note.modified)])
                    }
                    .padding(.top, 6)
                }

                Spacer(minLength: 4)

                Button(action: onToggleFavorite) {
                    Image(systemName: note.favorite ? "star.fill" : "star")
                        .font(.system(size: 15))
                        .foregroundStyle(note.favorite ? Color.yellow : s.tertiary)
                        .frame(width: 32, height: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(note.favorite ? "Remove favorite" : "Add favorite")

                noteMenu
            }
            .padding(.vertical, 13)
            .padding(.leading, 18)
            .padding(.trailing, 4)
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .overlay(alignment: .top) {
                if showsTopSeparator {
                    Rectangle()
                        .fill(s.separator)
                        .frame(height: 0.5)
                        .padding(.leading, 74)
                }
            }
        }
        .buttonStyle(.plain)
    }

    private var noteMenu: some View {
        Menu {
            NoteActions(note: note, onToggleFavorite: onToggleFavorite, onEdit: onEdit,
                        onDelete: onDelete, onChangeCategory: onChangeCategory)
        } label: {
            Image(systemName: "ellipsis")
                .foregroundStyle(MistScheme.current(colorScheme).tertiary)
                // 44 pt target, as in Bookmarks: the glyph alone is hard to hit with a finger.
                .frame(width: 44, height: 44)
                .contentShape(Rectangle())
        }
    }
}

// MARK: - Note Grid Card

/// Card-style grid row for a Note. Slightly larger preview area.
struct NoteGridCard: View {
    @Environment(\.appAccent) private var accent
    let note: Note
    let onTap: () -> Void
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void
    /// Not uploaded to the server yet.
    var isPending: Bool = false
    /// The note has a sync conflict, and the card says so, as on Android.
    var hasConflict: Bool = false

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 8) {
                HStack(alignment: .top, spacing: 6) {
                    Text(note.title.isEmpty ? String(localized: "Untitled") : note.title)
                        .font(.headline)
                        .lineLimit(2)
                        .foregroundStyle(.primary)

                    Spacer()

                    Button(action: onToggleFavorite) {
                        Image(systemName: note.favorite ? "star.fill" : "star")
                            .foregroundStyle(note.favorite ? .yellow : .secondary)
                    }
                    .buttonStyle(.plain)
                }

                let preview = NoteContentUtils.preview(of: note.content)
                if !preview.isEmpty {
                    Text(preview)
                        .font(.callout)
                        .foregroundStyle(.secondary)
                        .lineLimit(5)
                }

                Spacer(minLength: 4)

                HStack {
                    if hasConflict {
                        MistChip(String(localized: "Conflict"), accent: .coral)
                    } else if isPending {
                        MistChip(String(localized: "Pending"), accent: .gold)
                    }
                    if note.readonly {
                        MistChip(String(localized: "Read-only"), accent: .sky)
                    }
                    if !note.category.isEmpty {
                        // A single line: in the narrow iPhone column a long category would break in two with a hyphen
                        // inside the capsule.
                        Text(note.category)
                            .font(.caption2)
                            .fontWeight(.medium)
                            .lineLimit(1)
                            .truncationMode(.middle)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(
                                Capsule().fill(accent.opacity(0.12))
                            )
                            .foregroundStyle(.tint)
                    }
                    Spacer()
                    Text(NoteContentUtils.formatTimestamp(note.modified))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .fixedSize()
                }
            }
            .padding(15)
            .frame(maxWidth: .infinity, minHeight: 160, alignment: .topLeading)
            // The grid DOES need a card (otherwise you can't tell where each note ends), and in Mist that
            // card is the glass one.
            .mistCard(radius: 26)
        }
        .buttonStyle(.plain)
        .contextMenu {
            NoteActions(note: note, onToggleFavorite: onToggleFavorite, onEdit: onEdit,
                        onDelete: onDelete, onChangeCategory: onChangeCategory)
        }
    }
}

// MARK: - Actions

/// The menu of a note, the same for the row and the card.
private struct NoteActions: View {
    let note: Note
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void

    var body: some View {
        // Without write permission the server rejects these, and what was typed would be lost.
        if !note.readonly {
            Button { onEdit() } label: { SwiftUI.Label("Edit", systemImage: "pencil") }
            Button { onChangeCategory() } label: { SwiftUI.Label("Change category", systemImage: "tag") }
        }
        Button { onToggleFavorite() } label: {
            SwiftUI.Label(
                note.favorite ? "Remove favorite" : "Add favorite",
                systemImage: note.favorite ? "star.slash" : "star"
            )
        }
        if !note.readonly {
            Divider()
            Button(role: .destructive) { onDelete() } label: {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
        }
    }
}

// MARK: - Helpers

enum NoteContentUtils {
    /// Strips common markdown for a clean text preview.
    ///
    /// Twin of `stripMarkdown` in `NoteCard.kt` (androidMain). If you change one, change the other:
    /// the Android side has tests in `StripMarkdownTest`.
    static func preview(of content: String) -> String {
        var s = content
        let patterns: [(String, String)] = [
            // Code block fences: removed; the code stays.
            ("(?m)^```.*$", ""),
            ("(?m)^#{1,6}\\s+", ""),
            // Task checkboxes BEFORE bullets, or a stray "[ ]" is left.
            ("(?m)^\\s*[-*+]\\s+\\[[ xX]\\]\\s*", ""),
            ("(?m)^\\s*[-*+]\\s+", ""),
            ("(?m)^\\s*\\d+\\.\\s+", ""),
            ("(?m)^\\s*>\\s?", ""),
            // Tables: the separator row says nothing; in the other rows the pipes become spaces. Without
            // this the summary would read "… | a | b | |---|---| | 1 | 2 | …".
            ("(?m)^\\s*\\|?[\\s:|-]*-[\\s:|-]*\\|?\\s*$", ""),
            ("(?m)^\\s*\\|(.*)\\|\\s*$", "$1"),
            ("\\|", " "),
            ("!?\\[([^\\]]*)\\]\\([^)]*\\)", "$1"),
            ("\\*\\*(.+?)\\*\\*", "$1"),
            ("\\*(.+?)\\*", "$1"),
            ("~~(.+?)~~", "$1"),
            ("`+([^`]*)`+", "$1"),
            // An underscore only marks emphasis OUTSIDE a word, as in CommonMark: matching the inner ones
            // would turn `SOME_LONG_NAME` into `SOMELONGNAME`.
            ("(?<![\\p{L}\\p{N}_])__(.+?)__(?![\\p{L}\\p{N}_])", "$1"),
            ("(?<![\\p{L}\\p{N}_])_(.+?)_(?![\\p{L}\\p{N}_])", "$1")
        ]
        for (pattern, replacement) in patterns {
            s = s.replacingOccurrences(of: pattern, with: replacement, options: .regularExpression)
        }
        // Collapse repeated whitespace
        s = s.replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
        s = s.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.count > 200 {
            return String(s.prefix(200)) + "…"
        }
        return s
    }

    /// Format Unix epoch seconds → "Jan 5, 2026" or relative-ish string.
    static func formatTimestamp(_ epochSeconds: Int64) -> String {
        guard epochSeconds > 0 else { return "" }
        let date = Date(timeIntervalSince1970: TimeInterval(epochSeconds))
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .none
        return formatter.string(from: date)
    }
}
