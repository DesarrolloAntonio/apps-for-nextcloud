package com.desarrollodroide.nextcloudapps.data.repository.deck.card

import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.dao.AclRuleDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AssignedUserDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AttachmentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BoardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CommentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.LabelDao
import com.desarrollodroide.nextcloudapps.data.database.dao.PendingCloneOpDao
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.dao.StackDao
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CardRepositoryImplTest {

    private lateinit var fakeDeckApi: FakeCardDeckApi
    private lateinit var fakeDatabase: FakeDeckDatabase
    private lateinit var fakeCardDao: FakeCardDao
    private lateinit var fakeLabelDao: FakeLabelDao
    private lateinit var fakeAssignedUserDao: FakeAssignedUserDao
    private lateinit var fakeStackDao: FakeStackDao
    private lateinit var fakePendingCloneOpDao: FakePendingCloneOpDao
    private lateinit var repository: CardRepositoryImpl

    private val testAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        email = "test@test.com",
        appPassword = "pass",
        avatarUrl = null,
        isActive = true
    )

    @BeforeTest
    fun setup() {
        fakeDeckApi = FakeCardDeckApi()
        fakeCardDao = FakeCardDao()
        fakeLabelDao = FakeLabelDao()
        fakeAssignedUserDao = FakeAssignedUserDao()
        fakeStackDao = FakeStackDao()
        fakePendingCloneOpDao = FakePendingCloneOpDao()
        fakeDatabase = FakeDeckDatabase(
            fakeCardDao = fakeCardDao,
            fakeLabelDao = fakeLabelDao,
            fakeAssignedUserDao = fakeAssignedUserDao,
            fakeStackDao = fakeStackDao,
            fakePendingCloneOpDao = fakePendingCloneOpDao
        )
        repository = CardRepositoryImpl(
            deckApi = fakeDeckApi,
            database = fakeDatabase
        )
    }

    // ── 1. createCard_success_callsApiAndSavesLocally ──

    @Test
    fun createCard_success_callsApiAndSavesLocally() = runTest {
        val serverCardDTO = createTestCardDTO(id = 42, title = "Server Card", stackId = 1)
        fakeDeckApi.createCardResult = serverCardDTO

        val request = CreateCardRequest(title = "New Card", description = "desc")
        val result = repository.createCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            request = request
        )

        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = 42, actual = card.id)
        assertEquals(expected = "Server Card", actual = card.title)

        // Verify the synced card is stored in CardDao (optimistic was deleted, server card inserted)
        val storedCard = fakeCardDao.cards[42]
        assertNotNull(storedCard)
        assertEquals(expected = SyncStatus.SYNCED, actual = storedCard.syncStatus)
    }

    // ── 2. createCard_apiFailure_returnsError ──

    @Test
    fun createCard_apiFailure_returnsOptimisticCard() = runTest {
        fakeDeckApi.createCardResult = null // Will throw

        val request = CreateCardRequest(title = "Offline Card")
        val result = repository.createCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            request = request
        )

        // createCard returns success even on API failure (optimistic card)
        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = "Offline Card", actual = card.title)
        assertTrue(card.id < 0) // Optimistic cards have negative IDs

        // Verify the optimistic card is stored with PENDING_CREATE status
        val pendingCards = fakeCardDao.cards.values.filter { it.syncStatus == SyncStatus.PENDING_CREATE }
        assertEquals(expected = 1, actual = pendingCards.size)
    }

    // ── Offline copy-card-to-board (PENDING_CLONE) ──

    @Test
    fun cloneCard_online_reconcilesPlaceholderWithServerClone() = runTest {
        // Source card lives in the local SoT (no due date → no extra updateCard round-trip).
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
        // FakeCardDeckApi.cloneCard reuses createCardResult for its return value.
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        assertTrue(result.isSuccess)
        assertEquals(expected = 100, actual = result.getOrNull()?.id)
        // Placeholder reconciled into the real server card as SYNCED; no PENDING_CLONE remains.
        assertEquals(expected = SyncStatus.SYNCED, actual = fakeCardDao.cards[100]?.syncStatus)
        assertTrue(fakeCardDao.cards.values.none { it.syncStatus == SyncStatus.PENDING_CLONE })
        // Bridge row consumed.
        assertEquals(expected = 0, actual = fakePendingCloneOpDao.ops.size)
    }

    @Test
    fun cloneCard_offline_keepsOptimisticPlaceholderAndBridgeRow() = runTest {
        // Source has a due date the server clone would drop — the optimistic copy must keep it.
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(duedate = "2026-07-01T00:00:00+00:00")
        fakeDeckApi.createCardResult = null // clone API throws → offline

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        // Optimistic success even offline.
        assertTrue(result.isSuccess)
        val placeholder = result.getOrNull()
        assertNotNull(placeholder)
        assertTrue(placeholder.id < 0)                       // temporary negative id
        assertEquals(expected = 2, actual = placeholder.stackId)
        assertEquals(expected = "Original", actual = placeholder.title)
        assertEquals(expected = "2026-07-01T00:00:00+00:00", actual = placeholder.duedate)

        // Persisted as PENDING_CLONE with a matching bridge row carrying source + restore date.
        val pending = fakeCardDao.cards.values.filter { it.syncStatus == SyncStatus.PENDING_CLONE }
        assertEquals(expected = 1, actual = pending.size)
        assertEquals(expected = 1, actual = fakePendingCloneOpDao.ops.size)
        val op = fakePendingCloneOpDao.ops.first()
        assertEquals(expected = 5, actual = op.sourceCardId)
        assertEquals(expected = 2, actual = op.targetStackId)
        assertEquals(expected = "2026-07-01T00:00:00+00:00", actual = op.restoreDuedate)
    }

    @Test
    fun replacePendingCard_repointsPendingCloneSourceToRealId() = runTest {
        // A clone queued against a source card that was itself created offline (negative id).
        fakePendingCloneOpDao.insert(
            PendingCloneOpEntity(
                tempCardId = -10, sourceCardId = -7,
                targetBoardId = 9, targetStackId = 2, restoreDuedate = null
            )
        )

        // The source create reconciles: -7 → 70. The bridge row must follow.
        repository.replacePendingCard(
            oldId = -7,
            newCard = createTestCardEntity(id = 70, stackId = 1).toDomain()
        )

        assertEquals(expected = 70, actual = fakePendingCloneOpDao.ops.first().sourceCardId)
    }

    @Test
    fun cloneCard_online_withDuedate_preservesLabelsFromClone() = runTest {
        // Target stack must resolve to a board (saving the clone's labels needs getBoardIdForStack).
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        // Source has a due date → the due-date restore (updateCard) path runs.
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(duedate = "2026-07-01T00:00:00+00:00")
        // The clone endpoint resolves labels: the server clone (id 100) comes back WITH a label.
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
            .copy(labels = listOf(LabelDTO(id = 77, title = "Acción necesaria", color = "FF0000")))
        // The updateCard endpoint returns a BARE card with no resolved labels (real server shape).
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        assertTrue(result.isSuccess)
        // Regression guard: the label saved from the clone response must survive the due-date
        // restore (the bare updateCard response must NOT wipe the copied card's labels).
        assertTrue(
            fakeLabelDao.crossRefState[100]?.contains(77) == true,
            "Copied card lost its label after the due-date restore"
        )
    }

    // ── 3. updateCard_success_callsApiAndUpdatesLocal ──

    @Test
    fun updateCard_success_callsApiAndUpdatesLocal() = runTest {
        val updatedDTO = createTestCardDTO(id = 10, title = "Updated Title", stackId = 1)
        fakeDeckApi.updateCardResult = updatedDTO
        // updateCard now merges the patch onto the cached card (CARD-PUT-001), so it must exist.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")

        val request = UpdateCardRequest(title = Patch.Set("Updated Title"))
        val result = repository.updateCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 10,
            request = request
        )

        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = "Updated Title", actual = card.title)

        // Verify card was updated in CardDao
        val storedCard = fakeCardDao.updatedCards.find { it.id == 10 }
        assertNotNull(storedCard)
    }

    // ── 3b. CARD-PUT-001: a partial update must not wipe untouched fields ──
    //
    // Deck's card PUT is a FULL REPLACE: title/stackId/type/order/duedate/startdate/color/
    // description are applied unconditionally, and `done` is nulled when absent. Only `deletedAt`
    // and `archived` are guarded. So the repository has to send the cached card's full state.

    /** A cached card with every wipeable field populated. */
    private fun seedRichCard(id: Int = 10) {
        fakeCardDao.cards[id] = createTestCardEntity(id = id, stackId = 1, title = "Original", order = 7)
            .copy(
                duedate = "2026-01-01T00:00:00+00:00",
                done = "2026-02-02T00:00:00+00:00",
                color = "CC317C",
                startdate = "2025-12-25T00:00:00+00:00"
            )
    }

    @Test
    fun updateCard_titleOnlyPatch_sendsCachedDuedateDoneColorOrderStartdate() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "New", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(title = Patch.Set("New")))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("New", sent.title)
        assertEquals("2026-01-01T00:00:00+00:00", sent.duedate)  // else the server clears the due date
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)     // else the server un-marks it done
        assertEquals("CC317C", sent.color)                       // else the server clears the colour
        assertEquals("2025-12-25T00:00:00+00:00", sent.startdate)
        assertEquals(7, sent.order)                              // else the server resets order to 0
        assertEquals(null, sent.archived)                        // guarded: never auto-filled
    }

    @Test
    fun updateCard_clearDueDate_sendsNullDuedateButKeepsDoneAndColor() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        // Patch.Set(null) means "clear it" — distinct from Unchanged, which means "preserve it".
        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(duedate = Patch.Set(null)))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals(null, sent.duedate)
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)
        assertEquals("CC317C", sent.color)
        assertEquals("Original", sent.title)
    }

    @Test
    fun updateCard_clearColor_sendsNullColorButKeepsDoneDuedateAndOrder() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        // The "no colour" swatch: Patch.Set(null) removes the colour, whereas Unchanged would
        // preserve it. Everything untouched must still travel, or the server resets it.
        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(color = Patch.Set(null)))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals(null, sent.color)
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)
        assertEquals("2026-01-01T00:00:00+00:00", sent.duedate)
        assertEquals("2025-12-25T00:00:00+00:00", sent.startdate)
        assertEquals(7, sent.order)
    }

    @Test
    fun updateCard_archivePatch_sendsArchivedTrueAndPreservesEverythingElse() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(archived = Patch.Set(true)))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals(true, sent.archived)
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)
        assertEquals("CC317C", sent.color)
        assertEquals(7, sent.order)
    }

    @Test
    fun updateCard_cardNotCached_failsInsteadOfSendingAPartialWipe() = runTest {
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 99, title = "X", stackId = 1)

        val result = repository.updateCard(testAccount, 1, 1, 99, UpdateCardRequest(title = Patch.Set("X")))

        assertTrue(result.isFailure)
        assertEquals(null, fakeDeckApi.lastUpdateCardArgs) // must never reach the wire
    }

    // ── 4. deleteCard_success_callsApiAndDeletesLocal ──

    @Test
    fun deleteCard_success_callsApiAndDeletesLocal() = runTest {
        // Pre-populate a card in the DAO
        val existingCard = createTestCardEntity(id = 5, stackId = 1)
        fakeCardDao.cards[5] = existingCard
        fakeDeckApi.deleteCardSuccess = true

        val result = repository.deleteCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 5
        )

        assertTrue(result.isSuccess)
        // Card should have been deleted from the DAO
        assertTrue(fakeCardDao.deletedCardIds.contains(5))
    }

    // ── 5. getCard_success_returnsCard ──

    @Test
    fun getCard_success_returnsCard() = runTest {
        val cardDTO = createTestCardDTO(id = 7, title = "Fetched Card", stackId = 1)
        fakeDeckApi.getCardResult = cardDTO

        val result = repository.getCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 7
        )

        assertTrue(result.isSuccess)
        val card = result.getOrNull()
        assertNotNull(card)
        assertEquals(expected = 7, actual = card.id)
        assertEquals(expected = "Fetched Card", actual = card.title)
    }

    // ── 6. getCard_apiFailure_returnsError ──

    @Test
    fun getCard_apiFailure_returnsError() = runTest {
        fakeDeckApi.getCardResult = null // Will throw

        val result = repository.getCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 7
        )

        assertTrue(result.isFailure)
    }

    // ── 7. assignUserToCard_success_returnsAssignedUser ──

    @Test
    fun assignUserToCard_success_returnsAssignedUser() = runTest {
        val assignedUserDTO = AssignedUserDTO(
            id = 100,
            participant = OwnerDTO(
                primaryKey = "john",
                uid = "john",
                displayname = "John Doe",
                type = 0
            ),
            cardId = 10
        )
        fakeDeckApi.assignUserResult = assignedUserDTO

        val result = repository.assignUserToCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 10,
            userId = "john"
        )

        assertTrue(result.isSuccess)
        val user = result.getOrNull()
        assertNotNull(user)
        assertEquals(expected = 100, actual = user.id)
        assertEquals(expected = "john", actual = user.participant.uid)

        // Verify saved to local DB
        val storedUsers = fakeAssignedUserDao.insertedUsers
        assertTrue(storedUsers.isNotEmpty())
        assertEquals(expected = SyncStatus.SYNCED, actual = storedUsers.last().syncStatus)
    }

    // ── 8. assignLabelToCard_success_callsApi ──

    @Test
    fun assignLabelToCard_success_callsApi() = runTest {
        fakeDeckApi.assignLabelSuccess = true

        val result = repository.assignLabelToCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 10,
            labelId = 5
        )

        assertTrue(result.isSuccess)

        // Verify label cross-ref was inserted
        val crossRef = fakeLabelDao.insertedCrossRefs.find {
            it.cardId == 10 && it.labelId == 5
        }
        assertNotNull(crossRef)
    }

    // ── 9. reorderCard_success_returnsUpdatedCards ──

    @Test
    fun reorderCard_success_returnsUpdatedCards() = runTest {
        // Pre-populate the card in DAO for the optimistic update
        val existingCard = createTestCardEntity(id = 20, stackId = 1, order = 0)
        fakeCardDao.cards[20] = existingCard

        val reorderedDTOs = listOf(
            createTestCardDTO(id = 20, title = "Reordered", stackId = 2, order = 1),
            createTestCardDTO(id = 21, title = "Other Card", stackId = 2, order = 0)
        )
        fakeDeckApi.reorderCardResult = reorderedDTOs

        val result = repository.reorderCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            cardId = 20,
            order = 1,
            newStackId = 2
        )

        assertTrue(result.isSuccess)
        val cards = result.getOrNull()
        assertNotNull(cards)
        assertEquals(expected = 2, actual = cards.size)

        // Verify cards were updated locally
        assertTrue(fakeCardDao.updatedCards.any { it.id == 20 })
    }

    // ── 10. getPendingCreateCards_returnsCorrectList ──

    @Test
    fun getPendingCreateCards_returnsCorrectList() = runTest {
        // Insert cards with different sync statuses
        val pendingCard1 = createTestCardEntity(id = -1, stackId = 1, syncStatus = SyncStatus.PENDING_CREATE)
        val pendingCard2 = createTestCardEntity(id = -2, stackId = 1, syncStatus = SyncStatus.PENDING_CREATE)
        val syncedCard = createTestCardEntity(id = 3, stackId = 1, syncStatus = SyncStatus.SYNCED)

        fakeCardDao.cards[-1] = pendingCard1
        fakeCardDao.cards[-2] = pendingCard2
        fakeCardDao.cards[3] = syncedCard

        val pendingCards = repository.getPendingCreateCards()

        assertEquals(expected = 2, actual = pendingCards.size)
        assertTrue(pendingCards.all { it.id < 0 })
    }

    // ── Helper functions ──

    private fun createTestCardDTO(
        id: Int,
        title: String = "Test Card",
        stackId: Int = 1,
        order: Int = 0
    ): CardDTO = CardDTO(
        id = id,
        title = title,
        description = "Test description",
        stackId = stackId,
        type = "plain",
        lastModified = 1000,
        createdAt = 1000,
        labels = emptyList(),
        assignedUsers = emptyList(),
        attachments = null,
        attachmentCount = 0,
        owner = OwnerDTO(
            primaryKey = "testuser",
            uid = "testuser",
            displayname = "Test User",
            type = 0
        ),
        order = order,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        commentsCount = 0,
        overdue = 0,
        etag = "etag$id"
    )

    private fun createTestCardEntity(
        id: Int,
        stackId: Int = 1,
        title: String = "Test Card",
        order: Int = 0,
        syncStatus: SyncStatus = SyncStatus.SYNCED
    ): CardEntity = CardEntity(
        id = id,
        stackId = stackId,
        title = title,
        description = "Test description",
        type = "plain",
        order = order,
        archived = false,
        done = null,
        duedate = null,
        owner = "testuser",
        lastModified = 1000L,
        createdAt = 1000L,
        deletedAt = 0,
        commentsUnread = 0,
        commentsCount = 0,
        attachmentCount = 0,
        overdue = 0,
        etag = "etag$id",
        syncStatus = syncStatus
    )
}

