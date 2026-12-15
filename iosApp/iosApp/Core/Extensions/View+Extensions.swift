import SwiftUI
import ComposeApp

extension View {
    /// Conditionally apply a modifier
    @ViewBuilder
    func `if`<Content: View>(_ condition: Bool, transform: (Self) -> Content) -> some View {
        if condition {
            transform(self)
        } else {
            self
        }
    }

    /// Conditionally apply a modifier with an else clause
    @ViewBuilder
    func `if`<TrueContent: View, FalseContent: View>(
        _ condition: Bool,
        if ifTransform: (Self) -> TrueContent,
        else elseTransform: (Self) -> FalseContent
    ) -> some View {
        if condition {
            ifTransform(self)
        } else {
            elseTransform(self)
        }
    }

}

// MARK: - Error Alert

extension View {
    func errorAlert(error: Binding<String?>, title: String = "Error") -> some View {
        // A real two-way binding instead of `.constant(...)`: with a constant one
        // SwiftUI can't write `isPresented = false` on dismiss, so the error would
        // never be cleared and a second identical one would not be presented.
        let isPresented = Binding<Bool>(
            get: { error.wrappedValue != nil },
            set: { presented in
                if !presented { error.wrappedValue = nil }
            }
        )
        return alert(title, isPresented: isPresented) {
            Button("OK") {
                error.wrappedValue = nil
            }
        } message: {
            if let errorMessage = error.wrappedValue {
                Text(errorMessage)
            }
        }
    }
}

// MARK: - Environment in modal presentations

extension View {
    /// Re-injects the app's environment into the content of a `.sheet` / `.fullScreenCover`.
    ///
    /// A modal presentation is mounted in its own `PresentationHostingController`, a tree separate
    /// from the `WindowGroup`. On iOS the `WindowGroup`'s `environmentObject`s arrive anyway, but on
    /// "Designed for iPad" (the iPad app running on macOS) they do not, and the first view that reads
    /// an `@EnvironmentObject` crashes with SwiftUI's `fatalError`.
    ///
    /// On iOS it is a no-op: re-injecting what is already there changes nothing.
    func appEnvironment(_ theme: ThemeManager, _ auth: AuthManager) -> some View {
        self
            .environmentObject(theme)
            .environmentObject(auth)
            // Same as at the root (`NextcloudAppsApp`): sheets and covers carry their own tree.
            .tint(theme.accentColor.mistControlTint)
            .environment(\.appAccent, theme.accentColor)
    }
}
