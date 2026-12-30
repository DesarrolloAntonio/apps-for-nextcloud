package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.FakeDeckDatabase
import com.desarrollodroide.nextcloudapps.data.repository.deck.StubActivityApi
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.card.CardRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.comment.CommentRepositoryImpl
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckBoard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckCard
import com.desarrollodroide.nextcloudapps.data.repository.deck.deckStack
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepositoryImpl
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Deck queue with the real repositories on a fake database: what is left on the device after a drain. */
class DeckQueueTest {

    private lateinit var db: FakeDeckDatabase
    private lateinit var api: ServerApi
    private lateinit var comments: ServerComments
    private lateinit var queue: DeckSyncManager

    @BeforeTest
    fun setup() {
        db = FakeDeckDatabase()
        api = ServerApi()
        comments = ServerComments()
        val settings = MapSettings()
        val guard = SignOutGuard()
        val stacks = StackRepositoryImpl(api, db, settings, guard, transaction = { it() })
        queue = DeckSyncManager(
            deckApi = api,
            commentsApi = comments,
            boardRepository =
                BoardRepositoryImpl(api, StubActivityApi(), db, settings, guard, transaction = { it() }),
            stackRepository = stacks,
            cardRepository = CardRepositoryImpl(api, db, stacks, guard, transaction = { it() }),
            commentRepository = CommentRepositoryImpl(comments, db, guard, db.store::transaction),
            signOutGuard = guard
        )
        db.store.boards[1] = deckBoard(1)
        db.store.stacks[10] = deckStack(10, boardId = 1)
        db.store.cards[100] = deckCard(100, stackId = 10)
    }

    private suspend fun drain() = queue.syncPendingOperations(account, mutableListOf(serverBoard)).getOrThrow()

    // ── One drain at a time ──

    @Test
    fun `two drains at once upload a list only once`() = runTest {
        db.store.stacks[-5] = deckStack(-5, boardId = 1, syncStatus = SyncStatus.PENDING_CREATE)

        val first = async { drain() }
        val second = async { drain() }
        first.await()
        second.await()

        assertEquals(1, api.createdStacks)
    }

    // ── Cards of a list that has not been uploaded ──

    @Test
    fun `a card whose list could not be uploaded waits for it`() = runTest {
        db.store.stacks[-5] = deckStack(-5, boardId = 1, syncStatus = SyncStatus.PENDING_CREATE)
        db.store.cards[-6] = deckCard(-6, stackId = -5, syncStatus = SyncStatus.PENDING_CREATE)
        api.createStackFailure = HttpException(500, "Internal Server Error")
        // What an older server answers to a list it does not know.
        api.createCardFailure = HttpException(404, "Not found")

        drain()

        assertEquals(0, api.createdCards, "the server does not know the list")
        assertEquals(SyncStatus.PENDING_CREATE, assertNotNull(db.store.cards[-6], "the card is lost").syncStatus)
    }

    // ── Copies of cards ──

    private val copyOfCard100 =
        PendingCloneOpEntity(tempCardId = -9, sourceCardId = 100, targetBoardId = 1, targetStackId = 10)

    @Test
    fun `a copy that is being made right now is not made again`() = runTest {
        db.cloneOps.insert(copyOfCard100)

        InFlightUploads.track(InFlightUploads.DECK, -9) { drain() }

        assertEquals(0, api.copiesMade)
    }

    @Test
    fun `a copy left for later is made`() = runTest {
        db.cloneOps.insert(copyOfCard100)

        drain()

        assertEquals(1, api.copiesMade)
    }

    // ── Comments ──

    private fun comment(id: Int, message: String, replyTo: Int? = null, minute: Int = 0, status: SyncStatus) =
        CommentEntity(
            id = id, cardId = 100, message = message, actorId = "alice", actorType = "users",
            actorDisplayName = "Alice", creationDateTime = "2026-12-17T10:0$minute:00Z", replyTo = replyTo,
            syncStatus = status
        )

