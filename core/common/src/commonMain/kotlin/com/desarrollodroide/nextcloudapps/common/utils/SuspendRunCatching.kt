package com.desarrollodroide.nextcloudapps.common.utils

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching], but a cancellation is not a failure: it goes on its way. As a `Result.failure` it would reach the
 * screen as one more error, and whoever asked for it is no longer there.
 *
 * Not for a write whose `catch` leaves something in the queue: there, being cancelled also has to leave it.
 */
suspend inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
