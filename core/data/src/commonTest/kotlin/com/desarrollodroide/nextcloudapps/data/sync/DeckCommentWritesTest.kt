package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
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

/** The comments are on the device before anybody is asked, and go up as the queue would take them. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckCommentWritesTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val here = phone.here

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

    private suspend fun write(text: String, cardId: Int = milk.id, answerTo: Int? = null): Result<Comment> =
        phone.app.comments.createComment(phone.account, cardId, text, answerTo)

    private suspend fun edit(id: Int, text: String) =
        phone.app.comments.updateComment(phone.account, milk.id, id, text)

    private suspend fun delete(id: Int) = phone.app.comments.deleteComment(phone.account, milk.id, id)

    private suspend fun open() = phone.app.comments.getComments(phone.account, milk.id).getOrThrow()

    private fun shown() = here.comments.values.filter { it.syncStatus != SyncStatus.PENDING_DELETE }.map { it.message }
    private fun there() = server.comments.values.map { it.message }
    private fun assertNothingWaits() =
        assertEquals(emptyList(), here.comments.values.filter { it.syncStatus != SyncStatus.SYNCED })

    private suspend fun <T> offline(block: suspend () -> T): T {
        server.before = { throw RuntimeException("offline") }
        return block().also { server.before = {} }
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
    fun `a comment is on the device before the server answers`() = runTest {
        whileTheServerIsSilent({ write("Bought").getOrThrow() }) { assertEquals(listOf("Bought"), shown()) }
        assertEquals(listOf("Bought"), there())

        val id = server.comments.keys.single()
        whileTheServerIsSilent({ edit(id, "Not yet").getOrThrow() }) { assertEquals(listOf("Not yet"), shown()) }
        assertEquals(listOf("Not yet"), there())

        whileTheServerIsSilent({ delete(id).getOrThrow() }) { assertEquals(emptyList(), shown()) }
        assertEquals(emptyList(), there())
        assertTrue(here.comments.isEmpty())
    }

    @Test
    fun `whoever writes a comment gets it with its real id`() = runTest {
        val written = write("Bought").getOrThrow()

        assertEquals(server.comments.keys.single(), written.id)
        assertNothingWaits()
    }

    // ── It cannot go up now ──

    @Test
    fun `a comment whose answer is lost is not written twice even if the card is opened`() = runTest {
        server.afterwards = { server.afterwards = {}; throw RuntimeException("lost") }
        write("Bought").getOrThrow()

        assertEquals(listOf("Bought"), open().map { it.message })
        sync()

        assertEquals(listOf("Bought"), there())
        assertEquals(listOf("Bought"), open().map { it.message })
        assertNothingWaits()
    }

    @Test
    fun `a server in maintenance leaves the comment waiting`() = runTest {
        server.before = { throw HttpException(503, "Service Unavailable") }
        write("Bought").getOrThrow()
        server.before = {}
        assertEquals(SyncStatus.PENDING_CREATE, here.comments.values.single().syncStatus)

        sync()

        assertEquals(listOf("Bought"), there())
    }

    @Test
    fun `if the app dies before the server answers the queue finishes`() = runTest {
        for (isDone in listOf(false, true)) {
            suspend fun dying(block: suspend () -> Unit) {
                val die: suspend () -> Unit = { phone.die() }
                if (isDone) server.afterwards = die else server.before = die
                phone.killedIn(block)
                server.before = {}
                server.afterwards = {}
                sync()
                assertNothingWaits()
            }

            dying { write("Bought $isDone") }
            assertEquals(listOf("Bought $isDone"), there())

            dying { edit(server.comments.keys.single(), "Not yet") }
            assertEquals(listOf("Not yet"), there())

            dying { delete(server.comments.keys.single()) }
            assertEquals(emptyList(), there())
        }
    }

    // ── The server says no ──

    @Test
    fun `a comment that the server refuses is not left here`() = runTest {
        server.isReadOnly = true

        val result = write("Bought")

        assertEquals(403, (result.exceptionOrNull() as? HttpException)?.statusCode)
        assertTrue(here.comments.isEmpty())
    }

    @Test
    fun `the comment of somebody else that cannot be deleted is still seen`() = runTest {
        write("Bought").getOrThrow()
        server.isReadOnly = true

        assertTrue(delete(server.comments.keys.single()).isFailure)

        assertEquals(listOf("Bought"), shown())
        assertNothingWaits()
    }

    @Test
    fun `a refused edit gives back the text of the server but not over a later one`() = runTest {
        write("Bought").getOrThrow()
        val id = server.comments.keys.single()
        server.isReadOnly = true
        assertTrue(edit(id, "Not yet").isFailure)
        assertEquals(listOf("Bought"), shown())
        assertNothingWaits()

        server.before = { delay(10) }
        var changes = 0
        server.refusing = { ++changes == 1 }
        val first = async { edit(id, "Not yet") }
        delay(5)
        val second = async { edit(id, "Tomorrow") }

        assertTrue(first.await().isFailure)
        assertTrue(second.await().isSuccess)
        assertEquals(listOf("Tomorrow"), shown())
        assertEquals(listOf("Tomorrow"), there())
    }

    @Test
    fun `a refused edit leaves the one that was waiting from before`() = runTest {
        write("Bought").getOrThrow()
        val id = server.comments.keys.single()
        offline { edit(id, "Not yet").getOrThrow() }
        server.isReadOnly = true
        assertTrue(edit(id, "Tomorrow").isFailure)
        assertEquals(listOf("Not yet"), shown())

        server.isReadOnly = false
        sync()

        assertEquals(listOf("Not yet"), there())
        assertNothingWaits()
    }

    // ── While it goes up ──

    @Test
    fun `a comment edited or deleted while it goes up ends as the last thing that was done`() = runTest {
        server.before = { delay(10) }

        val first = launch { write("Bought") }
        val second = launch { write("Two litres") }
        delay(5)
        val (bought, litres) = listOf("Bought", "Two litres")
            .map { text -> here.comments.values.single { it.message == text }.id }
        edit(litres, "Three litres").getOrThrow()
        delete(bought).getOrThrow()
        first.join()
        second.join()
        assertEquals(listOf("Three litres"), shown())

        sync()

        assertEquals(listOf("Three litres"), there())
        assertNothingWaits()
    }

    @Test
    fun `a comment deleted while its edit goes up does not come back`() = runTest {
        write("Bought").getOrThrow()
        val id = server.comments.keys.single()
        server.before = { delay(10) }

        val editing = launch { edit(id, "Not yet") }
        delay(5)
        delete(id).getOrThrow()
        editing.join()

        assertTrue(there().isEmpty())
        assertTrue(here.comments.isEmpty())
    }

    @Test
    fun `opening the card does not undo what is waiting to go up`() = runTest {
        write("Bought").getOrThrow()
        write("Two litres").getOrThrow()
        val (bought, litres) = server.comments.keys.toList()
        offline {
            delete(bought).getOrThrow()
            edit(litres, "Three litres").getOrThrow()
        }

        assertEquals(listOf("Three litres"), open().map { it.message })
        sync()

        assertEquals(listOf("Three litres"), there())
    }

    @Test
    fun `what is done while the comments come down is not undone`() = runTest {
        write("Bought").getOrThrow()
        write("Two litres").getOrThrow()
        val (bought, litres) = server.comments.keys.toList()
        server.afterwards = {
            server.afterwards = {}
            delete(bought).getOrThrow()
            edit(litres, "Three litres").getOrThrow()
            write("Bread").getOrThrow()
        }

        assertEquals(setOf("Three litres", "Bread"), open().map { it.message }.toSet())
        assertNothingWaits()
    }

    // ── Things that are not on the server yet ──

    @Test
    fun `a comment on a card that has not gone up yet waits for it`() = runTest {
        val bread = offline {
            val request = CreateCardRequest(title = "Bread")
            phone.app.cards.createCard(phone.account, board.id, todo.id, request).getOrThrow()
        }
        // The network is back, but the card is still waiting.
        val question = write("White?", cardId = bread.id).getOrThrow()
        write("Yes", cardId = bread.id, answerTo = question.id).getOrThrow()

        sync()

        val (first, second) = server.comments.values.sortedBy { it.id }
        assertEquals("White?" to "Yes", first.message to second.message)
        assertEquals(first.id, second.parentId)
        assertEquals("Bread", server.cards.getValue(first.cardId).title)
    }

    @Test
    fun `an answer to a comment that has just got its real id is an answer`() = runTest {
        val question = offline { write("White?").getOrThrow() }
        sync()

        val answer = write("Yes", answerTo = question.id).getOrThrow()

        assertEquals("White?", answer.replyTo?.message)
        assertEquals(server.comments.keys.first(), server.comments.values.last().parentId)
    }

    private companion object {
        var firstId = 0
    }
}