// ── Fake DeckApi ──

/**
 * Captures exactly what the repository put on the wire. This is the whole point of CARD-PUT-001:
 * Deck's PUT is a full replace, so anything missing here is silently reset server-side.
 */
data class UpdateCardArgs(
    val title: String?,
    val description: String?,
    val order: Int?,
    val duedate: String?,
    val done: String?,
    val color: String?,
    val startdate: String?,
    val archived: Boolean?
)

class FakeCardDeckApi : DeckApi {
    var getCardResult: CardDTO? = null
    var createCardResult: CardDTO? = null
    var updateCardResult: CardDTO? = null
    var lastUpdateCardArgs: UpdateCardArgs? = null
    var deleteCardSuccess: Boolean = false
    var reorderCardResult: List<CardDTO>? = null
    var assignUserResult: AssignedUserDTO? = null
    var assignLabelSuccess: Boolean = false

    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO {
        return getCardResult ?: throw RuntimeException("API error: getCard")
    }

    override suspend fun createCard(
        boardId: Int,
        stackId: Int,
        title: String,
        type: String,
        description: String?,
        order: Int?,
        duedate: String?
    ): CardDTO {
        return createCardResult ?: throw RuntimeException("API error: createCard")
    }

    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO {
        return createCardResult ?: throw RuntimeException("API error: cloneCard")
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
        lastUpdateCardArgs = UpdateCardArgs(title, description, order, duedate, done, color, startdate, archived)
        return updateCardResult ?: throw RuntimeException("API error: updateCard")
    }

    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) {
        if (!deleteCardSuccess) throw RuntimeException("API error: deleteCard")
    }

    override suspend fun reorderCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int?
    ): List<CardDTO> {
        return reorderCardResult ?: throw RuntimeException("API error: reorderCard")
    }

    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO {
        return assignUserResult ?: throw RuntimeException("API error: assignUser")
    }

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        if (!assignLabelSuccess) throw RuntimeException("API error: assignLabel")
    }

    // Unused methods
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): BoardsResponse = throw NotImplementedError()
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
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO = throw NotImplementedError()
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()
}

