import SwiftUI

/// Shows the result of a write.
///
/// `snackbarMessage` is the only channel the shared ViewModels use to say how a write went:
/// `uiState.error` is filled only when a LOAD fails. A screen that does not draw it gives no sign
/// that, for example, moving a folder got a 403 from the server.
///
/// It is drawn at the bottom, over the content, and goes away by itself after 4 s (or when
/// tapped). When it disappears it tells the ViewModel through `onShown` so it clears the state;
/// otherwise the same message would reappear on the next recomposition.
struct AppSnackbar: ViewModifier {
    let message: String?
    /// Over a screen that shows the same messages, such as in a sheet. The one there is when it opens is already below.
    var isOverAnother = false
    let onShown: () -> Void

    @State private var visible: String?
    /// The last message taken, until the ViewModel clears it: the same one arriving twice is shown once.
    @State private var taken: String?
    /// It is cancelled and rescheduled if another message arrives before the previous one expires.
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
                        // Without this, VoiceOver announces nothing: a blind user would get no
                        // feedback at all.
                        .accessibilityAddTraits(.isStaticText)
                        .accessibilityLabel(text)
                }
            }
            .animation(.easeInOut(duration: 0.2), value: visible)
            // `initial`: the message can be there before the screen, from something that ended with the section closed.
            .onChange(of: message, initial: !isOverAnother) { _, newValue in
                guard newValue != taken else { return }
                taken = newValue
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
    /// Draws `message` as a snackbar and calls `onShown` when it goes away, so the ViewModel
    /// clears its state. Place it at the screen root, not per row.
    func appSnackbar(
        message: String?,
        isOverAnother: Bool = false,
        onShown: @escaping () -> Void
    ) -> some View {
        modifier(AppSnackbar(message: message, isOverAnother: isOverAnother, onShown: onShown))
    }
}
