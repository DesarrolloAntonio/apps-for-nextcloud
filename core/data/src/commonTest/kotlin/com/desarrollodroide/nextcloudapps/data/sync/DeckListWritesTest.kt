package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageStacksUseCase
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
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

/** The lists are on the device before anybody is asked, and go up as the queue would take them. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckListWritesTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val here = phone.here

    // The app remembers in memory which id each thing was given, so every test has its own.
    init { repeat(firstId) { server.nextId() }; firstId += 100 }

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val doing = FakeDeckServer.SStack(server.nextId(), board.id, "Doing", 1)
    private val done = FakeDeckServer.SStack(server.nextId(), board.id, "Done", 2)
    private val milk = FakeDeckServer.SCard(server.nextId(), todo.id, "Milk", "")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        listOf(todo, doing, done).forEach { server.stacks[it.id] = it }
        server.cards[milk.id] = milk
        sync()
    }

    private suspend fun sync() = phone.sync(board.id)

    private suspend fun create(title: String): Result<Stack> =
        ManageStacksUseCase(phone.app.stacks).createStack(phone.account, board.id, title)

    private suspend fun rename(id: Int, title: String): Result<Stack> =
        ManageStacksUseCase(phone.app.stacks).renameStack(phone.account, board.id, id, title)

    private suspend fun delete(id: Int): Result<Unit> =
        ManageStacksUseCase(phone.app.stacks).deleteStack(phone.account, board.id, id)

    /** Leaves the last one the first. */
    private suspend fun reorder(): List<Result<Stack>> {
        val now = phone.db.stackDao().getStacksByBoardId(board.id)
            .map { Stack(it.id, it.title, board.id, lastModified = 0, order = it.order) }
        return ManageStacksUseCase(phone.app.stacks)
            .reorderStacks(phone.account, board.id, listOf(now.last()) + now.dropLast(1))
    }

    private fun shown() = here.stacks.values.filter { it.deletedAt == 0 }.sortedBy { it.order }.map { it.title }
    private fun there() = server.visibleStacks(board.id).sortedBy { it.order }.map { it.title }
    private fun waiting(): List<StackEntity> = here.stacks.values.filter { it.syncStatus != SyncStatus.SYNCED }
    private fun assertBothHave(vararg titles: String) {
        assertEquals(titles.toList(), there(), "on the server")
        assertEquals(titles.toList(), shown(), "here")
        assertEquals(emptyList(), waiting())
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
        } finally {
            answer.complete(Unit)
            writing.join()
            server.before = {}
        }
    }

    // ── First here ──

    @Test
    fun `what is done with a list is on the device before the server answers`() = runTest {
        whileTheServerIsSilent({ create("Later").getOrThrow() }) {
            assertEquals(listOf("To do", "Doing", "Done", "Later"), shown())
            assertEquals(1, waiting().size)
        }
        assertBothHave("To do", "Doing", "Done", "Later")

        whileTheServerIsSilent({ rename(doing.id, "Now").getOrThrow() }) {
            assertEquals(listOf("To do", "Now", "Done", "Later"), shown())
            assertEquals(1, waiting().size)
        }
        assertBothHave("To do", "Now", "Done", "Later")

        whileTheServerIsSilent({ reorder().forEach { it.getOrThrow() } }) {
            assertEquals(listOf("Later", "To do", "Now", "Done"), shown())
            assertEquals(4, waiting().size)
        }
        assertBothHave("Later", "To do", "Now", "Done")

        whileTheServerIsSilent({ delete(doing.id).getOrThrow() }) {
            assertEquals(listOf("Later", "To do", "Done"), shown())
            assertEquals(1, waiting().size)
        }
        assertBothHave("Later", "To do", "Done")
    }

    @Test
    fun `whoever creates a list gets it with its real id`() = runTest {
        val later = create("Later").getOrThrow()

        assertEquals("Later", server.stacks[later.id]?.title)
    }

    // ── It cannot go up now ──

    @Test
    fun `what is done with a list and gets no answer ends up done once`() = runTest {
        suspend fun withoutAnswer(request: Int = 1, block: suspend () -> Unit) {
            var left = request
            server.afterwards = { if (--left == 0) throw RuntimeException("lost") }
            block()
            server.afterwards = {}
            assertTrue(waiting().isNotEmpty())
            sync()
        }

        withoutAnswer { create("Later").getOrThrow() }
        assertBothHave("To do", "Doing", "Done", "Later")
        withoutAnswer(request = 2) { rename(doing.id, "Now").getOrThrow() }
        assertBothHave("To do", "Now", "Done", "Later")
        withoutAnswer(request = 3) { reorder().forEach { it.getOrThrow() } }
        assertBothHave("Later", "To do", "Now", "Done")
        withoutAnswer { delete(doing.id).getOrThrow() }
        assertBothHave("Later", "To do", "Done")
    }

    @Test
    fun `a server in maintenance leaves what is done waiting`() = runTest {
        server.before = { throw HttpException(503, "Service Unavailable") }
        create("Later").getOrThrow()
        rename(todo.id, "Soon").getOrThrow()
        delete(done.id).getOrThrow()
        server.before = {}
        assertEquals(3, waiting().size)

        sync()

        assertBothHave("Soon", "Doing", "Later")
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

            dying { create("Later") }
            assertBothHave("To do", "Doing", "Done", "Later")
            // Reading the lists is the first request.
            dying(request = 2) { rename(doing.id, "Now") }
            assertBothHave("To do", "Now", "Done", "Later")
            dying(request = 2) { reorder() }
            assertBothHave("Later", "To do", "Now", "Done")
            dying { delete(server.stacks.values.single { it.title == "Later" && !it.deleted }.id) }
            assertBothHave("To do", "Now", "Done")
            rename(doing.id, "Doing").getOrThrow()
        }
    }

    // ── The server says no ──

    @Test
    fun `what the server refuses is as it was`() = runTest {
        server.isReadOnly = true

        val results = listOf(create("Later"), rename(todo.id, "Soon"), delete(doing.id)) + reorder()

        assertTrue(results.all { (it.exceptionOrNull() as? HttpException)?.statusCode == 403 }, "$results")
        assertBothHave("To do", "Doing", "Done")
    }

    @Test
    fun `a refused name does not take away a later one nor what waits from before`() = runTest {
        offline { reorder() }
        assertEquals(3, waiting().size)
        server.before = { delay(10) }
        // The lists are read, and then the change is refused.
        var changes = 0
        server.refusing = { ++changes == 1 }

        val first = async { rename(todo.id, "Soon") }
        delay(15)
        val second = async { rename(todo.id, "Today") }

        assertTrue(first.await().isFailure)
        assertTrue(second.await().isSuccess)
        server.before = {}
        assertEquals(listOf("Done", "Today", "Doing"), shown())
        sync()
        assertBothHave("Done", "Today", "Doing")
    }

    @Test
    fun `a refused name or place leaves the one that was waiting from before`() = runTest {
        offline {
            rename(todo.id, "Soon").getOrThrow()
            reorder()
        }
        server.isReadOnly = true
        assertTrue(rename(todo.id, "Today").isFailure)
        assertTrue(reorder().all { it.isFailure })
        assertEquals(listOf("Done", "Soon", "Doing"), shown())

        server.isReadOnly = false
        sync()

        assertBothHave("Done", "Soon", "Doing")
    }

    // ── While it goes up ──

    @Test
    fun `a list changed while it goes up ends as the last thing that was done`() = runTest {
        server.before = { delay(10) }

        val creating = listOf("Later", "Never").map { launch { create(it) } }
        delay(5)
        fun id(title: String) = here.stacks.values.single { it.title == title }.id
        val later = id("Later")
        val renaming = launch { rename(later, "Some day") }
        delete(id("Never")).getOrThrow()
        creating.forEach { it.join() }
        renaming.join()
        server.before = {}
        sync()
        assertBothHave("To do", "Doing", "Done", "Some day")

        server.before = { delay(10) }
        val first = launch { rename(todo.id, "Soon") }
        delay(15)
        // With the id that the screen had when it was opened.
        val others = listOf(launch { rename(todo.id, "Today") }, launch { delete(later) })
        first.join()
        others.forEach { it.join() }
        server.before = {}
        assertBothHave("Today", "Doing", "Done")
    }

    @Test
    fun `a card written in a list that is going up goes up behind it`() = runTest {
        server.before = { delay(10) }

        val creating = launch { create("Later") }
        delay(5)
        val later = here.stacks.values.single { it.title == "Later" }.id
        val request = CreateCardRequest(title = "Bread")
        phone.app.cards.createCard(phone.account, board.id, later, request).getOrThrow()
        creating.join()
        // The dialog was opened before the list had its real id.
        phone.app.cards.createCard(phone.account, board.id, later, CreateCardRequest(title = "Eggs")).getOrThrow()

        val list = server.stacks.values.single { it.title == "Later" }
        assertEquals(
            listOf("Bread", "Eggs"), server.cards.values.filter { it.stackId == list.id }.map { it.title }
        )
        assertTrue(here.cards.values.all { it.syncStatus == SyncStatus.SYNCED })
    }

    // ── Somebody else ──

    @Test
    fun `renaming a list that somebody deleted does not bring it back`() = runTest {
        todo.deleted = true

        rename(todo.id, "Soon").getOrThrow()
        sync()

        assertBothHave("Doing", "Done")
    }

    @Test
    fun `a new list with the name of one that has just been deleted is another one`() = runTest {
        offline {
            delete(todo.id).getOrThrow()
            create("To do").getOrThrow()
        }

        sync()

        assertBothHave("Doing", "Done", "To do")
        assertTrue(todo.deleted)
        assertTrue(here.cards.isEmpty(), "with the old one go its cards")
    }

    private companion object {
        var firstId = 0
    }
}
