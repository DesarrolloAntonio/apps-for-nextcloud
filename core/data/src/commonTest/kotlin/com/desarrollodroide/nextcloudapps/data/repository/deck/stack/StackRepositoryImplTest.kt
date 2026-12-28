package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckComment
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertNull

/**
 * Moving a card from one stack to another **on the server** must not delete and recreate it here: by CASCADE it
 * would lose its comments. All the cards are saved before any stack is cleaned up, so the order of the stacks
 * does not matter.
 */
class StackRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: FakeDeckApi
    private lateinit var repository: StackRepositoryImpl

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = FakeDeckApi()
        repository = StackRepositoryImpl(api, db, MapSettings(), SignOutGuard(), transaction = db.store::transaction)
    }

    private fun stackDto(id: Int, boardId: Int, cards: List<CardDTO>) = StackDTO(
        id = id,
        title = "Stack $id",
        boardId = boardId,
        deletedAt = 0,
        lastModified = 2_000,
        cards = cards,
        order = 0
    )

    private fun cardDto(id: Int, stackId: Int, title: String) = CardDTO(
        id = id,
        title = title,
        description = null,
        stackId = stackId,
        type = "plain",
        lastModified = 2_000,
        createdAt = 0,
        labels = null,
        assignedUsers = null,
        attachments = null,
        attachmentCount = null,
        owner = OwnerDTO(primaryKey = "testuser", uid = "testuser", displayname = "Test User"),
        order = 0,
        archived = false,
        done = null,
        duedate = null,
        deletedAt = 0,
        commentsUnread = 0,
        overdue = 0
    )

    // ── A board whose cards were never downloaded is not shown as empty ──

    @Test
    fun `offline a board never downloaded gives an error even if its lists come from the board list`() = runTest {
        // The lists arrive with `GET /boards?details=true`, without cards. Opening offline a board that has
        // never been opened has to give an error with "Retry", not EMPTY lists: the server may have cards.
        db.store.boards[1] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard(1)
        db.store.stacks[10] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack(10, 1)
        api.getStacksError = RuntimeException("Unable to resolve host")

        val result = repository.getStacks(stackTestAccount, boardId = 1)

        assertTrue(result.isFailure, "nothing has been downloaded for this board: it is an error, not an empty board")
    }

    @Test
    fun `offline a board already downloaded is still served from the cache`() = runTest {
        // The pair: with its cards in Room (the board has been opened with network), it is shown offline.
        db.store.boards[1] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard(1)
        db.store.stacks[10] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack(10, 1)
        db.store.cards[100] = com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard(100, stackId = 10)
        api.getStacksError = RuntimeException("Unable to resolve host")

        val result = repository.getStacks(stackTestAccount, boardId = 1)

        assertTrue(result.isSuccess, "offline-first: what was downloaded is shown: ${result.exceptionOrNull()}")
    }

    @Test
    fun `offline a board downloaded without lists opens empty`() = runTest {
        // It has been opened with network and it has no lists: that is what there is, not something missing.
        db.store.boards[1] = deckBoard(1)
        api.getStacksResult = StacksResponse(stacks = emptyList(), etag = null)
        repository.getStacks(stackTestAccount, boardId = 1).getOrThrow()
        api.getStacksError = RuntimeException("Unable to resolve host")

        val result = repository.getStacks(stackTestAccount, boardId = 1)

        assertEquals(emptyList(), result.getOrThrow())
    }

    @Test
    fun `what is uploaded while the board downloads is not deleted`() = runTest {
        // The answer was prepared before the upload, so neither the new list nor the new card is in it.
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "Deleted on the server")
        db.store.stacks[12] = deckStack(12, boardId = 1, title = "Deleted on the server")
        val known = repository.asItIsNow(1)
        db.store.stacks[11] = deckStack(11, boardId = 1, title = "Just uploaded")
        db.store.cards[101] = deckCard(101, stackId = 10, title = "Just uploaded")

        val answer = listOf(stackDto(10, 1, listOf(cardDto(102, stackId = 10, title = "Other"))))
        repository.saveStacksInTransaction(answer, boardId = 1, known = known)

        assertNotNull(db.store.stacks[11], "the new list disappears")
        assertNotNull(db.store.cards[101], "the new card disappears")
        assertNull(db.store.stacks[12], "what was there before and the server no longer has is deleted")
        assertNull(db.store.cards[100])
    }

    @Test
    fun `a list created on a board that is not on the server yet waits for the queue`() = runTest {
        db.store.boards[-1] = deckBoard(-1, syncStatus = SyncStatus.PENDING_CREATE)
        api.createStackError = HttpException(403, "Permission denied")

        val created = repository.createStack(stackTestAccount, boardId = -1, title = "New", order = 0)

        assertTrue(created.isSuccess, "it is lost: ${created.exceptionOrNull()}")
        assertEquals(SyncStatus.PENDING_CREATE, db.store.stacks.values.single().syncStatus)
    }

    private fun attachment(id: Int, cardId: Int) = AttachmentEntity(
        id = id, cardId = cardId, type = "file", data = "cover.png", lastModified = 1_000, createdAt = 0,
        createdBy = "testuser"
    )

    /**
     * The answer does not bring the attachments, only how many there are: one replaced by another looks the same. The
     * ones on the device are asked for again when there are none.
     */
    @Test
    fun `the attachments of a card changed on the server are asked for again`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[100] = deckCard(100, stackId = 10, lastModified = 1_000)
        db.store.cards[101] = deckCard(101, stackId = 10, lastModified = 2_000)
        db.store.cards[102] =
            deckCard(102, stackId = 10, lastModified = 1_000, syncStatus = SyncStatus.PENDING_UPDATE)
        for (id in 100..102) db.store.attachments[id to "file"] = attachment(id, cardId = id)

        // All three come with lastModified = 2000.
        val fromServer = listOf(stackDto(10, 1, (100..102).map { cardDto(it, stackId = 10, title = "Card $it") }))
        repository.saveStacksInTransaction(fromServer, boardId = 1, known = repository.asItIsNow(1))

        assertNull(db.store.attachments[100 to "file"], "the cover that was replaced is still shown")
        assertNotNull(db.store.attachments[101 to "file"], "the card has not changed: it is not worth another request")
        assertNotNull(db.store.attachments[102 to "file"], "the server does not replace a change of the user")
    }

    @Test
    fun `a card moved between stacks on the server keeps its comments`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1, title = "To do", order = 0)
        db.store.stacks[11] = deckStack(11, boardId = 1, title = "Hecho", order = 1)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "Comprar pan")
        db.store.comments[1000] = deckComment(1000, cardId = 100, message = "At the bakery downstairs")

        // The server returns it now in stack 11: someone moved it from the web.
        val fromServer = listOf(
            stackDto(10, 1, emptyList()),
            stackDto(11, 1, listOf(cardDto(100, stackId = 11, title = "Comprar pan")))
        )

        repository.saveStacksInTransaction(fromServer, boardId = 1, known = repository.asItIsNow(1))

        assertNotNull(db.store.cards[100], "the card has only moved, it was not deleted")
        assertNotNull(
            db.store.comments[1000],
            "the comment was lost by CASCADE when deleting and recreating the card"
        )
    }

    @Test
    fun `a card really deleted on the server IS cleaned up`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "No longer exists")
        db.store.comments[1000] = deckComment(1000, cardId = 100)

        val fromServer = listOf(stackDto(10, 1, emptyList()))

        repository.saveStacksInTransaction(fromServer, boardId = 1, known = repository.asItIsNow(1))

        assertNull(db.store.cards[100], "the server no longer has it in any stack")
        assertNull(db.store.comments[1000])
    }

    @Test
    fun `a card created offline is not swept by the sync`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[-2] = deckCard(
            -2,
            stackId = 10,
            title = "Written on the subway",
            syncStatus = SyncStatus.PENDING_CREATE
        )

        val fromServer = listOf(stackDto(10, 1, emptyList()))

        repository.saveStacksInTransaction(fromServer, boardId = 1, known = repository.asItIsNow(1))

        assertNotNull(db.store.cards[-2], "it has not reached the server yet: it cannot be in its response")
    }

    @Test
    fun `a list renamed offline is not overwritten by the server copy`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1, title = "Renamed on the train")
            .copy(syncStatus = SyncStatus.PENDING_UPDATE)

        val answer = listOf(stackDto(10, 1, emptyList()))
        repository.saveStacksInTransaction(answer, boardId = 1, known = repository.asItIsNow(1))

        val stack = assertNotNull(db.store.stacks[10])
        assertEquals("Renamed on the train", stack.title)
        assertEquals(SyncStatus.PENDING_UPDATE, stack.syncStatus, "still queued: it has not been uploaded")
    }

    @Test
    fun `a list deleted offline does not come back with the server copy`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
            .copy(syncStatus = SyncStatus.PENDING_DELETE, deletedAt = 5)

        val answer = listOf(stackDto(10, 1, emptyList()))
        repository.saveStacksInTransaction(answer, boardId = 1, known = repository.asItIsNow(1))

        assertEquals(SyncStatus.PENDING_DELETE, db.store.stacks[10]?.syncStatus)
        assertTrue(db.stackDao().getStacksByBoardId(1).isEmpty(), "it must stay off the screen")
    }

    @Test
    fun `a list with nothing pending does take the server copy`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1, title = "Old name")

        val answer = listOf(stackDto(10, 1, emptyList()))
        repository.saveStacksInTransaction(answer, boardId = 1, known = repository.asItIsNow(1))

        assertEquals("Stack 10", db.store.stacks[10]?.title)
    }

    @Test
    fun `the ETag is not kept if saving the stacks fails`() = runTest {
        // The fake database has no real transaction, so the write fails here on its own.
        val settings = MapSettings()
        api.getStacksResult = StacksResponse(listOf(stackDto(10, 1, emptyList())), etag = "fresh")

        StackRepositoryImpl(deckApi = api, database = db, settings = settings, signOutGuard = SignOutGuard())
            .getStacks(stackTestAccount, boardId = 1)

        assertTrue(settings.keys.none { "etag" in it }, "with it, the next load is a 304 and stays stale")
    }

    // ── A 403 is not being offline ────────────────────────────

    private val stackTestAccount = NextcloudAccount(
        id = "test-id",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        email = "test@test.com",
        appPassword = "pass",
        avatarUrl = null,
        isActive = true
    )

    @Test
    fun `if the server rejects the column for permissions it is NOT queued`() = runTest {
        // An account with `edit` but not `manage` on a shared board: the server will always say no, so as
        // PENDING_CREATE the column would be retried forever.
        api.createStackError = HttpException(403, "Forbidden")

        val result = repository.createStack(stackTestAccount, boardId = 1, title = "Nueva", order = 0)

        assertTrue(result.isFailure, "a 403 has to reach the user as a failure")
        assertTrue(
            db.store.stacks.values.none { it.syncStatus == SyncStatus.PENDING_CREATE },
            "it cannot stay queued: that retry will never work"
        )
    }

    @Test
    fun `with no network the column IS queued`() = runTest {
        // The negative pair. Without this, `createStack` could always fail and the test above would keep
        // passing, with offline mode broken.
        api.createStackError = RuntimeException("Connection refused")

        val result = repository.createStack(stackTestAccount, boardId = 1, title = "Nueva", order = 0)

        assertTrue(result.isSuccess, "work continues offline: this is an offline-first app")
        assertTrue(
            db.store.stacks.values.any { it.syncStatus == SyncStatus.PENDING_CREATE },
            "it had to stay pending to be uploaded later"
        )
    }

    @Test
    fun `offline two columns in a row stay in the order they were created`() = runTest {
        // Both arrive with `order = 999` (the use case default): on a tie the SECOND one would be drawn in
        // front of the first.
        api.createStackError = RuntimeException("Connection refused")

        val a = repository.createStack(stackTestAccount, boardId = 1, title = "A", order = 999).getOrThrow()
        val b = repository.createStack(stackTestAccount, boardId = 1, title = "B", order = 999).getOrThrow()

        val onScreen = db.stackDao().getStacksByBoardId(1).map { it.title }
        assertTrue(b.order > a.order, "B was created later: it goes behind (A=${a.order}, B=${b.order})")
        assertTrue(onScreen == listOf("A", "B"), "the screen order is the creation order: $onScreen")
    }

    @Test
    fun `creating a list online leaves alone one with the same name created offline`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[-3] = deckStack(-3, boardId = 1, title = "Ideas").copy(syncStatus = SyncStatus.PENDING_CREATE)
        db.store.cards[-4] = deckCard(-4, stackId = -3, title = "Written offline")
        api.createStackResult = stackDto(30, 1, emptyList()).copy(title = "Ideas")

        repository.createStack(stackTestAccount, boardId = 1, title = "Ideas", order = 0).getOrThrow()

        assertNotNull(db.store.stacks[-3], "it is another list, and it has not been uploaded")
        assertNotNull(db.store.cards[-4], "its cards would go with it by CASCADE")
    }

    @Test
    fun `renaming a list leaves it where it has been put on the web`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1, title = "Old", order = 0)
        api.getStacksResult = StacksResponse(listOf(stackDto(10, 1, emptyList()).copy(order = 4)), etag = null)

        repository.updateStack(stackTestAccount, 1, 10, UpdateStackRequest(title = "New")).getOrThrow()

        assertEquals(Triple(10, "New", 4), api.updatedStacks.single())
    }

    @Test
    fun `moving a list keeps the name it was given on the web`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1, title = "Old", order = 0)
        api.getStacksError = AssertionError("it has already been read")

        repository.updateStack(
            stackTestAccount, 1, 10, UpdateStackRequest(order = 2), onServer = Stack(10, "Of the web", 1, lastModified = 0, order = 0)
        ).getOrThrow()

        assertEquals(Triple(10, "Of the web", 2), api.updatedStacks.single())
        assertEquals("Of the web", db.store.stacks[10]?.title)
    }

    @Test
    fun `a list changed offline or created offline waits with what was changed`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1)
        db.store.stacks[-3] = deckStack(-3, 1, syncStatus = SyncStatus.PENDING_CREATE)
        api.getStacksError = RuntimeException("no network")

        repository.updateStack(stackTestAccount, 1, 10, UpdateStackRequest(order = 2)).getOrThrow()
        api.getStacksError = null
        api.getStacksResult = StacksResponse(listOf(stackDto(10, 1, emptyList())), etag = null)
        repository.updateStack(stackTestAccount, 1, -3, UpdateStackRequest(title = "New")).getOrThrow()

        assertEquals(setOf("order"), repository.getPendingUpdateFields(10))
        assertEquals("New" to SyncStatus.PENDING_CREATE, db.store.stacks[-3]?.let { it.title to it.syncStatus })
        assertTrue(api.updatedStacks.isEmpty(), "the server does not have it yet")
    }

    @Test
    fun `the local order is written in full with the position of each column`() = runTest {
        api.createStackError = RuntimeException("Connection refused")
        val a = repository.createStack(stackTestAccount, boardId = 1, title = "A", order = 0).getOrThrow()
        val b = repository.createStack(stackTestAccount, boardId = 1, title = "B", order = 0).getOrThrow()
        val c = repository.createStack(stackTestAccount, boardId = 1, title = "C", order = 0).getOrThrow()

        repository.applyLocalOrder(boardId = 1, orderedStackIds = listOf(c.id, a.id, b.id))

        assertTrue(
            db.stackDao().getStacksByBoardId(1).map { it.title } == listOf("C", "A", "B"),
            "the screen has to see the new order already"
        )
    }
}
