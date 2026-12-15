import Foundation

/// Waits for a load to really finish, instead of sleeping a fixed time: a fixed sleep hides the
/// indicator while a slow server is still answering, and makes the user wait for nothing with a
/// fast one.
///
/// It watches the ViewModel's real state, with two limits so it never hangs: a short grace period
/// in case the load hasn't started yet, and an overall timeout.
///
/// - Parameter isLoading: queried on every iteration; returns the ViewModel's loading flag.
///
/// The wait is not cut short by the caller's cancellation. SwiftUI cancels the `.refreshable` task
/// a few milliseconds after it starts on these screens, so a loop that honoured it would drop the
/// indicator as soon as the finger is released. The polling runs in its own task and this function
/// only waits for its result; the two limits still guarantee that it ends.
@MainActor
func awaitLoadingFinished(
    timeout: TimeInterval = 30,
    startGrace: TimeInterval = 0.3,
    isLoading: @escaping @MainActor () -> Bool
) async {
    let poll = Task { @MainActor in
        await pollUntilLoadingFinished(timeout: timeout, startGrace: startGrace, isLoading: isLoading)
    }
    await poll.value
}

@MainActor
private func pollUntilLoadingFinished(
    timeout: TimeInterval = 30,
    startGrace: TimeInterval = 0.3,
    isLoading: () -> Bool
) async {
    let step: UInt64 = 50_000_000  // 50 ms

    // 1. Give the load a moment to start: the state is updated asynchronously and without this we
    // would see `false` on the first iteration and return right away.
    var waitedForStart: TimeInterval = 0
    while !isLoading() && waitedForStart < startGrace {
        try? await Task.sleep(nanoseconds: step)
        waitedForStart += 0.05
    }

    // 2. Now wait for it to finish. The timeout keeps a stuck flag from leaving the indicator
    // spinning forever.
    var waited: TimeInterval = 0
    while isLoading() && waited < timeout {
        try? await Task.sleep(nanoseconds: step)
        waited += 0.05
    }
}
