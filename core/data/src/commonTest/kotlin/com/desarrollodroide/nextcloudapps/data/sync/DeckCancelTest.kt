package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What happens in Deck when whoever asks for something stops waiting for it. */
class DeckCancelTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val app = phone.app
    private val account = phone.account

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
        phone.sync(board.id)
    }

    @Test
    fun `whoever stops waiting for a download gets no answer`() = runTest {
        val downloads = mapOf<String, suspend () -> Any>(
            "lists" to { app.stacks.getStacks(account, board.id) },
            "lists of the server" to { app.stacks.getServerStacks(board.id) },
            "archived cards" to { app.stacks.fetchArchivedCards(board.id) },
            "board" to { app.boards.refreshBoard(account, board.id) },
            "boards" to { app.boards.fetchBoardsFromServer(account) },
            "comments" to { app.comments.getComments(account, milk.id) },
            "all" to { app.manageBoards.syncBoards(account) }
        )
        val answers = mutableMapOf<String, Any>()
        for ((name, download) in downloads) {
            server.before = { delay(1_000) }
            val waiting = launch { answers[name] = download() }
            delay(500)
            waiting.cancelAndJoin()
            server.before = {}
        }

        // As one more failure, it would be shown to whoever is not there any more.
        assertEquals(emptyMap(), answers)
    }

    @Test
    fun `the queue that is stopped halfway gives no answer and goes on another time`() = runTest {
        server.before = { throw RuntimeException("offline") }
        listOf("Bread", "Eggs").forEach {
            app.cards.createCard(account, board.id, todo.id, CreateCardRequest(title = it)).getOrThrow()
        }
        server.before = { delay(1_000) }
        var answer: Any? = null
        // The boards, the cards, and in the middle of the first new one.
        val upload = launch { answer = app.queue.syncPendingOperations(account) }
        delay(2_500)
        upload.cancelAndJoin()
        server.before = {}
        assertNull(answer)

        phone.sync(board.id)

        assertEquals(listOf("Bread", "Eggs", "Milk"), server.cards.values.map { it.title }.sorted())
    }

    @Test
    fun `what is written is saved even if whoever wrote it does not wait`() = runTest {
        server.labels[99] = FakeDeckServer.SLabel(99, board.id, "Urgent", "ff0000")
        server.changes++
        phone.sync(board.id)
        server.before = { delay(1_000) }

        val writes = listOf<suspend () -> Any>(
            { app.boards.updateBoard(account, board.id, UpdateBoardRequest(title = "House")) },
            { app.stacks.createStack(account, board.id, "Later", 999) },
            { app.boards.createLabel(account, board.id, "Cheap", "00ff00") },
            { app.cards.assignLabelToCard(account, board.id, todo.id, milk.id, 99) },
            { app.cards.assignUserToCard(account, board.id, todo.id, milk.id, "bob") },
            { app.comments.createComment(account, milk.id, "Bought", null) }
        )
        for (write in writes) {
            val writing = launch { write() }
            delay(500)
            writing.cancelAndJoin()
        }

        assertEquals("House", board.title)
        assertEquals(listOf("To do", "Later"), server.visibleStacks(board.id).map { it.title })
        assertEquals(setOf("Urgent", "Cheap"), server.labels.values.map { it.title }.toSet())
        assertEquals(listOf(99) to listOf("bob"), milk.labels.toList() to milk.users.toList())
        assertEquals(listOf("Bought"), server.comments.values.map { it.message })
        assertEquals(emptyList(), phone.here.cardLabels.filter { it.syncStatus != SyncStatus.SYNCED })
    }

    private companion object {
        var firstId = 0
    }
}
