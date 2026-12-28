package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckAclRule
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckComment
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckLabel
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.data.sync.createTestBoardDTO
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * `mergeAndSaveBoards` is the route that **deletes boards** when the server stops mentioning them, and a board
 * takes with it by cascade its stacks, its cards and the comments of those cards. These tests are the net under
 * the sweep protection.
 *
 * No network is needed: `mergeAndSaveBoards` already receives the server's boards.
 */
class BoardRepositoryImplTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var repository: BoardRepositoryImpl
    private lateinit var api: FakeDeckApi
    private val activityApi = StubActivityApi()

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = FakeDeckApi()
        repository = BoardRepositoryImpl(
            deckApi = api,
            activityApi = activityApi,
            database = db,
            settings = MapSettings(),
            signOutGuard = SignOutGuard(),
            transaction = { it() }
        )
    }

    /** A board as the server returns it. */
    private fun serverBoard(
        id: Int,
        title: String = "Board $id",
        lastModified: Long = 2_000L,
        stacks: List<Stack> = emptyList()
    ) = Board(
        id = id,
        title = title,
        owner = Owner(primaryKey = "testuser", uid = "testuser", displayname = "Test User"),
        color = "0082c9",
        permissions = Permissions(read = true, edit = true, manage = true, share = true),
        stacks = stacks,
        lastModified = lastModified
    )

    private fun serverStack(id: Int, boardId: Int, title: String = "Stack $id") =
        Stack(id = id, title = title, boardId = boardId, lastModified = 2_000L, order = 0)

    /** Board 1 synced, with a stack, a card, a comment, a label and an ACL. */
    private fun seedFullBoard(syncStatus: SyncStatus = SyncStatus.SYNCED, boardId: Int = 1) {
        db.store.boards[boardId] = deckBoard(boardId, syncStatus = syncStatus)
        db.store.stacks[10] = deckStack(10, boardId)
        db.store.cards[100] = deckCard(100, stackId = 10, title = "Buy bread")
        db.store.comments[1000] = deckComment(1000, cardId = 100, message = "Do not forget")
        db.store.labels[50] = deckLabel(50, boardId)
        db.store.aclRules[7] = deckAclRule(7, boardId)
    }

    // ── The sweep has to work ───────────────────────────────────────────────────────────────────

    @Test
    fun `a board deleted on the server disappears with everything that hung from it`() = runTest {
        seedFullBoard()

        // The server no longer mentions it and the board is old (outside the grace period).
        val result = repository.mergeAndSaveBoards(emptyList())

        assertTrue(result.isSuccess)
        assertNull(db.store.boards[1], "the board should have been deleted")
        assertTrue(db.store.stacks.isEmpty(), "stacks go by cascade")
        assertTrue(db.store.cards.isEmpty(), "cards go by cascade")
        assertTrue(db.store.comments.isEmpty(), "comments go by cascade")
        assertTrue(db.store.aclRules.isEmpty())
    }

    // ── Do not sweep work that is not uploaded ──────────────────────────────────────────────────

    @Test
    fun `a board with unuploaded changes is not deleted even if the server does not mention it`() = runTest {
        seedFullBoard(syncStatus = SyncStatus.PENDING_UPDATE)

        // A partial fetch, a revoked permission or a 429: the board does not come. That is NOT a delete.
        repository.mergeAndSaveBoards(emptyList())

        assertNotNull(db.store.boards[1], "a board with pending changes cannot be swept")
        assertNotNull(db.store.stacks[10])
        assertNotNull(db.store.cards[100], "the card would go by cascade with the board")
        assertNotNull(db.store.comments[1000], "and the comment behind the card")
        assertEquals(SyncStatus.PENDING_UPDATE, db.store.boards[1]?.syncStatus)
    }

    @Test
    fun `a board created offline survives the sweep`() = runTest {
        db.store.boards[-5] = deckBoard(-5, syncStatus = SyncStatus.PENDING_CREATE)
        db.store.stacks[-6] = deckStack(-6, boardId = -5, syncStatus = SyncStatus.PENDING_CREATE)
        db.store.cards[-7] = deckCard(-7, stackId = -6, syncStatus = SyncStatus.PENDING_CREATE)

        // Obviously it does not come from the server: it has not got there yet.
        repository.mergeAndSaveBoards(listOf(serverBoard(1)))

        assertNotNull(db.store.boards[-5], "the board created offline is all the user has")
        assertNotNull(db.store.stacks[-6])
        assertNotNull(db.store.cards[-7])
        assertNotNull(db.store.boards[1], "and the server one is saved anyway")
    }

    // ── Absence of data ≠ empty data ────────────────────────────────────────────────────────────

    @Test
    fun `a board missing from the snapshot keeps its labels and its ACL`() = runTest {
        // PENDING_UPDATE so it survives the sweep and reaches the save loop without the server having
        // said anything about it.
        seedFullBoard(syncStatus = SyncStatus.PENDING_UPDATE)

        repository.mergeAndSaveBoards(emptyList())

        assertNotNull(db.store.labels[50], "with no server data it cannot be concluded that it was deleted")
        assertNotNull(db.store.aclRules[7], "the same with the permissions")
    }

    // ── A normal sync cannot touch the children ─────────────────────────────────────────────────

    @Test
    fun `syncing a board that still exists does not lose cards or comments`() = runTest {
        seedFullBoard()

        repository.mergeAndSaveBoards(
            listOf(serverBoard(1, title = "Renamed", stacks = listOf(serverStack(10, 1))))
        )

        // If the upsert used @Insert(REPLACE) instead of IGNORE+UPDATE, the cascade would have taken
        // the stack, card and comment in a routine sync.
        assertEquals("Renamed", db.store.boards[1]?.title)
        assertNotNull(db.store.stacks[10])
        assertNotNull(db.store.cards[100])
        assertNotNull(db.store.comments[1000])
        assertTrue(db.boards.deletedBoardIds.isEmpty(), "it should not have deleted the board to reinsert it")
    }

    // ── Sweep of orphan stacks ──────────────────────────────────────────────────────────────────

    @Test
    fun `a stack that is no longer on the server is deleted but one created offline is not`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1, title = "Stays")
        db.store.stacks[11] = deckStack(11, 1, title = "Deleted on the server")
        db.store.cards[110] = deckCard(110, stackId = 11)
        db.store.stacks[-3] = deckStack(-3, 1, title = "Created offline", syncStatus = SyncStatus.PENDING_CREATE)
        db.store.cards[-4] = deckCard(-4, stackId = -3, syncStatus = SyncStatus.PENDING_CREATE)

        repository.mergeAndSaveBoards(listOf(serverBoard(1, stacks = listOf(serverStack(10, 1)))))

        assertNotNull(db.store.stacks[10])
        assertNull(db.store.stacks[11], "the server no longer has it")
        assertNull(db.store.cards[110], "and its cards go with it")
        assertNotNull(db.store.stacks[-3], "the stack created offline has not reached the server yet")
        assertNotNull(db.store.cards[-4])
    }

    @Test
    fun `a list and a label uploaded while the boards download are not deleted`() = runTest {
        // The answer was prepared before the upload, so it has neither of them.
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1, title = "Deleted on the server")
        db.store.labels[50] = deckLabel(50, 1)
        api.boardsResponse = com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse(
            boards = emptyList(), etag = null
        )
        api.whileDownloading = {
            db.store.stacks[11] = deckStack(11, 1, title = "Just uploaded")
            db.store.labels[51] = deckLabel(51, 1)
        }

        repository.fetchBoardsFromServer(account).getOrThrow()
        repository.mergeAndSaveBoards(listOf(serverBoard(1)))

        assertNotNull(db.store.stacks[11], "the new list disappears")
        assertNotNull(db.store.labels[51], "the new label disappears")
        assertNull(db.store.stacks[10], "what was there before and the server no longer has is deleted")
        assertNull(db.store.labels[50])
    }

    @Test
    fun `what a cancelled download knew does not serve for the next one`() = runTest {
        db.store.boards[1] = deckBoard(1)
        api.boardsResponse = com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse(
            boards = emptyList(), etag = null
        )
        repository.fetchBoardsFromServer(account).getOrThrow() // … and here it is cancelled: no merge
        db.store.stacks[11] = deckStack(11, 1)

        repository.fetchBoardsFromServer(account).getOrThrow()
        repository.mergeAndSaveBoards(listOf(serverBoard(1)))

        assertNull(db.store.stacks[11], "a list deleted on the server has to go in the next refresh")
    }

    @Test
    fun `signing out leaves no copies waiting`() = runTest {
        seedFullBoard()
        db.cloneOps.insert(
            PendingCloneOpEntity(tempCardId = -3, sourceCardId = 100, targetStackId = 10, targetBoardId = 1)
        )

        repository.clearLocalCache()

        assertTrue(db.store.cloneOps.isEmpty(), "the next account would make them")
        assertTrue(db.store.boards.isEmpty())
    }

    // ── Ownership transfer ──────────────────────────────────────────────────────────────────────

    @Test
    fun `transferring ownership calls the endpoint with the requested uid`() = runTest {
        val result = repository.transferBoardOwnership(account, boardId = 7, newOwnerUid = "bea")

        assertTrue(result.isSuccess)
        assertEquals(7 to "bea", api.lastTransferOwner)
    }

    @Test
    fun `if the server rejects it - the transfer does NOT report success`() = runTest {
        // The negative pair: without this, "calls the endpoint" would pass just the same with an unconditional
        // `Result.success`. A 401 here is "you are not the owner".
        api.transferOwnerError = IllegalStateException("Only the board owner can transfer ownership")

        val result = repository.transferBoardOwnership(account, boardId = 7, newOwnerUid = "bea")

        assertTrue(result.isFailure)
    }

    // ── The PUT replaces the whole board ─────────────────────────────────────

    @Test
    fun `archiving a board does not undo the name and the color it was given on the web`() = runTest {
        db.store.boards[7] = deckBoard(7, title = "Projects")
        api.getBoardResult = createTestBoardDTO(7, title = "Clients").copy(color = "ff0000")

        val result = repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(archived = true))

        assertEquals(Triple("Clients", "ff0000", true), api.updatedBoards.single())
        assertEquals("Clients", result.getOrThrow().title)
        assertEquals("Clients", db.store.boards[7]?.title)
    }

    @Test
    fun `what was waiting to be uploaded goes along with the next change`() = runTest {
        db.store.boards[7] = deckBoard(7, title = "Renamed offline", syncStatus = SyncStatus.PENDING_UPDATE)
            .copy(pendingFields = "title")
        api.getBoardResult = createTestBoardDTO(7, title = "Old").copy(color = "ff0000")

        repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(archived = true))

        assertEquals(Triple("Renamed offline", "ff0000", true), api.updatedBoards.single())
        assertEquals(SyncStatus.SYNCED, db.store.boards[7]?.syncStatus)
    }

    @Test
    fun `a change queued before knowing what was touched uploads all of it`() = runTest {
        db.store.boards[7] = deckBoard(7, title = "Renamed offline", syncStatus = SyncStatus.PENDING_UPDATE)
        api.getBoardResult = createTestBoardDTO(7, title = "Old").copy(color = "ff0000")

        repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(archived = true))

        assertEquals(Triple("Renamed offline", "0082c9", true), api.updatedBoards.single())
    }

    @Test
    fun `offline it is written down which fields were touched`() = runTest {
        db.store.boards[7] = deckBoard(7)

        repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(title = "New"))
        assertEquals(setOf("title"), repository.getPendingUpdateFields(7))
        repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(archived = true))
        assertEquals(setOf("title", "archived"), repository.getPendingUpdateFields(7))

        // Uploaded: the next change does not carry the ones of this.
        repository.markBoardAsSynced(7)
        repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(archived = false))
        assertEquals(setOf("archived"), repository.getPendingUpdateFields(7))
    }

    @Test
    fun `a board that is not on the server yet can be renamed`() = runTest {
        db.store.boards[-5] = deckBoard(-5, syncStatus = SyncStatus.PENDING_CREATE)
        api.getBoardResult = createTestBoardDTO(-5)

        assertTrue(repository.updateBoard(account, boardId = -5, request = UpdateBoardRequest(title = "New")).isSuccess)

        assertTrue(api.updatedBoards.isEmpty())
        assertEquals("New" to SyncStatus.PENDING_CREATE, db.store.boards[-5]?.let { it.title to it.syncStatus })
    }

    // ── Groups ───────────────────────────────────────────────────────────────

    @Test
    fun `a group is shared with as a group`() = runTest {
        // As a person, the server accepts it without a word and nobody gets the board.
        val group = User(id = "marketing", username = "marketing", displayName = "Marketing", isGroup = true)

        repository.shareBoard(account, boardId = 7, participant = group).getOrThrow()
        assertEquals(1 to "marketing", api.lastAcl)
        repository.shareBoard(account, boardId = 7, participant = group.copy(isGroup = false)).getOrThrow()
        assertEquals(0 to "marketing", api.lastAcl)
    }

    @Test
    fun `a group is not one of the people of the board`() = runTest {
        // A card cannot be assigned to it, and it is not a member more.
        db.store.boards[1] = deckBoard(1, ownerUid = "testuser")
        db.store.aclRules[7] = deckAclRule(7, 1, participantUid = "alice")
        db.store.aclRules[8] = deckAclRule(8, 1, participantUid = "marketing").copy(type = 1)

        val board = assertNotNull(repository.getBoard(account, 1))

        assertEquals(listOf("testuser", "alice"), board.users.map { it.uid })
        assertEquals(2, board.acl.size)
    }

    // ── A server rejection is not queued ─────────────────────────────────────

    @Test
    fun `a 403 when editing the board does NOT leave it pending forever`() = runTest {
        // Without `manage` permission on a shared board the server will always say no to a rename: queued as if
        // it were "offline", the board would stay "Pending" forever, retried on every sync.
        db.store.boards[7] = deckBoard(7, title = "Original")
        api.getBoardResult = createTestBoardDTO(7, title = "Original")
        api.updateBoardError = HttpException(403, "Forbidden")

        val result = repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(title = "New"))

        assertTrue(result.isFailure)
        val row = db.store.boards.getValue(7)
        assertEquals(SyncStatus.SYNCED, row.syncStatus, "what the server rejected is not queued")
        assertEquals("Original", row.title, "and the local title is not touched")
    }

    @Test
    fun `with no network - editing the board IS queued`() = runTest {
        // The negative pair: offline mode keeps working the same.
        db.store.boards[7] = deckBoard(7, title = "Original")
        api.updateBoardError = RuntimeException("no network")

        val result = repository.updateBoard(account, boardId = 7, request = UpdateBoardRequest(title = "New"))

        assertTrue(result.isSuccess)
        val row = db.store.boards.getValue(7)
        assertEquals(SyncStatus.PENDING_UPDATE, row.syncStatus)
        assertEquals("New", row.title)
    }

    @Test
    fun `a 403 when deleting the board does not hide it`() = runTest {
        db.store.boards[7] = deckBoard(7)
        api.deleteBoardError = HttpException(403, "Forbidden")

        val result = repository.deleteBoard(account, boardId = 7)

        assertTrue(result.isFailure)
        val row = db.store.boards.getValue(7)
        assertEquals(SyncStatus.SYNCED, row.syncStatus)
        assertEquals(0, row.deletedAt, "the board is still visible")
    }

    @Test
    fun `a 403 when creating a board does NOT leave it pending forever`() = runTest {
        // The server can be set so that only some groups create boards.
        api.createBoardError = HttpException(403, "Creating boards has been disabled for your account.")

        val result = repository.createBoard(account, title = "Mine", color = "0082c9")

        assertTrue(result.isFailure)
        assertTrue(db.store.boards.isEmpty())
    }

    @Test
    fun `with no network - the new board IS queued`() = runTest {
        api.createBoardError = RuntimeException("no network")

        val result = repository.createBoard(account, title = "Mine", color = "0082c9")

        assertTrue(result.isSuccess)
        assertEquals(SyncStatus.PENDING_CREATE, db.store.boards.values.single().syncStatus)
    }

    @Test
    fun `a board uploaded after being created offline keeps its place in the list`() = runTest {
        // The server answers the creation with `lastModified = 0`, and the list goes by date.
        db.store.boards[-1] = deckBoard(-1).copy(syncStatus = SyncStatus.PENDING_CREATE, lastModified = 500)

        repository.replacePendingBoard(oldId = -1, newBoard = serverBoard(9).copy(lastModified = 0))

        assertEquals(setOf(9), db.store.boards.keys)
        assertEquals(500, db.store.boards[9]?.lastModified)
    }

    // ── What is pending inside a board survives a refresh of the board list ─────────────────────

    @Test
    fun `refreshing the boards keeps the lists and labels changed offline`() = runTest {
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, 1, title = "List offline").copy(syncStatus = SyncStatus.PENDING_UPDATE)
        db.store.stacks[11] = deckStack(11, 1).copy(syncStatus = SyncStatus.PENDING_DELETE, deletedAt = 5)
        db.store.labels[50] = deckLabel(50, 1, title = "Label offline").copy(syncStatus = SyncStatus.PENDING_UPDATE)
        val fromServer = serverBoard(1, stacks = listOf(serverStack(10, 1), serverStack(11, 1)))
            .copy(labels = listOf(Label(id = 50, title = "Old", color = "FF0000", boardId = 1, lastModified = 1)))

        repository.mergeAndSaveBoards(listOf(fromServer)).getOrThrow()

        assertEquals("List offline", db.store.stacks[10]?.title)
        assertEquals(SyncStatus.PENDING_UPDATE, db.store.stacks[10]?.syncStatus)
        assertEquals(SyncStatus.PENDING_DELETE, db.store.stacks[11]?.syncStatus)
        assertEquals("Label offline", db.store.labels[50]?.title)
        assertEquals(SyncStatus.PENDING_UPDATE, db.store.labels[50]?.syncStatus)
    }

    @Test
    fun `refreshing the boards does not take the labels off the cards`() = runTest {
        seedFullBoard()
        db.store.cardLabels += CardLabelCrossRef(cardId = 100, labelId = 50)
        val fromServer = serverBoard(1, stacks = listOf(serverStack(10, 1)))
            .copy(labels = listOf(Label(id = 50, title = "Label 50", color = "FF0000", boardId = 1, lastModified = 1)))

        repository.mergeAndSaveBoards(listOf(fromServer)).getOrThrow()

        assertEquals(1, db.store.cardLabels.size, "deleting the label to insert it again drags them by CASCADE")
    }

    @Test
    fun `a label deleted on the server IS removed`() = runTest {
        seedFullBoard()

        repository.mergeAndSaveBoards(listOf(serverBoard(1, stacks = listOf(serverStack(10, 1))))).getOrThrow()

        assertTrue(db.store.labels.isEmpty())
    }

    // ── Discarding an edit gives back the server's version ──────────────────────────────────────

    @Test
    fun `discarding an offline rename lets the server win on the next refresh`() = runTest {
        // After an offline rename the local row keeps the edit time, newer than the server's. Discarding it by
        // only marking it SYNCED is not enough: the "SYNCED vs SYNCED" merge keeps the most recent one, so the
        // discarded title would never leave the phone.
        db.store.boards[7] =
            deckBoard(7, title = "Discarded", lastModified = 5_000L, syncStatus = SyncStatus.PENDING_UPDATE)

        repository.discardPendingBoardUpdate(7)
        repository.mergeAndSaveBoards(listOf(serverBoard(7, title = "From the server", lastModified = 2_000L)))

        val row = db.store.boards.getValue(7)
        assertEquals("From the server", row.title)
        assertEquals(SyncStatus.SYNCED, row.syncStatus)
    }

    @Test
    fun `marking SYNCED after a real upload does not overwrite the local title with an older one`() = runTest {
        // The negative pair: the "newer SYNCED wins" rule still holds for what is not discarded (a row
        // just uploaded with the local time, against an older snapshot).
        db.store.boards[7] =
            deckBoard(7, title = "Uploaded", lastModified = 5_000L, syncStatus = SyncStatus.PENDING_UPDATE)

        repository.markBoardAsSynced(7)
        repository.mergeAndSaveBoards(listOf(serverBoard(7, title = "Old", lastModified = 2_000L)))

        assertEquals("Uploaded", db.store.boards.getValue(7).title)
    }

    // ── The list ETag is only saved when what was downloaded is already in Room ─────────────────

    @Test
    fun `if the download never gets saved the next refresh does not send the ETag`() = runTest {
        // The list download answers 200, but the sync can be cancelled (screen rotation) before
        // `mergeAndSaveBoards`. With the ETag already saved, every refresh after that would be a 304 over stale
        // boards.
        api.boardsResponse = com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse(
            boards = emptyList(), etag = "E1"
        )

        repository.fetchBoardsFromServer(account)       // … and here it is cancelled: no merge
        repository.fetchBoardsFromServer(account)

        assertEquals(listOf<String?>(null, null), api.boardsIfNoneMatch)
    }

    @Test
    fun `with the download saved the next refresh does send the ETag`() = runTest {
        api.boardsResponse = com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse(
            boards = emptyList(), etag = "E1"
        )

        val boards = repository.fetchBoardsFromServer(account).getOrThrow()
        repository.mergeAndSaveBoards(boards)
        repository.fetchBoardsFromServer(account)

        assertEquals(listOf(null, "E1"), api.boardsIfNoneMatch)
    }

    // ── The activity of a card ──

    @Test
    fun `a card that has not gone up yet has no activity and nobody is asked for it`() = runTest {
        val card = TempIds.next()
        assertEquals(emptyList(), repository.getCardActivity(card).getOrThrow())
        assertEquals(emptyList(), activityApi.cards)

        UploadedIds.record(UploadedIds.DECK, card, 7)
        repository.getCardActivity(card).getOrThrow()
        assertEquals(listOf(7), activityApi.cards)
    }

    private val account = NextcloudAccount(
        id = "test@https://cloud.test.com",
        serverUrl = "https://cloud.test.com",
        username = "testuser",
        displayName = "Test User",
        appPassword = "pw"
    )
}
