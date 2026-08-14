import SwiftUI
import ComposeApp

/// Full settings view with Appearance, Account, and About sections
struct SettingsFullView: View {
    @Environment(\.appAccent) private var accent
    @EnvironmentObject private var authManager: AuthManager
    @EnvironmentObject private var themeManager: ThemeManager
    @Environment(\.colorScheme) private var colorScheme
    @State private var showLogoutAlert = false
    @State private var isLoggingOut = false
    @AppStorage("selectedAccentColor") private var selectedAccentColor: String = "0082c9"

    var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                // Appearance section
                appearanceSection

                // Account section
                accountSection

                // About section
                aboutSection
            }
            .padding(.horizontal, 16)
            .padding(.top, 12)
            .padding(.bottom, 32)
        }
        .scrollIndicators(.hidden)
        .background(backgroundGradient)
        .navigationTitle("Settings")
        .navigationBarTitleDisplayMode(.large)
        .alert("Sign Out", isPresented: $showLogoutAlert) {
            Button("Cancel", role: .cancel) { }
            Button("Sign Out", role: .destructive) {
                logout()
            }
        } message: {
            Text("Are you sure you want to sign out? You will need to log in again to access your data.")
        }
    }

    // MARK: - Background

    private var backgroundGradient: some View {
        SettingsBackgroundGradient()
    }

    // MARK: - Appearance Section

    private var appearanceSection: some View {
        SettingsSection(title: "Appearance", icon: "paintbrush.fill", iconColor: .purple, colorScheme: colorScheme) {
            VStack(spacing: 20) {
                // Theme selector
                VStack(alignment: .leading, spacing: 12) {
                    Text("Theme")
                        .font(.subheadline)
                        .fontWeight(.semibold)
                        .foregroundStyle(.secondary)

                    HStack(spacing: 10) {
                        ForEach(ThemeMode.allCases, id: \.self) { mode in
                            ThemeOptionButton(
                                mode: mode,
                                isSelected: themeManager.themeMode == mode,
                                colorScheme: colorScheme
                            ) {
                                withAnimation(.easeInOut(duration: 0.2)) {
                                    themeManager.themeMode = mode
                                }
                            }
                        }
                    }
                }

                Divider()
                    .background(colorScheme == .dark ? Color.white.opacity(0.1) : Color.black.opacity(0.1))

                // Accent color selector
                VStack(alignment: .leading, spacing: 12) {
                    Text("Accent Color")
                        .font(.subheadline)
                        .fontWeight(.semibold)
                        .foregroundStyle(.secondary)

                    LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 12), count: 6), spacing: 12) {
                        ForEach(accentColors, id: \.self) { color in
                            Circle()
                                .fill(Color(hex: color))
                                .frame(width: 40, height: 40)
                                .overlay {
                                    if selectedAccentColor == color {
                                        Image(systemName: "checkmark")
                                            .font(.system(size: 14, weight: .bold))
                                            .foregroundStyle(.white)
                                    }
                                }
                                .overlay {
                                    Circle()
                                        .strokeBorder(
                                            selectedAccentColor == color
                                                ? Color.white.opacity(0.3)
                                                : Color.clear,
                                            lineWidth: 2
                                        )
                                }
                                .scaleEffect(selectedAccentColor == color ? 1.1 : 1.0)
                                .animation(.spring(response: 0.3), value: selectedAccentColor)
                                .onTapGesture {
                                    withAnimation {
                                        selectedAccentColor = color
                                    }
                                }
                        }
                    }
                }
            }
        }
    }

    // MARK: - Account Section

    private var accountSection: some View {
        SettingsSection(title: "Account", icon: "person.fill", iconColor: .blue, colorScheme: colorScheme) {
            VStack(spacing: 16) {
                // User info
                HStack(spacing: 14) {
                    ZStack {
                        Circle()
                            .fill(accent.opacity(colorScheme == .dark ? 0.3 : 0.15))
                            .frame(width: 50, height: 50)

                        Image(systemName: "person.fill")
                            .font(.title2)
                            .foregroundStyle(.tint)
                    }

                    VStack(alignment: .leading, spacing: 3) {
                        Text(sessionUsername)
                            .font(.body)
                            .fontWeight(.medium)
                            .accessibilityIdentifier("set_account_user")

                        Text(sessionServerUrl)
                            .accessibilityIdentifier("set_account_server")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                            // `.tail` y no `.middle`: si aun así no cabe, se prefiere perder el
                            // final (puerto, ruta) y conservar el host, que es lo que identifica
                            // el servidor. Ver `sessionServerUrl`.
                            .truncationMode(.tail)
                    }

                    Spacer()

                    Image(systemName: "checkmark.circle.fill")
                        .font(.title2)
                        .foregroundStyle(.green)
                }

                Divider()
                    .background(colorScheme == .dark ? Color.white.opacity(0.1) : Color.black.opacity(0.1))

                // Logout button
                Button(role: .destructive) {
                    showLogoutAlert = true
                } label: {
                    HStack {
                        Image(systemName: "rectangle.portrait.and.arrow.right")
                            .font(.body)
                        Text("Sign Out")
                            .fontWeight(.medium)
                        Spacer()
                        if isLoggingOut {
                            ProgressView()
                        } else {
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundStyle(.tertiary)
                        }
                    }
                    .foregroundStyle(.red)
                    .padding(.vertical, 4)
                }
                .disabled(isLoggingOut)
            }
        }
    }

    // MARK: - About Section

    private var aboutSection: some View {
        SettingsSection(title: "About", icon: "info.circle.fill", iconColor: .gray, colorScheme: colorScheme) {
            HStack(spacing: 14) {
                ZStack {
                    Circle()
                        .fill(Color.gray.opacity(colorScheme == .dark ? 0.3 : 0.15))
                        .frame(width: 50, height: 50)

                    Image(systemName: "app.badge")
                        .font(.title2)
                        .foregroundStyle(.gray)
                }

                VStack(alignment: .leading, spacing: 3) {
                    Text("Nextcloud Apps")
                        .font(.body)
                        .fontWeight(.medium)

                    Text("Version \(appVersion)")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }

                Spacer()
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

// MARK: - Settings Section

struct SettingsSection<Content: View>: View {
    let title: String
    let icon: String
    let iconColor: Color
    let colorScheme: ColorScheme
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            // Header
            HStack(spacing: 8) {
                Image(systemName: icon)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(iconColor)

                Text(title)
                    .font(.subheadline)
                    .fontWeight(.semibold)
                    .foregroundStyle(iconColor)
            }
            .padding(.leading, 4)

            // Content card
            content()
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: 16)
                        .fill(colorScheme == .dark
                            ? Color(hex: "2C2C2E")
                            : Color.white
                        )
                        .shadow(
                            color: colorScheme == .dark
                                ? Color.clear
                                : Color.black.opacity(0.06),
                            radius: 8,
                            x: 0,
                            y: 2
                        )
                )
        }
    }
}

// MARK: - Theme Option Button

struct ThemeOptionButton: View {
    @Environment(\.appAccent) private var accent
    let mode: ThemeMode
    let isSelected: Bool
    let colorScheme: ColorScheme
    let action: () -> Void

    var body: some View {
        Button {
            action()
        } label: {
            VStack(spacing: 8) {
                Image(systemName: mode.icon)
                    .font(.title3)
                    .foregroundStyle(isSelected ? .white : .primary)

                Text(mode.title)
                    .font(.caption)
                    .fontWeight(.medium)
                    .foregroundStyle(isSelected ? .white : .secondary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .background(
                RoundedRectangle(cornerRadius: 12)
                    .fill(isSelected
                        ? accent
                        : (colorScheme == .dark
                            ? Color(hex: "3A3A3C")
                            : Color(hex: "F2F2F7")
                        )
                    )
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12)
                    .strokeBorder(
                        isSelected ? Color.clear : (colorScheme == .dark
                            ? Color.white.opacity(0.1)
                            : Color.black.opacity(0.05)
                        ),
                        lineWidth: 1
                    )
            )
        }
        .buttonStyle(.plain)
    }
}
