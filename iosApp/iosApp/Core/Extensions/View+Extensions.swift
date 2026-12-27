import SwiftUI
import ComposeApp

// MARK: - Error Alert

extension View {
    func errorAlert(error: Binding<String?>, title: String = String(localized: "Error")) -> some View {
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

    /// For a failure that lives in a Kotlin ViewModel, where `onDismiss` has to clear it. It stays in the state until
    /// someone does: with it there, the next change of the state would bring the alert back, and the same failure
    /// would not be seen a second time.
    func errorAlert(_ message: String?, onDismiss: @escaping () -> Void) -> some View {
        errorAlert(error: Binding(
            get: { message },
            set: { newValue in
                if newValue == nil { onDismiss() }
            }
        ))
    }
}

// MARK: - Delete confirmation

extension View {
    /// Asks before deleting what is waiting in `item`. `nil` = nothing to ask.
    func deleteConfirmation<Item>(
        _ title: String,
        item: Binding<Item?>,
        identifier: String = "",
        message: @escaping (Item) -> String,
        onDelete: @escaping (Item) -> Void
    ) -> some View {
        let isPresented = Binding<Bool>(
            get: { item.wrappedValue != nil },
            set: { presented in
                if !presented { item.wrappedValue = nil }
            }
        )
        return alert(title, isPresented: isPresented, presenting: item.wrappedValue) { waiting in
            Button("Cancel", role: .cancel) { }
            Button("Delete", role: .destructive) { onDelete(waiting) }
                .accessibilityIdentifier(identifier)
        } message: { waiting in
            Text(message(waiting))
        }
    }
}

// MARK: - Colors to choose from

extension View {
    /// For a circle of color that is chosen with a tap gesture. To VoiceOver it is a button, with the name the system
    /// gives to that color in the language of the device.
    func colorChoiceAccessibility(_ color: Color, isSelected: Bool) -> some View {
        accessibilityElement()
            .accessibilityLabel(UIColor(color).accessibilityName)
            .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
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