// ── Fake CardDao ──

class FakeCardDao : CardDao {
    val cards = mutableMapOf<Int, CardEntity>()
    val updatedCards = mutableListOf<CardEntity>()
    val deletedCardIds = mutableListOf<Int>()

    override suspend fun getCardById(cardId: Int): CardEntity? = cards[cardId]

    override suspend fun getCardsByStackId(stackId: Int): List<CardEntity> {
        return cards.values.filter { it.stackId == stackId }
    }

    override suspend fun getVisibleCardsByStackId(stackId: Int, excludeStatus: SyncStatus): List<CardEntity> {
        return cards.values.filter { it.stackId == stackId && it.syncStatus != excludeStatus }
    }

    override fun observeCardsByBoardId(boardId: Int): Flow<List<CardEntity>> = flowOf(emptyList())

    override suspend fun insertCard(card: CardEntity) {
        cards[card.id] = card
    }

    override suspend fun insertCardIfNotExists(card: CardEntity): Long {
        if (!cards.containsKey(card.id)) {
            cards[card.id] = card
            return card.id.toLong()
        }
        return -1
    }

    override suspend fun updateCard(card: CardEntity) {
        cards[card.id] = card
        updatedCards.add(card)
    }

    override suspend fun deleteCard(card: CardEntity) {
        cards.remove(card.id)
        deletedCardIds.add(card.id)
    }

