import SwiftUI
import ComposeApp

// MARK: - Note List Row

/// Compact list row for a Note. Shows title, content preview, category chip, modified date, favorite toggle.
struct NoteListRow: View {
    let note: Note
    let isSelected: Bool
    let onTap: () -> Void
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 6) {
                HStack(alignment: .top, spacing: 8) {
                    Text(note.title.isEmpty ? "Untitled" : note.title)
                        .font(.subheadline)
                        .fontWeight(.semibold)
                        .lineLimit(1)
                        .foregroundStyle(.primary)

                    Spacer()

                    Button(action: onToggleFavorite) {
                        Image(systemName: note.favorite ? "star.fill" : "star")
                            .font(.subheadline)
                            .foregroundStyle(note.favorite ? .yellow : .secondary)
                    }
                    .buttonStyle(.plain)

                    noteMenu
                }

                let preview = NoteContentUtils.preview(of: note.content)
                if !preview.isEmpty {
                    Text(preview)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }

                HStack(spacing: 8) {
                    if !note.category.isEmpty {
                        Text(note.category)
                            .font(.caption2)
                            .fontWeight(.medium)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(
                                Capsule().fill(Color.nextcloudBlue.opacity(0.12))
                            )
                            .foregroundStyle(Color.nextcloudBlue)
                    }
                    Spacer()
                    Text(NoteContentUtils.formatTimestamp(note.modified))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            // Replicando News: la fila no es una tarjeta, va suelta sobre el degradado y la separa
            // una línea. Iba en `systemBackground`, negro puro en modo oscuro, y sobre el fondo
            // teñido no se distinguía. La marca de SELECCIÓN se queda: en el iPad es lo único que
            // dice qué nota estás viendo en el otro panel.
            .padding(.vertical, 10)
            .padding(.horizontal, 8)
            .background(
                RoundedRectangle(cornerRadius: 10)
                    .fill(isSelected ? Color.nextcloudBlue.opacity(0.16) : Color.clear)
            )
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }

    private var noteMenu: some View {
        Menu {
            Button {
                onEdit()
            } label: {
                SwiftUI.Label("Edit", systemImage: "pencil")
            }

            Button {
                onChangeCategory()
            } label: {
                SwiftUI.Label("Change category", systemImage: "tag")
            }

            Button {
                onToggleFavorite()
            } label: {
                SwiftUI.Label(
                    note.favorite ? "Remove favorite" : "Add favorite",
                    systemImage: note.favorite ? "star.slash" : "star"
                )
            }

            Divider()

            Button(role: .destructive) {
                onDelete()
            } label: {
                SwiftUI.Label("Delete", systemImage: "trash")
            }
        } label: {
            Image(systemName: "ellipsis")
                .foregroundStyle(.secondary)
                .frame(width: 20, height: 20)
        }
    }
}

// MARK: - Note Grid Card

/// Card-style grid row for a Note. Slightly larger preview area.
struct NoteGridCard: View {
    let note: Note
    let isSelected: Bool
    let onTap: () -> Void
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void

    var body: some View {
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 8) {
                HStack(alignment: .top, spacing: 6) {
                    Text(note.title.isEmpty ? "Untitled" : note.title)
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
                    if !note.category.isEmpty {
                        Text(note.category)
                            .font(.caption2)
                            .fontWeight(.medium)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 3)
                            .background(
                                Capsule().fill(Color.nextcloudBlue.opacity(0.12))
                            )
                            .foregroundStyle(Color.nextcloudBlue)
                    }
                    Spacer()
                    Text(NoteContentUtils.formatTimestamp(note.modified))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(14)
            .frame(maxWidth: .infinity, minHeight: 160, alignment: .topLeading)
            // La rejilla SÍ necesita tarjeta —si no, no se sabe dónde acaba cada nota—, pero con
            // material en lugar de `systemBackground`: así levanta del degradado en claro y oscuro.
            .background(
                RoundedRectangle(cornerRadius: 16)
                    .fill(isSelected ? AnyShapeStyle(Color.nextcloudBlue.opacity(0.16)) : AnyShapeStyle(.regularMaterial))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 16)
                    .stroke(isSelected ? Color.nextcloudBlue : Color.clear, lineWidth: 1.5)
            )
        }
        .buttonStyle(.plain)
        .contextMenu {
            Button { onEdit() } label: { SwiftUI.Label("Edit", systemImage: "pencil") }
            Button { onChangeCategory() } label: { SwiftUI.Label("Change category", systemImage: "tag") }
            Button { onToggleFavorite() } label: {
                SwiftUI.Label(
                    note.favorite ? "Remove favorite" : "Add favorite",
                    systemImage: note.favorite ? "star.slash" : "star"
                )
            }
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
    static func preview(of content: String) -> String {
        var s = content
        // Strip headings, bold, italic, strikethrough, code, links, list bullets, blockquotes
        let patterns: [(String, String)] = [
            ("(?m)^#{1,6}\\s+", ""),
            ("\\*{1,3}([^*]+)\\*{1,3}", "$1"),
            ("_{1,3}([^_]+)_{1,3}", "$1"),
            ("~~([^~]+)~~", "$1"),
            ("`{1,3}([^`]+)`{1,3}", "$1"),
            ("\\[([^\\]]+)\\]\\([^)]+\\)", "$1"),
            ("(?m)^[-*+]\\s+", ""),
            ("(?m)^>\\s+", ""),
            ("(?m)^\\d+\\.\\s+", "")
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
