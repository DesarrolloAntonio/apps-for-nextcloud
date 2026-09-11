import SwiftUI
import ComposeApp

// MARK: - Folder Row View (custom expandable with configurable tap behavior)

struct FolderRowView: View {
    let folder: NewsFolder
    let feeds: [NewsFeed]
    let unreadCount: Int
    /// Whether a search is currently active (changes badge color)
    var isSearching: Bool = false
    /// Function to get display count for a feed (avoids Kotlin Map conversion issues)
    var getDisplayCountForFeed: ((NewsFeed) -> Int)?
    @Binding var isExpanded: Bool
    var isSelected: Bool = false
    /// Currently selected feed (to highlight feeds inside folder)
    var selectedFeed: NewsFeed? = nil
    /// Folder tap behavior from shared ViewModel settings
    var folderTapBehavior: FolderTapBehavior = .entireRow
    var onFolderTap: () -> Void
    var onFeedSelect: (NewsFeed) -> Void
    var onDeleteFolder: (() -> Void)?
    var onDeleteFeed: ((NewsFeed) -> Void)?
    var onRenameFeed: ((NewsFeed) -> Void)?
    var onMoveFeed: ((NewsFeed) -> Void)?

    /// IOS-63: antes leía `ThemeManager.shared`, que además de no ser la instancia `@StateObject`
    /// de la App es una lectura estática: daba el color bueno pero no repintaba al cambiarlo.
    @Environment(\.appAccent) private var accentColor

    /// La separa de la fila de arriba dentro del grupo de cristal.
    var showsTopSeparator: Bool = true

    @Environment(\.colorScheme) private var colorScheme

    /// La carpeta del lienzo (`V4News`, grupo «Folders»): glifo, nombre con «N feeds» debajo, cifra
    /// tonal y un chevron **a la derecha** que gira al desplegar. Los feeds de dentro van debajo,
    /// sangrados, en la misma tarjeta.
    ///
    /// Se deja de usar `DisclosureGroup`: pintaba su propio chevron y su propio sangrado, y no
    /// había forma de que casara con el resto del grupo de cristal.
    var body: some View {
        VStack(spacing: 0) {
            folderRow
            if isExpanded {
                ForEach(Array(feeds.enumerated()), id: \.element.id) { _, feed in
                    Button {
                        onFeedSelect(feed)
                    } label: {
                        nestedFeedRow(feed: feed, isSelected: selectedFeed?.id == feed.id)
                    }
                    .buttonStyle(.plain)
                    .id("feed-\(feed.id)")
                }
            }
        }
    }

    // MARK: - Fila de la carpeta