    override suspend fun deleteCardById(cardId: Int) {
        cards.remove(cardId)
        deletedCardIds.add(cardId)
    }

    override suspend fun getCardsBySyncStatus(status: SyncStatus): List<CardEntity> {
        return cards.values.filter { it.syncStatus == status }
    }

    override fun observeCardsBySyncStatus(status: SyncStatus): Flow<List<CardEntity>> {
        return flowOf(cards.values.filter { it.syncStatus == status })
    }

    override suspend fun getPendingCreateCardsCount(): Int {
        return cards.values.count { it.syncStatus == SyncStatus.PENDING_CREATE }
    }

    override suspend fun getPendingUpdateCardsCount(): Int {
        return cards.values.count { it.syncStatus == SyncStatus.PENDING_UPDATE }
    }

    override suspend fun getPendingDeleteCardsCount(): Int {
        return cards.values.count { it.syncStatus == SyncStatus.PENDING_DELETE }
    }

    override fun observeCardsWithDueDate(): Flow<List<CardEntity>> = flowOf(emptyList())
    override suspend fun getCardsWithDueDate(): List<CardEntity> = emptyList()
    override fun observeAllCards(): Flow<List<CardEntity>> = flowOf(cards.values.toList())
    override suspend fun getAllCards(): List<CardEntity> = cards.values.toList()
}

