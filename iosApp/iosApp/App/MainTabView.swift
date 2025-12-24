import SwiftUI
import ComposeApp

/// Main tab bar navigation for the app
struct MainTabView: View {
    @State private var selectedTab: Tab = .deck

    enum Tab: String, CaseIterable {
        case deck = "Deck"
        case bookmarks = "Bookmarks"
        case settings = "Settings"

        var icon: String {
            switch self {
            case .deck: return "rectangle.stack"
            case .bookmarks: return "bookmark"
            case .settings: return "gear"
            }
        }
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            // Deck Tab
            NavigationStack {
                BoardListView()
            }
            .tabItem {
                Label(Tab.deck.rawValue, systemImage: Tab.deck.icon)
            }
            .tag(Tab.deck)

            // Bookmarks Tab
            NavigationStack {
                BookmarksPlaceholderView()
            }
            .tabItem {
                Label(Tab.bookmarks.rawValue, systemImage: Tab.bookmarks.icon)
            }
            .tag(Tab.bookmarks)

            // Settings Tab
            NavigationStack {
                SettingsPlaceholderView()
            }
            .tabItem {
                Label(Tab.settings.rawValue, systemImage: Tab.settings.icon)
            }
            .tag(Tab.settings)
        }
        .tint(Color.nextcloudBlue)
    }
}

// MARK: - Placeholder Views (to be implemented)

struct BookmarksPlaceholderView: View {
    var body: some View {
        ContentUnavailableView(
            "Bookmarks",
            systemImage: "bookmark",
            description: Text("Coming soon in Sprint 5")
        )
        .navigationTitle("Bookmarks")
    }
}

struct SettingsPlaceholderView: View {
    @State private var showLogoutAlert = false
    @State private var isLoggingOut = false

    var body: some View {
        List {
            Section("Account") {
                Button(role: .destructive) {
                    showLogoutAlert = true
                } label: {
                    HStack {
                        Label("Sign Out", systemImage: "rectangle.portrait.and.arrow.right")
                        if isLoggingOut {
                            Spacer()
                            ProgressView()
                        }
                    }
                }
                .disabled(isLoggingOut)
            }

            Section {
                Text("More settings coming soon...")
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Settings")
        .alert("Sign Out", isPresented: $showLogoutAlert) {
            Button("Cancel", role: .cancel) { }
            Button("Sign Out", role: .destructive) {
                logout()
            }
        } message: {
            Text("Are you sure you want to sign out?")
        }
    }

    private func logout() {
        isLoggingOut = true

        // Call Kotlin logout with callback
        KoinIOSHelperKt.koinHelper.logout {
            DispatchQueue.main.async {
                self.isLoggingOut = false
                // Post notification to trigger auth state change
                NotificationCenter.default.post(name: .userDidLogout, object: nil)
            }
        }
    }
}
