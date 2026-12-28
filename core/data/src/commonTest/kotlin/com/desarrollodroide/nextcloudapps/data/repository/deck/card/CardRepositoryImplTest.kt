package com.desarrollodroide.nextcloudapps.data.repository.deck.card

import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeAssignedUserDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeCardDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeLabelDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakePendingCloneOpDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeStackDao
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckLabel
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CardRepositoryImplTest {

    private lateinit var fakeDeckApi: FakeDeckApi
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
        fakeDeckApi = FakeDeckApi()
        // The DAOs come from the same fake database so they share a store: that way the cascades between
        // tables behave as in Room and not as loose maps.
        fakeDatabase = FakeDeckDatabase()
        fakeCardDao = fakeDatabase.cardsDao
        fakeLabelDao = fakeDatabase.labelsDao
        fakeAssignedUserDao = fakeDatabase.assignees
        fakeStackDao = fakeDatabase.stacksDao
        fakePendingCloneOpDao = fakeDatabase.cloneOps
        repository = CardRepositoryImpl(
            deckApi = fakeDeckApi,
            database = fakeDatabase,
            stackRepository = StackRepositoryImpl(
                fakeDeckApi, fakeDatabase, MapSettings(), SignOutGuard(), transaction = { it() }
            ),
            signOutGuard = SignOutGuard(),
            transaction = { it() }
        )
        // No card is out of a list, nor a list out of a board.
        for (id in 1..2) {
            fakeStackDao.stacks[id] =
                StackEntity(id = id, title = "List $id", boardId = 1, lastModified = 1000L, order = id)
        }
    }

    // ── Aggregate views do not show what was already deleted ──

    @Test
    fun `Upcoming notices an assignment even if the cards table does not change`() = runTest {
        // The ⋯ menu in Upcoming chooses between "Assign to me" and "Unassign myself" by the assignees. Room
        // does not re-emit the `cards` query on a change in `assigned_users`, so `observeVisibleCards` has to
        // observe both.
        val cardEntity = createTestCardEntity(id = 1, stackId = 1, title = "With date")
        fakeCardDao.cards[1] = cardEntity
        // Like Room: the cards flow does not emit again while `cards` does not change.
        fakeCardDao.visibleCardsFlowOverride = kotlinx.coroutines.flow.MutableStateFlow(listOf(cardEntity))
        val emissions = mutableListOf<List<com.desarrollodroide.nextcloudapps.model.deck.Card>>()
        val collection = backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            repository.observeVisibleCards().collect { emissions += it }
        }

        fakeAssignedUserDao.insertAssignedUser(
            AssignedUserEntity(
                id = 10, cardId = 1, participantUid = "me", participantDisplayName = "me",
                participantPrimaryKey = "me"
            )
        )
        testScheduler.advanceUntilIdle()

        assertEquals(
            listOf("me"),
            emissions.last().single().assignedUsers.orEmpty().map { it.participant.uid },
            "the Upcoming list did not notice the assignment"
        )
        collection.cancel()
    }

    @Test
    fun `but the drain still sees all of them`() = runTest {
        // The negative pair: `getAllCards` CANNOT filter, because the twin adoption needs to know which
        // ids already exist locally, including those pending delete.
        fakeCardDao.cards[1] = createTestCardEntity(id = 1, stackId = 1)
        fakeCardDao.cards[2] = createTestCardEntity(id = 2, stackId = 1)
            .copy(syncStatus = SyncStatus.PENDING_DELETE)

        assertEquals(expected = 2, actual = repository.getAllCards().size)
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

        // Verify the synced card is stored in CardDao (the optimistic one is gone, the server card is in)
        val storedCard = fakeCardDao.cards[42]
        assertNotNull(storedCard)
        assertEquals(expected = SyncStatus.SYNCED, actual = storedCard.syncStatus)
    }

    @Test
    fun `a 403 when creating the card does not leave it pending forever`() = runTest {
        // On a read-only shared board the server will always say no: taken for "offline", the optimistic card
        // would stay on screen as PENDING_CREATE, retried on every sync.
        fakeDeckApi.createCardError = HttpException(403, "Forbidden")

        val result = repository.createCard(
            account = testAccount,
            boardId = 1,
            stackId = 1,
            request = CreateCardRequest(title = "Cannot")
        )

        assertTrue(result.isFailure)
        assertTrue(
            fakeCardDao.cards.values.none { it.title == "Cannot" },
            "the optimistic card is removed: it will never exist"
        )
    }

    @Test
    fun `a card created in a list that is not on the server yet waits for the queue`() = runTest {
        // The server answers the same 403 to a list it does not know.
        fakeDeckApi.createCardError = HttpException(403, "Permission denied")

        val result = repository.createCard(testAccount, 1, stackId = -5, request = CreateCardRequest(title = "New"))

        assertTrue(result.isSuccess, "the card is lost: ${result.exceptionOrNull()}")
        assertEquals(SyncStatus.PENDING_CREATE, fakeCardDao.cards.values.single().syncStatus)
    }

    @Test
    fun `a 403 when deleting the card neither hides it nor leaves it pending`() = runTest {
        // On a read-only shared board the server refuses the delete: taken for "offline", the card would be
        // hidden on the phone as PENDING_DELETE forever while still on the server.
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Someone else")
        fakeDeckApi.deleteCardError = HttpException(403, "Forbidden")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = 5)

        assertTrue(result.isFailure, "the user has to be told it was not deleted")
        assertEquals(
            expected = SyncStatus.SYNCED,
            actual = fakeCardDao.cards[5]!!.syncStatus,
            "and the card is visible again: it still exists"
        )
    }

    @Test
    fun `deleting a card created offline that has not uploaded yet just deletes it here`() = runTest {
        // Created offline, deleted online before draining. A DELETE with the temporary id returns 403: taken
        // for a rejection, the card would stay and the next drain would upload it. The pair is the test above:
        // a 403 on a card that DOES exist on the server still does not delete it.
        fakeCardDao.cards[-77] = createTestCardEntity(id = -77, stackId = 1, title = "Not uploaded")
            .copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeDeckApi.deleteCardError = HttpException(403, "Forbidden")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = -77)

        assertTrue(result.isSuccess, "there is nothing for the server to reject")
        assertNull(fakeCardDao.cards[-77], "and nothing is left to upload")
    }

    @Test
    fun `with network - renaming a card that has not uploaded yet saves it for the CREATE`() = runTest {
        // Created offline and renamed online before draining. The call with the temporary id returns 403: taken
        // for a rejection, the change would be thrown away.
        fakeCardDao.cards[-5] = createTestCardEntity(id = -5, stackId = 1, title = "Vieja")
            .copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeDeckApi.rejectsTemporaryIds = true

        val result = repository.updateCard(testAccount, 1, 1, -5, UpdateCardRequest(title = Patch.Set("Nueva")))

        assertTrue(result.isSuccess, "there is no server that can reject a card it does not have")
        assertEquals("Nueva", fakeCardDao.cards[-5]!!.title)
        assertEquals(SyncStatus.PENDING_CREATE, fakeCardDao.cards[-5]!!.syncStatus, "the CREATE uploads it")
    }

    @Test
    fun `with network - labelling a card that has not uploaded yet leaves it queued`() = runTest {
        // The same with labels. The pair is `a 403 when adding the label does NOT queue it`: on a card
        // that does exist, the 403 is still a rejection.
        fakeCardDao.cards[-5] = createTestCardEntity(id = -5, stackId = 1, title = "Not uploaded")
            .copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeDeckApi.rejectsTemporaryIds = true

        val result = repository.assignLabelToCard(testAccount, boardId = 1, stackId = 1, cardId = -5, labelId = 3)

        assertTrue(result.isSuccess)
        assertEquals(SyncStatus.PENDING_CREATE, fakeLabelDao.getCardLabelCrossRef(cardId = -5, labelId = 3)?.syncStatus)
    }

    @Test
    fun `a 401 when deleting the card leaves the delete queued`() = runTest {
        // With the session revoked, the delete waits; it is not undone like the 403 of the
        // test above, which is its pair.
        fakeCardDao.cards[6] = createTestCardEntity(id = 6, stackId = 1, title = "Mine")
        fakeDeckApi.deleteCardError = HttpException(401, "Unauthorized")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = 6)

        assertTrue(result.isSuccess)
        assertEquals(expected = SyncStatus.PENDING_DELETE, actual = fakeCardDao.cards[6]!!.syncStatus)
    }

    @Test
    fun `with no network - deleting the card hides it and leaves it queued`() = runTest {
        // The pair: without this, "it is not hidden" would pass just the same with code that never
        // deleted anything offline, which is exactly what this app promises.
        fakeCardDao.cards[6] = createTestCardEntity(id = 6, stackId = 1, title = "Mine")
        fakeDeckApi.deleteCardError = RuntimeException("no network")

        val result = repository.deleteCard(account = testAccount, boardId = 1, stackId = 1, cardId = 6)

        assertTrue(result.isSuccess)
        assertEquals(expected = SyncStatus.PENDING_DELETE, actual = fakeCardDao.cards[6]!!.syncStatus)
    }

    // ── Card labels are queued offline ──

    @Test
    fun `adding a label offline leaves it queued and visible`() = runTest {
        seedCardWithLabel()
        fakeDeckApi.assignLabelError = RuntimeException("Unable to resolve host")

        val result = repository.assignLabelToCard(testAccount, boardId = 1, stackId = 1, cardId = 1, labelId = 7)

        assertTrue(result.isSuccess)
        assertEquals(
            expected = SyncStatus.PENDING_CREATE,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus
        )
        assertEquals(
            expected = listOf(7),
            actual = fakeLabelDao.getVisibleLabelsForCard(1).map { it.id },
            message = "and it is drawn: the user sees it added"
        )
    }

    @Test
    fun `a 403 when adding the label does NOT queue it`() = runTest {
        // The negative pair of the above: on a shared board without permission the label will never go
        // in, so queueing it only serves to retry it on every sync forever.
        seedCardWithLabel()
        fakeDeckApi.assignLabelError = HttpException(403, "Forbidden")

        val result = repository.assignLabelToCard(testAccount, boardId = 1, stackId = 1, cardId = 1, labelId = 7)

        assertTrue(result.isFailure)
        assertNull(fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7))
    }

    @Test
    fun `removing a server label offline leaves it pending delete and stops it being drawn`() = runTest {
        seedCardWithLabel(withLabelSet = true)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")

        val result = repository.removeLabelFromCard(testAccount, boardId = 1, stackId = 1, cardId = 1, labelId = 7)

        assertTrue(result.isSuccess)
        assertEquals(
            expected = SyncStatus.PENDING_DELETE,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus,
            message = "the row STAYS, which is what allows sending the DELETE when the network is back"
        )
        assertTrue(
            fakeLabelDao.getVisibleLabelsForCard(1).isEmpty(),
            "but it is not drawn: for the user it is already removed"
        )
    }

    @Test
    fun `removing offline a label the server does not have either leaves nothing queued`() = runTest {
        // The other negative pair: added offline and removed before syncing, the server never saw it and there
        // is no DELETE to send.
        seedCardWithLabel()
        fakeDeckApi.assignLabelError = RuntimeException("Unable to resolve host")
        repository.assignLabelToCard(testAccount, 1, 1, cardId = 1, labelId = 7)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")

        repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        assertNull(fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7))
        assertTrue(repository.getPendingLabelAssignments().isEmpty())
        assertTrue(repository.getPendingLabelRemovals().isEmpty())
    }

    @Test
    fun `adding back offline the one that was removed returns it to SYNCED`() = runTest {
        // And there is nothing to send here either: the server has it and will keep having it.
        seedCardWithLabel(withLabelSet = true)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")
        repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)
        fakeDeckApi.assignLabelError = RuntimeException("Unable to resolve host")

        repository.assignLabelToCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        assertEquals(
            expected = SyncStatus.SYNCED,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus
        )
        assertTrue(repository.getPendingLabelRemovals().isEmpty())
    }

    @Test
    fun `a 403 when removing the label leaves it as it was`() = runTest {
        seedCardWithLabel(withLabelSet = true)
        fakeDeckApi.removeLabelError = HttpException(403, "Forbidden")

        val result = repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        assertTrue(result.isFailure)
        assertEquals(
            expected = SyncStatus.SYNCED,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus,
            message = "it is still there, which is what the server has"
        )
    }

    @Test
    fun `refreshing the card from the server does not undo the label removed offline`() = runTest {
        // Replacing ALL the rows of the card with the server's would make the first board refresh bring back
        // the label the user has just removed.
        seedCardWithLabel(withLabelSet = true)
        fakeDeckApi.removeLabelError = RuntimeException("Unable to resolve host")
        repository.removeLabelFromCard(testAccount, 1, 1, cardId = 1, labelId = 7)

        fakeLabelDao.replaceCardLabelRelations(
            cardId = 1,
            labels = listOf(deckLabel(id = 7, boardId = 1)),
            refs = listOf(CardLabelCrossRef(cardId = 1, labelId = 7))
        )

        assertEquals(
            expected = SyncStatus.PENDING_DELETE,
            actual = fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7)?.syncStatus
        )
    }

    @Test
    fun `refreshing the card DOES prune the labels the server no longer has`() = runTest {
        // The negative pair of the previous one: keeping what is pending cannot turn into pruning
        // nothing, or a label removed from the web would stay here forever.
        seedCardWithLabel(withLabelSet = true)

        fakeLabelDao.replaceCardLabelRelations(cardId = 1, labels = emptyList(), refs = emptyList())

        assertNull(fakeLabelDao.getCardLabelCrossRef(cardId = 1, labelId = 7))
    }

    /** Card 1 in list 1 of board 1, with label 7 existing on the board. */
    private fun seedCardWithLabel(withLabelSet: Boolean = false) {
        fakeCardDao.cards[1] = createTestCardEntity(id = 1, stackId = 1, title = "QA")
        fakeDatabase.store.labels[7] = deckLabel(id = 7, boardId = 1, title = "Urgente")
        if (withLabelSet) {
            fakeDatabase.store.cardLabels.add(CardLabelCrossRef(cardId = 1, labelId = 7))
        }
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
        // FakeDeckApi.cloneCard reuses createCardResult for its return value.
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
    fun `a 403 when copying a card leaves no placeholder behind`() = runTest {
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
        fakeDeckApi.cloneCardError = HttpException(403, "Forbidden")

        val result = repository.cloneCard(testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertTrue(result.isFailure)
        assertEquals(setOf(5), fakeCardDao.cards.keys)
        assertTrue(fakePendingCloneOpDao.ops.isEmpty(), "what the server rejects is not queued")
    }

    @Test
    fun `copying a card that is not on the server yet waits for the queue`() = runTest {
        fakeCardDao.cards[-5] = createTestCardEntity(id = -5, stackId = 1, title = "Offline")
        fakeDeckApi.cloneCardError = HttpException(403, "Forbidden")

        val result = repository.cloneCard(testAccount, targetBoardId = 9, targetStackId = 2, cardId = -5)

        assertTrue(result.isSuccess)
        assertEquals(0, fakeDeckApi.cloneCardCalls, "the server does not know that id")
        assertEquals(1, fakePendingCloneOpDao.ops.size)
    }

    @Test
    fun `two copies made offline in a row are both kept`() = runTest {
        // With the same temporary id, the second one would replace the first.
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")

        repeat(2) { repository.cloneCard(testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5) }

        assertEquals(2, fakeCardDao.cards.values.count { it.syncStatus == SyncStatus.PENDING_CLONE })
        assertEquals(2, fakePendingCloneOpDao.ops.size)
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
    fun `an assignment made offline on a card created offline follows it on upload`() = runTest {
        // The assignment row hangs from the temporary id with CASCADE: if it is not re-pointed before the
        // temporary card is deleted, the card reaches the server unassigned.
        fakeCardDao.cards[-7] = createTestCardEntity(id = -7, stackId = 1, title = "QA_CardOff")
        fakeAssignedUserDao.insertAssignedUser(
            AssignedUserEntity(
                id = -70, cardId = -7, participantUid = "me", participantDisplayName = "me",
                participantPrimaryKey = "me", syncStatus = SyncStatus.PENDING_CREATE
            )
        )

        repository.replacePendingCard(
            oldId = -7,
            newCard = createTestCardEntity(id = 995, stackId = 1, title = "QA_CardOff").toDomain()
        )

        assertEquals(
            listOf("me"),
            fakeAssignedUserDao.getVisibleAssignedUsersForCard(995).map { it.participantUid },
            "the assignment made offline has to follow the card"
        )
        assertTrue(fakeAssignedUserDao.getVisibleAssignedUsersForCard(-7).isEmpty())
    }

    @Test
    fun `what is edited while a new card is being uploaded is not lost`() = runTest {
        val sent = createTestCardEntity(id = -5, stackId = 1, title = "Draft").copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeCardDao.cards[-5] = sent.copy(description = "Written meanwhile")

        repository.replacePendingCard(
            oldId = -5,
            newCard = sent.copy(id = 50, title = "Draft").toDomain(),
            sent = sent.toDomain()
        )

        val uploaded = fakeCardDao.cards.getValue(50)
        assertEquals("Written meanwhile", uploaded.description)
        assertEquals(SyncStatus.PENDING_UPDATE, uploaded.syncStatus)
        assertEquals(setOf("description"), repository.getPendingUpdateFields(50))
        assertEquals(50, repository.uploadedCardId(-5), "the open screen can follow it")
    }

    @Test
    fun `a new card that nobody touched stays as uploaded`() = runTest {
        val sent = createTestCardEntity(id = -5, stackId = 1, title = "Draft").copy(syncStatus = SyncStatus.PENDING_CREATE)
        fakeCardDao.cards[-5] = sent

        repository.replacePendingCard(oldId = -5, newCard = sent.copy(id = 50).toDomain(), sent = sent.toDomain())

        assertEquals(SyncStatus.SYNCED, fakeCardDao.cards.getValue(50).syncStatus)
    }

    @Test
    fun replacePendingCard_repointsOfflineLabelsToRealId() = runTest {
        // When a card created offline is uploaded, its temporary row is deleted and `onDelete = CASCADE` takes
        // the label relations along: if they are not re-pointed first, the label disappears from the phone and
        // never reaches the server.
        fakeCardDao.cards[-7] = createTestCardEntity(id = -7, stackId = 1, title = "QA_CardOff")
        fakeLabelDao.insertCardLabelCrossRef(
            CardLabelCrossRef(cardId = -7, labelId = 1154, syncStatus = SyncStatus.PENDING_CREATE)
        )

        repository.replacePendingCard(
            oldId = -7,
            newCard = createTestCardEntity(id = 995, stackId = 1, title = "QA_CardOff").toDomain()
        )

        assertEquals(
            expected = setOf(1154),
            actual = fakeLabelDao.crossRefState[995].orEmpty(),
            "the label added offline has to follow the card"
        )
        assertEquals(
            expected = emptySet(),
            actual = fakeLabelDao.crossRefState[-7].orEmpty(),
            "and not be left hanging from the temporary id"
        )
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
            .copy(labels = listOf(LabelDTO(id = 77, title = "Action needed", color = "FF0000")))
        fakeDeckApi.getCardResult = fakeDeckApi.createCardResult
        // The updateCard endpoint returns a BARE card with no resolved labels (real server shape).
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        val result = repository.cloneCard(
            account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5
        )

        assertTrue(result.isSuccess)
        // The label saved from the clone response must survive the due-date restore: the bare updateCard
        // response must NOT wipe the copied card's labels.
        assertTrue(
            fakeLabelDao.crossRefState[100]?.contains(77) == true,
            "Copied card lost its label after the due-date restore"
        )
    }

    @Test
    fun `copying a card keeps its color and start date`() = runTest {
        // The Deck clone copies neither `color` nor `startdate`: without restoring them from the source card,
        // the copy would have no color or start date.
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(color = "ff7f50", startdate = "2026-10-08T09:00:00+00:00")
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
        fakeDeckApi.getCardResult = fakeDeckApi.createCardResult
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
            .copy(color = "ff7f50", startdate = "2026-10-08T09:00:00+00:00")

        val result = repository.cloneCard(account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertTrue(result.isSuccess)
        val put = assertNotNull(fakeDeckApi.lastUpdateCardArgs, "the copy restored nothing on the server")
        assertEquals("ff7f50", put.color)
        assertEquals("2026-10-08T09:00:00+00:00", put.startdate)
        assertEquals("ff7f50", fakeCardDao.cards[100]?.color)
    }

    @Test
    fun `a copy whose dates could not be set is not made again`() = runTest {
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
            .copy(duedate = "2026-07-01T00:00:00+00:00", color = "ff7f50")
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
        fakeDeckApi.updateCardResult = null // the PUT that sets them fails

        val result = repository.cloneCard(testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertEquals(100, result.getOrThrow().id)
        assertTrue(fakePendingCloneOpDao.ops.isEmpty(), "the next sync would copy the card again")
        val copy = assertNotNull(fakeCardDao.cards[100])
        assertEquals("2026-07-01T00:00:00+00:00", copy.duedate)
        assertEquals(SyncStatus.PENDING_UPDATE, copy.syncStatus, "its dates still have to go up")
        assertEquals(setOf("duedate", "color"), fakeCardDao.cards[100]?.pendingFields?.split(',')?.toSet())
    }

    @Test
    fun `a copy being made is marked so that the queue does not make another one`() = runTest {
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)
        var marked = false
        fakeDeckApi.whileCloning = {
            marked = InFlightUploads.isInFlight(InFlightUploads.DECK, fakePendingCloneOpDao.ops.single().tempCardId)
        }

        repository.cloneCard(testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertTrue(marked)
    }

    @Test
    fun `copying a card without color or dates does not make an extra PUT`() = runTest {
        fakeStackDao.stacks[2] = StackEntity(id = 2, title = "Lista2", boardId = 9, lastModified = 1000L, order = 0)
        fakeCardDao.cards[5] = createTestCardEntity(id = 5, stackId = 1, title = "Original")
        fakeDeckApi.createCardResult = createTestCardDTO(id = 100, title = "Original", stackId = 2)

        repository.cloneCard(account = testAccount, targetBoardId = 9, targetStackId = 2, cardId = 5)

        assertNull(fakeDeckApi.lastUpdateCardArgs)
    }

    // ── 3. updateCard_success_callsApiAndUpdatesLocal ──

    @Test
    fun updateCard_success_callsApiAndUpdatesLocal() = runTest {
        val updatedDTO = createTestCardDTO(id = 10, title = "Updated Title", stackId = 1)
        fakeDeckApi.updateCardResult = updatedDTO
        // updateCard merges the patch onto the cached card, so it must exist.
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

    // ── 3b. A partial update must not wipe untouched fields ──
    //
    // Deck's card PUT is a FULL REPLACE: title/stackId/type/order/duedate/startdate/color/
    // description are applied unconditionally, and `done` is nulled when absent. So the repository has to
    // send the card's full state.

    /** A card with every wipeable field populated, the same here and on the server. */
    private fun seedRichCard(id: Int = 10) {
        fakeCardDao.cards[id] = createTestCardEntity(id = id, stackId = 1, title = "Original", order = 7)
            .copy(
                duedate = "2026-01-01T00:00:00+00:00",
                done = "2026-02-02T00:00:00+00:00",
                color = "CC317C",
                startdate = "2025-12-25T00:00:00+00:00"
            )
        fakeDeckApi.getCardResult = createTestCardDTO(id = id, title = "Original", stackId = 1).copy(
            order = 7,
            duedate = "2026-01-01T00:00:00+00:00",
            done = "2026-02-02T00:00:00+00:00",
            color = "CC317C",
            startdate = "2025-12-25T00:00:00+00:00"
        )
    }

    @Test
    fun updateCard_titleOnly_keepsTheDescriptionSomeoneElseSavedMeanwhile() = runTest {
        // The web changed the description; the app, with the old copy, changes only the title.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")
            .copy(description = "old, from the local copy")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
            .copy(description = "written on the web a moment ago")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Nuevo", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(title = Patch.Set("Nuevo")))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("Nuevo", sent.title)
        assertEquals("written on the web a moment ago", sent.description)
    }

    @Test
    fun `if the card cannot be read the change is queued instead of uploading the local copy`() = runTest {
        // The server may have a newer description, and a PUT with the local one would erase it.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")
            .copy(description = "old, from the local copy")
        fakeDeckApi.getCardResult = null
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Nuevo", stackId = 1)

        val result = repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(title = Patch.Set("Nuevo")))

        assertNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("Nuevo", result.getOrThrow().title)
        assertEquals(SyncStatus.PENDING_UPDATE, fakeCardDao.cards[10]?.syncStatus)
        assertEquals(setOf("title"), fakeCardDao.cards[10]?.pendingFields?.split(',')?.toSet())
    }

    @Test
    fun updateCard_descriptionPatch_winsOverTheServerCopy() = runTest {
        // The pair: what the user did change is what is sent, even if the server has something else.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Original")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
            .copy(description = "the server one")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(description = Patch.Set("the user one")))

        assertEquals("the user one", assertNotNull(fakeDeckApi.lastUpdateCardArgs).description)
    }

    @Test
    fun `what is added goes at the end of the description of the server`() = runTest {
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Ideas")
            .copy(description = "old, from the local copy")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Ideas", stackId = 1)
            .copy(description = "written on the web")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Ideas", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(appendToDescription = "https://example.com"))

        assertEquals(
            "written on the web\n\nhttps://example.com", assertNotNull(fakeDeckApi.lastUpdateCardArgs).description
        )
    }

    @Test
    fun `without a connection what is added waits with the description of the device`() = runTest {
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Ideas").copy(description = "local")
        fakeDeckApi.getCardResult = null

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(appendToDescription = "more"))

        assertEquals("local\n\nmore", fakeCardDao.cards[10]?.description)
        assertEquals("description", fakeCardDao.cards[10]?.pendingFields)
    }

    @Test
    fun `a title changed offline is uploaded when marking the card done online`() = runTest {
        // The title is changed offline and, with the network back but the queue not drained yet, the card is
        // marked done. The base of the merge is the server copy: if only the current change (`done`) went on
        // top, the server's title would be sent and ours would be lost.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Title offline")
            .copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = "title")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Title offline", stackId = 1)

        repository.updateCard(
            testAccount, 1, 1, 10, UpdateCardRequest(done = Patch.Set("2026-09-21T10:00:00+00:00"))
        )

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("Title offline", sent.title, "what was pending from before has to upload")
        assertEquals("2026-09-21T10:00:00+00:00", sent.done)
    }

    @Test
    fun `with something pending - what was not touched still comes from the server`() = runTest {
        // The pair: putting what is pending on top cannot send the whole local copy again, which is what
        // overwrote what was written on the web.
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1, title = "Title offline")
            .copy(
                description = "old, from the local copy",
                syncStatus = SyncStatus.PENDING_UPDATE,
                pendingFields = "title"
            )
        fakeDeckApi.getCardResult = createTestCardDTO(id = 10, title = "Original", stackId = 1)
            .copy(description = "written on the web")
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "Title offline", stackId = 1)

        repository.updateCard(
            testAccount, 1, 1, 10, UpdateCardRequest(done = Patch.Set("2026-09-21T10:00:00+00:00"))
        )

        assertEquals("written on the web", assertNotNull(fakeDeckApi.lastUpdateCardArgs).description)
    }

    @Test
    fun updateCard_titleOnlyPatch_sendsDuedateDoneColorOrderStartdate() = runTest {
        seedRichCard()
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 10, title = "New", stackId = 1)

        repository.updateCard(testAccount, 1, 1, 10, UpdateCardRequest(title = Patch.Set("New")))

        val sent = assertNotNull(fakeDeckApi.lastUpdateCardArgs)
        assertEquals("New", sent.title)
        assertEquals("2026-01-01T00:00:00+00:00", sent.duedate)  // else the server clears the due date
        assertEquals("2026-02-02T00:00:00+00:00", sent.done)     // else the server un-marks it done
        assertEquals("CC317C", sent.color)                       // a null would remove it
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

    // ── 6. getCard_apiFailure_returnsError ──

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
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1)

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
        fakeCardDao.cards[10] = createTestCardEntity(id = 10, stackId = 1)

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
        fakeCardDao.cards[21] = createTestCardEntity(id = 21, stackId = 2, order = 0)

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

    @Test
    fun `moving a card with a title changed offline takes the title up too`() = runTest {
        fakeCardDao.cards[20] = createTestCardEntity(id = 20, stackId = 1, title = "Title offline", order = 0)
            .copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = "title")
        fakeDeckApi.getCardResult = createTestCardDTO(id = 20, title = "Original", stackId = 1, order = 0)
        fakeDeckApi.updateCardResult = createTestCardDTO(id = 20, title = "Title offline", stackId = 1, order = 0)
        fakeDeckApi.reorderCardResult =
            listOf(createTestCardDTO(id = 20, title = "Title offline", stackId = 2, order = 0))

        repository.reorderCard(testAccount, boardId = 1, stackId = 1, cardId = 20, order = 0, newStackId = 2)

        assertEquals("Title offline", assertNotNull(fakeDeckApi.lastUpdateCardArgs).title)
        val row = assertNotNull(fakeCardDao.cards[20])
        assertEquals("Title offline" to 2, row.title to row.stackId)
        assertEquals(SyncStatus.SYNCED, row.syncStatus)
    }

    @Test
    fun `moving a card with nothing pending leaves it as the server says`() = runTest {
        // The pair: with no pending edit, the server rules and the row ends up SYNCED.
        fakeCardDao.cards[20] = createTestCardEntity(id = 20, stackId = 1, title = "Original", order = 0)
        fakeDeckApi.reorderCardResult =
            listOf(createTestCardDTO(id = 20, title = "From the server", stackId = 2, order = 0))

        repository.reorderCard(testAccount, boardId = 1, stackId = 1, cardId = 20, order = 0, newStackId = 2)

        val row = assertNotNull(fakeCardDao.cards[20])
        assertEquals("From the server", row.title)
        assertEquals(SyncStatus.SYNCED, row.syncStatus)
    }

    @Test
    fun `moving a card offline queues the position and nothing else`() = runTest {
        // Without a record of what was touched, the queue would upload the whole row and run over whatever
        // was changed on the web.
        fakeCardDao.cards[20] = createTestCardEntity(id = 20, stackId = 1, order = 0)

        repository.reorderCard(testAccount, boardId = 1, stackId = 1, cardId = 20, order = 3, newStackId = 2)

        assertEquals(SyncStatus.PENDING_UPDATE, fakeCardDao.cards[20]?.syncStatus)
        assertEquals(setOf("order"), repository.getPendingUpdateFields(20))
    }

    @Test
    fun `a 403 when moving a card puts everything back where it was`() = runTest {
        val moved = createTestCardEntity(id = 20, stackId = 1, order = 0)
        val neighbour = createTestCardEntity(id = 21, stackId = 2, order = 0)
        fakeCardDao.cards[20] = moved
        fakeCardDao.cards[21] = neighbour
        fakeDeckApi.reorderCardError = HttpException(403, "Forbidden")

        val result =
            repository.reorderCard(testAccount, boardId = 1, stackId = 1, cardId = 20, order = 0, newStackId = 2)

        assertTrue(result.isFailure)
        assertEquals(moved, fakeCardDao.cards[20])
        assertEquals(neighbour, fakeCardDao.cards[21], "the ones that made room go back too")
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
 * Captures exactly what the repository put on the wire. This is the whole point of the merge:
 * Deck's PUT is a full replace, so anything missing here is silently reset server-side.
 */


// The DAO fakes live in `data/repository/deck/DeckFakes.kt` (shared harness):
// they reproduce the schema cascades and the DELETE+INSERT of `@Insert(REPLACE)`.
