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

    /// Apply modifier only on iPad
    @ViewBuilder
    func iPadOnly<Content: View>(_ transform: (Self) -> Content) -> some View {
        if UIDevice.current.userInterfaceIdiom == .pad {
            transform(self)
        } else {
            self
        }
    }

    /// Apply modifier only on iPhone
    @ViewBuilder
    func iPhoneOnly<Content: View>(_ transform: (Self) -> Content) -> some View {
        if UIDevice.current.userInterfaceIdiom == .phone {
            transform(self)
        } else {
            self
        }
    }
}

// MARK: - Loading Overlay

struct LoadingOverlay: ViewModifier {
    let isLoading: Bool
    let message: String?

    func body(content: Content) -> some View {
        ZStack {
            content
                .disabled(isLoading)

            if isLoading {
                Color.black.opacity(0.3)
                    .ignoresSafeArea()

                VStack(spacing: 16) {
                    ProgressView()
                        .scaleEffect(1.5)
                    if let message = message {
                        Text(message)
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(24)
                .background(.regularMaterial)
                .clipShape(RoundedRectangle(cornerRadius: 16))
            }
        }
    }
}

extension View {
    func loadingOverlay(isLoading: Bool, message: String? = nil) -> some View {
        modifier(LoadingOverlay(isLoading: isLoading, message: message))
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
