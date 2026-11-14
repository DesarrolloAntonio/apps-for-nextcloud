import SwiftUI
import ComposeApp

/// Full settings view with Appearance, Account, and About sections.
///
/// Repintada con la dirección **Mist** (`Core/Theme/MistTheme.swift` + `MistComponents.swift`).
/// La estructura es la misma que había: el lienzo proponía partir Appearance en subpantallas y
/// añadir un interruptor «Blurred bars», y las dos cosas se descartaron — en iOS el desenfoque de
/// las barras lo da la plataforma, no es un ajuste. La barra de navegación y su botón «Done`
/// (que pone `HomeView`) son nativos y no se tocan.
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
                // La guía de marca de Nextcloud pide dejar claro que no es su app; hasta ahora el
                // aviso sólo estaba en la ficha de la tienda (PROMOTION_PLAN §2 D1). Mismo texto
                // que Android.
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
            // F36: mismo aviso que Android (COMMON-7) cuando hay cambios sin subir.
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

    /// Qué destinos ofrece la extensión de compartir. En iOS la app tiene una sola entrada en la
    /// hoja del sistema, así que esto filtra lo que sale dentro de ella (en Android apaga cada
    /// entrada de la hoja).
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
            // ABS-01: Ajustes no enlazaba la política de privacidad ni la ayuda. Las mismas URL
            // que el login (`AppLinks`, en core/model).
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
            // Report a problem: el mismo `mailto:` que Android (`AppLinks.reportProblemMailto`).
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

    /// El servidor **sin el esquema**, igual que en Android (`AccountCard`).
    ///
    /// Antes se pintaba la URL entera con `.truncationMode(.middle)`, y en un iPhone eso daba
    /// `https://nube....ple.ts.net:8086`: se comía justo el host, que es lo único que el usuario
    /// reconoce, para dejar sitio a un `https://` que no aporta nada. Quitando el esquema cabe
    /// entera (visto en simulador el 2026-08-14).
    private var sessionServerUrl: String {
        let url = KoinIOSHelperKt.koinHelper.getSessionInfo().baseUrl
        guard !url.isEmpty else { return "Connected to Nextcloud" }
        if url.hasPrefix("https://") { return String(url.dropFirst("https://".count)) }
        if url.hasPrefix("http://") { return String(url.dropFirst("http://".count)) }
        return url
    }
}

// MARK: - Theme Option Button

/// Los tres modos de tema. El lienzo no tiene un control así —su Appearance son filas con
/// interruptor—, de modo que se viste con lo que sí define: `fieldBg` + `cardRim` apagado, `tint`
/// encendido, y el radio grande de la familia.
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