    private fun seed(vararg list: CommentEntity) = list.forEach { db.store.comments[it.id] = it }

    @Test
    fun `an answer to a comment written offline goes up as an answer`() = runTest {
        // The answer is stored first on purpose: the order of the queue is not the one of the conversation.
        seed(
            comment(-2, "answer", replyTo = -1, minute = 2, status = SyncStatus.PENDING_CREATE),
            comment(-1, "question", minute = 1, status = SyncStatus.PENDING_CREATE)
        )

        drain()

        val question = db.store.comments.values.single { it.message == "question" }
        assertEquals(listOf("question" to null, "answer" to question.id), comments.created)
    }

    @Test
    fun `an answer whose question could not be uploaded waits and keeps pointing at it`() = runTest {
        seed(
            comment(-1, "question", minute = 1, status = SyncStatus.PENDING_CREATE),
            comment(-2, "answer", replyTo = -1, minute = 2, status = SyncStatus.PENDING_CREATE)
        )
        comments.failOn = "question"
        drain()
        assertTrue(comments.created.isEmpty(), "the answer went up on its own")

        comments.failOn = null
        drain()

        assertEquals(listOf("question", "answer"), comments.created.map { it.first })
        assertNotNull(comments.created.last().second)
    }

    @Test
    fun `an answer left behind keeps pointing at its question once it has its real id`() = runTest {
        seed(
            comment(-1, "question", minute = 1, status = SyncStatus.PENDING_CREATE),
            comment(-2, "answer", replyTo = -1, minute = 2, status = SyncStatus.PENDING_CREATE)
        )
        comments.failOn = "answer"
        drain()
        comments.failOn = null

        drain()

        val question = db.store.comments.values.single { it.message == "question" }
        assertEquals(listOf("question" to null, "answer" to question.id), comments.created)
    }

    @Test
    fun `an answer written offline to a comment of the server goes up as an answer`() = runTest {
        seed(
            comment(70, "from the server", status = SyncStatus.SYNCED),
            comment(-2, "answer", replyTo = 70, minute = 2, status = SyncStatus.PENDING_CREATE)
        )

        drain()

        assertEquals(listOf<Pair<String, Int?>>("answer" to 70), comments.created)
    }

    @Test
    fun `an answer to a comment that was deleted meanwhile is not lost`() = runTest {
        seed(
            comment(70, "deleted on the web", status = SyncStatus.SYNCED),
            comment(-2, "answer", replyTo = 70, minute = 2, status = SyncStatus.PENDING_CREATE)
        )
        comments.unknownParents = setOf(70)

        drain()

        assertEquals(listOf<Pair<String, Int?>>("answer" to null), comments.created)
        assertTrue(db.store.comments.values.none { it.syncStatus == SyncStatus.PENDING_CREATE })
    }

    @Test
    fun `a comment edited offline stays on the card once uploaded`() = runTest {
        seed(comment(70, "corrected", status = SyncStatus.PENDING_UPDATE))

        drain()

        val stored = assertNotNull(db.store.comments[70], "it disappears from the card")
        assertEquals("corrected", stored.message)
        assertEquals(SyncStatus.SYNCED, stored.syncStatus)
    }

    @Test
    fun `deleting a comment that is already gone leaves the queue`() = runTest {
        seed(comment(70, "gone", status = SyncStatus.PENDING_DELETE))
        comments.deleteFailure = HttpException(404, "No comment found.")

        drain()

        assertNull(db.store.comments[70])
    }

    // ── Assignments the server refuses ──

    private fun assignment(status: SyncStatus) {
        db.store.assignedUsers["100|bob"] = AssignedUserEntity(
            id = 1, cardId = 100, participantUid = "bob", participantPrimaryKey = "bob",
            participantDisplayName = "Bob", syncStatus = status
        )
    }

    @Test
    fun `assigning someone who is no longer on the board leaves the queue`() = runTest {
        assignment(SyncStatus.PENDING_CREATE)
        api.assignmentFailure = HttpException(400, "The user is not part of the board")

        drain()

        assertTrue(db.store.assignedUsers.isEmpty())
    }

