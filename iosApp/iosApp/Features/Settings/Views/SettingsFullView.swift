import SwiftUI
import ComposeApp

/// Full settings view with Appearance, Account, and About sections
struct SettingsFullView: View {
    @EnvironmentObject private var authManager: AuthManager
    @State private var showLogoutAlert = false
    @State private var isLoggingOut = false
    @State private var selectedTheme: ThemeMode = .system
    @AppStorage("selectedAccentColor") private var selectedAccentColor: String = "0082c9"

    var body: some View {
        ZStack {
            // Background gradient
            backgroundGradient

            ScrollView {
                VStack(spacing: 24) {
                    // Welcome message
                    welcomeSection

                    // Appearance section
                    appearanceSection

                    // Account section
                    accountSection

                    // About section
                    aboutSection
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
            }
        }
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
        LinearGradient(
            colors: [
                Color(hex: "F3F6FF"),
                Color(hex: "E8EDFF").opacity(0.5),
                Color.white
            ],
            startPoint: .top,
            endPoint: .bottom
        )
        .ignoresSafeArea()
    }

    // MARK: - Welcome Section

    private var welcomeSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Settings")
                .font(.title2)
                .fontWeight(.bold)

            Text("Customize your Nextcloud Apps experience")
                .font(.subheadline)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.top, 8)
    }

    // MARK: - Appearance Section

    private var appearanceSection: some View {
        SettingsSection(title: "Appearance", icon: "paintbrush.fill", iconColor: .purple) {
            VStack(spacing: 16) {
                // Theme selector
                VStack(alignment: .leading, spacing: 12) {
                    Text("Theme")
                        .font(.subheadline)
                        .fontWeight(.medium)

                    HStack(spacing: 12) {
                        ForEach(ThemeMode.allCases, id: \.self) { mode in
                            ThemeOptionButton(
                                mode: mode,
                                isSelected: selectedTheme == mode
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

                // Accent color selector
                VStack(alignment: .leading, spacing: 12) {
                    Text("Accent Color")
                        .font(.subheadline)
                        .fontWeight(.medium)

                    LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 6), spacing: 12) {
                        ForEach(accentColors, id: \.self) { color in
                            Circle()
                                .fill(Color(hex: color))
                                .frame(width: 36, height: 36)
                                .overlay {
                                    if selectedAccentColor == color {
                                        Image(systemName: "checkmark")
                                            .font(.caption.bold())
                                            .foregroundStyle(.white)
                                    }
                                }
                                .shadow(color: Color(hex: color).opacity(0.3), radius: 3, x: 0, y: 2)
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
        SettingsSection(title: "Account", icon: "person.fill", iconColor: .blue) {
            VStack(spacing: 0) {
                // User info (placeholder - would show actual user)
                HStack(spacing: 12) {
                    ZStack {
                        Circle()
                            .fill(Color.nextcloudBlue.opacity(0.2))
                            .frame(width: 48, height: 48)

                        Image(systemName: "person.fill")
                            .font(.title3)
                            .foregroundStyle(Color.nextcloudBlue)
                    }

                    VStack(alignment: .leading, spacing: 2) {
                        Text("Logged In")
                            .font(.subheadline)
                            .fontWeight(.medium)

                        Text("Connected to Nextcloud")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }

                    Spacer()
                }
                .padding(.bottom, 16)

                Divider()
                    .padding(.vertical, 8)

                // Logout button
                Button(role: .destructive) {
                    showLogoutAlert = true
                } label: {
                    HStack {
                        Image(systemName: "rectangle.portrait.and.arrow.right")
                        Text("Sign Out")
                        Spacer()
                        if isLoggingOut {
                            ProgressView()
                        }
                    }
                    .foregroundStyle(.red)
                }
                .disabled(isLoggingOut)
            }
        }
    }

    // MARK: - About Section

    private var aboutSection: some View {
        SettingsSection(title: "About", icon: "info.circle.fill", iconColor: .gray) {
            HStack(spacing: 12) {
                ZStack {
                    Circle()
                        .fill(Color.nextcloudBlue.opacity(0.1))
                        .frame(width: 48, height: 48)

                    Image(systemName: "info.circle.fill")
                        .font(.title3)
                        .foregroundStyle(Color.nextcloudBlue)
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text("Version")
                        .font(.subheadline)
                        .fontWeight(.medium)

                    Text(appVersion)
                        .font(.caption)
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
        // AuthManager will detect state change via watcher and update UI
        // The view will be dismissed when RootView switches to LoginView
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

    private let accentColors = [
        "0082c9", "317CBA", "4169E1", "9C27B0",
        "E91E63", "F44336", "FF9800", "FFEB3B",
        "4CAF50", "009688", "795548", "607D8B"
    ]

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
        case .system: return "gear"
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
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            // Header
            HStack(spacing: 8) {
                Image(systemName: icon)
                    .font(.subheadline)
                    .foregroundStyle(iconColor)

                Text(title)
                    .font(.headline)
            }

            // Content
            content()
                .padding(16)
                .background(
                    RoundedRectangle(cornerRadius: 16)
                        .fill(Color(.systemBackground))
                )
        }
    }
}

// MARK: - Theme Option Button

struct ThemeOptionButton: View {
    let mode: ThemeMode
    let isSelected: Bool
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
                    .foregroundStyle(isSelected ? .white : .primary)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 16)
            .background(
                RoundedRectangle(cornerRadius: 12)
                    .fill(isSelected ? Color.nextcloudBlue : Color(.systemGray6))
            )
        }
        .buttonStyle(.plain)
    }
}

