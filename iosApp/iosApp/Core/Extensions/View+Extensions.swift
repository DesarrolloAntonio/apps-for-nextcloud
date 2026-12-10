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

// MARK: - Entorno en presentaciones modales

extension View {
    /// Vuelve a inyectar el entorno de la app en el contenido de un `.sheet` / `.fullScreenCover`.
    ///
    /// **Por qué hace falta.** Una presentación modal se monta en su propio
    /// `PresentationHostingController`, un árbol aparte del `WindowGroup`. En iOS los
    /// `environmentObject` del `WindowGroup` llegan igualmente, pero en **«Designed for iPad»**
    /// (la app de iPad corriendo en macOS) **no**: la primera vista que lea un
    /// `@EnvironmentObject` revienta con el `fatalError` de SwiftUI.
    ///
    /// Es lo que pasaba al abrir **Notes** desde la Home en macOS: la Home presenta la sección en
    /// un `fullScreenCover` y `NotesSplitView.sidebarContent` lee `themeManager`
    /// (`EXC_BREAKPOINT` en `EnvironmentObject.error()`, 2026-08-19). Afectaba igual a News,
    /// Bookmarks y a la hoja de Ajustes; Deck se libraba por no leer ningún `EnvironmentObject`.
    ///
    /// En iOS es un no-op: reinyectar lo que ya está no cambia nada.
    func appEnvironment(_ theme: ThemeManager, _ auth: AuthManager) -> some View {
        self
            .environmentObject(theme)
            .environmentObject(auth)
            // Igual que en la raíz (`NextcloudAppsApp`): las hojas y covers llevan su propio árbol.
            .tint(theme.accentColor.mistControlTint)
            .environment(\.appAccent, theme.accentColor)
    }
}
