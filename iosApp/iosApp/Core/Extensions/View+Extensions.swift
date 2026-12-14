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
        // C10 fix: a real two-way binding instead of .constant(...). With a
        // constant binding SwiftUI can't write `isPresented = false` on dismiss,
        // so the error string was never cleared by the framework and a second
        // identical error never re-presented. The setter clears it on dismiss.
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
    /// **Why it is needed.** A modal presentation is mounted in its own
    /// `PresentationHostingController`, a tree separate from the `WindowGroup`. On iOS the
    /// `WindowGroup`'s `environmentObject`s arrive anyway, but on **"Designed for iPad"** (the iPad
    /// app running on macOS) they do **not**: the first view that reads an `@EnvironmentObject`
    /// crashes with SwiftUI's `fatalError`.
    ///
    /// This is what happened when opening **Notes** from Home on macOS: Home presents the section
    /// in a `fullScreenCover` and `NotesSplitView.sidebarContent` reads `themeManager`
    /// (`EXC_BREAKPOINT` in `EnvironmentObject.error()`). It affected News, Bookmarks and the
    /// Settings sheet the same way; Deck escaped because it reads no `EnvironmentObject`.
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
