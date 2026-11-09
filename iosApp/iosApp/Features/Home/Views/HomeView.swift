import SwiftUI

/// Home screen with grid of available Nextcloud apps.
///
/// Rediseño «Mist» (lienzo `Estilo E - Mist` de Claude Design): fondo lavanda con manchas de
/// color, tarjetas de cristal y radios grandes — todo en `Core/Theme/MistTheme.swift`.
/// **La navegación se queda nativa**: la `NavigationStack`, el `.toolbar` y sus botones no los
/// toca el rediseño.
struct HomeView: View {
    @EnvironmentObject private var authManager: AuthManager
    /// El color de acento que el usuario elige en Ajustes. Sigue mandando en la barra nativa; el
    /// contenido, en cambio, va con los tokens de Mist.
    @EnvironmentObject private var themeManager: ThemeManager
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme
    @State private var selectedApp: NextcloudApp?
    @State private var showSettings = false

    /// Adaptive grid columns: 2 en iPhone, más en iPad. El hueco es el `tileGap` del lienzo.
    private var columns: [GridItem] {
        [GridItem(.adaptive(minimum: 160), spacing: MistScheme.tileGap)]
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
                MistBackground()

                ScrollView {
                    VStack(alignment: .leading, spacing: 0) {
                        welcomeSection
                            .padding(.horizontal, MistScheme.headPad)
                            .padding(.top, 20)
                            .padding(.bottom, 22)

                        LazyVGrid(columns: columns, spacing: MistScheme.tileGap) {
                            AppCard(app: .deck) { selectedApp = .deck }
                            AppCard(app: .bookmarks) { selectedApp = .bookmarks }
                            AppCard(app: .news) { selectedApp = .news }
                            AppCard(app: .notes) { selectedApp = .notes }
                        }
                        .padding(.horizontal, MistScheme.pad)

                        // «More apps» va a ancho completo debajo de la rejilla, no como una celda
                        // más: en el lienzo es una fila punteada, no una tarjeta de app.
                        MoreAppsCard()
                            .padding(.horizontal, MistScheme.pad)
                            .padding(.top, 14)
                            .padding(.bottom, 24)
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

                        Text("Apps for Nextcloud")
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
            // Al estrechar la ventana del iPad (Split View, ventana a 1/3) el cover se cierra
            // porque el `get` pasa a `nil`, y SwiftUI escribía ese `nil` aquí: la sección abierta
            // se perdía y volvías a la Home (iPad A16, 2026-10-07). Ese `nil` no es un «atrás» del
            // usuario —el cover sólo se cierra con su botón, que pone `selectedApp` a mano—, así
            // que se ignora y la sección sigue abierta, ahora apilada. La clase de tamaño se mira
            // en la ventana, no en `horizontalSizeClass`: este cierre lo captura con el valor de
            // antes del cambio (todavía `.regular`).
            set: { newValue in
                if newValue == nil && Self.keyWindowIsCompact() { return }
                selectedApp = newValue
            }
        )
    }

    /// Clase de tamaño horizontal de la ventana en este instante (UIKit, no el entorno capturado).
    private static func keyWindowIsCompact() -> Bool {
        let window = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .flatMap(\.windows)
            .first(where: \.isKeyWindow)
        return window?.traitCollection.horizontalSizeClass == .compact
    }

    // MARK: - Welcome Section

    private var welcomeSection: some View {
        let s = MistScheme.current(colorScheme)
        return VStack(alignment: .leading, spacing: 0) {
            Text("YOUR APPS")
                .font(.system(size: 11, weight: .semibold))
                .tracking(1)
                .foregroundStyle(s.secondary)
                .padding(.bottom, 8)

            Text("Welcome back!")
                .font(.system(size: 35, weight: .bold))
                .tracking(-1.1)
                .foregroundStyle(s.label)

            Text("Choose an app to get started")
                .font(.system(size: 15, weight: .regular))
                .foregroundStyle(s.secondary)
                .padding(.top, 6)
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

/// Baldosa de app en cristal: marca redonda con el color de la app muy diluido, nombre y
/// descripción. El alto es fijo para que las dos columnas casen aunque una descripción ocupe una
/// línea y la otra dos.
struct AppCard: View {
    @Environment(\.colorScheme) private var colorScheme
    let app: NextcloudApp
    let onTap: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button {
            if app.isAvailable {
                onTap()
            }
        } label: {
            VStack(alignment: .leading, spacing: 0) {
                MistAppMark(palette: app.mistPalette, systemImage: app.iconFilled, size: 50)

                Text(app.displayName)
                    .font(.system(size: 17, weight: .semibold))
                    .tracking(-0.43)
                    .foregroundStyle(s.label)
                    .padding(.top, 15)

                Text(app.isComingSoon ? "Coming soon" : app.description)
                    .font(.system(size: 13))
                    .foregroundStyle(s.secondary)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, minHeight: MistScheme.tileDescMinHeight, alignment: .topLeading)
                    .padding(.top, 3)
            }
            .padding(.horizontal, MistScheme.tilePadSide)
            .padding(.top, MistScheme.tilePadTop)
            .padding(.bottom, MistScheme.tilePadBottom)
            .frame(height: 158, alignment: .topLeading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .mistCard()
        }
        .buttonStyle(ScaleButtonStyle())
        // Mismo identificador que en Compose (`home_tile_deck`, …). Ver `NextcloudApp.testIdentifier`:
        // este enum es de Swift, no el de Kotlin, aunque se llamen igual.
        .accessibilityIdentifier(app.testIdentifier)
        .disabled(!app.isAvailable)
    }
}

// MARK: - More Apps

/// Fila punteada de «lo que aún no está». No lleva cristal a propósito: en el lienzo es un hueco
/// marcado, no una tarjeta más, y con cristal competiría con las cuatro apps de verdad.
struct MoreAppsCard: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        HStack(spacing: 14) {
            Image(systemName: "ellipsis")
                .font(.system(size: 18, weight: .bold))
                .foregroundStyle(s.secondary)
                .frame(width: 34, height: 34)
                .background(Circle().fill(s.fieldBg))

            VStack(alignment: .leading, spacing: 1) {
                Text("More apps")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(s.label)
                Text("Files, Talk, Photos…")
                    .font(.system(size: 13))
                    .foregroundStyle(s.secondary)
            }

            Spacer(minLength: 8)

            Text("SOON")
                .font(.system(size: 11, weight: .semibold))
                .tracking(0.5)
                .foregroundStyle(.white)
                .padding(.horizontal, 9)
                .padding(.vertical, 3)
                .background(Capsule().fill(s.warn))
        }
        .padding(.horizontal, 17)
        .padding(.vertical, 13)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay {
            RoundedRectangle(cornerRadius: MistScheme.smallRadius, style: .continuous)
                .strokeBorder(s.separator, style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
        }
    }
}

// MARK: - Scale Button Style

struct ScaleButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.982 : 1.0)
            .animation(.spring(response: 0.3, dampingFraction: 0.6), value: configuration.isPressed)
    }
}