// ── Fake LabelDao ──

class FakeLabelDao : LabelDao {
    val insertedCrossRefs = mutableListOf<CardLabelCrossRef>()
    val deletedCardLabelCardIds = mutableListOf<Int>()
    val insertedLabels = mutableListOf<LabelEntity>()
    // Final crossref state (cardId -> labelIds), so tests can assert the labels a card ENDS with,
    // not just the sequence of insert/delete ops.
    val crossRefState = mutableMapOf<Int, MutableSet<Int>>()

    override fun getLabelsByBoardId(boardId: Int): Flow<List<LabelEntity>> = flowOf(emptyList())
    override suspend fun getLabelsByBoardIdSync(boardId: Int): List<LabelEntity> = emptyList()
    override suspend fun getVisibleLabelsByBoardId(boardId: Int): List<LabelEntity> = emptyList()
    override suspend fun getPendingLabels(): List<LabelEntity> = emptyList()
    override suspend fun getPendingLabelsByBoardId(boardId: Int): List<LabelEntity> = emptyList()
    override fun observeLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<LabelEntity>> = flowOf(emptyList())
    override suspend fun getLabelsForCard(cardId: Int): List<LabelEntity> = emptyList()

    override suspend fun insertLabel(label: LabelEntity) {
        insertedLabels.add(label)
    }

