package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A card stays where the user leaves it, with a connection or without it. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckMovesTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val here = phone.here

    // The app remembers in memory which id each thing was given, so every test has its own.
    init { repeat(firstId) { server.nextId() }; firstId += 100 }

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val doing = FakeDeckServer.SStack(server.nextId(), board.id, "Doing", 1)
    /** As the web leaves them: nobody has numbered them. */
    private val cards = listOf("a", "b", "c", "d").associateWith {
        FakeDeckServer.SCard(server.nextId(), todo.id, it, "").also { card -> card.order = 999 }
    }
    private val other = FakeDeckServer.SCard(server.nextId(), doing.id, "x", "").also { it.order = 999 }

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        listOf(todo, doing).forEach { server.stacks[it.id] = it }
        (cards.values + other).forEach { server.cards[it.id] = it }
        sync()
    }

    private suspend fun sync() = phone.sync(board.id)

    private suspend fun move(card: String, to: Int, list: FakeDeckServer.SStack = todo): Result<List<Card>> {
        val id = cards.getValue(card).id
        return phone.app.cards.reorderCard(phone.account, board.id, here.cards.getValue(id).stackId, id, to, list.id)
    }

    private suspend fun rename(card: String, title: String) = cards.getValue(card).id.let { id ->
        val request = UpdateCardRequest(title = Patch.Set(title))
        phone.app.cards.updateCard(phone.account, board.id, here.cards.getValue(id).stackId, id, request)
    }

    private fun shown(list: FakeDeckServer.SStack = todo) = here.cards.values
        .filter { it.stackId == list.id && !it.archived }
        .sortedWith(compareBy({ it.order }, { it.id < 0 }, { abs(it.id) })).map { it.title }
    private fun there(list: FakeDeckServer.SStack = todo) = server.cards.values
        .filter { it.stackId == list.id && !it.deleted && !it.archived }
        .sortedWith(compareBy({ it.order }, { it.id })).map { it.title }

    private fun assertBothHave(vararg titles: String, list: FakeDeckServer.SStack = todo) {
        assertEquals(titles.toList(), there(list), "on the server")
        assertEquals(titles.toList(), shown(list), "here")
        assertEquals(emptyList(), here.cards.values.filter { it.syncStatus != SyncStatus.SYNCED })
    }

    private suspend fun offline(block: suspend () -> Unit) {
        server.before = { throw RuntimeException("offline") }
        block()
        server.before = {}
    }

    // ── First here ──

    @Test
    fun `a card is where it was left before the server answers and with one request`() = runTest {
        val answer = CompletableDeferred<Unit>()
        server.before = { answer.await() }
        val before = server.requests
        val moving = launch { move("c", to = 0).getOrThrow() }
        runCurrent()
        try {
            assertEquals(listOf("c", "a", "b", "d"), shown())
        } finally {
            answer.complete(Unit)
            moving.join()
        }

        assertBothHave("c", "a", "b", "d")
        assertEquals(1, server.requests - before)
    }

    // ── It cannot go up now ──

    @Test
    fun `a card moved without a connection is in the same place on the server`() = runTest {
        offline { move("c", to = 0).getOrThrow() }

        sync()

        assertBothHave("c", "a", "b", "d")
    }

    @Test
    fun `a card moved to another list without a connection is in its place there`() = runTest {
        offline {
            move("c", to = 0, list = doing).getOrThrow()
            move("a", to = 2, list = doing).getOrThrow()
        }

        sync()

        assertBothHave("b", "d")
        assertBothHave("c", "x", "a", list = doing)
    }

    @Test
    fun `a card moved and changed without a connection keeps both things`() = runTest {
        offline {
            rename("c", "C").getOrThrow()
            move("c", to = 0, list = doing).getOrThrow()
        }

        sync()

        assertBothHave("C", "x", list = doing)
    }

    @Test
    fun `a list put in any order without a connection has it on the server`() = runTest {
        val random = Random(7)
        repeat(40) { round ->
            val target = cards.keys.shuffled(random)
            offline {
                // As dragging does it: one after another, from the top.
                target.forEachIndexed { place, card -> if (shown()[place] != card) move(card, to = place).getOrThrow() }
            }
            assertEquals(target, shown(), "$round")

            sync()

            assertBothHave(*target.toTypedArray())
        }
    }

    @Test
    fun `a move whose answer is lost or in which the app dies ends up done`() = runTest {
        server.afterwards = { server.afterwards = {}; throw RuntimeException("lost") }
        move("c", to = 0).getOrThrow()
        sync()
        assertBothHave("c", "a", "b", "d")

        server.before = { phone.die() }
        phone.killedIn { move("d", to = 0) }
        server.before = {}
        assertEquals(listOf("d", "c", "a", "b"), shown())
        sync()
        assertBothHave("d", "c", "a", "b")
    }

    // ── The server says no ──

    @Test
    fun `a move that is refused puts everything back but not over what came later`() = runTest {
        server.before = { delay(10) }
        server.refusing = { true }

        val moving = async { move("d", to = 0) }
        delay(5)
        server.before = {}
        offline { rename("a", "A").getOrThrow() }

        assertEquals(403, (moving.await().exceptionOrNull() as? HttpException)?.statusCode)
        server.refusing = { false }
        assertEquals(listOf("A", "b", "c", "d"), shown())
        sync()
        assertBothHave("A", "b", "c", "d")
    }

    // ── Somebody else ──

    @Test
    fun `moving a card that somebody archived moves it in the archive`() = runTest {
        cards.getValue("c").archived = true

        offline { move("c", to = 0, list = doing).getOrThrow() }
        sync()

        val card = cards.getValue("c")
        assertEquals(doing.id to true, card.stackId to card.archived)
        assertEquals(emptyList(), here.cards.values.filter { it.syncStatus != SyncStatus.SYNCED })
    }

    @Test
    fun `moving a card that somebody deleted does not bring it back`() = runTest {
        cards.getValue("c").deleted = true

        offline { move("c", to = 0, list = doing).getOrThrow() }
        sync()

        assertTrue(cards.getValue("c").deleted)
        assertNull(here.cards[cards.getValue("c").id])
    }

    // ── While something else goes up ──

    @Test
    fun `a card moved again while it goes up ends where it was left last`() = runTest {
        server.before = { delay(10) }

        val first = launch { move("c", to = 0, list = doing).getOrThrow() }
        delay(5)
        val second = launch { move("c", to = 1).getOrThrow() }
        first.join()
        second.join()

        assertBothHave("a", "c", "b", "d")
        assertBothHave("x", list = doing)
    }

    @Test
    fun `a card moved while the board comes down stays where it was left`() = runTest {
        server.afterwards = {
            server.afterwards = {}
            move("c", to = 0, list = doing).getOrThrow()
        }

        phone.app.stacks.getStacks(phone.account, board.id).getOrThrow()

        assertBothHave("a", "b", "d")
        assertBothHave("c", "x", list = doing)
    }

    @Test
    fun `a card moved while its title goes up is moved too`() = runTest {
        server.before = { delay(10) }

        val renaming = launch { rename("c", "C").getOrThrow() }
        delay(15)
        val moving = launch { move("c", to = 0).getOrThrow() }
        renaming.join()
        moving.join()

        assertBothHave("C", "a", "b", "d")
    }

    private companion object {
        var firstId = 0
    }
}
