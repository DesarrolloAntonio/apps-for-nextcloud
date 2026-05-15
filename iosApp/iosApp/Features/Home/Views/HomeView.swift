import SwiftUI

/// Home screen with grid of available Nextcloud apps
struct HomeView: View {
    @EnvironmentObject private var authManager: AuthManager
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var selectedApp: NextcloudApp?
    @State private var showSettings = false

    /// Adaptive grid columns: more columns on iPad, 2 fixed on iPhone
    private var columns: [GridItem] {
        // Use adaptive layout like Android's GridCells.Adaptive(minSize = 160.dp)
        [GridItem(.adaptive(minimum: 160), spacing: 16)]
    }

    var body: some View {
        // iPad: Use fullScreenCover for apps to avoid nested navigation
        // iPhone: Use NavigationStack with push navigation
        if horizontalSizeClass == .regular && selectedApp == .deck {
            // iPad: Present DeckSplitView directly with custom back action
            DeckSplitView(onDismiss: { selectedApp = nil })
        } else if horizontalSizeClass == .regular && selectedApp == .news {
            // iPad: Present NewsRootView directly with custom back action
            NewsRootView(onDismiss: { selectedApp = nil })
        } else if horizontalSizeClass == .regular && selectedApp == .bookmarks {
            // iPad: Present BookmarksSplitView directly with custom back action
            BookmarksSplitView(onDismiss: { selectedApp = nil })
        } else if horizontalSizeClass == .regular && selectedApp == .notes {
            // iPad: Present NotesSplitView directly with custom back action
            NotesSplitView(onDismiss: { selectedApp = nil })
        } else {
            NavigationStack {
                ZStack {
                    // Background gradient
                    LinearGradient(
                        colors: [
                            Color.nextcloudBlue.opacity(0.1),
                            Color(.systemBackground)
                        ],
                        startPoint: .top,
                        endPoint: .center
                    )
                    .ignoresSafeArea()

                    ScrollView {
                        VStack(alignment: .leading, spacing: 0) {
                            // Welcome section
                            welcomeSection
                                .padding(.horizontal, 24)
                                .padding(.top, 8)
                                .padding(.bottom, 32)

                            // Apps grid - Available apps + Coming Soon card
                            LazyVGrid(columns: columns, spacing: 16) {
                                // Deck - Available
                                AppCard(app: .deck) {
                                    selectedApp = .deck
                                }

                                // Bookmarks - Available
                                AppCard(app: .bookmarks) {
                                    selectedApp = .bookmarks
                                }

                                // News - Available
                                AppCard(app: .news) {
                                    selectedApp = .news
                                }

                                // Notes - Available
                                AppCard(app: .notes) {
                                    selectedApp = .notes
                                }

                                // Coming Soon placeholder
                                ComingSoonCard()
                            }
                            .padding(.horizontal, 20)
                            .padding(.bottom, 20)
                        }
                    }
                }
                .toolbarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .principal) {
                        // Icon + title centered
                        HStack(spacing: 12) {
                            Image(systemName: "square.grid.2x2.fill")
                                .font(.system(size: 18))
                                .foregroundStyle(Color.nextcloudBlue)
                                .frame(width: 32, height: 32)
                                .background(Color.nextcloudBlue.opacity(0.1))
                                .clipShape(Circle())

                            Text("Nextcloud Apps")
                                .font(.headline)
                                .fontWeight(.bold)
                        }
                    }
                    ToolbarItem(placement: .topBarTrailing) {
                        Button {
                            showSettings = true
                        } label: {
                            Image(systemName: "gearshape")
                                .foregroundStyle(.primary)
                        }
                    }
                }
                .navigationDestination(item: $selectedApp) { app in
                    destinationView(for: app)
                }
                .sheet(isPresented: $showSettings) {
                    NavigationStack {
                        SettingsFullView()
                            .toolbar {
                                ToolbarItem(placement: .topBarTrailing) {
                                    Button("Done") {
                                        showSettings = false
                                    }
                                }
                            }
                    }
                    .presentationCornerRadius(24)
                }
            }
        }
    }

    // MARK: - Welcome Section

    private var welcomeSection: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("Welcome back!")
                .font(.title)
                .fontWeight(.bold)

            Text("Choose an app to get started")
                .font(.body)
                .foregroundStyle(.secondary)
        }
    }

    // MARK: - Navigation Destinations

    @ViewBuilder
    private func destinationView(for app: NextcloudApp) -> some View {
        switch app {
        case .deck:
            // Use DeckRootView which automatically switches between iPhone/iPad layouts
            DeckRootView()
        case .news:
            // Use NewsRootView for News app
            NewsRootView()
        case .bookmarks:
            BookmarksRootView()
        case .notes:
            NotesRootView()
        default:
            Text("\(app.displayName) coming soon")
        }
    }
}

// MARK: - App Card

struct AppCard: View {
    let app: NextcloudApp
    let onTap: () -> Void

    @State private var isPressed = false

    var body: some View {
        Button {
            if app.isAvailable {
                onTap()
            }
        } label: {
            VStack(alignment: .leading, spacing: 0) {
                // Icon
                Image(systemName: app.isAvailable ? app.iconFilled : app.icon)
                    .font(.system(size: 28))
                    .foregroundStyle(app.isAvailable ? Color.nextcloudBlue : .secondary.opacity(0.5))
                    .frame(maxWidth: .infinity, alignment: .leading)

                Spacer()

                // Title and description
                VStack(alignment: .leading, spacing: 2) {
                    Text(app.displayName)
                        .font(.subheadline)
                        .fontWeight(.semibold)
                        .foregroundStyle(.primary)

                    Text(app.isComingSoon ? "Coming soon" : app.description)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            .padding(16)
            .frame(height: 140)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                RoundedRectangle(cornerRadius: 20)
                    .fill(app.isAvailable
                        ? Color.nextcloudBlue.opacity(0.08)
                        : Color(.systemGray6))
            )
            .overlay(alignment: .topTrailing) {
                if app.isComingSoon {
                    Text("SOON")
                        .font(.system(size: 9, weight: .bold))
                        .foregroundStyle(.white)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color.orange.opacity(0.9))
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                        .padding(8)
                }
            }
        }
        .buttonStyle(ScaleButtonStyle())
        .disabled(!app.isAvailable)
    }
}

// MARK: - Coming Soon Card

struct ComingSoonCard: View {
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            // Icon
            Image(systemName: "ellipsis.circle")
                .font(.system(size: 28))
                .foregroundStyle(.secondary.opacity(0.5))
                .frame(maxWidth: .infinity, alignment: .leading)

            Spacer()

            // Title and description
            VStack(alignment: .leading, spacing: 2) {
                Text("More Apps")
                    .font(.subheadline)
                    .fontWeight(.semibold)
                    .foregroundStyle(.primary)

                Text("Coming soon...")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
        }
        .padding(16)
        .frame(height: 140)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            RoundedRectangle(cornerRadius: 20)
                .fill(Color(.systemGray6))
        )
        .overlay(alignment: .topTrailing) {
            Text("SOON")
                .font(.system(size: 9, weight: .bold))
                .foregroundStyle(.white)
                .padding(.horizontal, 8)
                .padding(.vertical, 4)
                .background(Color.orange.opacity(0.9))
                .clipShape(RoundedRectangle(cornerRadius: 8))
                .padding(8)
        }
    }
}

// MARK: - Scale Button Style

struct ScaleButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.95 : 1.0)
            .animation(.spring(response: 0.3, dampingFraction: 0.6), value: configuration.isPressed)
    }
}