    @Test
    fun `unassigning someone who was not assigned any more leaves the queue`() = runTest {
        assignment(SyncStatus.PENDING_DELETE)
        api.assignmentFailure = HttpException(404, "No assignment found")

        drain()

        assertTrue(db.store.assignedUsers.isEmpty())
    }

    @Test
    fun `unassigning without permission shows that person again`() = runTest {
        assignment(SyncStatus.PENDING_DELETE)
        api.assignmentFailure = HttpException(403, "Permission denied")

        drain()

        assertEquals(SyncStatus.SYNCED, db.store.assignedUsers.values.single().syncStatus)
    }

    @Test
    fun `an assignment that fails without network stays in the queue`() = runTest {
        assignment(SyncStatus.PENDING_CREATE)
        api.assignmentFailure = IllegalStateException("no connection")

        drain()

        assertEquals(SyncStatus.PENDING_CREATE, db.store.assignedUsers.values.single().syncStatus)
    }

    private val account = NextcloudAccount(
        id = "test@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice",
        displayName = "Alice", appPassword = "pw"
    )

    private val serverBoard = Board(
        id = 1, title = "Board 1", color = "0082c9",
        owner = Owner(primaryKey = "alice", uid = "alice", displayname = "Alice"),
        permissions = Permissions(read = true, edit = true, manage = true, share = true),
        stacks = listOf(Stack(id = 10, title = "Stack 10", boardId = 1, order = 0, etag = null, lastModified = 1)),
        lastModified = 1
    )
}

private class ServerApi(base: DeckApi = FakeDeckApi()) : DeckApi by base {
    var createdStacks = 0
    var createStackFailure: Exception? = null
    var createdCards = 0
    var createCardFailure: Exception? = null
    var copiesMade = 0
    var assignmentFailure: Exception? = null

    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?) =
        StacksResponse(
            stacks = listOf(StackDTO(id = 10, title = "Stack 10", boardId = 1, lastModified = 1, order = 0)),
            etag = null
        )

    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO {
        createStackFailure?.let { throw it }
        createdStacks++
        // The time the request takes, which is when another drain can come in.
        delay(1_000)
        return StackDTO(id = 500 + createdStacks, title = title, boardId = boardId, lastModified = 1, order = 0)
    }

    override suspend fun createCard(
        boardId: Int, stackId: Int, title: String, type: String, description: String?, order: Int?, duedate: String?
    ): CardDTO {
        createdCards++
        throw createCardFailure ?: IllegalStateException("not used")
    }

    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO {
        copiesMade++
        throw IllegalStateException("not needed here")
    }

    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) =
        throw assignmentFailure ?: IllegalStateException("not used")

    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) =
        throw assignmentFailure ?: IllegalStateException("not used")
}

private class ServerComments : DeckCommentsApi {
    /** Message and parent of each comment created. */
    val created = mutableListOf<Pair<String, Int?>>()
    var failOn: String? = null
    var unknownParents = emptySet<Int>()
    var deleteFailure: Exception? = null

    private fun dto(id: Int, cardId: Int, message: String) = CommentDTO(
        id = id, objectId = cardId, message = message, actorId = "alice", actorType = "users",
        actorDisplayName = "Alice", creationDateTime = "2026-12-17T10:00:00+00:00"
    )

    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<CommentDTO> = emptyList()

    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): CommentDTO {
        if (message == failOn) throw IllegalStateException("no connection")
        if (parentId in unknownParents) throw HttpException(400, "Invalid parent id")
        created += message to parentId
        return dto(id = 800 + created.size, cardId = cardId, message = message)
    }

    override suspend fun updateComment(cardId: Int, commentId: Int, message: String) = dto(commentId, cardId, message)

    override suspend fun deleteComment(cardId: Int, commentId: Int) {
        deleteFailure?.let { throw it }
    }
}
