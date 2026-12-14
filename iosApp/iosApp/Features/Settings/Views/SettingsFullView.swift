import SwiftUI
import ComposeApp

/// Full settings view with Appearance, Account, and About sections.
///
/// Painted with the **Mist** direction (`Core/Theme/MistTheme.swift` + `MistComponents.swift`).
/// The structure is the same as before: the canvas proposed splitting Appearance into sub-screens and
/// adding a "Blurred bars" switch, and both were dropped. On iOS the bar blur comes from the
/// platform, it is not a setting. The navigation bar and its "Done" button
/// (set by `HomeView`) are native and left alone.
struct SettingsFullView: View {
    @EnvironmentObject private var authManager: AuthManager
    @EnvironmentObject private var themeManager: ThemeManager
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openURL) private var openURL
    @State private var showLogoutAlert = false
    @State private var isLoggingOut = false
    @State private var shareTargets: [ShareStore.Target: Bool] = [:]
    @AppStorage("selectedAccentColor") private var selectedAccentColor: String = "0082c9"

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                MistGroupLabel("Appearance")
                appearanceGroup
                    .padding(.bottom, 26)

                MistGroupLabel("Share from other apps")
                shareGroup
                    .padding(.bottom, 26)

                MistGroupLabel("Account")
                accountGroup
                    .padding(.bottom, 26)

                MistGroupLabel("About")
                aboutGroup
                // Nextcloud's brand guidelines ask to make clear this is not their app; the notice
                // used to be only in the store listing. Same text as Android.
                MistGroupFooter("Apps for Nextcloud is an independent app, not affiliated with or "
                    + "endorsed by Nextcloud GmbH. Nextcloud is a trademark of Nextcloud GmbH.")
            }
            .padding(.top, 12)
            .padding(.bottom, 36)
        }
        .scrollIndicators(.hidden)
        .background(MistBackground())
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.large)
        .alert("Sign Out", isPresented: $showLogoutAlert) {
            Button("Cancel", role: .cancel) { }
            Button("Sign Out", role: .destructive) {
                logout()
            }
        } message: {
            // Same notice as Android when there are changes not yet uploaded.
            if authManager.pendingOfflineChanges > 0 {
                let n = authManager.pendingOfflineChanges
                Text(n == 1
                     ? "You have 1 change made offline that hasn't reached the server yet. Signing out deletes it for good. Connect and let it sync first, or sign out and lose it."
                     : "You have \(n) changes made offline that haven't reached the server yet. Signing out deletes them for good. Connect and let them sync first, or sign out and lose them.")
            } else {
                Text("Are you sure you want to sign out? You will need to log in again to access your data.")
            }
        }
    }

    // MARK: - Appearance

    private var appearanceGroup: some View {
        let s = MistScheme.current(colorScheme)
        return MistGroup {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Theme")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(s.secondary)

                    HStack(spacing: 10) {
                        ForEach(ThemeMode.allCases, id: \.self) { mode in
                            ThemeOptionButton(
                                mode: mode,
                                isSelected: themeManager.themeMode == mode
                            ) {
                                withAnimation(.easeInOut(duration: 0.2)) {
                                    themeManager.themeMode = mode
                                }
                            }
                        }
                    }
                }

                Rectangle()
                    .fill(s.separator)
                    .frame(height: 0.5)

                VStack(alignment: .leading, spacing: 12) {
                    Text("Accent Color")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(s.secondary)

                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 6),
                              spacing: 12) {
                        ForEach(accentColors, id: \.self) { color in
                            accentSwatch(color)
                        }
                    }
                }
            }
            .padding(18)
        }
    }

    private func accentSwatch(_ color: String) -> some View {
        let s = MistScheme.current(colorScheme)
        let isSelected = selectedAccentColor == color
        return Circle()
            .fill(Color(hex: color))
            .frame(width: 40, height: 40)
            .overlay {
                if isSelected {
                    Image(systemName: "checkmark")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(.white)
                }
            }
            .overlay {
                Circle().strokeBorder(isSelected ? s.cardShine : .clear, lineWidth: 2)
            }
            .scaleEffect(isSelected ? 1.1 : 1.0)
            .animation(.spring(response: 0.3), value: selectedAccentColor)
            .onTapGesture {
                withAnimation { selectedAccentColor = color }
            }
    }

    // MARK: - Share

    /// Which destinations the share extension offers. On iOS the app has a single entry in the
    /// system sheet, so this filters what appears inside it (on Android it turns off each
    /// sheet entry).
    private var shareGroup: some View {
        MistGroup {
            ForEach(Array(ShareStore.Target.allCases.enumerated()), id: \.element) { index, target in
                MistRow(title: "Save to \(target.title)",
                        subtitle: shareTargets[target] == false ? "Hidden from the share sheet" : "Shown in the share sheet",
                        systemImage: target.systemImage,
                        accent: .sky,
                        isLast: index == ShareStore.Target.allCases.count - 1) {
                    Toggle("", isOn: Binding(
                        get: { shareTargets[target] ?? true },
                        set: { enabled in
                            ShareStore.setEnabled(target, enabled)
                            shareTargets[target] = enabled
                        }
                    ))
                    .labelsHidden()
                }
            }
        }
        .onAppear {
            shareTargets = Dictionary(uniqueKeysWithValues: ShareStore.Target.allCases.map { ($0, ShareStore.isEnabled($0)) })
        }
    }

    // MARK: - Account

    private var accountGroup: some View {
        let s = MistScheme.current(colorScheme)
        return MistGroup {
            MistRow(title: sessionUsername,
                    subtitle: sessionServerUrl,
                    systemImage: "person.fill",
                    accent: .coral,
                    titleIdentifier: "set_account_user",
                    subtitleIdentifier: "set_account_server") {
                Image(systemName: "checkmark.circle.fill")
                    .font(.system(size: 20))
                    .foregroundStyle(s.ok)
            }

            MistRow(title: "Sign Out",
                    subtitle: "Sign out from your Nextcloud account",
                    systemImage: "rectangle.portrait.and.arrow.right",
                    danger: true,
                    isLast: true,
                    action: { showLogoutAlert = true }) {
                if isLoggingOut {
                    ProgressView()
                } else {
                    MistDisclosure()
                }
            }
            .disabled(isLoggingOut)
        }
    }

    // MARK: - About

    private var aboutGroup: some View {
        MistGroup {
            MistRow(title: "Apps for Nextcloud",
                    subtitle: "Version \(appVersion)",
                    systemImage: "info.circle.fill",
                    accent: .gold,
                    isLast: !AppLinks.shared.hasPrivacyPolicy && !AppLinks.shared.hasHelp
                        && !AppLinks.shared.hasSupportEmail) {
                #if DEBUG
                MistChip("DEBUG", accent: .gold)
                #endif
            }
            // Settings did not link the privacy policy or the help. The same URLs
            // as the login (`AppLinks`, in core/model).
            if AppLinks.shared.hasPrivacyPolicy, let url = URL(string: AppLinks.shared.PRIVACY_POLICY) {
                MistRow(title: "Privacy Policy",
                        systemImage: "hand.raised.fill",
                        accent: .gold,
                        isLast: !AppLinks.shared.hasHelp && !AppLinks.shared.hasSupportEmail,
                        action: { openURL(url) }) {
                    MistDisclosure()
                }
            }
            if AppLinks.shared.hasHelp, let url = URL(string: AppLinks.shared.HELP) {
                MistRow(title: "Help",
                        systemImage: "questionmark.circle.fill",
                        accent: .gold,
                        isLast: !AppLinks.shared.hasSupportEmail,
                        action: { openURL(url) }) {
                    MistDisclosure()
                }
            }
            // Report a problem: the same `mailto:` as Android (`AppLinks.reportProblemMailto`).
            if AppLinks.shared.hasSupportEmail, let url = URL(string: reportProblemMailto) {
                MistRow(title: "Report a problem",
                        subtitle: "Opens an email with your app and device version",
                        systemImage: "ladybug.fill",
                        accent: .gold,
                        isLast: true,
                        action: { openURL(url) }) {
                    MistDisclosure()
                }
            }
        }
    }

    // MARK: - Actions

    private func logout() {
        isLoggingOut = true
        authManager.logout()
    }

    // MARK: - Constants

    private let accentColors = AppColors.accentColorOptions

    private var appVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
    }

    private var reportProblemMailto: String {
        let build = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "?"
        let device = UIDevice.current
        var info = utsname()
        uname(&info)
        let model = withUnsafePointer(to: &info.machine) {
            $0.withMemoryRebound(to: CChar.self, capacity: 1) { String(cString: $0) }
        }
        return AppLinks.shared.reportProblemMailto(
            appVersion: "\(appVersion) (\(build))",
            os: "\(device.systemName) \(device.systemVersion)",
            device: "\(device.model) \(model)"
        )
    }

    private var sessionUsername: String {
        let username = KoinIOSHelperKt.koinHelper.getSessionInfo().username
        return username.isEmpty ? "Logged In" : username
    }

    /// The server **without the scheme**, as on Android (`AccountCard`).
    ///
    /// The whole URL used to be drawn with `.truncationMode(.middle)`, and on an iPhone that gave
    /// `https://cloud....ple.ts.net:8086`: it ate exactly the host, the only thing the user
    /// recognises, to make room for an `https://` that adds nothing. Without the scheme it fits
    /// whole.
    private var sessionServerUrl: String {
        let url = KoinIOSHelperKt.koinHelper.getSessionInfo().baseUrl
        guard !url.isEmpty else { return "Connected to Nextcloud" }
        if url.hasPrefix("https://") { return String(url.dropFirst("https://".count)) }
        if url.hasPrefix("http://") { return String(url.dropFirst("http://".count)) }
        return url
    }
}

// MARK: - Theme Option Button

/// The three theme modes. The canvas has no such control (its Appearance is rows with a
/// switch), so it is dressed with what it does define: `fieldBg` + muted `cardRim`, `tint`
/// on, and the family's large radius.
struct ThemeOptionButton: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.appAccent) private var accent
    let mode: ThemeMode
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: mode.icon)
                    .font(.system(size: 19))
                    .foregroundStyle(isSelected ? accent.mistOnColor : s.label)

                Text(mode.title)
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(isSelected ? accent.mistOnColor : s.secondary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .background {
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .fill(isSelected ? AnyShapeStyle(accent) : AnyShapeStyle(s.fieldBg))
            }
            .overlay {
                RoundedRectangle(cornerRadius: 20, style: .continuous)
                    .strokeBorder(isSelected ? .clear : s.cardRim, lineWidth: 0.5)
            }
        }
        .buttonStyle(.plain)
    }
}
