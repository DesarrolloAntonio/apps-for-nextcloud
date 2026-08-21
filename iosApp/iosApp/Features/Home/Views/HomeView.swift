import SwiftUI

/// Home screen with grid of available Nextcloud apps
struct HomeView: View {
    @EnvironmentObject private var authManager: AuthManager
    /// El color de acento que el usuario elige en Ajustes. Hasta ahora esta pantalla llevaba el
    /// azul de Nextcloud escrito a mano, así que el selector de color no hacía nada aquí —sólo en
    /// News, que sí lo consultaba— y quedaba la sensación de que la Home ignora el tema.
    @EnvironmentObject private var themeManager: ThemeManager
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var selectedApp: NextcloudApp?
    @State private var showSettings = false

    /// Adaptive grid columns: more columns on iPad, 2 fixed on iPhone
    private var columns: [GridItem] {
        // Use adaptive layout like Android's GridCells.Adaptive(minSize = 160.dp)
        [GridItem(.adaptive(minimum: 160), spacing: 16)]
    }

    var body: some View {
        // C9 fix: ONE stable root for every size class. The NavigationStack with
        // the grid is ALWAYS present; the selected app is pushed onto it on iPhone,
        // or presented in a fullScreenCover on iPad (a separate hierarchy, so the
        // iPad NavigationSplitView is not nested inside a NavigationStack). The root
        // no longer swaps by size class, so rotating the iPad no longer tears down
        // and rebuilds the whole tree.
        NavigationStack {
            ZStack {
                // Background gradient
                LinearGradient(
                    colors: [
                        themeManager.accentColor.opacity(0.1),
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
                            .foregroundStyle(themeManager.accentColor)
                            .frame(width: 32, height: 32)
                            .background(themeManager.accentColor.opacity(0.1))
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
                    // Mismo identificador que en Compose (`home_settings`), para que las dos
                    // suites seleccionen igual y no haya que buscar por icono ni por píxeles.
                    .accessibilityIdentifier("home_settings")
                }
            }
            // iPhone (compact): push the selected app onto the home stack.
            .navigationDestination(item: pushBinding) { app in
                appRootView(for: app)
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
                .appEnvironment(themeManager, authManager)
            }
        }
        // iPad (regular): present the app full-screen in its own hierarchy.
        .fullScreenCover(item: coverBinding) { app in
            appRootView(for: app, onDismiss: { selectedApp = nil })
                .appEnvironment(themeManager, authManager)
        }
    }

    // MARK: - Size-class-aware presentation routing

    /// iPhone push: el iPhone SIEMPRE apila la sección en el stack de la Home, en vertical y en
    /// horizontal. Ojo con `horizontalSizeClass` a secas: un Pro Max en horizontal reporta
    /// `.regular` y la sección se reconstruía como cover de iPad al girar. Ver `isPadLayout`.
    /// Compact width pushes the selected app onto the home stack, so every
    /// app (Deck/Bookmarks/News/Notes) slides in from the right. Each app's RootView
    /// renders a plain pushable view on iPhone (no nested NavigationStack of its own).
    private var pushBinding: Binding<NextcloudApp?> {
        Binding(
            get: { isPadLayout(horizontalSizeClass) ? nil : selectedApp },
            set: { selectedApp = $0 }
        )
    }

    /// Cover: iPad presents the app full-screen in its own hierarchy so its
    /// NavigationSplitView is not nested inside the home's NavigationStack.
    private var coverBinding: Binding<NextcloudApp?> {
        Binding(
            get: { isPadLayout(horizontalSizeClass) ? selectedApp : nil },
            set: { selectedApp = $0 }
        )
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

    // MARK: - App presentation

    /// One presentation builder for both iPhone (push) and iPad (cover).
    /// `onDismiss` is only passed for the iPad cover (its custom back button);
    /// on iPhone the home's NavigationStack provides the back action.
    @ViewBuilder
    private func appRootView(for app: NextcloudApp, onDismiss: (() -> Void)? = nil) -> some View {
        switch app {
        case .deck:
            DeckRootView(onDismiss: onDismiss)
        case .news:
            NewsRootView(onDismiss: onDismiss)
        case .bookmarks:
            BookmarksRootView(onDismiss: onDismiss)
        case .notes:
            NotesRootView(onDismiss: onDismiss)
        default:
            Text("\(app.displayName) coming soon")
        }
    }
}

// MARK: - App Card

struct AppCard: View {
    @EnvironmentObject private var themeManager: ThemeManager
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
                    .foregroundStyle(app.isAvailable ? themeManager.accentColor : .secondary.opacity(0.5))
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
                        ? themeManager.accentColor.opacity(0.08)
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
        // Mismo identificador que en Compose (`home_tile_deck`, …). Ver `NextcloudApp.testIdentifier`:
        // este enum es de Swift, no el de Kotlin, aunque se llamen igual.
        .accessibilityIdentifier(app.testIdentifier)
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

