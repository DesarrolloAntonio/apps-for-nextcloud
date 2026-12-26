package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckStore
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageBoardUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.CancellationException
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

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val server = FakeDeckServer()
    private val db = FakeDeckDatabase()
    private val here = db.store
    private val settings = MapSettings()
    private var app = App()

    /** What is in memory, and is made again when the app is opened. */
    private inner class App {
        val boards =
            BoardRepositoryImpl(server, StubActivityApi(), db, settings, ::inTransaction) { server.now.toLong() }
        val stacks = StackRepositoryImpl(server, db, settings, ::inTransaction)
        val cards = CardRepositoryImpl(server, db, ::inTransaction) { server.now.toLong() }
        val queue = DeckSyncManager(server, server, boards, stacks, cards, CommentRepositoryImpl(server, db.commentDao()))
        val manageBoards = ManageBoardUseCase(boards, queue)
    }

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

    /** How everything was when the transaction that is open began: with a cut in it, Room goes back there. */
    private var beforeTransaction: (() -> Unit)? = null

    private suspend fun inTransaction(block: suspend () -> Unit) {
        if (beforeTransaction != null) return block()
        beforeTransaction = here.photo()
        try {
            block()
        } finally {
            beforeTransaction = null
        }
    }

    private suspend fun sync() {
        app.manageBoards.syncBoards(account).getOrThrow()
        app.stacks.getStacks(account, board.id).getOrThrow()
        server.now += 3_600
    }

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
        var asItWas: (() -> Unit)? = null
        here.onWrite = {
            if (asItWas == null && isCutHere()) asItWas = beforeTransaction ?: here.photo()
            if (asItWas != null) throw CancellationException("killed")
        }
        server.before = { if (asItWas != null) throw CancellationException("killed") }
        app.queue.syncPendingOperations(account)

        here.onWrite = {}
        server.before = {}
        checkNotNull(asItWas) { "it never got to the cut" }.invoke()
        app = App()
        sync()
        sync()
    }

    private fun FakeDeckStore.photo(): () -> Unit {
        val maps = listOf(boards, stacks, cards, labels, aclRules, comments, attachments, assignedUsers)
        val copies = maps.map { it.toMap() }
        val labelsOfCards = cardLabels.toSet()
        val copiesOfCards = cloneOps.toList()
        return {
            maps.zip(copies).forEach { (map, copy) ->
                @Suppress("UNCHECKED_CAST")
                (map as MutableMap<Any, Any>).run { clear(); putAll(copy as Map<Any, Any>) }
            }
            cardLabels.clear(); cardLabels += labelsOfCards
            cloneOps.clear(); cloneOps += copiesOfCards
        }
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
        app = App()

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
    }
}
