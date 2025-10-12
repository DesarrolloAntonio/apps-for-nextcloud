package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerCardsTest {
    
    private lateinit var fakeCardDeckApi: FakeCardDeckApi
    private lateinit var fakeBoardRepository: FakeBoardRepository
    private lateinit var fakeStackRepository: FakeStackRepository
    private lateinit var fakeCardRepository: FakeCardRepository
    private lateinit var syncManager: DeckSyncManager
    
    private val testAccount = NextcloudAccount(
        url = "https://test.com",
        username = "testuser",
        token = "testtoken"
    )
    
    @BeforeTest
    fun setup() {
        fakeCardDeckApi = FakeCardDeckApi()
        fakeBoardRepository = FakeBoardRepository()
        fakeStackRepository = FakeStackRepository()
        fakeCardRepository = FakeCardRepository()
        
        syncManager = DeckSyncManager(
            deckApi = fakeCardDeckApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository
        )
    }
    
    @Test
    fun `sync pending create card successfully creates on server`() = runTest {
        val card = createTestCard(id = -1, stackId = 1, title = "New Card")
        fakeCardRepository.pendingCreateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeCardDeckApi.createdCards.isNotEmpty())
        assertEquals(expected = "New Card", actual = fakeCardDeckApi.createdCards[0].title)
    }
    
    @Test
    fun `sync pending update card successfully updates on server`() = runTest {
        val card = createTestCard(id = 100, stackId = 1, title = "Updated Card")
        fakeCardRepository.pendingUpdateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeCardDeckApi.updatedCards.isNotEmpty())
        assertEquals(expected = 100, actual = fakeCardDeckApi.updatedCards[0].first)
    }
    
    @Test
    fun `sync pending delete card successfully deletes from server`() = runTest {
        val card = createTestCard(id = 100, stackId = 1)
        fakeCardRepository.pendingDeleteCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertTrue(fakeCardDeckApi.deletedCardIds.contains(100))
    }
    
    @Test
    fun `sync multiple cards from same stack`() = runTest {
        val card1 = createTestCard(id = -1, stackId = 1, title = "Card 1")
        val card2 = createTestCard(id = -2, stackId = 1, title = "Card 2")
        val card3 = createTestCard(id = -3, stackId = 1, title = "Card 3")
        
        fakeCardRepository.pendingCreateCards.addAll(listOf(card1, card2, card3))
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 3, actual = result.getOrNull())
        assertEquals(expected = 3, actual = fakeCardDeckApi.createdCards.size)
    }
    
    @Test
    fun `sync cards from different stacks`() = runTest {
        val card1 = createTestCard(id = -1, stackId = 1, title = "Card S1")
        val card2 = createTestCard(id = -2, stackId = 2, title = "Card S2")
        
        fakeCardRepository.pendingCreateCards.addAll(listOf(card1, card2))
        fakeCardRepository.boardIdByStackId[1] = 10
        fakeCardRepository.boardIdByStackId[2] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 2, actual = result.getOrNull())
        assertEquals(expected = 2, actual = fakeCardDeckApi.createdCards.size)
    }
    
    @Test
    fun `sync mixed card operations`() = runTest {
        val createCard = createTestCard(id = -1, stackId = 1, title = "New")
        val updateCard = createTestCard(id = 100, stackId = 1, title = "Updated")
        val deleteCard = createTestCard(id = 200, stackId = 1)
        
        fakeCardRepository.pendingCreateCards.add(createCard)
        fakeCardRepository.pendingUpdateCards.add(updateCard)
        fakeCardRepository.pendingDeleteCards.add(deleteCard)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 3, actual = result.getOrNull())
        assertEquals(expected = 1, actual = fakeCardDeckApi.createdCards.size)
        assertEquals(expected = 1, actual = fakeCardDeckApi.updatedCards.size)
        assertEquals(expected = 1, actual = fakeCardDeckApi.deletedCardIds.size)
    }
    
    @Test
    fun `sync continues after one card fails`() = runTest {
        val card1 = createTestCard(id = -1, stackId = 1, title = "Fail Card")
        val card2 = createTestCard(id = -2, stackId = 1, title = "Success Card")
        
        fakeCardRepository.pendingCreateCards.addAll(listOf(card1, card2))
        fakeCardRepository.boardIdByStackId[1] = 10
        fakeCardDeckApi.failOnCardTitle = "Fail Card"
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = result.getOrNull())
        assertEquals(expected = 1, actual = fakeCardDeckApi.createdCards.size)
        assertEquals(expected = "Success Card", actual = fakeCardDeckApi.createdCards[0].title)
    }
    
    @Test
    fun `sync card with description preserves content`() = runTest {
        val description = "# Task\n- Item 1\n- Item 2\n\n**Bold text**"
        val card = createTestCard(
            id = -1,
            stackId = 1,
            title = "Card with Description",
            description = description
        )
        
        fakeCardRepository.pendingCreateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeCardDeckApi.createdCards.isNotEmpty())
        assertEquals(expected = description, actual = fakeCardDeckApi.createdCards[0].description)
    }
    
    @Test
    fun `sync card with duedate preserves date`() = runTest {
        val duedate = "2025-12-31T23:59:59Z"
        val card = createTestCard(
            id = -1,
            stackId = 1,
            title = "Card with Due Date",
            duedate = duedate
        )
        
        fakeCardRepository.pendingCreateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeCardDeckApi.createdCards.isNotEmpty())
        assertEquals(expected = duedate, actual = fakeCardDeckApi.lastCreatedDuedate)
    }
    
    @Test
    fun `sync card with order preserves order value`() = runTest {
        val card = createTestCard(
            id = -1,
            stackId = 1,
            title = "Ordered Card",
            order = 42
        )
        
        fakeCardRepository.pendingCreateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeCardDeckApi.createdCards.isNotEmpty())
        assertEquals(expected = 42, actual = fakeCardDeckApi.lastCreatedOrder)
    }
    
    @Test
    fun `sync archived card preserves archived state`() = runTest {
        val card = createTestCard(
            id = 100,
            stackId = 1,
            title = "Archived Card",
            archived = true
        )
        
        fakeCardRepository.pendingUpdateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeCardDeckApi.updatedCards.isNotEmpty())
        assertEquals(expected = true, actual = fakeCardDeckApi.lastUpdatedArchived)
    }
    
    @Test
    fun `sync done card preserves done state`() = runTest {
        val card = createTestCard(
            id = 100,
            stackId = 1,
            title = "Done Card",
            done = true
        )
        
        fakeCardRepository.pendingUpdateCards.add(card)
        fakeCardRepository.boardIdByStackId[1] = 10
        
        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = null
        )
        
        assertTrue(result.isSuccess)
        assertTrue(fakeCardDeckApi.updatedCards.isNotEmpty())
        assertEquals(expected = true, actual = fakeCardDeckApi.lastUpdatedDone)
    }
    
    private fun createTestCard(
        id: Int,
        stackId: Int,
        title: String = "Test Card",
        description: String = "",
        order: Int = 0,
        duedate: String? = null,
        archived: Boolean = false,
        done: Boolean = false
    ): Card = Card(
        id = id,
        stackId = stackId,
        title = title,
        description = description,
        type = "plain",
        order = order,
        archived = archived,
        done = done,
        duedate = duedate,
        owner = "user1",
        lastModified = 1000L,
        createdAt = 1000L,
        deletedAt = 0,
        commentsUnread = 0,
        attachmentCount = 0,
        overdue = false,
        etag = "etag$id",
        labels = null,
        assignedUsers = null,
        attachments = null
    )
}

