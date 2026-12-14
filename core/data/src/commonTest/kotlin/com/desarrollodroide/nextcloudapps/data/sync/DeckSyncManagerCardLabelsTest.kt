package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The drain of card labels added or removed offline.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerCardLabelsTest {

    private lateinit var api: FakeCardLabelsDeckApi
    private lateinit var cardRepository: FakeCardLabelsRepository
    private lateinit var syncManager: DeckSyncManager

    private val account = createTestAccount()

    @BeforeTest
    fun setup() {
        api = FakeCardLabelsDeckApi()
        cardRepository = FakeCardLabelsRepository()
        syncManager = DeckSyncManager(
            deckApi = api,
            commentsApi = BaseFakeCommentsApi(),
            boardRepository = BaseFakeBoardRepository(),
            stackRepository = BaseFakeStackRepository(),
            cardRepository = cardRepository,
            commentRepository = BaseFakeCommentRepository()
        )
    }

    @Test
    fun `when the network is back the queued label is uploaded and becomes SYNCED`() = runTest {
        cardRepository.queued += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")

        syncManager.syncPendingOperations(account)

        assertEquals(expected = listOf(10 to 7), actual = api.asignadas)
        assertEquals(expected = listOf(10 to 7), actual = cardRepository.markedAsSynced)
    }

    @Test
    fun `and the queued removal is deleted on the server and disappears from the table`() = runTest {
        cardRepository.queuedForDelete +=
            PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")

        syncManager.syncPendingOperations(account)

        assertEquals(expected = listOf(10 to 7), actual = api.quitadas)
        assertEquals(expected = listOf(10 to 7), actual = cardRepository.deleted)
    }

    @Test
    fun `a 403 on upload removes it from the queue instead of retrying forever`() = runTest {
        // Shared board without permission: the label will never go in. Leaving it queued would be a
        // doomed request on EVERY sync, and a "pending" badge that never goes down.
        cardRepository.queued += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")
        api.errorAlAsignar = HttpException(403, "Forbidden")

        syncManager.syncPendingOperations(account)

        assertEquals(expected = listOf(10 to 7), actual = cardRepository.deleted)
        assertTrue(cardRepository.markedAsSynced.isEmpty())
    }

    @Test
    fun `a 401 on upload leaves it queued - it is the session - not the board`() = runTest {
        // With the app password revoked, the drain took the 401 for a board rejection and THREW AWAY
        // the label added offline, against what the expired-session dialog promises ("Nothing on this
        // device is deleted"). The pair is the 403 above.
        cardRepository.queued += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")
        api.errorAlAsignar = HttpException(401, "Unauthorized")

        syncManager.syncPendingOperations(account)

        assertTrue(cardRepository.deleted.isEmpty(), "it stays queued until the user signs in again")
    }

    @Test
    fun `but a network failure LEAVES it queued`() = runTest {
        // The negative pair: if any failure removed it, the user would lose the label right when the
        // sync runs with the network only half there.
        cardRepository.queued += PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")
        api.errorAlAsignar = RuntimeException("Unable to resolve host")

        syncManager.syncPendingOperations(account)

        assertTrue(cardRepository.deleted.isEmpty(), "it stays queued for the next attempt")
        assertTrue(cardRepository.markedAsSynced.isEmpty())
    }

    @Test
    fun `a 403 on removal returns it to SYNCED - which is what the server has`() = runTest {
        cardRepository.queuedForDelete +=
            PendingCardLabel(cardId = 10, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")
        api.errorAlQuitar = HttpException(403, "Forbidden")

        syncManager.syncPendingOperations(account)

        assertEquals(expected = listOf(10 to 7), actual = cardRepository.markedAsSynced)
        assertTrue(cardRepository.deleted.isEmpty(), "the label is still set and is drawn again")
    }

    @Test
    fun `a label on a card that does not exist on the server yet waits`() = runTest {
        // Negative id = card created offline. It has to upload first; sending the label against an id
        // the server does not know only earns a 404.
        cardRepository.queued += PendingCardLabel(cardId = -3, labelId = 7, cardTitle = "QA", labelTitle = "Urgent")

        syncManager.syncPendingOperations(account)

        assertTrue(api.asignadas.isEmpty())
        assertTrue(cardRepository.deleted.isEmpty())
        assertTrue(cardRepository.markedAsSynced.isEmpty())
    }
}

private class FakeCardLabelsRepository : BaseFakeCardRepository() {
    val queued = mutableListOf<PendingCardLabel>()
    val queuedForDelete = mutableListOf<PendingCardLabel>()
    val markedAsSynced = mutableListOf<Pair<Int, Int>>()
    val deleted = mutableListOf<Pair<Int, Int>>()

    override suspend fun getPendingLabelAssignments() = queued.toList()
    override suspend fun getPendingLabelRemovals() = queuedForDelete.toList()

    override suspend fun markCardLabelAsSynced(cardId: Int, labelId: Int) {
        markedAsSynced += cardId to labelId
    }

    override suspend fun deletePendingCardLabel(cardId: Int, labelId: Int) {
        deleted += cardId to labelId
    }
}

private class FakeCardLabelsDeckApi : DeckApi {
    val asignadas = mutableListOf<Pair<Int, Int>>()
    val quitadas = mutableListOf<Pair<Int, Int>>()
    var errorAlAsignar: Throwable? = null
    var errorAlQuitar: Throwable? = null

    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?) =
        BoardsResponse(boards = emptyList(), etag = null)

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        errorAlAsignar?.let { throw it }
        asignadas += cardId to labelId
    }

    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        errorAlQuitar?.let { throw it }
        quitadas += cardId to labelId
    }

    // The rest is not touched on these routes.
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int) = throw NotImplementedError()
    override suspend fun undoDeleteBoard(boardId: Int): BoardDTO = throw NotImplementedError()
    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse = throw NotImplementedError()
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()
    override suspend fun getStack(boardId: Int, stackId: Int, ifNoneMatch: String?): StackDTO = throw NotImplementedError()
    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?): CardDTO = throw NotImplementedError()
    override suspend fun updateCard(boardId: Int, stackId: Int, cardId: Int, title: String?, description: String?, type: String?, owner: String?, order: Int?, duedate: String?, archived: Boolean?, done: String?, color: String?, startdate: String?): CardDTO = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): List<CardDTO> = throw NotImplementedError()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO = throw NotImplementedError()
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) = Unit
    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO = throw NotImplementedError()
}
