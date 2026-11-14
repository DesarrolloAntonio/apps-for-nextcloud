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
    /// Aún no ha subido al servidor.
    var isPending: Bool = false
    /// F9 (QA 2026-11-13): en Android la fila decía «Conflict»; en iOS sólo había el aviso de arriba.
    var hasConflict: Bool = false

    /// El color de acento de Ajustes, como en Bookmarks.
    @EnvironmentObject private var themeManager: ThemeManager

    /// La separa de la fila de arriba dentro del grupo. Va ARRIBA, como en `BookmarkListRow`, para
    /// que la primera fila no deje una línea pegada al borde redondeado.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        let tint = note.favorite ? Color.yellow : themeManager.accentColor
        return Button(action: onTap) {
            // Misma anatomía que la fila de Bookmarks: lámina de 40 a la izquierda, título de 15
            // seminegrita, línea de metadatos y el ⋯ con su diana de 44. Antes cada nota era una
            // tarjeta suelta con aire alrededor; ahora van todas en UN grupo con hairlines.
            HStack(alignment: .top, spacing: 16) {
                // `text.badge.star` para las favoritas: se distinguen de un vistazo aunque la
                // estrella que se toca sea la de la derecha.
                Image(systemName: note.favorite ? "text.badge.star" : "note.text")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(tint)
                    .frame(width: 40, height: 40)
                    .background {
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .fill(tint.opacity(s.isDark ? 0.22 : 0.14))
                    }

                VStack(alignment: .leading, spacing: 0) {
                    Text(note.title.isEmpty ? "Untitled" : note.title)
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
                            MistChip("Conflict", accent: .coral)
                        } else if isPending {
                            MistChip("Pending", accent: .gold)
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
            // En el iPad es lo único que dice qué nota estás viendo en el otro panel.
            .background { if isSelected { Rectangle().fill(accent.opacity(0.16)) } }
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
                .foregroundStyle(MistScheme.current(colorScheme).tertiary)
                // Diana de 44, como en Bookmarks: con 20 había que acertar con la punta del dedo.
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
    let isSelected: Bool
    let onTap: () -> Void
    let onToggleFavorite: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void
    let onChangeCategory: () -> Void
    /// Aún no ha subido al servidor.
    var isPending: Bool = false
    /// F9 (QA 2026-11-13): en Android la fila decía «Conflict»; en iOS sólo había el aviso de arriba.
    var hasConflict: Bool = false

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
                    if hasConflict {
                        MistChip("Conflict", accent: .coral)
                    } else if isPending {
                        MistChip("Pending", accent: .gold)
                    }
                    if !note.category.isEmpty {
                        // Una sola línea: en la columna estrecha del iPhone «QA_IOS_Cat» partía en
                        // dos con guion dentro de la cápsula.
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
