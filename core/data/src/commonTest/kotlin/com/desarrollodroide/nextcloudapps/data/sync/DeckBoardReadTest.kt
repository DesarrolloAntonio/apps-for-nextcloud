package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckServer
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckLabel
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a board that is open draws, read from the device. */
class DeckBoardReadTest {

    private val phone = DeckPhone(FakeDeckServer())
    private val here = phone.here

    @BeforeTest
    fun `two lists and three cards`() {
        here.boards[1] = deckBoard(1)
        here.stacks[10] = deckStack(10, boardId = 1, title = "To do", order = 0)
        here.stacks[11] = deckStack(11, boardId = 1, title = "Doing", order = 1)
        here.cards[100] = deckCard(100, stackId = 10, title = "a", order = 1)
        here.cards[101] = deckCard(101, stackId = 10, title = "b", order = 0)
        here.cards[102] = deckCard(102, stackId = 11, title = "c")
        here.labels[7] = deckLabel(7, boardId = 1, title = "Urgent")
        listOf(100, 101).forEach { here.cardLabels += CardLabelCrossRef(it, labelId = 7) }
        here.assignedUsers["100|bob"] = AssignedUserEntity(1, 100, "bob", "Bob", "bob")
        here.attachments[5 to "file"] = AttachmentEntity(5, 102, "file", "cover.png", 1, 1, "bob")
    }

    private suspend fun board(): List<Stack> = phone.app.stacks.observeStacks(1).first()

    private fun List<Stack>.drawn() = flatMap { it.cards }.map { card ->
        val more = card.labels.orEmpty().map { it.title } + card.assignedUsers.orEmpty().map { it.participant.uid } +
            card.attachments.orEmpty().map { it.data }
        "${card.title}: ${more.joinToString()}"
    }

    @Test
    fun `each card is drawn with what it has in its list and in its place`() = runTest {
        assertEquals(listOf("To do", "Doing"), board().map { it.title })
        assertEquals(listOf("b: Urgent", "a: Urgent, bob", "c: cover.png"), board().drawn())
    }

    @Test
    fun `what is waiting to be deleted is not drawn`() = runTest {
        here.cards[101] = here.cards.getValue(101).copy(syncStatus = SyncStatus.PENDING_DELETE)
        here.assignedUsers["100|bob"] =
            here.assignedUsers.getValue("100|bob").copy(syncStatus = SyncStatus.PENDING_DELETE)
        here.labels[7] = here.labels.getValue(7).copy(syncStatus = SyncStatus.PENDING_DELETE)

        assertEquals(listOf("a: ", "c: cover.png"), board().drawn())
    }

    @Test
    fun `a board asks the same however many cards it has`() = runTest {
        var questions = 0
        here.onAccess = { questions++ }
        board()
        val withThree = questions

        for (id in 200..400) here.cards[id] = deckCard(id, stackId = 11)
        questions = 0
        board()

        assertEquals(withThree, questions)
        assertTrue(questions <= 5, "one for each table: $questions")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `the new name of a label is seen on its cards`() = runTest {
        val seen = mutableListOf<List<String>>()
        val collection = launch(UnconfinedTestDispatcher(testScheduler)) {
            phone.app.stacks.observeStacks(1).collect { seen += it.drawn() }
        }

        phone.db.labelDao().insertLabel(here.labels.getValue(7).copy(title = "Today"))
        testScheduler.runCurrent()

        assertEquals("b: Today", seen.last().first())
        collection.cancel()
    }
}