// Fake API with Card operations
class FakeCardDeckApi : DeckApi {
    val createdCards = mutableListOf<CardDTO>()
    val updatedCards = mutableListOf<Pair<Int, CardDTO>>()
    val deletedCardIds = mutableListOf<Int>()
    var failOnCardTitle: String? = null
    var lastCreatedOrder: Int? = null
    var lastCreatedDuedate: String? = null
    var lastUpdatedArchived: Boolean? = null
    var lastUpdatedDone: Boolean? = null
    
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): List<BoardDTO> = emptyList()
    
    override suspend fun createCard(
        boardId: Int,
        stackId: Int,
        title: String,
        type: String,
        description: String?,
        order: Int?,
        duedate: String?
    ): CardDTO {
        if (failOnCardTitle == title) throw Exception("Failed to create card: $title")
        
        lastCreatedOrder = order
        lastCreatedDuedate = duedate
        
        val newCard = CardDTO(
            id = 1000 + createdCards.size,
            title = title,
            description = description ?: "",
            stackId = stackId,
            type = type,
            lastModified = 1000,
            createdAt = 1000,
            labels = null,
            assignedUsers = null,
            attachments = null,
            attachmentCount = 0,
            owner = OwnerDTO("user1", "user1", "User 1", 0),
            order = order ?: 0,
            archived = false,
            done = null,
            duedate = duedate,
            deletedAt = 0,
            commentsUnread = 0,
            overdue = false,
            etag = "etag"
        )
        createdCards.add(newCard)
        return newCard
    }
    
    override suspend fun updateCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        title: String?,
        description: String?,
        type: String?,
        owner: String?,
        order: Int?,
        duedate: String?,
        archived: Boolean?,
        done: String?
    ): CardDTO {
        lastUpdatedArchived = archived
        lastUpdatedDone = done != null
        
        val updatedCard = CardDTO(
            id = cardId,
            title = title ?: "Updated",
            description = description ?: "",
            stackId = stackId,
            type = type ?: "plain",
            lastModified = 1000,
            createdAt = 1000,
            labels = null,
            assignedUsers = null,
            attachments = null,
            attachmentCount = 0,
            owner = OwnerDTO(owner ?: "user1", owner ?: "user1", "User", 0),
            order = order ?: 0,
            archived = archived ?: false,
            done = done,
            duedate = duedate,
            deletedAt = 0,
            commentsUnread = 0,
            overdue = false,
            etag = "etag"
        )
        updatedCards.add(cardId to updatedCard)
        return updatedCard
    }
    
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) {
        deletedCardIds.add(cardId)
    }
    
    // Métodos no implementados
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int) = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()
    override suspend fun undoDeleteBoard(boardId: Int): BoardDTO = throw NotImplementedError()
    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): List<AclRuleDTO> = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): List<StackDTO> = throw NotImplementedError()
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()
    override suspend fun getStack(boardId: Int, stackId: Int, ifNoneMatch: String?): StackDTO = throw NotImplementedError()
    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): CardDTO = throw NotImplementedError()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO = throw NotImplementedError()
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override fun clearBoardsCache() = throw NotImplementedError()
}

