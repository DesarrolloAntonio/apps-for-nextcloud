import SwiftUI

/// Why an app of the server cannot be used, and what to do about it. It takes the whole screen.
struct AppUnavailableView: View {
    @Environment(\.colorScheme) private var colorScheme
    let app: NextcloudApp
    let title: LocalizedStringKey
    let text: LocalizedStringKey
    /// Getting it from the app store of Nextcloud would help.
    var offersStore = true
    /// The server is being asked again.
    let isChecking: Bool
    let onCheckAgain: () -> Void

    var body: some View {
        let s = MistScheme.current(colorScheme)
        ScrollView {
            VStack(spacing: 12) {
                MistAppMark(palette: app.mistPalette, systemImage: app.icon, size: 104)
                    .accessibilityHidden(true)
                Text(title)
                    .font(.title2.bold())
                    .foregroundStyle(s.label)
                    .padding(.top, 12)
                    .accessibilityAddTraits(.isHeader)
                Text(text)
                    .font(.callout)
                    .foregroundStyle(s.secondary)
                Button(action: onCheckAgain) {
                    Text("Check again").font(.headline).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .buttonBorderShape(.capsule)
                .controlSize(.large)
                .disabled(isChecking)
                .padding(.top, 12)
                if offersStore {
                    Button("See \(app.displayName) in the app store") {
                        URLUtils.open("https://apps.nextcloud.com/apps/\(app.rawValue)")
                    }
                    .frame(minHeight: 44)
                }
            }
            .multilineTextAlignment(.center)
            .padding(.horizontal, 24)
            .padding(.top, 36)
            .padding(.bottom, 26)
            .frame(maxWidth: 480)
            .mistCard(radius: MistScheme.cardRadius)
            .padding(.horizontal, MistScheme.pad)
            .containerRelativeFrame(.vertical, alignment: .center) { height, _ in height * 0.85 }
        }
        .scrollBounceBehavior(.basedOnSize)
        .frame(maxWidth: .infinity)
        .background { MistBackground() }
        .navigationTitle(app.displayName)
        .navigationBarTitleDisplayMode(.inline)
    }
}

/// The screen of an app of the server, or what to do when the server does not have that app.
struct AppOnServer<Content: View>: View {
    let app: NextcloudApp
    let isMissing: Bool
    let isChecking: Bool
    let onCheckAgain: () -> Void
    /// On an iPad it takes the whole screen, without the stack of Home behind it: this leads back to it.
    let onDismiss: (() -> Void)?
    @ViewBuilder let content: () -> Content

    /// It is still said while the server is asked again: the error goes away then, and the screen would go through an
    /// empty list.
    @State private var isTold = false
    @State private var hasOpened = false

    var body: some View {
        Group {
            if isMissing || isTold { missing } else { content() }
        }
        .task(id: [isMissing, isChecking]) {
            // The ViewModel outlives the screen: what it says is from the last time.
            if !hasOpened && isMissing { onCheckAgain() }
            hasOpened = true
            if isMissing {
                isTold = true
            } else if !isChecking {
                // The error goes away a moment before the load starts.
                try? await Task.sleep(for: .milliseconds(300))
                if !Task.isCancelled { isTold = false }
            }
        }
    }

    @ViewBuilder
    private var missing: some View {
        let view = AppUnavailableView(
            app: app,
            title: "\(app.displayName) isn't on your server",
            text: "Ask your administrator to install \(app.displayName) from the Nextcloud app store, or to turn it on.",
            isChecking: isChecking,
            onCheckAgain: onCheckAgain
        )
        .accessibilityIdentifier("\(app.rawValue)_unavailable")
        if let onDismiss {
            NavigationStack {
                view.toolbar { ToolbarItem(placement: .topBarLeading) { BackToHomeButton(action: onDismiss) } }
            }
        } else {
            view
        }
    }
}

/// Back to Home, on an iPad.
struct BackToHomeButton: View {
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: "chevron.left").font(.system(size: 17, weight: .semibold))
        }
        .accessibilityLabel("Back")
    }
}
