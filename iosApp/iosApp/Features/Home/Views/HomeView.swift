import SwiftUI

/// Home screen with grid of available Nextcloud apps.
///
/// "Mist" redesign: lavender background with colour blobs, glass cards and large radii, all in
/// `Core/Theme/MistTheme.swift`.
/// **Navigation stays native**: the `NavigationStack`, the `.toolbar` and its buttons are not
/// touched by the redesign.
struct HomeView: View {
    @EnvironmentObject private var authManager: AuthManager
    /// The accent colour the user picks in Settings. It still drives the native bar; the content uses
    /// the Mist tokens instead.
    @EnvironmentObject private var themeManager: ThemeManager
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme
    @State private var selectedApp: NextcloudApp?
    @State private var showSettings = false

    /// Adaptive grid columns: 2 on iPhone, more on iPad. The gap is the design's `tileGap`.
    private var columns: [GridItem] {
        [GridItem(.adaptive(minimum: 160), spacing: MistScheme.tileGap)]
    }

    var body: some View {
        // ONE stable root for every size class. The NavigationStack with
        // the grid is ALWAYS present; the selected app is pushed onto it on iPhone,
        // or presented in a fullScreenCover on iPad (a separate hierarchy, so the
        // iPad NavigationSplitView is not nested inside a NavigationStack). The root
        // does not swap by size class, so rotating the iPad does not tear down
        // and rebuild the whole tree.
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

                        // "More apps" goes full width below the grid, not as one more cell: in the design it is a
                        // dotted row, not an app card.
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
                    // Same identifier as in Compose (`home_settings`), so both suites select the same way and
                    // there is no need to search by icon or by pixels.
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

    /// iPhone push: the iPhone ALWAYS stacks the section on the Home stack, in portrait and in
    /// landscape. Beware of a bare `horizontalSizeClass`: a Pro Max in landscape reports `.regular`
    /// and the section would be rebuilt as an iPad cover on rotation. See `isPadLayout`.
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
            // When the iPad window narrows (Split View, 1/3 window) the cover closes because the `get`
            // becomes `nil`, and SwiftUI would write that `nil` here: the open section was lost and you ended up
            // back on Home. That `nil` is not a user "back" (the cover only closes with its own button, which
            // sets `selectedApp` by hand), so it is ignored and the section stays open, now stacked. The size
            // class is read from the window, not from `horizontalSizeClass`: this closure captures the value from
            // before the change (still `.regular`).
            set: { newValue in
                if newValue == nil && Self.keyWindowIsCompact() { return }
                selectedApp = newValue
            }
        )
    }

    /// Horizontal size class of the window right now (UIKit, not the captured environment).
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

/// Glass app tile: round mark with the app colour heavily diluted, name and description. The
/// height is fixed so the two columns line up even if one description takes one line and the other
/// two.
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
        // Same identifier as in Compose (`home_tile_deck`, …). See `NextcloudApp.testIdentifier`:
        // this enum is the Swift one, not the Kotlin one, even though they share a name.
        .accessibilityIdentifier(app.testIdentifier)
        .disabled(!app.isAvailable)
    }
}

// MARK: - More Apps

/// Dotted row for "what is not there yet". It has no glass on purpose: in the design it is a marked
/// gap, not one more card, and with glass it would compete with the four real apps.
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
