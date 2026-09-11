import SwiftUI
import ComposeApp

// MARK: - Note List Row

/// Compact list row for a Note. Shows title, content preview, category chip, modified date, favorite toggle.
struct NoteListRow: View {
    @Environment(\.appAccent) private var accent
    let note: Note
    let isSelected: Bool
    let onTap: () -> Void
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void

    /// El color de acento de Ajustes, como en Bookmarks.
    @EnvironmentObject private var themeManager: ThemeManager

    var body: some View {
        Button(action: onTap) {
            HStack(alignment: .top, spacing: 12) {
                // Icono a la izquierda, igual que el favicon de Bookmarks: da un ancla visual fija
                // y alinea el arranque del texto de todas las filas. `text.badge.star` para las
                // favoritas, para que se distingan de un vistazo aunque la estrella de la derecha
                // sea la que se toca.
                Image(systemName: note.favorite ? "text.badge.star" : "note.text")
                    .font(.title2)
                    .foregroundStyle(note.favorite ? Color.yellow : themeManager.accentColor)
                    .frame(width: 48, height: 48)
                    .background((note.favorite ? Color.yellow : themeManager.accentColor).opacity(0.14))
                    .clipShape(RoundedRectangle(cornerRadius: 12))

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
                                Capsule().fill(themeManager.accentColor.opacity(0.12))
                            )
                            .foregroundStyle(themeManager.accentColor)
                    }
                    Spacer()
                    Text(NoteContentUtils.formatTimestamp(note.modified))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                }
            }
            // Mismo lenguaje que Bookmarks: tarjeta con material y una sombra suave, para que cada
            // nota sea un objeto con bordes propios. El material se adapta solo a claro y oscuro,
            // que es lo que fallaba con `systemBackground` —negro puro sobre casi negro—.
            //
            // La marca de SELECCIÓN sustituye al material en vez de superponerse: en el iPad es lo
            // único que dice qué nota estás viendo en el otro panel, y tiene que ganar.
            .padding(.vertical, 15)
            .padding(.horizontal, 16)
            // Cristal de Mist. La marca de selección sigue sustituyendo al material, no
            // superponiéndose: en el iPad es lo único que dice qué nota estás viendo.
            .background {
                if isSelected {
                    RoundedRectangle(cornerRadius: 26, style: .continuous)
                        .fill(accent.opacity(0.16))
                }
            }
            .modifier(NoteCardSurface(isSelected: isSelected, radius: 26))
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
    @Environment(\.appAccent) private var accent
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
                                Capsule().fill(accent.opacity(0.12))
                            )
                            .foregroundStyle(.tint)
                    }
                    Spacer()
                    Text(NoteContentUtils.formatTimestamp(note.modified))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }
            .padding(15)
            .frame(maxWidth: .infinity, minHeight: 160, alignment: .topLeading)
            // La rejilla SÍ necesita tarjeta —si no, no se sabe dónde acaba cada nota—, y en Mist
            // esa tarjeta es la de cristal.
            .background {
                if isSelected {
                    RoundedRectangle(cornerRadius: 26, style: .continuous)
                        .fill(accent.opacity(0.16))
                }
            }
            .modifier(NoteCardSurface(isSelected: isSelected, radius: 26))
            .overlay {
                RoundedRectangle(cornerRadius: 26, style: .continuous)
                    .strokeBorder(isSelected ? accent : Color.clear, lineWidth: 1.5)
            }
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
    ///
    /// Gemelo de `stripMarkdown` en `NoteCard.kt` (androidMain). Si tocas una, toca la otra: hay
    /// tests del lado Android en `StripMarkdownTest`.
    static func preview(of content: String) -> String {
        var s = content
        let patterns: [(String, String)] = [
            // Vallas de bloque de código: fuera; el código se queda.
            ("(?m)^```.*$", ""),
            ("(?m)^#{1,6}\\s+", ""),
            // Casillas de tarea ANTES que las viñetas, o queda un "[ ]" suelto.
            ("(?m)^\\s*[-*+]\\s+\\[[ xX]\\]\\s*", ""),
            ("(?m)^\\s*[-*+]\\s+", ""),
            ("(?m)^\\s*\\d+\\.\\s+", ""),
            ("(?m)^\\s*>\\s?", ""),
            // Tablas: la fila separadora no dice nada; en las demás las tuberías pasan a espacios.
            // Sin esto el resumen salía "… | a | b | |---|---| | 1 | 2 | …".
            ("(?m)^\\s*\\|?[\\s:|-]*-[\\s:|-]*\\|?\\s*$", ""),
            ("(?m)^\\s*\\|(.*)\\|\\s*$", "$1"),
            ("\\|", " "),
            ("!?\\[([^\\]]*)\\]\\([^)]*\\)", "$1"),
            ("\\*\\*(.+?)\\*\\*", "$1"),
            ("\\*(.+?)\\*", "$1"),
            ("~~(.+?)~~", "$1"),
            ("`+([^`]*)`+", "$1"),
            // El guion bajo sólo marca énfasis FUERA de una palabra. La regla vieja
            // (`_{1,3}([^_]+)_{1,3}`) se comía los de dentro y `OFFLINE_EDIT_BACK` se pintaba
            // `OFFLINEEDITBACK` (medido en device el 2026-09-02). CommonMark tampoco admite el
            // énfasis intrapalabra con `_`.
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


// MARK: - Superficie de la nota

/// Aplica el cristal de Mist **sólo cuando la nota no está seleccionada**: la lámina del acento
/// tiene que ganarle al material, no mezclarse con él.
private struct NoteCardSurface: ViewModifier {
    let isSelected: Bool
    let radius: CGFloat

    func body(content: Content) -> some View {
        if isSelected {
            content.clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
        } else {
            content.mistCard(radius: radius)
        }
    }
}