    override suspend fun insertLabelIfNotExists(label: LabelEntity) {
        insertedLabels.add(label)
    }

    override suspend fun insertLabels(labels: List<LabelEntity>) {
        insertedLabels.addAll(labels)
    }

    override suspend fun updateSyncStatus(labelId: Int, syncStatus: SyncStatus) {}
    override suspend fun deleteLabelsByBoardId(boardId: Int) {}
    override suspend fun deleteSyncedLabelsByBoardId(boardId: Int) {}
    override suspend fun deleteLabelById(labelId: Int) {}
    override suspend fun deleteCardLabelsByLabelId(labelId: Int) {}

    override suspend fun insertCardLabelCrossRef(crossRef: CardLabelCrossRef) {
        insertedCrossRefs.add(crossRef)
        crossRefState.getOrPut(crossRef.cardId) { mutableSetOf() }.add(crossRef.labelId)
    }

    override suspend fun deleteCardLabelsByCardId(cardId: Int) {
        deletedCardLabelCardIds.add(cardId)
        crossRefState[cardId]?.clear()
    }

    override suspend fun getCardLabelCrossRefsByLabelId(labelId: Int): List<CardLabelCrossRef> = emptyList()
    override suspend fun deleteCardLabel(cardId: Int, labelId: Int) {}
    override fun observeCardLabelCrossRefs(): Flow<List<CardLabelCrossRef>> = flowOf(emptyList())
    override suspend fun deleteAllLabels() {}
}

// ── Fake AssignedUserDao ──

class FakeAssignedUserDao : AssignedUserDao {
    val insertedUsers = mutableListOf<AssignedUserEntity>()
    private val users = mutableMapOf<String, AssignedUserEntity>() // key: "$cardId-$participantUid"

    override suspend fun getAssignedUsersForCard(cardId: Int): List<AssignedUserEntity> {
        return users.values.filter { it.cardId == cardId }
    }

    override fun observeAssignedUsersForCard(cardId: Int): Flow<List<AssignedUserEntity>> = flowOf(emptyList())

