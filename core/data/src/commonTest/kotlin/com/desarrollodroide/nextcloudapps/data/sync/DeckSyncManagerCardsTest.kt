package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeckSyncManagerCardsTest {
    
    private lateinit var fakeCardDeckApi: FakeCardDeckApi
    private lateinit var fakeCommentsApi: FakeCardsCommentsApi
    private lateinit var fakeBoardRepository: BaseFakeBoardRepository
    private lateinit var fakeStackRepository: BaseFakeStackRepository
    private lateinit var fakeCardRepository: BaseFakeCardRepository
    private lateinit var fakeCommentRepository: FakeCardsCommentRepository
    private lateinit var syncManager: DeckSyncManager

    private val testAccount = createTestAccount()

    @BeforeTest
    fun setup() {
        fakeCardDeckApi = FakeCardDeckApi()
        fakeCommentsApi = FakeCardsCommentsApi()
        fakeBoardRepository = BaseFakeBoardRepository()
        fakeStackRepository = BaseFakeStackRepository()
        fakeCardRepository = BaseFakeCardRepository()
        fakeCommentRepository = FakeCardsCommentRepository()

        syncManager = DeckSyncManager(
            deckApi = fakeCardDeckApi,
            commentsApi = fakeCommentsApi,
            boardRepository = fakeBoardRepository,
            stackRepository = fakeStackRepository,
            cardRepository = fakeCardRepository,
            commentRepository = fakeCommentRepository
        )
    }
    
    /** As the server gives it: always with its lists. */
    private val boardWithItsList = createTestBoard(id = 1).copy(stacks = listOf(createTestStack(id = 1, boardId = 1)))

    // ── Twin adoption ──

    // ── What the POST does not carry ──

    @Test
    fun `a card created and marked done offline uploads as done`() = runTest {
        // The Deck POST only carries title, type, description, order and due date: anything else set offline
        // (done, here) has to be sent with a PUT behind it.
        fakeCardRepository.boardIdByStackId[1] = 1
        fakeCardRepository.pendingCreateCards.add(
            createTestCard(id = -9, stackId = 1, title = "New", done = "2026-09-21T10:00:00+00:00")
        )

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(boardWithItsList))

        val created = fakeCardDeckApi.createdCards.single()
        val put = fakeCardDeckApi.sentPuts.singleOrNull { it.id == created.id }
        assertNotNull(put, "what the POST does not carry has to go in a PUT behind it")
        assertEquals("2026-09-21T10:00:00+00:00", put.done)
    }

    @Test
    fun `a card created offline with nothing else does not make a needless PUT`() = runTest {
        // The pair: with nothing that the POST does not carry, the POST is enough.
        fakeCardRepository.boardIdByStackId[1] = 1
        fakeCardRepository.pendingCreateCards.add(createTestCard(id = -9, stackId = 1, title = "New"))

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(boardWithItsList))

        assertEquals(1, fakeCardDeckApi.createdCards.size)
        assertTrue(fakeCardDeckApi.sentPuts.isEmpty(), "there is nothing else to send")
    }

    // ── Draining an offline edit cannot overwrite what the server changed ──

    @Test
    fun `draining an offline edit keeps what the server changed in the meantime`() = runTest {
        // The TITLE of a card is changed offline and, meanwhile, its DESCRIPTION is changed from the web.
        // Uploading the whole local card would overwrite the web description without warning.
        fakeCardRepository.boardIdByStackId[1] = 1
        fakeCardRepository.pendingUpdateCards.add(
            createTestCard(id = 500, stackId = 1, title = "QA_Card1_off", description = "old description")
        )
        fakeCardRepository.pendingFieldsByCard[500] = setOf("title")
        fakeCardDeckApi.serverCardById[500] = serverCardDto(500, 1, "QA_Card1", "description from the web")

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(boardWithItsList))

        val sent = fakeCardDeckApi.sentPuts.single { it.id == 500 }
        assertEquals("QA_Card1_off", sent.title, "the title edited offline does have to upload")
        assertEquals("description from the web", sent.description, "what was not touched belongs to the server")
    }

    @Test
    fun `if the card cannot be read its offline edit waits`() = runTest {
        // Uploading the local copy would erase what was changed on the web in the meantime.
        fakeCardRepository.boardIdByStackId[1] = 1
        fakeCardRepository.pendingUpdateCards.add(
            createTestCard(id = 500, stackId = 1, title = "QA_Card1_off", description = "old description")
        )
        fakeCardRepository.pendingFieldsByCard[500] = setOf("title")
        fakeCardDeckApi.getCardError = IllegalStateException("timeout")

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(boardWithItsList))

        assertTrue(fakeCardDeckApi.sentPuts.isEmpty())
    }

    @Test
    fun `without knowing which fields were touched - the local card is uploaded`() = runTest {
        // The pair: a queued row may not record its fields, and uploading nothing would be worse than uploading
        // what is there.
        fakeCardRepository.boardIdByStackId[1] = 1
        fakeCardRepository.pendingUpdateCards.add(
            createTestCard(id = 501, stackId = 1, title = "local", description = "local")
        )
        fakeCardDeckApi.serverCardById[501] = serverCardDto(501, 1, "server", "server")

        syncManager.syncPendingOperations(account = testAccount, serverBoards = mutableListOf(boardWithItsList))

        val sent = fakeCardDeckApi.sentPuts.single { it.id == 501 }
        assertEquals("local", sent.title)
        assertEquals("local", sent.description)
    }

    /** A card as the server returns it inside its column. */
    private fun serverCardDto(id: Int, stackId: Int, title: String, description: String) = CardDTO(
        id = id,
        title = title,
        description = description,
        stackId = stackId,
        type = "plain",
        lastModified = 2_000,
        createdAt = 1000,
        labels = null,
        assignedUsers = null,
        attachments = null,
        attachmentCount = null,
        owner = OwnerDTO(primaryKey = "user1", uid = "user1", displayname = "User 1"),
        order = 0,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        overdue = 0
    )

    private fun serverStackDto(id: Int, boardId: Int, cards: List<CardDTO>) = StackDTO(
        id = id,
        title = "Stack $id",
        boardId = boardId,
        deletedAt = 0,
        lastModified = 2_000,
        cards = cards,
        order = 0
    )

    @Test
    fun `if the server already has the card another one is not created`() = runTest {
        // The POST arrived and the response got lost: the row is still PENDING_CREATE and the next drain would
        // duplicate it.
        fakeCardRepository.pendingCreateCards.add(
            createTestCard(id = -1, stackId = 1, title = "Buy bread", description = "with seeds")
        )
        fakeCardDeckApi.serverStacksByBoard[1] = listOf(
            serverStackDto(1, 1, listOf(serverCardDto(900, 1, "Buy bread", "with seeds")))
        )

        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(boardWithItsList)
        )

        assertTrue(result.isSuccess)
        assertTrue(fakeCardDeckApi.createdCards.isEmpty(), "retrying the POST leaves the card TWICE")
        assertEquals(expected = 1, actual = fakeCardRepository.replacedCards.size)
        assertEquals(expected = 900, actual = fakeCardRepository.replacedCards[0].second.id)
    }

    @Test
    fun `a card that already exists on the phone is not adopted`() = runTest {
        // The negative pair: two cards can have the same name without being the same one.
        val alreadyLocal = createTestCard(id = 900, stackId = 1, title = "Buy bread", description = "with seeds")
        fakeCardRepository.allLocalCards.add(alreadyLocal)
        fakeCardRepository.pendingCreateCards.add(
            createTestCard(id = -1, stackId = 1, title = "Buy bread", description = "with seeds")
        )
        fakeCardDeckApi.serverStacksByBoard[1] = listOf(
            serverStackDto(1, 1, listOf(serverCardDto(900, 1, "Buy bread", "with seeds")))
        )

        syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(boardWithItsList)
        )

        assertEquals(
            expected = 1,
            actual = fakeCardDeckApi.createdCards.size,
            "this card is really new: it has to be created"
        )
    }

    @Test
    fun `if the server cannot give the board the card is created anyway`() = runTest {
        // The anti-duplicate check cannot become a reason NOT to upload what the user wrote.
        fakeCardDeckApi.getStacksError = HttpException(500, "unwell")
        fakeCardRepository.pendingCreateCards.add(createTestCard(id = -1, stackId = 1, title = "Offline"))

        val result = syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(boardWithItsList)
        )

        assertTrue(result.isSuccess)
        assertEquals(expected = 1, actual = fakeCardDeckApi.createdCards.size)
    }

    @Test
    fun `without an answer the card waits instead of going up twice`() = runTest {
        fakeCardDeckApi.getStacksError = Exception("offline")
        fakeCardRepository.pendingCreateCards.add(createTestCard(id = -1, stackId = 1, title = "Offline"))

        syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(boardWithItsList)
        )

        assertTrue(fakeCardDeckApi.createdCards.isEmpty())
        assertEquals(1, fakeCardRepository.pendingCreateCards.size)
    }

    @Test
    fun `the board is queried only once even with several cards`() = runTest {
        repeat(3) { i ->
            fakeCardRepository.pendingCreateCards.add(createTestCard(id = -(i + 1), stackId = 1, title = "Card $i"))
        }
        fakeCardDeckApi.serverStacksByBoard[1] = listOf(serverStackDto(1, 1, emptyList()))

        syncManager.syncPendingOperations(
            account = testAccount,
            serverBoards = mutableListOf(boardWithItsList)
        )

        assertEquals(expected = 1, actual = fakeCardDeckApi.getStacksCalls, "one request per board, not per card")
        assertEquals(expected = 3, actual = fakeCardDeckApi.createdCards.size)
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
    fun `a delete that the server refuses leaves the queue and asks for the list again`() = runTest {
        // Deck says 403 both when the card is gone and when it cannot be deleted: in the second case it has to come back.
        fakeCardRepository.pendingDeleteCards.add(createTestCard(id = 100, stackId = 1))
        fakeCardRepository.boardIdByStackId[1] = 10
        fakeCardDeckApi.deleteCardError = HttpException(403, "Forbidden")

        syncManager.syncPendingOperations(account = testAccount, serverBoards = null)

        assertEquals(listOf(100), fakeCardRepository.deletedCardIds)
        assertEquals(listOf(10), fakeStackRepository.clearedStackCaches)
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
            done = "2025-01-01T00:00:00Z"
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
    
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): BoardsResponse =
        BoardsResponse(emptyList(), null)
    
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
            overdue = 0,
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
        done: String?,
        color: String?,
        startdate: String?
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
            overdue = 0,
            etag = "etag"
        )
        sentPuts += updatedCard
        updatedCards.add(cardId to updatedCard)
        return updatedCard
    }
    
    var deleteCardError: Exception? = null
    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) {
        deleteCardError?.let { throw it }
        deletedCardIds.add(cardId)
    }
    
    // Unimplemented methods
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO = throw NotImplementedError()
    override suspend fun deleteBoard(boardId: Int) = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()

    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    /** What the server says it has on each board; without seeding, it behaves as if it failed. */
    val serverStacksByBoard = mutableMapOf<Int, List<StackDTO>>()
    var getStacksCalls = 0
    var getStacksError: Exception? = null
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse {
        getStacksCalls++
        getStacksError?.let { throw it }
        val stacks = serverStacksByBoard[boardId] ?: throw HttpException(500, "Board $boardId is not seeded")
        return StacksResponse(stacks = stacks, etag = null)
    }
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()

    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    /** The card as it is TODAY on the server, for the drain merge. */
    var serverCardById = mutableMapOf<Int, CardDTO>()
    /** What arrived in each PUT, whole: it is what the drain merge looks at. */
    val sentPuts = mutableListOf<CardDTO>()

    var getCardError: Exception? = null

    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO {
        getCardError?.let { throw it }
        return serverCardById[cardId] ?: createdCards.firstOrNull { it.id == cardId } ?: throw NotImplementedError()
    }
    override suspend fun reorderCard(boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int?): List<CardDTO> = throw NotImplementedError()
    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()

    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) = Unit
    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO = CardDTO(
        id = cardId,
        title = "Cloned",
        description = "",
        stackId = targetStackId,
        type = "plain",
        lastModified = 1000,
        createdAt = 1000,
        labels = null,
        assignedUsers = null,
        attachments = null,
        attachmentCount = 0,
        owner = OwnerDTO("user1", "user1", "User 1", 0),
        order = 0,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        overdue = 0,
        etag = "etag"
    )
}

