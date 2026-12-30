package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The labels, and who has each card, are on the device before anybody is asked, and go up as the queue would take them.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckLabelWritesTest {

    private val server = FakeDeckServer()
    private val phone = DeckPhone(server)
    private val here = phone.here
    private val account = phone.account

    // The app remembers in memory which id each thing was given, so every test has its own.
    init { repeat(firstId) { server.nextId() }; firstId += 100 }

    private val board = FakeDeckServer.SBoard(server.nextId(), "Home", "0082c9")
    private val todo = FakeDeckServer.SStack(server.nextId(), board.id, "To do", 0)
    private val milk = FakeDeckServer.SCard(server.nextId(), todo.id, "Milk", "")
    private val urgent = FakeDeckServer.SLabel(server.nextId(), board.id, "Urgent", "ff0000")

    @BeforeTest
    fun `the device has what the server has`() = runTest {
        server.boards[board.id] = board
        server.stacks[todo.id] = todo
        server.cards[milk.id] = milk
        server.labels[urgent.id] = urgent
        sync()
    }

    private suspend fun sync() = phone.sync(board.id)

    private suspend fun putOn(labelId: Int = urgent.id) =
        phone.app.cards.assignLabelToCard(account, board.id, todo.id, milk.id, labelId)
    private suspend fun takeOff(labelId: Int = urgent.id) =
        phone.app.cards.removeLabelFromCard(account, board.id, todo.id, milk.id, labelId)
    private suspend fun assign(uid: String = "bob") =
        phone.app.cards.assignUserToCard(account, board.id, todo.id, milk.id, uid)
    private suspend fun unassign(uid: String = "bob") =
        phone.app.cards.unassignUserFromCard(account, board.id, todo.id, milk.id, uid)
    private suspend fun create(title: String) = phone.app.boards.createLabel(account, board.id, title, "00ff00")
    private suspend fun rename(title: String, id: Int = urgent.id) =
        phone.app.boards.updateLabel(account, board.id, id, title, "ff0000")
    private suspend fun delete(id: Int = urgent.id) = phone.app.boards.deleteLabel(account, board.id, id)

    private fun onCard() = here.cardLabels.filter { it.syncStatus != SyncStatus.PENDING_DELETE }
        .map { here.labels.getValue(it.labelId).title }.sorted()
    private fun people() =
        here.assignedUsers.values.filter { it.syncStatus != SyncStatus.PENDING_DELETE }.map { it.participantUid }
    private fun labels() =
        here.labels.values.filter { it.syncStatus != SyncStatus.PENDING_DELETE }.map { it.title }.sorted()

    private fun waiting() = here.cardLabels.count { it.syncStatus != SyncStatus.SYNCED } +
        here.assignedUsers.values.count { it.syncStatus != SyncStatus.SYNCED } +
        here.labels.values.count { it.syncStatus != SyncStatus.SYNCED }

    private fun assertBothHave(onCard: List<String>, people: List<String>, labels: List<String>) {
        assertEquals(onCard, milk.labels.map { server.labels.getValue(it).title }.sorted(), "on the card there")
        assertEquals(onCard, onCard(), "on the card here")
        assertEquals(people, milk.users.toList(), "people there")
        assertEquals(people, people(), "people here")
        assertEquals(labels, server.labels.values.map { it.title }.sorted(), "labels there")
        assertEquals(labels, labels(), "labels here")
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

    // ── First here ──

    @Test
    fun `labels and people are on the device before the server answers`() = runTest {
        whileTheServerIsSilent({ putOn().getOrThrow() }) { assertEquals(listOf("Urgent"), onCard()) }
        whileTheServerIsSilent({ assign().getOrThrow() }) { assertEquals(listOf("bob"), people()) }
        whileTheServerIsSilent({ create("Cheap").getOrThrow() }) { assertEquals(listOf("Cheap", "Urgent"), labels()) }
        whileTheServerIsSilent({ rename("Today").getOrThrow() }) { assertEquals(listOf("Today"), onCard()) }
        assertBothHave(onCard = listOf("Today"), people = listOf("bob"), labels = listOf("Cheap", "Today"))

        whileTheServerIsSilent({ takeOff().getOrThrow() }) { assertEquals(emptyList(), onCard()) }
        whileTheServerIsSilent({ unassign().getOrThrow() }) { assertEquals(emptyList(), people()) }
        whileTheServerIsSilent({ delete().getOrThrow() }) { assertEquals(listOf("Cheap"), labels()) }
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Cheap"))
    }

    @Test
    fun `whoever is put on a card has the id of the server afterwards`() = runTest {
        val user = assign().getOrThrow()

        assertTrue(user.id > 0)
        assertEquals(listOf(user.id), here.assignedUsers.values.map { it.id })
    }

    // ── It cannot go up now ──

    private val everything: List<suspend () -> Unit> = listOf(
        { putOn() }, { assign() }, { create("Cheap") }, { rename("Today") }, { takeOff() }, { unassign() }, { delete() }
    )

    @Test
    fun `what gets no answer ends up done once`() = runTest {
        everything.forEachIndexed { index, write ->
            server.afterwards = { throw RuntimeException("lost") }
            write()
            server.afterwards = {}
            assertEquals(1, waiting(), "$index")
            sync()
            assertEquals(0, waiting(), "$index")
            if (index == 3) assertBothHave(listOf("Today"), people = listOf("bob"), labels = listOf("Cheap", "Today"))
        }
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Cheap"))
    }

    @Test
    fun `a server in maintenance leaves everything waiting`() = runTest {
        everything.forEachIndexed { index, write ->
            server.before = { throw HttpException(503, "Service Unavailable") }
            write()
            server.before = {}
            assertEquals(1, waiting(), "$index")
            sync()
            if (index == 3) assertBothHave(listOf("Today"), people = listOf("bob"), labels = listOf("Cheap", "Today"))
        }
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Cheap"))
    }

    @Test
    fun `if the app dies before the server answers the queue finishes`() = runTest {
        for (isDone in listOf(false, true)) {
            everything.forEachIndexed { index, write ->
                val die: suspend () -> Unit = { phone.die() }
                if (isDone) server.afterwards = die else server.before = die
                phone.killedIn(write)
                server.before = {}
                server.afterwards = {}
                sync()
                if (index == 3) assertBothHave(listOf("Today"), listOf("bob"), labels = listOf("Cheap", "Today"))
            }
            assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Cheap"))

            // Everything as at the beginning, with the same label.
            server.labels.clear()
            server.labels[urgent.id] = urgent.also { it.title = "Urgent" }
            server.changes++
            sync()
        }
    }

    // ── The server says no ──

    @Test
    fun `what the server refuses is as it was`() = runTest {
        server.isReadOnly = true
        val refused = listOf(putOn(), assign(), create("Cheap"), rename("Today"), delete())
        assertTrue(refused.all { (it.exceptionOrNull() as? HttpException)?.statusCode == 403 }, "$refused")
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Urgent"))

        server.isReadOnly = false
        putOn().getOrThrow()
        assign().getOrThrow()
        server.isReadOnly = true
        assertTrue(takeOff().isFailure)
        assertTrue(unassign().isFailure)
        assertBothHave(onCard = listOf("Urgent"), people = listOf("bob"), labels = listOf("Urgent"))
    }

    @Test
    fun `a name that another label has is refused and the label is as it was`() = runTest {
        create("Cheap").getOrThrow()

        assertTrue(create("Cheap").isFailure)
        assertTrue(rename("Cheap").isFailure)

        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Cheap", "Urgent"))
    }

    @Test
    fun `a refused name does not take away a later one`() = runTest {
        server.before = { delay(10) }
        var changes = 0
        server.refusing = { ++changes == 1 }

        val first = async { rename("Today") }
        delay(5)
        val second = async { rename("Now") }

        assertTrue(first.await().isFailure)
        assertTrue(second.await().isSuccess)
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Now"))
    }

    @Test
    fun `a refused name leaves the one that was waiting from before`() = runTest {
        offline { rename("Today").getOrThrow() }
        server.isReadOnly = true
        assertTrue(rename("Now").isFailure)
        assertEquals(listOf("Today"), labels())

        server.isReadOnly = false
        sync()

        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Today"))
    }

    // ── While it goes up ──

    @Test
    fun `what is done and undone while it goes up ends as the last thing that was done`() = runTest {
        server.before = { delay(10) }

        suspend fun together(first: suspend () -> Unit, second: suspend () -> Unit) = coroutineScope {
            launch { first() }
            // The first one is on its way.
            delay(5)
            launch { second() }
        }
        together({ putOn() }, { takeOff() })
        together({ assign() }, { unassign() })
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Urgent"))

        putOn()
        assign()
        together({ takeOff() }, { putOn() })
        together({ unassign() }, { assign() })
        assertBothHave(onCard = listOf("Urgent"), people = listOf("bob"), labels = listOf("Urgent"))
    }

    @Test
    fun `a label changed while it goes up ends as the last thing that was done`() = runTest {
        server.before = { delay(10) }

        val creating = listOf("Cheap", "Never").map { launch { create(it) } }
        delay(5)
        fun id(title: String) = here.labels.values.single { it.title == title }.id
        val cheap = id("Cheap")
        val others = listOf(
            launch { putOn(cheap) }, launch { rename("On sale", cheap) }, launch { delete(id("Never")) }
        )
        (creating + others).forEach { it.join() }
        server.before = {}
        sync()
        assertBothHave(onCard = listOf("On sale"), people = emptyList(), labels = listOf("On sale", "Urgent"))

        server.before = { delay(10) }
        val renaming = launch { rename("Today") }
        delay(5)
        val deleting = launch { delete() }
        renaming.join()
        deleting.join()
        assertBothHave(onCard = listOf("On sale"), people = emptyList(), labels = listOf("On sale"))
    }

    // ── Things that are not on the server yet ──

    @Test
    fun `a label that has not gone up yet waits with a connection too`() = runTest {
        var cheap = 0
        offline { cheap = create("Cheap").getOrThrow().id }

        rename("On sale", cheap).getOrThrow()
        putOn(cheap).getOrThrow()
        sync()
        assertBothHave(onCard = listOf("On sale"), people = emptyList(), labels = listOf("On sale", "Urgent"))

        // With the id that the screen had when it was opened.
        takeOff(cheap).getOrThrow()
        delete(cheap).getOrThrow()
        assertBothHave(onCard = emptyList(), people = emptyList(), labels = listOf("Urgent"))
    }

    private companion object {
        var firstId = 0
    }
}