    override suspend fun getVisibleAssignedUsersForCard(cardId: Int, excludeStatus: SyncStatus): List<AssignedUserEntity> {
        return users.values.filter { it.cardId == cardId && it.syncStatus != excludeStatus }
    }

    override fun observeVisibleAssignedUsersForCard(cardId: Int, excludeStatus: SyncStatus): Flow<List<AssignedUserEntity>> = flowOf(emptyList())

    override suspend fun insertAssignedUser(assignedUser: AssignedUserEntity) {
        insertedUsers.add(assignedUser)
        users["${assignedUser.cardId}-${assignedUser.participantUid}"] = assignedUser
    }

    override suspend fun insertAssignedUsers(assignedUsers: List<AssignedUserEntity>) {
        assignedUsers.forEach { insertAssignedUser(it) }
    }

    override suspend fun updateAssignedUser(assignedUser: AssignedUserEntity) {
        users["${assignedUser.cardId}-${assignedUser.participantUid}"] = assignedUser
    }

    override suspend fun updateSyncStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus) {
        val key = "$cardId-$participantUid"
        users[key]?.let { users[key] = it.copy(syncStatus = syncStatus) }
    }

    override suspend fun deleteAssignedUser(cardId: Int, participantUid: String) {
        users.remove("$cardId-$participantUid")
    }

    override suspend fun deleteAssignedUsersForCard(cardId: Int) {
        users.keys.removeAll { it.startsWith("$cardId-") }
    }

    override suspend fun deleteSyncedAssignedUsersForCard(cardId: Int, syncStatus: SyncStatus) {
        users.entries.removeAll { it.value.cardId == cardId && it.value.syncStatus == syncStatus }
    }

    override suspend fun getAssignedUsersBySyncStatus(syncStatus: SyncStatus): List<AssignedUserEntity> {
        return users.values.filter { it.syncStatus == syncStatus }
    }

    override fun observeAssignedUsersBySyncStatus(syncStatus: SyncStatus): Flow<List<AssignedUserEntity>> = flowOf(emptyList())

    override suspend fun getPendingAssignedUsers(syncStatus: SyncStatus): List<AssignedUserEntity> {
        return users.values.filter { it.syncStatus != syncStatus }
    }

    override fun observePendingAssignedUsers(syncStatus: SyncStatus): Flow<List<AssignedUserEntity>> = flowOf(emptyList())

    override suspend fun getAssignedUserByCardAndUser(cardId: Int, participantUid: String): AssignedUserEntity? {
        return users["$cardId-$participantUid"]
    }

    override fun observeAssignedUsersByBoardId(boardId: Int): Flow<List<AssignedUserEntity>> = flowOf(emptyList())
}

// ── Fake StackDao ──

class FakeStackDao : StackDao {
    val stacks = mutableMapOf<Int, StackEntity>()

    override fun observeStacksByBoardId(boardId: Int): Flow<List<StackEntity>> = flowOf(emptyList())
    override suspend fun getStacksByBoardId(boardId: Int): List<StackEntity> {
        return stacks.values.filter { it.boardId == boardId }
    }
    override suspend fun getStackById(stackId: Int): StackEntity? = stacks[stackId]
    override suspend fun insertStackIfNotExists(stack: StackEntity): Long = stack.id.toLong()
    override suspend fun updateStack(stack: StackEntity) { stacks[stack.id] = stack }
    override suspend fun deleteStack(stack: StackEntity) { stacks.remove(stack.id) }
    override suspend fun deleteStacksByBoardId(boardId: Int) {}
    override suspend fun deleteStackById(stackId: Int) { stacks.remove(stackId) }
    override suspend fun getStacksBySyncStatus(status: SyncStatus): List<StackEntity> = emptyList()
    override fun observeStacksBySyncStatus(status: SyncStatus): Flow<List<StackEntity>> = flowOf(emptyList())
    override suspend fun updateSyncStatus(stackId: Int, status: SyncStatus) {}
    override suspend fun getPendingCreateStacksCount(boardId: Int): Int = 0
    override suspend fun getPendingUpdateStacksCount(boardId: Int): Int = 0
    override suspend fun getPendingDeleteStacksCount(boardId: Int): Int = 0
    override suspend fun getTotalPendingCreateStacksCount(): Int = 0
    override suspend fun getTotalPendingUpdateStacksCount(): Int = 0
    override suspend fun getTotalPendingDeleteStacksCount(): Int = 0
}

