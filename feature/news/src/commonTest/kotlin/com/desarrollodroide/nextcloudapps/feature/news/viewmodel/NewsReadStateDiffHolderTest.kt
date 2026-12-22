package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class NewsReadStateDiffHolderTest {

    private val commits = mutableListOf<Set<Long>>()
    private var fails = false

    private fun TestScope.holder(): NewsReadStateDiffHolder {
        val holder = NewsReadStateDiffHolder(backgroundScope, StandardTestDispatcher(testScheduler)) { ids ->
            if (fails) error("database locked")
            commits += ids
        }
        runCurrent()
        return holder
    }

    @Test
    fun `what is scrolled past in a row is written together`() = runTest {
        val holder = holder()

        holder.markAsRead(1)
        advanceTimeBy(500)
        holder.markAsRead(1, 2)
        advanceTimeBy(500)
        holder.markAsRead(1, 2, 3)
        assertEquals(emptyList(), commits)
        advanceTimeBy(1_001)

        assertEquals(listOf(setOf(1L, 2L, 3L)), commits)
    }

    @Test
    fun `what is already written is not written again until it is forgotten`() = runTest {
        val holder = holder()
        holder.markAsRead(1)
        holder.commitPending()

        // It may have been marked as unread on purpose since then.
        holder.markAsRead(1, 2)
        holder.commitPending()
        assertEquals(listOf(setOf(1L), setOf(2L)), commits)

        holder.clearCommittedTracking()
        holder.markAsRead(1)
        holder.commitPending()
        assertEquals(setOf(1L), commits.last())
    }

    @Test
    fun `if the write fails they go with the next one`() = runTest {
        val holder = holder()
        fails = true
        holder.markAsRead(1)
        advanceTimeBy(1_001)

        fails = false
        holder.markAsRead(2)
        advanceTimeBy(1_001)

        assertEquals(listOf(setOf(1L, 2L)), commits)
    }

    @Test
    fun `another account does not get what was waiting`() = runTest {
        val holder = holder()
        holder.markAsRead(1)

        holder.clearDiffs()
        advanceUntilIdle()
        holder.commitPending()

        assertEquals(emptyList(), commits)
    }
}
