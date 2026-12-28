package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SignOutGuardTest {

    private val guard = SignOutGuard()
    private val table = mutableListOf<String>()

    @Test
    fun `what arrives after signing out is not saved and nobody goes on with it`() = runTest {
        val session = guard.begin()
        session.save { table += "in time" }
        guard.clear { table.clear() }

        val job = launch {
            session.save { table += "late" }
            table += "and what comes next"
        }
        job.join()

        assertTrue(job.isCancelled)
        assertTrue(session.isOver)
        assertEquals(emptyList(), table)
    }

    @Test
    fun `the next one to sign in saves what they download`() = runTest {
        guard.clear { table.clear() }

        val session = guard.begin()
        session.ensureOpen()
        session.save { table += "theirs" }

        assertFalse(session.isOver)
        assertEquals(listOf("theirs"), table)
    }

    @Test
    fun `everything that is done inside is of the session in which it began`() = runTest {
        val work = launch {
            guard.during {
                guard.save { table += "in time" }
                guard.clear { table.clear() }
                // As a part of something else, which has to be of the same session.
                guard.during { guard.save { table += "late" } }
            }
        }
        work.join()

        assertTrue(work.isCancelled)
        assertEquals(emptyList(), table)
        guard.save { table += "what is written now" }
        assertEquals(listOf("what is written now"), table)
    }

    @Test
    fun `what is saved as a part of something else does not wait for itself`() = runTest {
        guard.during { guard.save { guard.save { table += "a" }; guard.begin().save { table += "b" } } }
        assertTrue(guard.begin().saveIfOpen { guard.begin().saveIfOpen { table += "c" } })

        assertEquals(listOf("a", "b", "c"), table)
    }

    @Test
    fun `whoever has to say how it ended is told and goes on`() = runTest {
        val session = guard.begin()
        assertTrue(session.saveIfOpen { table += "in time" })
        guard.clear { table.clear() }

        assertFalse(session.saveIfOpen { table += "late" })
        assertEquals(emptyList(), table)
    }

    @Test
    fun `closing the session of a module does not stop another one`() = runTest {
        val another = SignOutGuard()

        another.during {
            guard.clear { table.clear() }
            another.save { table += "theirs" }
        }

        assertEquals(listOf("theirs"), table)
    }

    @Test
    fun `what is being saved is finished before everything is deleted`() = runTest {
        val isSaved = CompletableDeferred<Unit>()
        launch { guard.begin().save { isSaved.await(); table += "a" } }
        runCurrent()
        launch { guard.clear { table.clear() } }
        runCurrent()

        isSaved.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(emptyList(), table)
    }
}
