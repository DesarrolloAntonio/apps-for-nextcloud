import SwiftUI

/// IOS-4: canal de resultado de las escrituras, que en iOS no existía.
///
/// Los ViewModels compartidos usan `snackbarMessage` como **único** canal para decir cómo fue una
/// escritura —Notes y Bookmarks juntan más de 35 llamadas a `showSnackbar(...)`—, los wrappers lo
/// exponían y ninguna vista SwiftUI lo leía. El único alert de iOS escucha `uiState.error`, que
/// solo se rellena cuando falla una CARGA. Resultado: mover ocho carpetas y que el servidor
/// devuelva 403 no cambiaba nada en pantalla, así que cualquier fallo se percibía como «la app se
/// ha colgado». Android lo arregló en AND-4; esto es el gemelo.
///
/// Se pinta abajo, sobre el contenido, y se va solo a los 4 s (o al tocarlo). Al desaparecer avisa
/// al ViewModel con `onShown` para que limpie el estado; si no, el mismo mensaje reaparecería en
/// la siguiente recomposición.
struct AppSnackbar: ViewModifier {
    let message: String?
    let onShown: () -> Void

    @State private var visible: String?
    /// Se cancela y se reprograma si llega otro mensaje antes de que expire el anterior.
    @State private var dismissTask: Task<Void, Never>?

    func body(content: Content) -> some View {
        content
            .overlay(alignment: .bottom) {
                if let text = visible {
                    Text(text)
                        .font(.subheadline)
                        .foregroundStyle(.white)
                        .multilineTextAlignment(.leading)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16)
                        .padding(.vertical, 12)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(Color.black.opacity(0.85))
                        )
                        .padding(.horizontal, 16)
                        .padding(.bottom, 16)
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                        .onTapGesture { dismiss() }
                        // Sin esto, VoiceOver no anuncia nada: el usuario ciego se queda
                        // exactamente igual que antes del arreglo.
                        .accessibilityAddTraits(.isStaticText)
                        .accessibilityLabel(text)
                }
            }
            .animation(.easeInOut(duration: 0.2), value: visible)
            .onChange(of: message) { _, newValue in
                guard let newValue, !newValue.isEmpty else { return }
                visible = newValue
                dismissTask?.cancel()
                dismissTask = Task {
                    try? await Task.sleep(for: .seconds(4))
                    guard !Task.isCancelled else { return }
                    dismiss()
                }
            }
    }

    private func dismiss() {
        dismissTask?.cancel()
        dismissTask = nil
        visible = nil
        onShown()
    }
}

extension View {
    /// Pinta `message` como snackbar y llama a `onShown` cuando se va, para que el ViewModel
    /// limpie su estado. Colócalo en la raíz de la pantalla, no por fila.
    func appSnackbar(message: String?, onShown: @escaping () -> Void) -> some View {
        modifier(AppSnackbar(message: message, onShown: onShown))
    }
}