// ── Fake DeckDatabase ──

@Suppress("NOTHING_TO_OVERRIDE")
class FakeDeckDatabase(
    private val fakeCardDao: FakeCardDao,
    private val fakeLabelDao: FakeLabelDao,
    private val fakeAssignedUserDao: FakeAssignedUserDao,
    private val fakeStackDao: FakeStackDao,
    private val fakePendingCloneOpDao: FakePendingCloneOpDao
) : DeckDatabase() {
    override fun boardDao(): BoardDao = throw NotImplementedError()
    override fun stackDao(): StackDao = fakeStackDao
    override fun cardDao(): CardDao = fakeCardDao
    override fun labelDao(): LabelDao = fakeLabelDao
    override fun aclRuleDao(): AclRuleDao = throw NotImplementedError()
    override fun assignedUserDao(): AssignedUserDao = fakeAssignedUserDao
    override fun attachmentDao(): AttachmentDao = throw NotImplementedError()
    /**
     * DATA-19: `replacePendingCard` re-apunta los comentarios antes de borrar la card temporal, así
     * que el repositorio necesita este DAO de verdad. Con `NotImplementedError` ni siquiera se
     * podía construir.
     */
    private val fakeCommentDao = FakeCommentDao()
    override fun commentDao(): CommentDao = fakeCommentDao
    override fun pendingCloneOpDao(): PendingCloneOpDao = fakePendingCloneOpDao

    override fun createInvalidationTracker(): androidx.room.InvalidationTracker = throw NotImplementedError()
    override fun clearAllTables() {}
}

// ── Fake PendingCloneOpDao (in-memory) ──

class FakePendingCloneOpDao : PendingCloneOpDao {
    val ops = mutableListOf<PendingCloneOpEntity>()
    private val countFlow = kotlinx.coroutines.flow.MutableStateFlow(0)

    override suspend fun insert(op: PendingCloneOpEntity) {
        ops.removeAll { it.tempCardId == op.tempCardId }
        ops.add(op)
        countFlow.value = ops.size
    }

    override suspend fun getAll(): List<PendingCloneOpEntity> = ops.toList()

    override suspend fun deleteByTempCardId(tempCardId: Int) {
        ops.removeAll { it.tempCardId == tempCardId }
        countFlow.value = ops.size
    }

    override suspend fun reassignSourceId(oldId: Int, newId: Int) {
        for (i in ops.indices) {
            if (ops[i].sourceCardId == oldId) ops[i] = ops[i].copy(sourceCardId = newId)
        }
    }

    override suspend fun count(): Int = ops.size

    override fun observeCount(): kotlinx.coroutines.flow.Flow<Int> = countFlow
}

/** Mínimo para DATA-19: registra el re-apuntado de comentarios de una card temporal a su id real. */
private class FakeCommentDao : CommentDao {
    val reassigned = mutableListOf<Pair<Int, Int>>()
    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        reassigned.add(oldId to newId)
    }
    override fun observeCommentsByCardId(cardId: Int) = kotlinx.coroutines.flow.flowOf(emptyList<CommentEntity>())
    override suspend fun getCommentsByCardId(cardId: Int): List<CommentEntity> = emptyList()
    override suspend fun getVisibleCommentsByCardId(cardId: Int): List<CommentEntity> = emptyList()
    override suspend fun getCommentById(commentId: Int): CommentEntity? = null
    override suspend fun getPendingComments(): List<CommentEntity> = emptyList()
    override fun observeCommentsBySyncStatus(syncStatus: SyncStatus) =
        kotlinx.coroutines.flow.flowOf(emptyList<CommentEntity>())
    override suspend fun insertComment(comment: CommentEntity) {}
    override suspend fun insertComments(comments: List<CommentEntity>) {}
    override suspend fun deleteAllComments() {}
    override suspend fun updateSyncStatus(commentId: Int, syncStatus: SyncStatus) {}
    override suspend fun updateCommentMessage(commentId: Int, message: String, syncStatus: SyncStatus) {}
    override suspend fun deleteCommentsByCardId(cardId: Int) {}
    override suspend fun deleteSyncedCommentsByCardId(cardId: Int) {}
    override suspend fun deleteCommentById(commentId: Int) {}
}
