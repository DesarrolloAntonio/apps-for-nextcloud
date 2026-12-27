package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is changed in a card is on the device before anybody is asked, and goes up as the queue would take it. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckCardWritesTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val here = phone.here

    // The app remembers in memory which id each thing was given, so every test has its own.
    init { repeat(firstId) { server.nextId() }; firstId += 100 }

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val doing = FakeDeckServer.SStack(server.nextId(), board.id, "Doing", 1)
    private val milk = FakeDeckServer.SCard(server.nextId(), todo.id, "Milk", "Two litres")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        listOf(todo, doing).forEach { server.stacks[it.id] = it }
        server.cards[milk.id] = milk
        sync()
    }

    private suspend fun sync() = phone.sync(board.id)

    private suspend fun edit(request: UpdateCardRequest, id: Int = milk.id): Result<Card> =
        phone.app.cards.updateCard(phone.account, board.id, here.cards[id]?.stackId ?: todo.id, id, request)

    private suspend fun title(text: String) = edit(UpdateCardRequest(title = Patch.Set(text)))
    private suspend fun text(text: String) = edit(UpdateCardRequest(description = Patch.Set(text)))
    private suspend fun done() = edit(UpdateCardRequest(done = Patch.Set(TODAY)))

    private fun row(): CardEntity = here.cards.getValue(milk.id)

    private fun assertNothingWaits() =
        assertEquals(emptyList(), here.cards.values.filter { it.syncStatus != SyncStatus.SYNCED })

    private suspend fun offline(block: suspend () -> Unit) {
        server.before = { throw RuntimeException("offline") }
        block()
        server.before = {}
    }

    /** Runs [write] against a server that says nothing, looks at the device, and only then lets it answer. */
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
    fun `what is changed in a card is on the device before the server answers`() = runTest {
        val changes = mapOf<UpdateCardRequest, (CardEntity) -> Any?>(
            UpdateCardRequest(title = Patch.Set("Oat milk")) to { it.title == "Oat milk" },
            UpdateCardRequest(description = Patch.Set("One")) to { it.description == "One" },
            UpdateCardRequest(appendToDescription = "And bread") to { it.description == "One\n\nAnd bread" },
            UpdateCardRequest(duedate = Patch.Set(TODAY)) to { it.duedate == TODAY },
            UpdateCardRequest(startdate = Patch.Set(TODAY)) to { it.startdate == TODAY },
            UpdateCardRequest(color = Patch.Set("ff0000")) to { it.color == "ff0000" },
            UpdateCardRequest(done = Patch.Set(TODAY)) to { it.done == TODAY },
            UpdateCardRequest(archived = Patch.Set(true)) to { it.archived }
        )
        for ((request, isThere) in changes) {
            whileTheServerIsSilent({ edit(request).getOrThrow() }) {
                assertEquals(true, isThere(row()), "$request")
                assertEquals(SyncStatus.PENDING_UPDATE, row().syncStatus, "$request")
            }
            assertEquals(true, isThere(row()), "$request")
            assertNothingWaits()
        }
        assertEquals("Oat milk|One\n\nAnd bread", "${milk.title}|${milk.description}")
        assertTrue(milk.archived)
    }

    @Test
    fun `a second change is seen without waiting for the first one`() = runTest {
        // Ticking a task, leaving the card and coming back: what is typed next starts from what is on the device.
        whileTheServerIsSilent({
            val first = launch { text("[x] one\n[ ] two") }
            launch { text("[x] one\n[x] two") }
            first.join()
        }) {
            assertEquals("[x] one\n[x] two", row().description)
        }

        assertEquals("[x] one\n[x] two", milk.description)
        assertNothingWaits()
    }

    @Test
    fun `a change asks no more than reading the card and saving it`() = runTest {
        val before = server.requests

        title("Oat milk").getOrThrow()

        assertEquals(2, server.requests - before)
    }

    @Test
    fun `the queue asks for nothing while the change goes up on its own`() = runTest {
        val before = server.requests
        server.before = { delay(10) }

        val change = launch { title("Oat milk").getOrThrow() }
        delay(5)
        phone.app.queue.syncPendingOperations(phone.account).getOrThrow()
        change.join()

        assertEquals(2, server.requests - before)
        assertEquals("Oat milk", milk.title)
    }

    @Test
    fun `an answer from before the change does not bring back what there was`() = runTest {
        val urgent = FakeDeckServer.SLabel(server.nextId(), board.id, "Urgent", "ff0000")
        server.labels[urgent.id] = urgent
        server.changes++
        sync()
        val writeAll: suspend () -> Unit = {
            server.afterwards = {}
            text("[x] one").getOrThrow()
            phone.app.cards.assignLabelToCard(phone.account, board.id, todo.id, milk.id, urgent.id).getOrThrow()
            phone.app.cards.assignUserToCard(phone.account, board.id, todo.id, milk.id, "bob").getOrThrow()
            val request = UpdateStackRequest(title = "Today")
            phone.app.stacks.updateStack(phone.account, board.id, todo.id, request).getOrThrow()
            phone.app.boards.updateLabel(phone.account, board.id, urgent.id, "Now", "ff0000").getOrThrow()
            assertNothingWaits()
        }
        fun drawn() = listOf(
            row().description, here.stacks.getValue(todo.id).title, here.labels.values.map { it.title },
            here.cardLabels.size, here.assignedUsers.size
        )

        // The board is asked for, the user does all that, and then the answer arrives.
        server.afterwards = writeAll
        phone.app.stacks.getStacks(phone.account, board.id).getOrThrow()
        assertEquals(listOf<Any?>("[x] one", "Today", listOf("Now"), 1, 1), drawn())

        // The same with all the boards.
        phone.app.stacks.updateStack(phone.account, board.id, todo.id, UpdateStackRequest(title = "To do")).getOrThrow()
        phone.app.boards.updateLabel(phone.account, board.id, urgent.id, "Urgent", "ff0000").getOrThrow()
        server.afterwards = {
            server.afterwards = {}
            phone.app.stacks.updateStack(phone.account, board.id, todo.id, UpdateStackRequest(title = "Today"))
            phone.app.boards.updateLabel(phone.account, board.id, urgent.id, "Now", "ff0000")
        }
        phone.app.manageBoards.syncBoards(phone.account).getOrThrow()
        assertEquals(listOf<Any?>("[x] one", "Today", listOf("Now"), 1, 1), drawn())
    }

    // ── It cannot go up now ──

    @Test
    fun `a change whose answer is lost waits and goes up once`() = runTest {
        var requests = 0
        server.afterwards = { if (++requests == 2) throw RuntimeException("lost") }
        text("Three litres").getOrThrow()
        server.afterwards = {}
        assertEquals(SyncStatus.PENDING_UPDATE, row().syncStatus)

        sync()

        assertEquals("Three litres", milk.description)
        assertNothingWaits()
    }

    @Test
    fun `a server in maintenance leaves the change waiting`() = runTest {
        server.before = { throw HttpException(503, "Service Unavailable") }
        text("Three litres").getOrThrow()
        server.before = {}
        assertEquals("Three litres" to SyncStatus.PENDING_UPDATE, row().description to row().syncStatus)

        sync()

        assertEquals("Three litres", milk.description)
    }

    @Test
    fun `if the app dies before the server answers the queue takes it up`() = runTest {
        // Once for each request that a change makes, before and after the server has done it.
        for (request in 1..2) for (isDone in listOf(false, true)) {
            val what = "Litres: $request $isDone"
            var left = request
            val dieInIt: suspend () -> Unit = { if (--left == 0) phone.die() }
            if (isDone) server.afterwards = dieInIt else server.before = dieInIt
            phone.killedIn { text(what) }
            server.before = {}
            server.afterwards = {}
            assertEquals(what, row().description)

            sync()

            assertEquals(what, milk.description)
            assertNothingWaits()
        }
    }

    // ── The server says no ──

    @Test
    fun `a card that this account cannot change goes back to how it was`() = runTest {
        val before = row()
        server.isReadOnly = true

        val result = title("Oat milk")

        assertEquals(403, (result.exceptionOrNull() as? HttpException)?.statusCode)
        assertEquals(before, row())
    }

    @Test
    fun `a card of a board that cannot even be read goes back to how it was`() = runTest {
        val before = row()
        board.deletedAt = server.now

        val result = title("Oat milk")

        assertEquals(403, (result.exceptionOrNull() as? HttpException)?.statusCode)
        assertEquals(before, row())
    }

    @Test
    fun `a refused change does not take away what was written after it`() = runTest {
        // The server refuses the first one only.
        server.before = { delay(10) }
        var changes = 0
        server.refusing = { ++changes == 1 }

        val first = async { edit(UpdateCardRequest(title = Patch.Set("Oat milk"), color = Patch.Set("ff0000"))) }
        delay(15)
        val second = async { title("Soy milk") }

        assertTrue(first.await().isFailure)
        assertTrue(second.await().isSuccess)
        assertEquals("Soy milk" to null, row().title to row().color)
        assertEquals("Soy milk" to null, milk.title to milk.color)
        assertNothingWaits()
    }

    @Test
    fun `two refused changes of the same text leave the one of the server`() = runTest {
        server.before = { delay(10) }
        server.isReadOnly = true

        val first = async { title("Oat milk") }
        delay(15)
        val second = async { title("Soy milk") }

        assertTrue(first.await().isFailure)
        assertTrue(second.await().isFailure)
        assertEquals("Milk", row().title)
        assertNothingWaits()
    }

    @Test
    fun `a refused change leaves waiting what was written before without a connection`() = runTest {
        offline { text("Three litres").getOrThrow() }
        server.isReadOnly = true

        assertTrue(done().isFailure)

        assertNull(row().done)
        assertEquals("Three litres" to "description", row().description to row().pendingFields)
        assertEquals(SyncStatus.PENDING_UPDATE, row().syncStatus)
    }

    @Test
    fun `a refused title leaves the one that was waiting from before`() = runTest {
        offline { title("Oat milk").getOrThrow() }
        server.isReadOnly = true
        assertTrue(title("Soy milk").isFailure)
        assertEquals("Oat milk" to SyncStatus.PENDING_UPDATE, row().title to row().syncStatus)

        server.isReadOnly = false
        sync()

        assertEquals("Oat milk", milk.title)
    }

    @Test
    fun `a card deleted while its change is refused comes back without it if it cannot be deleted either`() = runTest {
        val before = row()
        server.before = { delay(10) }
        server.isReadOnly = true

        val change = async { title("Oat milk") }
        delay(5)
        val deletion = async { phone.app.cards.deleteCard(phone.account, board.id, todo.id, milk.id) }

        assertTrue(change.await().isFailure)
        assertTrue(deletion.await().isFailure)
        assertEquals(before.title to SyncStatus.SYNCED, row().title to row().syncStatus)
    }

    // ── Somebody else ──

    @Test
    fun `what is written in a card that somebody deleted brings it back`() = runTest {
        milk.deleted = true

        text("Three litres").getOrThrow()

        assertEquals("Three litres" to false, milk.description to milk.deleted)
        assertNothingWaits()
    }

    @Test
    fun `marking as done a card that somebody deleted says that it cannot be`() = runTest {
        // The pair of the one above: there is no text to lose.
        milk.deleted = true

        assertTrue(done().isFailure)

        assertTrue(milk.deleted)
        assertNull(here.cards[milk.id])
    }

    @Test
    fun `what is added twice in a row goes behind what somebody else wrote`() = runTest {
        milk.description = "Two litres, or three"
        server.before = { delay(10) }

        val first = async { edit(UpdateCardRequest(appendToDescription = "one")) }
        delay(5)
        val second = async { edit(UpdateCardRequest(appendToDescription = "two")) }
        first.await().getOrThrow()
        second.await().getOrThrow()

        assertEquals("Two litres, or three\n\none\n\ntwo", milk.description)
        assertEquals(milk.description, row().description)
    }

    // ── While something else happens ──

    @Test
    fun `what is written in a card that has just got its real id is saved`() = runTest {
        // The title is saved a while after typing it, and meanwhile the card has gone up.
        var temporary = 0
        offline {
            val request = CreateCardRequest(title = "Bread")
            temporary = phone.app.cards.createCard(phone.account, board.id, todo.id, request).getOrThrow().id
        }
        sync()

        edit(UpdateCardRequest(title = Patch.Set("White bread")), id = temporary).getOrThrow()

        assertEquals(listOf("Milk", "White bread"), server.cards.values.map { it.title }.sorted())
    }

    @Test
    fun `what the creation of a card does not carry goes up behind it`() = runTest {
        // It only carries title, type, description, order and due date.
        offline {
            val request = CreateCardRequest(title = "Bread")
            val bread = phone.app.cards.createCard(phone.account, board.id, todo.id, request).getOrThrow()
            val more = UpdateCardRequest(
                done = Patch.Set(TODAY), color = Patch.Set("ff0000"), startdate = Patch.Set(TODAY)
            )
            edit(more, id = bread.id).getOrThrow()
        }

        phone.app.queue.syncPendingOperations(phone.account).getOrThrow()

        val bread = server.cards.values.single { it.title == "Bread" }
        assertEquals(listOf(TODAY, "ff0000", TODAY), listOf(bread.done, bread.color, bread.startdate))
        assertNothingWaits()
    }

    @Test
    fun `a change made while the queue takes the card up is not lost whatever it is`() = runTest {
        offline { title("Oat milk").getOrThrow() }
        server.before = { delay(10) }
        here.onAccess = { delay(1) }

        val upload = launch { phone.app.queue.syncPendingOperations(phone.account) }
        for (pause in 0..40 step 4) {
            delay(pause.toLong())
            text("Litres: $pause").getOrThrow()
        }
        upload.join()

        assertEquals("Oat milk" to "Litres: 40", milk.title to milk.description)
        assertEquals("Oat milk" to "Litres: 40", row().title to row().description)
        assertNothingWaits()
    }

    private companion object {
        var firstId = 0
        const val TODAY = "2027-01-01T00:00:00+00:00"
    }
}