// Fake Comments Api for Cards test
class FakeCardsCommentsApi : DeckCommentsApi {
    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO> = emptyList()
    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO = throw NotImplementedError()
    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO = throw NotImplementedError()
    override suspend fun deleteComment(cardId: Int, commentId: Int) = throw NotImplementedError()
}

// Fake Comment Repository for Cards test
class FakeCardsCommentRepository : CommentRepository {

    override suspend fun getComments(account: NextcloudAccount, cardId: Int): Result<List<Comment>> = Result.success(emptyList())

    override suspend fun createComment(account: NextcloudAccount, cardId: Int, message: String, parentId: Int?): Result<Comment> = Result.failure(NotImplementedError())
    override suspend fun updateComment(account: NextcloudAccount, cardId: Int, commentId: Int, message: String): Result<Comment> = Result.failure(NotImplementedError())
    override suspend fun deleteComment(account: NextcloudAccount, cardId: Int, commentId: Int): Result<Unit> = Result.failure(NotImplementedError())
    override suspend fun getPendingCreateComments(): List<Comment> = emptyList()
    override suspend fun getPendingUpdateComments(): List<Comment> = emptyList()
    override suspend fun getPendingDeleteComments(): List<Comment> = emptyList()
    override fun observePendingCreateComments(): Flow<List<Comment>> = flowOf(emptyList())
    override fun observePendingUpdateComments(): Flow<List<Comment>> = flowOf(emptyList())
    override fun observePendingDeleteComments(): Flow<List<Comment>> = flowOf(emptyList())
    override suspend fun markCommentAsSynced(oldId: Int, newId: Int, comment: Comment) {}
    override suspend fun deletePendingComment(commentId: Int) {}
    override suspend fun discardPendingComment(commentId: Int) = deletePendingComment(commentId)


}
