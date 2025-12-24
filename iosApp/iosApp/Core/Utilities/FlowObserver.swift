import Foundation
import Combine

/// A utility class to observe Kotlin StateFlow from Swift.
/// With SKIE, StateFlows are automatically converted to AsyncSequence,
/// so this wrapper helps integrate them with SwiftUI's @Published properties.
@MainActor
class FlowObserver<T>: ObservableObject {
    @Published var value: T

    private var task: Task<Void, Never>?

    init(initialValue: T) {
        self.value = initialValue
    }

    /// Start observing an async sequence (SKIE-converted StateFlow)
    func observe<S: AsyncSequence>(_ sequence: S) where S.Element == T {
        task?.cancel()
        task = Task { [weak self] in
            do {
                for try await newValue in sequence {
                    guard !Task.isCancelled else { break }
                    self?.value = newValue
                }
            } catch {
                // Stream ended or was cancelled
            }
        }
    }

    /// Stop observing
    func cancel() {
        task?.cancel()
        task = nil
    }

    deinit {
        task?.cancel()
    }
}

// MARK: - Async Task Helper

/// Utility to safely run async code and handle cancellation
func withAsyncTask<T>(
    priority: TaskPriority? = nil,
    operation: @escaping @Sendable () async throws -> T,
    onSuccess: @escaping @MainActor (T) -> Void,
    onError: @escaping @MainActor (Error) -> Void = { _ in }
) -> Task<Void, Never> {
    Task(priority: priority) {
        do {
            let result = try await operation()
            await MainActor.run {
                onSuccess(result)
            }
        } catch {
            if !(error is CancellationError) {
                await MainActor.run {
                    onError(error)
                }
            }
        }
    }
}
