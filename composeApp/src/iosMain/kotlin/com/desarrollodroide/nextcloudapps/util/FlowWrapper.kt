package com.desarrollodroide.nextcloudapps.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Wrapper to observe Kotlin Flows from Swift.
 * Since SKIE doesn't support Kotlin 2.2.10 yet, we use this manual approach.
 *
 * Usage in Swift:
 * ```swift
 * let wrapper = viewModel.observeUiState()
 * wrapper.watch { state in
 *     // Update UI
 * }
 * ```
 */
class FlowWrapper<T : Any>(private val flow: Flow<T>) {
    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    /**
     * Start observing the flow. Call this from Swift.
     * @param block Callback invoked on each emission
     */
    fun watch(block: (T) -> Unit): Cancellable {
        job?.cancel()
        job = scope.launch {
            flow.collect { value ->
                block(value)
            }
        }
        return object : Cancellable {
            override fun cancel() {
                job?.cancel()
                job = null
            }
        }
    }

    /**
     * Get current value if this is a StateFlow
     */
    fun currentValue(): T? {
        return (flow as? StateFlow<T>)?.value
    }
}

/**
 * Interface for cancelling flow observation
 */
interface Cancellable {
    fun cancel()
}

/**
 * Extension to easily create FlowWrapper from any Flow
 */
fun <T : Any> Flow<T>.asWrapper(): FlowWrapper<T> = FlowWrapper(this)

/**
 * Extension to easily create FlowWrapper from StateFlow
 */
fun <T : Any> StateFlow<T>.asWrapper(): FlowWrapper<T> = FlowWrapper(this)
