import SwiftUI
import ComposeApp

// MARK: - Feed Row View (similar to BoardRowView in Deck)

struct FeedRowView: View {
    let feed: NewsFeed
    /// Count to display (search result count or unread count)
    var displayCount: Int? = nil
    /// Whether a search is currently active (changes badge color)
    var isSearching: Bool = false
    var isSelected: Bool = false
    var onDelete: (() -> Void)?
    var onRename: (() -> Void)?
    var onMove: (() -> Void)?

    /// IOS-63: antes leía `ThemeManager.shared`, que además de no ser la instancia `@StateObject`
    /// de la App es una lectura estática: daba el color bueno pero no repintaba al cambiarlo.
    @Environment(\.appAccent) private var accentColor

    /// The count to show in the badge
    private var badgeCount: Int {
        displayCount ?? Int(feed.unreadCount)
    }

    /// La separa de la fila de arriba dentro del grupo de cristal.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    /// La fila del lienzo (`V4News`, grupo «Feeds»): miniatura redonda, nombre, cifra y chevron.
    ///
    /// Antes llevaba además la URL debajo del nombre, el contador en píldora y un botón ⋯ — y en
    /// la columna de 240 pt del iPad al nombre le quedaban ~70 pt: «20MINU…». El lienzo no pinta
    /// ninguna de las tres cosas. Las acciones (renombrar, mover, darse de baja) pasan a la
    /// pulsación larga, que es el menú nativo de iOS.
    var body: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 13) {
            FaviconAsyncImage(
                url: feed.faviconLink,
                size: 30,
                cornerRadius: 15,
                placeholderIcon: "globe",
                accentColor: accentColor
            )

            Text(feed.title)
                .font(.system(size: 17))
                .foregroundStyle(isSelected ? accentColor.mistInk(dark: s.isDark) : s.label)
                .lineLimit(2)
                .multilineTextAlignment(.leading)

            Spacer(minLength: 6)

            if badgeCount > 0 {
                // Cifra lisa, como el lienzo. Buscando, en el acento: es lo único que distingue
                // «resultados de búsqueda» de «sin leer», que antes hacía el color de la píldora.
                Text(badgeCount > 999 ? "999+" : "\(badgeCount)")
                    .font(.system(size: 13, weight: isSearching ? .semibold : .regular))
                    .foregroundStyle(isSearching ? accentColor.mistInk(dark: s.isDark) : s.secondary)
                    .fixedSize()
            }

            // El ⋯ en el sitio del chevron: el chevron no decía nada (que un feed se abre al
            // tocarlo ya se sabe) y el menú en pulsación larga no se descubría. Mismo ancho, así
            // que los nombres siguen saliendo enteros. La pulsación larga se queda de atajo.
            if hasActions {
                MistMoreMenu { feedActions }
            }
        }
        .padding(.leading, 18)
        .padding(.trailing, 10)
        .padding(.vertical, 11)
        .frame(minHeight: 52)
        .background(isSelected ? accentColor.opacity(0.12) : .clear)
        .contentShape(Rectangle())
        .overlay(alignment: .top) {
            if showsTopSeparator {
                Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 61)
            }
        }
        .contextMenu { feedActions }
    }

    private var hasActions: Bool { onRename != nil || onMove != nil || onDelete != nil }

    @ViewBuilder
    private var feedActions: some View {
        if let onRename {
            Button { onRename() } label: { SwiftUI.Label("Rename", systemImage: "pencil") }
        }
        if let onMove {
            Button { onMove() } label: { SwiftUI.Label("Move to folder", systemImage: "folder") }
        }
        if let onDelete {
            Button(role: .destructive) { onDelete() } label: {
                // Mismo texto que Android: «Delete feed» sonaba a borrar sólo la fila.
                SwiftUI.Label("Unsubscribe", systemImage: "trash")
            }
        }
    }
}

// MARK: - Previews

#Preview {
    VStack(spacing: 8) {
        // Would need mock data for preview
        Text("FeedRowView Preview")
            .foregroundStyle(.secondary)
    }
    .padding()
}
