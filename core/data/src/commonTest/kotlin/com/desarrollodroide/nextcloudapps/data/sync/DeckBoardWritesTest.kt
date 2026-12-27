package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The boards are on the device before anybody is asked, and go up as the queue would take them. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckBoardWritesTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val here = phone.here
    private val account = phone.account

    // The app remembers in memory which id each thing was given, so every test has its own.
    init { repeat(firstId) { server.nextId() }; firstId += 100 }

    private val home = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val work = FakeDeckServer.SBoard(server.nextId(), "Work", "0082c9")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        listOf(home, work).forEach { server.boards[it.id] = it }
        sync()
    }

    private suspend fun sync() {
        phone.app.manageBoards.syncBoards(account).getOrThrow()
        server.now += 3_600
    }

    private suspend fun create(title: String): Result<Board> = phone.app.boards.createBoard(account, title, "ff0000")
    private suspend fun rename(title: String, id: Int = home.id) =
        phone.app.boards.updateBoard(account, id, UpdateBoardRequest(title = title))
    private suspend fun archive(id: Int = home.id) =
        phone.app.boards.updateBoard(account, id, UpdateBoardRequest(archived = true))
    private suspend fun delete(id: Int = home.id) = phone.app.boards.deleteBoard(account, id)

    private fun shown() = here.boards.values.filter { it.syncStatus != SyncStatus.PENDING_DELETE && it.deletedAt == 0 }
        .map { if (it.archived) "(${it.title})" else it.title }.sorted()
    private fun there() = server.boards.values.filter { it.deletedAt == 0 }
        .map { if (it.archived) "(${it.title})" else it.title }.sorted()
    private fun waiting() = here.boards.values.count { it.syncStatus != SyncStatus.SYNCED }

    private fun assertBothHave(vararg titles: String) {
        assertEquals(titles.toList(), there(), "on the server")
        assertEquals(titles.toList(), shown(), "here")
        assertEquals(0, waiting())
    }

    private suspend fun offline(block: suspend () -> Unit) {
        server.before = { throw RuntimeException("offline") }
        block()
        server.before = {}
    }

    private suspend fun TestScope.whileTheServerIsSilent(write: suspend () -> Unit, look: () -> Unit) {
        val answer = CompletableDeferred<Unit>()
        server.before = { answer.await() }
        val writing = launch { write() }
        runCurrent()
        try {
            look()
            assertEquals(1, waiting())
        } finally {
            answer.complete(Unit)
            writing.join()
            server.before = {}
        }
    }

    @Test
    fun `what is done with a board is on the device before the server answers`() = runTest {
        whileTheServerIsSilent({ create("Trip").getOrThrow() }) {
            assertEquals(listOf("Home", "Trip", "Work"), shown())
        }
        whileTheServerIsSilent({ rename("House").getOrThrow() }) {
            assertEquals(listOf("House", "Trip", "Work"), shown())
        }
        whileTheServerIsSilent({ archive().getOrThrow() }) { assertEquals(listOf("(House)", "Trip", "Work"), shown()) }
        whileTheServerIsSilent({ delete(work.id).getOrThrow() }) { assertEquals(listOf("(House)", "Trip"), shown()) }
        assertBothHave("(House)", "Trip")
    }

    @Test
    fun `whoever creates a board gets it with its real id`() = runTest {
        val trip = create("Trip").getOrThrow()

        assertEquals("Trip", server.boards[trip.id]?.title)
    }

    // ── It cannot go up now ──

    @Test
    fun `what gets no answer ends up done once`() = runTest {
        suspend fun withoutAnswer(request: Int = 1, block: suspend () -> Unit) {
            var left = request
            server.afterwards = { if (--left == 0) throw RuntimeException("lost") }
            block()
            server.afterwards = {}
            assertEquals(1, waiting())
            sync()
        }

        withoutAnswer { create("Trip").getOrThrow() }
        assertBothHave("Home", "Trip", "Work")
        // The board is read, and then changed.
        withoutAnswer(request = 2) { rename("House").getOrThrow() }
        assertBothHave("House", "Trip", "Work")
        withoutAnswer { delete().getOrThrow() }
        assertBothHave("Trip", "Work")
    }

    @Test
    fun `a server in maintenance leaves what is done waiting`() = runTest {
        server.before = { throw HttpException(503, "Service Unavailable") }
        create("Trip").getOrThrow()
        archive().getOrThrow()
        delete(work.id).getOrThrow()
        server.before = {}
        assertEquals(3, waiting())

        sync()

        assertBothHave("(Home)", "Trip")
    }

    @Test
    fun `if the app dies before the server answers the queue finishes`() = runTest {
        for (isDone in listOf(false, true)) {
            suspend fun dying(request: Int = 1, block: suspend () -> Unit) {
                var left = request
                val die: suspend () -> Unit = { if (--left == 0) phone.die() }
                if (isDone) server.afterwards = die else server.before = die
                phone.killedIn(block)
                server.before = {}
                server.afterwards = {}
                sync()
            }

            dying { create("Trip") }
            assertBothHave("Home", "Trip", "Work")
            dying(request = 2) { rename("House") }
            assertBothHave("House", "Trip", "Work")
            dying { delete(server.boards.values.single { it.title == "Trip" && it.deletedAt == 0 }.id) }
            assertBothHave("House", "Work")
            rename("Home").getOrThrow()
        }
    }

    // ── The server says no ──

    @Test
    fun `what the server refuses is as it was`() = runTest {
        val before = here.boards.toMap()
        server.isReadOnly = true

        val results = listOf(create("Trip"), rename("House"), archive(), delete())

        assertTrue(results.all { (it.exceptionOrNull() as? HttpException)?.statusCode == 403 }, "$results")
        assertBothHave("Home", "Work")
        assertEquals(before.keys, here.boards.keys)
    }

    @Test
    fun `a refused name does not take away a later one nor what waits from before`() = runTest {
        offline { archive().getOrThrow() }
        server.before = { delay(10) }
        var changes = 0
        server.refusing = { ++changes == 1 }

        val first = async { rename("House") }
        delay(15)
        val second = async { rename("Flat") }

        assertTrue(first.await().isFailure)
        assertTrue(second.await().isSuccess)
        assertBothHave("(Flat)", "Work")
    }

    @Test
    fun `a refused name leaves the one that was waiting from before`() = runTest {
        offline { rename("House").getOrThrow() }
        server.isReadOnly = true
        assertTrue(rename("Flat").isFailure)
        assertEquals(listOf("House", "Work"), shown())

        server.isReadOnly = false
        sync()

        assertBothHave("House", "Work")
    }

    // ── While it goes up ──

    @Test
    fun `a board changed while it goes up ends as the last thing that was done`() = runTest {
        server.before = { delay(10) }

        val creating = listOf("Trip", "Never").map { launch { create(it) } }
        delay(5)
        fun id(title: String) = here.boards.values.single { it.title == title }.id
        val trip = id("Trip")
        val others = listOf(launch { rename("Holidays", trip) }, launch { delete(id("Never")) })
        (creating + others).forEach { it.join() }
        server.before = {}
        sync()
        assertBothHave("Holidays", "Home", "Work")

        server.before = { delay(10) }
        val renaming = launch { rename("House") }
        delay(15)
        // With the id that the screen had when it was opened.
        val last = listOf(launch { archive() }, launch { delete(trip) })
        renaming.join()
        last.forEach { it.join() }
        assertBothHave("(House)", "Work")
    }

    @Test
    fun `a name written while the boards come down is not lost`() = runTest {
        home.color = "00ff00"
        work.color = "00ff00"
        server.changes++
        var isWritten = false
        // Between any two things that are done with the database, also when the answer is being stored.
        var left = 0
        for (moment in 0..60) {
            left = moment
            isWritten = false
            here.onAccess = {
                if (!isWritten && left-- == 0) {
                    isWritten = true
                    rename("House $moment").getOrThrow()
                }
            }
            sync()
            // The next answer would hide it.
            if (isWritten) assertEquals(listOf("House $moment", "Work"), shown())
            phone.app.boards.refreshBoard(account, home.id).getOrThrow()
            here.onAccess = {}
            server.changes++
            if (isWritten) assertBothHave("House $moment", "Work")
        }
    }

    @Test
    fun `a board that is going up when the account leaves is not left for the next one`() = runTest {
        server.before = { delay(10) }

        val creating = launch { create("Trip") }
        delay(5)
        phone.app.boards.clearLocalCache()
        creating.join()

        // As one more to delete, the next account would delete it on the server.
        assertTrue(here.boards.isEmpty())
    }

    @Test
    fun `a list whose answer is lost is not there twice after looking at the board`() = runTest {
        server.afterwards = { server.afterwards = {}; throw RuntimeException("lost") }
        phone.app.stacks.createStack(account, home.id, "Later", 0).getOrThrow()

        // Also asked from the details of the board, which does not go through the queue.
        phone.app.boards.refreshBoard(account, home.id).getOrThrow()
        assertEquals(1, here.stacks.size)
        sync()

        assertEquals(listOf("Later"), server.visibleStacks(home.id).map { it.title })
        assertEquals(1, here.stacks.size)
    }

    @Test
    fun `what is put in a board that is going up goes up behind it`() = runTest {
        server.before = { delay(10) }

        val creating = launch { create("Trip") }
        delay(5)
        val trip = here.boards.values.single { it.title == "Trip" }.id
        val packing = launch { phone.app.stacks.createStack(account, trip, "Pack", 0).getOrThrow() }
        creating.join()
        packing.join()
        // It is still open with the id that it had.
        val boots = phone.app.stacks.createStack(account, trip, "Buy", 1).getOrThrow()
        val request = CreateCardRequest(title = "Boots")
        phone.app.cards.createCard(account, trip, boots.id, request).getOrThrow()
        phone.app.boards.createLabel(account, trip, "Cheap", "00ff00").getOrThrow()
        server.before = {}
        sync()

        val board = server.boards.values.single { it.title == "Trip" }
        assertEquals(setOf("Pack", "Buy"), server.visibleStacks(board.id).map { it.title }.toSet())
        assertEquals(listOf("Boots" to boots.id), server.cards.values.map { it.title to it.stackId })
        assertEquals(listOf("Cheap" to board.id), server.labels.values.map { it.title to it.boardId })
    }

    private companion object {
        var firstId = 0
    }
}
