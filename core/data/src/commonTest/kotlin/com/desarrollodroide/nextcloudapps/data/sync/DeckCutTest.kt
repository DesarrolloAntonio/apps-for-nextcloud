package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Deck when the app dies between two writes, and when a card is deleted while it is being saved. */
class DeckCutTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val account = phone.account
    private val here = phone.here
    private val app get() = phone.app

    // The app remembers in memory which id each thing was given, so every test has its own.
    init { repeat(firstId) { server.nextId() }; firstId += 100 }

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val milk = FakeDeckServer.SCard(server.nextId(), todo.id, "Milk", "")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        server.stacks[todo.id] = todo
        server.cards[milk.id] = milk
        sync()
    }

    private suspend fun sync() = phone.sync(board.id)

    private suspend fun offline(block: suspend () -> Unit) {
        server.before = { throw RuntimeException("offline") }
        block()
        server.before = {}
    }

    /**
     * Uploads what is waiting and dies right after the write that makes [isCutHere] true. Nothing that comes afterwards
     * is written nor sent. Then the app is opened again, with a connection.
     */
    private suspend fun uploadAndDieWhen(isCutHere: () -> Boolean) {
        phone.isCutHere = isCutHere
        phone.killedIn { app.queue.syncPendingOperations(account) }
        sync()
        sync()
    }

    private fun titlesOnServer() = server.cards.values.filter { server.isVisible(it) }.map { it.title }.sorted()

    private suspend fun create(title: String) =
        app.cards.createCard(account, board.id, todo.id, CreateCardRequest(title = title)).getOrThrow()

    private suspend fun rename(title: String) = app.cards
        .updateCard(account, board.id, todo.id, milk.id, UpdateCardRequest(title = Patch.Set(title))).getOrThrow()

    private suspend fun delete() = app.cards.deleteCard(account, board.id, todo.id, milk.id).getOrThrow()

    // ── A cut while the temporary row is being changed for the real one ──

    @Test
    fun `if the answer of a new card is lost it is not made twice`() = runTest {
        // The pair of the ones below: this one is already solved.
        offline { create("Bread") }
        server.afterwards = { if (server.cards.values.any { it.title == "Bread" }) throw RuntimeException("lost") }
        app.queue.syncPendingOperations(account)
        server.afterwards = {}

        sync()

        assertEquals(listOf("Bread", "Milk"), titlesOnServer())
    }

    @Test
    fun `a new card is not made twice`() = runTest {
        offline { create("Bread") }

        uploadAndDieWhen { here.cards.values.any { it.title == "Bread" && it.id > 0 } }

        assertEquals(listOf("Bread", "Milk"), titlesOnServer())
    }

    @Test
    fun `a new card that was marked as done stays done`() = runTest {
        offline {
            val bread = create("Bread")
            app.cards.updateCard(account, board.id, todo.id, bread.id, UpdateCardRequest(done = Patch.Set(TODAY)))
        }

        // The POST does not carry that it is done.
        uploadAndDieWhen { !here.isInTransaction && here.cards.values.any { it.title == "Bread" && it.id > 0 } }

        assertEquals(listOf(TODAY), server.cards.values.filter { it.title == "Bread" }.map { it.done })
    }

    @Test
    fun `a new list is not made twice`() = runTest {
        offline { app.stacks.createStack(account, board.id, "Shopping", 1).getOrThrow() }

        uploadAndDieWhen { here.stacks.values.any { it.title == "Shopping" && it.id > 0 } }

        assertEquals(listOf("Shopping", "To do"), server.visibleStacks(board.id).map { it.title }.sorted())
    }

    @Test
    fun `a new board is not made twice`() = runTest {
        offline { app.boards.createBoard(account, "Holidays", "ff0000").getOrThrow() }

        uploadAndDieWhen { here.boards.values.any { it.title == "Holidays" && it.id > 0 } }

        assertEquals(listOf("Holidays", "Home"), server.boards.values.map { it.title }.sorted())
    }

    @Test
    fun `a new label stays on its card`() = runTest {
        offline {
            val label = app.boards.createLabel(account, board.id, "Urgent", "ff0000").getOrThrow()
            app.cards.assignLabelToCard(account, board.id, todo.id, milk.id, label.id).getOrThrow()
        }

        uploadAndDieWhen { here.labels.values.none { it.title == "Urgent" && it.id < 0 } }

        assertEquals(listOf("Urgent"), milk.labels.map { server.labels.getValue(it).title })
    }

    // ── Deleting a card while what was written in it is being saved ──

    @Test
    fun `a card deleted while the server does not answer stays deleted`() = runTest {
        server.before = { delay(30_000); throw RuntimeException("timeout") }
        val edit = launch { rename("Oat milk") }
        delay(5_000)
        joinAll(edit, launch { delete() })
        val statusAfterwards = here.cards[milk.id]?.syncStatus

        server.before = {}
        sync()

        assertTrue(milk.deleted, "the user deleted it, and it was left as $statusAfterwards: it is back as '${milk.title}'")
    }

    @Test
    fun `a card deleted while its change goes up stays deleted even if deleting it fails`() = runTest {
        var requests = 0
        server.before = {
            delay(10)
            // It is read, it is changed, and then the connection breaks.
            if (++requests >= 3) throw RuntimeException("offline")
        }
        val edit = launch { rename("Oat milk") }
        delay(15)
        joinAll(edit, launch { delete() })
        val statusAfterwards = here.cards[milk.id]?.syncStatus

        server.before = {}
        sync()

        assertTrue(milk.deleted, "the user deleted it, and it was left as $statusAfterwards: it is back as '${milk.title}'")
    }

    @Test
    fun `a card deleted without a connection is deleted afterwards`() = runTest {
        // The pair of the two above: without an edit in between it works.
        offline { delete() }
        assertEquals(SyncStatus.PENDING_DELETE, here.cards[milk.id]?.syncStatus)

        sync()

        assertTrue(milk.deleted)
    }

    private companion object {
        var firstId = 0
        const val TODAY = "2027-01-01T00:00:00+00:00"
    }
}
