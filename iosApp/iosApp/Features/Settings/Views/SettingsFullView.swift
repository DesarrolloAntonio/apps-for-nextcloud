import SwiftUI
import ComposeApp

/// Full settings view with Appearance, Account, and About sections
struct SettingsFullView: View {
    @EnvironmentObject private var authManager: AuthManager
    @Environment(\.colorScheme) private var colorScheme
    @State private var showLogoutAlert = false
    @State private var isLoggingOut = false
    @AppStorage("selectedThemeMode") private var selectedTheme: ThemeMode = .system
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
            .padding(.vertical, 12)
        }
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
        .onAppear {
            // Apply persisted theme on appear
            applyTheme(selectedTheme)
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
                                isSelected: selectedTheme == mode,
                                colorScheme: colorScheme
                            ) {
                                withAnimation(.easeInOut(duration: 0.2)) {
                                    selectedTheme = mode
                                    applyTheme(mode)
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
                            .fill(Color.nextcloudBlue.opacity(colorScheme == .dark ? 0.3 : 0.15))
                            .frame(width: 50, height: 50)

                        Image(systemName: "person.fill")
                            .font(.title2)
                            .foregroundStyle(Color.nextcloudBlue)
                    }

                    VStack(alignment: .leading, spacing: 3) {
                        Text("Logged In")
                            .font(.body)
                            .fontWeight(.medium)

                        Text("Connected to Nextcloud")
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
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

    private func applyTheme(_ mode: ThemeMode) {
        guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
              let window = scene.windows.first else { return }

        UIView.transition(with: window, duration: 0.3, options: .transitionCrossDissolve) {
            switch mode {
            case .light:
                window.overrideUserInterfaceStyle = .light
            case .dark:
                window.overrideUserInterfaceStyle = .dark
            case .system:
                window.overrideUserInterfaceStyle = .unspecified
            }
        }
    }

    // MARK: - Constants

    private let accentColors = AppColors.accentColorOptions

    private var appVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"
    }
}

// MARK: - Theme Mode

enum ThemeMode: String, CaseIterable {
    case light
    case dark
    case system

    var icon: String {
        switch self {
        case .light: return "sun.max.fill"
        case .dark: return "moon.fill"
        case .system: return "gearshape"
        }
    }

    var title: String {
        switch self {
        case .light: return "Light"
        case .dark: return "Dark"
        case .system: return "System"
        }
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
                        ? Color.nextcloudBlue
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
