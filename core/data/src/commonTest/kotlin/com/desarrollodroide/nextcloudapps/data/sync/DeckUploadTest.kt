package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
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
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What was done offline goes up to a server where somebody else has been changing things, or whose answer got lost. */
class DeckUploadTest {

    private val account = NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val server = FakeDeckServer()
    private val db = FakeDeckDatabase()
    private val here = db.store
    private val settings = MapSettings()
    private val guard = SignOutGuard()
    private val boards =
        BoardRepositoryImpl(server, StubActivityApi(), db, settings, guard, { it() }) { server.now.toLong() }
    private val stacks = StackRepositoryImpl(server, db, settings, guard, transaction = { it() })
    private val cards = CardRepositoryImpl(server, db, stacks, guard, { it() }) { server.now.toLong() }
    private val comments = CommentRepositoryImpl(server, db, guard, here::transaction) { server.now.toLong() }
    private val queue = DeckSyncManager(server, server, boards, stacks, cards, comments, guard)
    private val manageBoards = ManageBoardUseCase(boards, queue)

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val doing = FakeDeckServer.SStack(server.nextId(), board.id, "Doing", 1)
    private val milk = FakeDeckServer.SCard(server.nextId(), todo.id, "Milk", "")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        listOf(todo, doing).forEach { server.stacks[it.id] = it }
        server.cards[milk.id] = milk
        sync()
    }

    private suspend fun sync() {
        manageBoards.syncBoards(account).getOrThrow()
        open()
        server.now += 3_600
    }

    private suspend fun open() = stacks.getStacks(account, board.id).getOrThrow()

    private suspend fun <T> offline(block: suspend () -> T): T {
        server.before = { throw RuntimeException("offline") }
        return block().also { server.before = {} }
    }

    /** The server does it, but the device does not know. [request] is the one whose answer gets lost. */
    private suspend fun <T> withoutAnswer(request: Int = 1, block: suspend () -> T): T {
        var left = request
        server.afterwards = {
            if (--left == 0) {
                server.afterwards = {}
                throw RuntimeException("lost")
            }
        }
        return block()
    }

    private suspend fun edit(id: Int, request: UpdateCardRequest) {
        val card = here.cards.getValue(id)
        cards.updateCard(account, board.id, card.stackId, id, request).getOrThrow()
    }

    private suspend fun create(title: String, stackId: Int = todo.id, text: String = "") =
        cards.createCard(account, board.id, stackId, CreateCardRequest(title = title, description = text)).getOrThrow()

    private fun cardsOnBoard() = server.cards.values.filter { server.isVisible(it) }.map { it.title }.sorted()
    private fun waiting() = here.cards.values.filter { it.syncStatus != SyncStatus.SYNCED }.map { it.title }

    // ── Somebody else has changed the card ──

    @Test
    fun `a new title does not take the card back from where somebody moved it`() = runTest {
        offline { edit(milk.id, UpdateCardRequest(title = Patch.Set("Oat milk"))) }
        milk.stackId = doing.id

        sync()

        assertEquals("Oat milk" to doing.id, milk.title to milk.stackId)
        assertEquals(doing.id, here.cards.getValue(milk.id).stackId)
    }

    @Test
    fun `with a connection a new title does not take it back either`() = runTest {
        milk.stackId = doing.id

        edit(milk.id, UpdateCardRequest(title = Patch.Set("Oat milk")))

        assertEquals("Oat milk" to doing.id, milk.title to milk.stackId)
    }

    @Test
    fun `what is written on a card that somebody archived goes up`() = runTest {
        offline { edit(milk.id, UpdateCardRequest(description = Patch.Set("Two litres"))) }
        milk.archived = true

        sync()

        assertEquals("Two litres" to true, milk.description to milk.archived)
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `a card archived without an answer does not wait forever`() = runTest {
        withoutAnswer(request = 2) { edit(milk.id, UpdateCardRequest(archived = Patch.Set(true))) }
        assertTrue(milk.archived)

        sync()

        assertTrue(milk.archived)
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `what was written on a card that somebody deleted brings it back`() = runTest {
        offline { edit(milk.id, UpdateCardRequest(description = Patch.Set("Two litres"))) }
        milk.deleted = true

        sync()

        assertEquals(listOf("Milk"), cardsOnBoard())
        assertEquals("Two litres", milk.description)
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `marking as done a card that somebody deleted does not bring it back`() = runTest {
        offline { edit(milk.id, UpdateCardRequest(done = Patch.Set("2027-01-01T00:00:00+00:00"))) }
        milk.deleted = true

        sync()

        assertTrue(milk.deleted)
        assertFalse(milk.id in here.cards)
    }

    @Test
    fun `a card written in a list that somebody deleted goes to one with its name and nothing else`() = runTest {
        offline { create("Bread") }
        todo.deleted = true

        sync()

        assertEquals(listOf("Bread"), cardsOnBoard())
        assertEquals(listOf("Doing", "To do"), server.visibleStacks(board.id).map { it.title }.sorted())
        assertEquals(listOf("Bread"), here.cards.values.map { it.title })
    }

    @Test
    fun `two cards written in a list that somebody deleted go to the same one`() = runTest {
        offline { create("Bread"); create("Eggs") }
        todo.deleted = true

        sync()

        assertEquals(listOf("Bread", "Eggs"), cardsOnBoard())
        assertEquals(2, server.visibleStacks(board.id).size)
    }

    @Test
    fun `a comment on a card that somebody took out of a deleted list goes up`() = runTest {
        offline {
            comments.createComment(account, milk.id, "Bought", null).getOrThrow()
            create("Bread")
        }
        milk.stackId = doing.id
        todo.deleted = true

        sync()

        assertEquals(listOf("Bought"), server.comments.values.map { it.message })
        assertEquals(doing.id, here.cards.getValue(milk.id).stackId)
    }

    // ── The answer got lost ──

    @Test
    fun `a card whose answer got lost is not seen twice when the board is opened`() = runTest {
        withoutAnswer { create("Bread") }

        open()
        assertEquals(1, here.cards.values.count { it.title == "Bread" })

        sync()
        assertEquals(listOf("Bread", "Milk"), cardsOnBoard())
        assertEquals(1, here.cards.values.count { it.title == "Bread" })
    }

    @Test
    fun `the date given to a card whose answer got lost goes up`() = runTest {
        val bread = withoutAnswer { create("Bread") }
        edit(bread.id, UpdateCardRequest(duedate = Patch.Set("2027-01-01T00:00:00+00:00")))

        sync()

        assertEquals("2027-01-01T00:00:00+00:00", server.cards.values.single { it.title == "Bread" }.duedate)
    }

    @Test
    fun `a copy whose answer got lost is not made again`() = runTest {
        withoutAnswer { cards.cloneCard(account, board.id, doing.id, milk.id).getOrThrow() }

        sync()

        assertEquals(listOf("Milk", "Milk"), cardsOnBoard())
    }

    @Test
    fun `a comment whose answer got lost is not written again`() = runTest {
        withoutAnswer { comments.createComment(account, milk.id, "Bought", null).getOrThrow() }

        sync()

        assertEquals(listOf("Bought"), server.comments.values.map { it.message })
        assertTrue(here.comments.values.all { it.syncStatus == SyncStatus.SYNCED })
    }

    @Test
    fun `a label whose answer got lost does not wait forever`() = runTest {
        val label = withoutAnswer { boards.createLabel(account, board.id, "Urgent", "ff0000").getOrThrow() }
        cards.assignLabelToCard(account, board.id, todo.id, milk.id, label.id).getOrThrow()

        sync()

        assertEquals(listOf("Urgent"), server.labels.values.map { it.title })
        assertEquals(server.labels.keys, milk.labels.toSet())
    }

    @Test
    fun `a copy is not taken for a card that says the same and was there before`() = runTest {
        val old = FakeDeckServer.SCard(server.nextId(), doing.id, "Milk", "").also { it.done = "2026-01-01T00:00:00Z" }
        server.cards[old.id] = old
        milk.duedate = "2027-01-01T00:00:00+00:00"
        manageBoards.syncBoards(account).getOrThrow()
        here.cards[milk.id] = here.cards.getValue(milk.id).copy(duedate = milk.duedate)
        offline { cards.cloneCard(account, board.id, doing.id, milk.id).getOrThrow() }

        sync()

        assertEquals(listOf("Milk", "Milk", "Milk"), cardsOnBoard())
        assertEquals("2026-01-01T00:00:00Z", old.done)
    }

    @Test
    fun `a copy goes with what is written in its card even if that cannot go up`() = runTest {
        offline {
            edit(milk.id, UpdateCardRequest(description = Patch.Set("Two litres")))
            cards.cloneCard(account, board.id, doing.id, milk.id).getOrThrow()
        }
        server.refusedCard = milk.id

        sync()
        sync()

        assertEquals("Two litres", server.cards.values.single { it.stackId == doing.id }.description)
    }

    @Test
    fun `a new card with a date goes up in one request`() = runTest {
        offline {
            val request = CreateCardRequest(title = "Bread", duedate = "2027-01-01T10:00:00Z")
            cards.createCard(account, board.id, todo.id, request).getOrThrow()
        }

        queue.syncPendingOperations(account).getOrThrow()

        assertEquals(0, server.cardChanges)
    }

    // ── Things that depend on others created offline ──

    @Test
    fun `the labels of a board created offline go up with it`() = runTest {
        offline {
            val trip = boards.createBoard(account, "Trip", "0082c9").getOrThrow()
            boards.createLabel(account, trip.id, "Urgent", "ff0000").getOrThrow()
        }

        sync()

        val trip = server.boards.values.single { it.title == "Trip" }
        assertEquals(listOf("Urgent" to trip.id), server.labels.values.map { it.title to it.boardId })
    }

    @Test
    fun `a copy to a list created offline is made`() = runTest {
        offline {
            val later = stacks.createStack(account, board.id, "Later", 999).getOrThrow()
            cards.cloneCard(account, board.id, later.id, milk.id).getOrThrow()
        }

        sync()

        assertEquals(listOf("Milk", "Milk"), cardsOnBoard())
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `a copy of a card that was deleted afterwards is still made`() = runTest {
        offline {
            val bread = create("Bread")
            cards.cloneCard(account, board.id, doing.id, bread.id).getOrThrow()
            cards.deleteCard(account, board.id, todo.id, bread.id).getOrThrow()
        }

        sync()

        assertEquals(listOf("Bread", "Milk"), cardsOnBoard())
        assertTrue(waiting().isEmpty())
    }

    @Test
    fun `a card moved to a list and deleted with it is deleted`() = runTest {
        offline {
            cards.reorderCard(account, board.id, todo.id, milk.id, 0, doing.id).getOrThrow()
            cards.deleteCard(account, board.id, doing.id, milk.id).getOrThrow()
            stacks.deleteStack(account, board.id, doing.id).getOrThrow()
        }

        sync()

        assertTrue(cardsOnBoard().isEmpty())
    }

    // ── Boards that somebody deleted ──

    @Test
    fun `a board that somebody deleted goes even with a change waiting`() = runTest {
        offline { boards.updateBoard(account, board.id, UpdateBoardRequest(title = "House")).getOrThrow() }
        board.deletedAt = server.now

        manageBoards.syncBoards(account).getOrThrow()

        assertTrue(here.boards.isEmpty())
    }

    @Test
    fun `two new boards with the same name and their own lists are two`() = runTest {
        offline {
            repeat(2) {
                val trip = boards.createBoard(account, "Trip", "0082c9").getOrThrow()
                stacks.createStack(account, trip.id, "List $it", 0).getOrThrow()
            }
        }

        manageBoards.syncBoards(account).getOrThrow()

        val lists = server.boards.values.filter { it.title == "Trip" }.map { trip -> server.visibleStacks(trip.id).size }
        assertEquals(listOf(1, 1), lists)
    }

    @Test
    fun `a board that cannot be deleted is seen again`() = runTest {
        val other = FakeDeckServer.SBoard(server.nextId(), "Work", "0082c9").also { server.boards[it.id] = it }
        manageBoards.syncBoards(account).getOrThrow()
        offline { boards.deleteBoard(account, board.id).getOrThrow() }
        server.refusedBoard = board.id

        manageBoards.syncBoards(account).getOrThrow()
        manageBoards.syncBoards(account).getOrThrow()

        assertEquals(setOf(board.id, other.id), here.boards.keys)
    }

    @Test
    fun `a new board is not taken for one with its name that is in the trash`() = runTest {
        board.deletedAt = server.now
        manageBoards.syncBoards(account).getOrThrow()
        offline { boards.createBoard(account, "Home", "0082c9").getOrThrow() }

        manageBoards.syncBoards(account).getOrThrow()

        assertEquals(1, server.boards.values.count { it.title == "Home" && it.deletedAt == 0 })
        assertEquals(1, here.boards.size)
    }

    // ── While something goes up or comes down ──

    @Test
    fun `what is written while the card goes up stays`() = runTest {
        offline { edit(milk.id, UpdateCardRequest(title = Patch.Set("Oat milk"))) }
        server.before = { delay(10) }

        // The queue asks for the boards, reads the card and changes it: the edit gets there between the last two.
        val upload = async { queue.syncPendingOperations(account) }
        delay(5)
        edit(milk.id, UpdateCardRequest(title = Patch.Set("Soy milk")))
        upload.await()

        assertEquals("Soy milk", milk.title)
        assertEquals("Soy milk", here.cards.getValue(milk.id).title)
    }

    @Test
    fun `a card deleted while it is being created is deleted there too`() = runTest {
        val bread = offline {
            create("Bread").also { edit(it.id, UpdateCardRequest(done = Patch.Set("2027-01-01T00:00:00Z"))) }
        }
        var requests = 0
        // The boards, the cards of the board and then the card.
        server.afterwards = {
            if (++requests == 3) cards.deleteCard(account, board.id, todo.id, bread.id).getOrThrow()
        }

        sync()
        sync()

        assertEquals(listOf("Milk"), cardsOnBoard())
    }

    @Test
    fun `an edit is saved even if the screen is left while it waits`() = runTest {
        server.before = { delay(10) }

        val edit = launch { edit(milk.id, UpdateCardRequest(title = Patch.Set("Oat milk"))) }
        delay(5)
        edit.cancelAndJoin()

        assertEquals("Oat milk", milk.title)
    }

    @Test
    fun `a card deleted while its change goes up does not come back`() = runTest {
        offline { edit(milk.id, UpdateCardRequest(title = Patch.Set("Oat milk"))) }
        server.before = { delay(10) }

        val upload = async { queue.syncPendingOperations(account) }
        delay(15)
        cards.deleteCard(account, board.id, todo.id, milk.id).getOrThrow()
        upload.await()

        assertTrue(milk.deleted)
        assertNull(here.cards[milk.id])
    }

    @Test
    fun `a card deleted while the board comes down does not come back`() = runTest {
        milk.description = "Two litres"
        server.afterwards = {
            server.afterwards = {}
            cards.deleteCard(account, board.id, todo.id, milk.id).getOrThrow()
        }

        open()

        assertNull(here.cards[milk.id])
    }

    @Test
    fun `what was left out of an answer is asked for again`() = runTest {
        server.listsHaveEtag = true
        milk.description = "Two litres"
        // Deleted here while the answer travels, but the server had not deleted it: it has to be seen again.
        server.afterwards = {
            server.afterwards = {}
            db.cardDao().deleteCardById(milk.id)
        }
        open()
        assertNull(here.cards[milk.id])

        open()

        assertEquals("Two litres", here.cards.getValue(milk.id).description)
    }

    @Test
    fun `somebody taken off a card offline is not put back by opening the board`() = runTest {
        cards.assignUserToCard(account, board.id, todo.id, milk.id, "bob").getOrThrow()
        offline { cards.unassignUserFromCard(account, board.id, todo.id, milk.id, "bob").getOrThrow() }

        open()
        sync()

        assertTrue(milk.users.isEmpty())
    }
}
