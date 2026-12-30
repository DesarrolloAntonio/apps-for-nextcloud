import SwiftUI

/// Home screen with grid of available Nextcloud apps.
///
/// The look comes from `Core/Theme/MistTheme.swift`. Navigation is native: the `NavigationStack`,
/// the `.toolbar` and its buttons.
struct HomeView: View {
    @EnvironmentObject private var authManager: AuthManager
    /// The accent colour the user picks in Settings. It drives the native bar; the content uses the
    /// Mist tokens instead.
    @EnvironmentObject private var themeManager: ThemeManager
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var colorScheme
    @State private var selectedApp: NextcloudApp?
    /// What a section uses to stay as it is while something is being written in it.
    @StateObject private var layout = PadLayoutHold()
    @State private var showSettings = false

    private static let minTileWidth: CGFloat = 160

    /// The apps and the gap for the ones to come, in two, three or six columns. Two on an iPhone.
    private var tiles: some View {
        ViewThatFits(in: .horizontal) {
            grid(columns: 6)
            grid(columns: 3)
            grid(columns: 2)
        }
    }

    private func grid(columns: Int) -> some View {
        let apps: [NextcloudApp?] = NextcloudApp.allCases + [nil]
        return Grid(horizontalSpacing: MistScheme.tileGap, verticalSpacing: MistScheme.tileGap) {
            ForEach(Array(stride(from: 0, to: apps.count, by: columns)), id: \.self) { start in
                GridRow {
                    ForEach(apps[start..<min(start + columns, apps.count)], id: \.self) { app in
                        Group {
                            if let app {
                                AppCard(app: app) { selectedApp = app }
                            } else {
                                MoreAppsCard()
                            }
                        }
                        // The ideal one is what says whether they fit.
                        .frame(idealWidth: Self.minTileWidth, maxWidth: .infinity)
                    }
                }
            }
        }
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

                        tiles
                            .padding(.horizontal, MistScheme.pad)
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
                    .accessibilityLabel("Settings")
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
        // A section that goes away with something open over it may not say that it has closed.
        .onChange(of: selectedApp) { _, app in
            if app == nil { layout.end() }
        }
    }

    // MARK: - Size-class-aware presentation routing

    /// iPhone push: the iPhone always stacks the section on the Home stack, in portrait and in
    /// landscape, so every app slides in from the right. Each app's RootView renders a plain pushable
    /// view on iPhone (no nested NavigationStack of its own).
    ///
    /// Beware of a bare `horizontalSizeClass`: a Pro Max in landscape reports `.regular` and the
    /// section would be rebuilt as an iPad cover on rotation. See `isPadLayout`.
    private var pushBinding: Binding<NextcloudApp?> {
        Binding(
            get: { layout.isPad(horizontalSizeClass) ? nil : selectedApp },
            set: { selectedApp = $0 }
        )
    }

    /// Cover: iPad presents the app full-screen in its own hierarchy so its
    /// NavigationSplitView is not nested inside the home's NavigationStack.
    private var coverBinding: Binding<NextcloudApp?> {
        Binding(
            get: { layout.isPad(horizontalSizeClass) ? selectedApp : nil },
            // When the iPad window narrows (Split View, 1/3 window) the cover closes because the `get`
            // becomes `nil`, and SwiftUI writes that `nil` here. It is not a user "back" (the cover only
            // closes with its own button, which sets `selectedApp` by hand), so it is ignored: otherwise the
            // open section would be lost, instead of staying open, now stacked. The size class is read from
            // the window because this closure captures the `horizontalSizeClass` from before the change.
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
        case .tripbook:
            TripbookRootView(layout: layout, onDismiss: onDismiss)
        case .tasks:
            TasksRootView(onDismiss: onDismiss)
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

    static let height: CGFloat = 158

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 0) {
                MistAppMark(palette: app.mistPalette, systemImage: app.icon, size: 50)

                Text(app.displayName)
                    .font(.system(size: 17, weight: .semibold))
                    .tracking(-0.43)
                    .foregroundStyle(s.label)
                    .padding(.top, 15)

                Text(app.description)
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
            .frame(height: Self.height, alignment: .topLeading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .mistCard()
        }
        .buttonStyle(ScaleButtonStyle())
        .accessibilityIdentifier(app.testIdentifier)
    }
}

// MARK: - More Apps

/// Dotted tile for "what is not there yet", as big as the others. It has no glass on purpose: it is a marked gap, not
/// one more card, and with glass it would compete with the real apps.
struct MoreAppsCard: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let s = MistScheme.current(colorScheme)
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top) {
                Image(systemName: "ellipsis")
                    .font(.system(size: 20, weight: .bold))
                    .foregroundStyle(s.secondary)
                    .frame(width: 50, height: 50)
                    .background(Circle().fill(s.fieldBg))
                    .accessibilityHidden(true)
                Spacer(minLength: 4)
                Text("SOON")
                    .font(.system(size: 11, weight: .semibold))
                    .tracking(0.5)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 9)
                    .padding(.vertical, 3)
                    .background(Capsule().fill(s.warn))
            }

            Text("More apps")
                .font(.system(size: 17, weight: .semibold))
                .tracking(-0.43)
                .foregroundStyle(s.secondary)
                .padding(.top, 15)

            Text("Files, Talk, Photos…")
                .font(.system(size: 13))
                .foregroundStyle(s.secondary)
                .multilineTextAlignment(.leading)
                .padding(.top, 3)
        }
        .padding(.horizontal, MistScheme.tilePadSide)
        .padding(.top, MistScheme.tilePadTop)
        .padding(.bottom, MistScheme.tilePadBottom)
        .frame(height: AppCard.height, alignment: .topLeading)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay {
            RoundedRectangle(cornerRadius: MistScheme.cardRadius, style: .continuous)
                .strokeBorder(s.separator, style: StrokeStyle(lineWidth: 1, dash: [4, 4]))
        }
        .accessibilityElement(children: .combine)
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
