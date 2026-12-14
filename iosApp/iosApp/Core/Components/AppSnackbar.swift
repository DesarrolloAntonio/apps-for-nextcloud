import SwiftUI

/// Result channel for writes, which did not exist on iOS.
///
/// The shared ViewModels use `snackbarMessage` as the **only** channel to say how a write went
/// (Notes and Bookmarks together make more than 35 calls to `showSnackbar(...)`). The wrappers
/// exposed it and no SwiftUI view read it. The only iOS alert listens to `uiState.error`, which
/// is filled only when a LOAD fails. Result: moving eight folders and getting a 403 from the
/// server changed nothing on screen, so any failure felt like "the app hung". Android has the
/// same fix; this is its twin.
///
/// It is drawn at the bottom, over the content, and goes away by itself after 4 s (or when
/// tapped). When it disappears it tells the ViewModel through `onShown` so it clears the state;
/// otherwise the same message would reappear on the next recomposition.
struct AppSnackbar: ViewModifier {
    let message: String?
    let onShown: () -> Void

    @State private var visible: String?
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
    /// Draws `message` as a snackbar and calls `onShown` when it goes away, so the ViewModel
    /// clears its state. Place it at the screen root, not per row.
    func appSnackbar(message: String?, onShown: @escaping () -> Void) -> some View {
        modifier(AppSnackbar(message: message, onShown: onShown))
    }
}
