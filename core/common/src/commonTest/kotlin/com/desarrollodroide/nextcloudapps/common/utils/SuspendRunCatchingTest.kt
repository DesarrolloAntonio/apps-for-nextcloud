package com.desarrollodroide.nextcloudapps.common.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SuspendRunCatchingTest {

    @Test
    fun `what goes well is a success`() = runTest {
        assertEquals(7, suspendRunCatching { 7 }.getOrThrow())
    }

    @Test
    fun `an exception is a failure`() = runTest {
        assertIs<IllegalStateException>(suspendRunCatching { error("no") }.exceptionOrNull())
    }

    @Test
    fun `a cancellation does not come back as a failure`() = runTest {
        var isTold = false
        val started = CompletableDeferred<Unit>()
        val job = launch {
            suspendRunCatching {
                started.complete(Unit)
                awaitCancellation()
            }
            isTold = true
        }
        started.await()
        job.cancel()
        runCurrent()

        assertTrue(job.isCancelled)
        assertFalse(isTold, "Whoever asked goes on as if it had failed")
    }
}