// Extended Fake Card Repository
class FakeCardRepository : CardRepository {
    val pendingCreateCards = mutableListOf<Card>()
    val pendingUpdateCards = mutableListOf<Card>()
    val pendingDeleteCards = mutableListOf<Card>()
    val boardIdByStackId = mutableMapOf<Int, Int>()
    val replacedCards = mutableListOf<Pair<Int, Card>>()
    val syncedCardIds = mutableListOf<Int>()
    val deletedCardIds = mutableListOf<Int>()
    
    override suspend fun getPendingCreateCards(): List<Card> = pendingCreateCards
    override suspend fun getPendingUpdateCards(): List<Card> = pendingUpdateCards
    override suspend fun getPendingDeleteCards(): List<Card> = pendingDeleteCards
    override suspend fun getBoardIdForStack(stackId: Int): Int = boardIdByStackId[stackId] ?: 1
    
    override suspend fun replacePendingCard(oldId: Int, newCard: Card) {
        replacedCards.add(oldId to newCard)
    }
    
    override suspend fun markCardAsSynced(cardId: Int) {
        syncedCardIds.add(cardId)
    }
    
    override suspend fun deletePendingCard(cardId: Int) {
        deletedCardIds.add(cardId)
    }
    
    override fun observePendingCreateCards(): kotlinx.coroutines.flow.Flow<List<Card>> =
        kotlinx.coroutines.flow.flowOf(pendingCreateCards)
    
    override fun observePendingUpdateCards(): kotlinx.coroutines.flow.Flow<List<Card>> =
        kotlinx.coroutines.flow.flowOf(pendingUpdateCards)
    
    override fun observePendingDeleteCards(): kotlinx.coroutines.flow.Flow<List<Card>> =
        kotlinx.coroutines.flow.flowOf(pendingDeleteCards)
    
    // Métodos no implementados
    override suspend fun syncCards(stackId: Int, cards: List<Card>) = throw NotImplementedError()
    override suspend fun getCardById(cardId: Int): Card? = throw NotImplementedError()
    override fun observeCardsForStack(stackId: Int): kotlinx.coroutines.flow.Flow<List<Card>> = throw NotImplementedError()
    override suspend fun createCard(boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int, duedate: String?): Result<Card> = throw NotImplementedError()
    override suspend fun updateCard(card: Card): Result<Card> = throw NotImplementedError()
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int): Result<Unit> = throw NotImplementedError()
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): Result<Card> = throw NotImplementedError()
}