    private var folderRow: some View {
        let s = MistScheme.current(colorScheme)
        return HStack(spacing: 13) {
            Image(systemName: "folder.fill")
                .font(.system(size: 21))
                .foregroundStyle(accentColor)
                .frame(width: 26)

            VStack(alignment: .leading, spacing: 1) {
                Text(folder.name)
                    .font(.system(size: 17))
                    .foregroundStyle(isSelected ? accentColor.mistInk(dark: s.isDark) : s.label)
                    .lineLimit(1)
                    .truncationMode(.tail)
                Text("\(feeds.count) feed\(feeds.count == 1 ? "" : "s")")
                    .font(.system(size: 13))
                    .foregroundStyle(s.secondary)
            }

            Spacer(minLength: 6)

            if unreadCount > 0 {
                MistCount(value: unreadCount, tint: accentColor)
            }

            expandChevron
        }
        .padding(.leading, 18)
        .padding(.trailing, 10)
        .padding(.vertical, 10)
        .frame(minHeight: 58)
        .background(isSelected ? accentColor.opacity(0.12) : .clear)
        .contentShape(Rectangle())
        .onTapGesture {
            // Los dos comportamientos del ajuste «Folder tap»:
            //  - fila entera → despliega;
            //  - sólo chevron → la fila abre los artículos de la carpeta y despliega el chevron.
            switch folderTapBehavior {
            case .entireRow: withAnimation(.easeInOut(duration: 0.2)) { isExpanded.toggle() }
            case .chevronOnly: onFolderTap()
            }
        }
        // Antes, en modo «fila entera», abrir los artículos era una pulsación larga que no se veía
        // en ningún sitio. Ahora la pulsación larga es el menú nativo, y «Open articles» es su
        // primera entrada: la misma acción, pero se descubre.
        .contextMenu {
            Button { onFolderTap() } label: {
                SwiftUI.Label("Open articles", systemImage: "list.bullet.rectangle")
            }
            if let onDeleteFolder {
                Divider()
                Button(role: .destructive) { onDeleteFolder() } label: {
                    SwiftUI.Label("Delete folder", systemImage: "trash")
                }
            }
        }
        .overlay(alignment: .top) {
            if showsTopSeparator {
                Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 57)
            }
        }
    }

    private var expandChevron: some View {
        Image(systemName: "chevron.right")
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(MistScheme.current(colorScheme).tertiary)
            .rotationEffect(.degrees(isExpanded ? 90 : 0))
            .animation(.easeInOut(duration: 0.2), value: isExpanded)
            // 36 pt de diana: a 14 pt de glifo era imposible acertar con el dedo.
            .frame(width: 36, height: 36)
            .contentShape(Rectangle())
            .onTapGesture {
                withAnimation(.easeInOut(duration: 0.2)) { isExpanded.toggle() }
            }
    }

    // MARK: - Feed de dentro de la carpeta

    private func nestedFeedRow(feed: NewsFeed, isSelected: Bool) -> some View {
        let s = MistScheme.current(colorScheme)
        // Use the provided function to get display count, or fall back to unread count
        let displayCount = getDisplayCountForFeed?(feed) ?? Int(feed.unreadCount)

        return HStack(spacing: 12) {
            FaviconAsyncImage(url: feed.faviconLink, size: 26, cornerRadius: 13,
                              placeholderIcon: "globe", accentColor: accentColor)

            Text(feed.title)
                .font(.system(size: 15))
                .foregroundStyle(isSelected ? accentColor.mistInk(dark: s.isDark) : s.label)
                .lineLimit(2)
                .multilineTextAlignment(.leading)

            Spacer(minLength: 6)

            if displayCount > 0 {
                Text(displayCount > 999 ? "999+" : "\(displayCount)")
                    .font(.system(size: 13, weight: isSearching ? .semibold : .regular))
                    .foregroundStyle(isSearching ? accentColor.mistInk(dark: s.isDark) : s.secondary)
                    .fixedSize()
            }

            // El ⋯ en el sitio del chevron, igual que en `FeedRowView`.
            if onDeleteFeed != nil || onRenameFeed != nil || onMoveFeed != nil {
                MistMoreMenu { nestedFeedActions(feed) }
            }
        }
        .padding(.leading, 36)
        .padding(.trailing, 10)
        .padding(.vertical, 10)
        .frame(minHeight: 48)
        .background(isSelected ? accentColor.opacity(0.12) : .clear)
        .contentShape(Rectangle())
        .overlay(alignment: .top) {
            Rectangle().fill(s.separator).frame(height: 0.5).padding(.leading, 74)
        }
        .contextMenu { nestedFeedActions(feed) }
    }

    @ViewBuilder
    private func nestedFeedActions(_ feed: NewsFeed) -> some View {
        if let onRenameFeed {
            Button { onRenameFeed(feed) } label: { SwiftUI.Label("Rename", systemImage: "pencil") }
        }
        if let onMoveFeed {
            Button { onMoveFeed(feed) } label: { SwiftUI.Label("Move to folder", systemImage: "folder") }
        }
        if let onDeleteFeed {
            Button(role: .destructive) { onDeleteFeed(feed) } label: {
                SwiftUI.Label("Unsubscribe", systemImage: "trash")
            }
        }
    }
}

// MARK: - Previews

#Preview {
    List {
        Text("FolderRowView Preview - needs mock data")
            .foregroundStyle(.secondary)
    }
}
