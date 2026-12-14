import Foundation

/// Wait for the load to **really finish**, instead of sleeping half a second.
///
/// The four `refresh()` calls in the wrappers used to run `viewModel.loadX()` and then
/// `Task.sleep(500 ms)`. The pull-to-refresh indicator disappeared after 500 ms whatever happened:
/// with a slow server the list kept the old data with no sign that work was still going on; and if
/// the load was instant, half a second of waiting was wasted.
///
/// This waits for the ViewModel's real state, with two limits so it never hangs: a short grace
/// period in case the load hasn't started yet, and an overall timeout.
///
/// - Parameter isLoading: queried on every iteration; returns the ViewModel's loading flag.
///
/// **The wait is not cut short by the caller's cancellation.** SwiftUI cancels the `.refreshable`
/// task a few milliseconds after it starts on these screens (measured on an iPhone with a simulated
/// slow network: `Task.isCancelled == true` after 7 ms), and the loop used to exit as soon as it saw
/// that: the indicator went away when the finger was released even though the reload lasted 9 s
/// more, in all four features. So the polling runs in its own task and this function only waits for
/// its result; the two limits below still guarantee that it ends.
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
