package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.BoardSettings
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import com.desarrollodroide.nextcloudapps.model.deck.Permissions
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardSettingsDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.PermissionsDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// Test utilities and helper functions
fun createTestAccount() = NextcloudAccount(
    id = "test-id",
    serverUrl = "https://test.com",
    username = "testuser",
    displayName = "Test User",
    email = "test@test.com",
    appPassword = "testtoken",
    avatarUrl = null,
    isActive = true
)

fun createTestBoard(
    id: Int,
    title: String = "Test Board",
    color: String = "0000FF",
    lastModified: Long = 1000L,
    syncStatus: SyncStatus = SyncStatus.SYNCED
): Board = Board(
    id = id,
    title = title,
    color = color,
    archived = false,
    owner = Owner(
        primaryKey = "user1",
        uid = "user1",
        displayname = "User 1"
    ),
    permissions = Permissions(
        read = true,
        edit = true,
        manage = false,
        share = false
    ),
    lastModified = lastModified,
    etag = "etag$id",
    shared = 0,
    deletedAt = 0,
    labels = emptyList(),
    acl = emptyList(),
    users = emptyList(),
    settings = BoardSettings(
        notifyDue = "all",
        calendar = false
    ),
    syncStatus = syncStatus
)

fun createTestBoardDTO(
    id: Int,
    title: String = "Test Board",
    lastModified: Int = 1000
): BoardDTO = BoardDTO(
    id = id,
    title = title,
    color = "0000FF",
    archived = false,
    owner = OwnerDTO(
        primaryKey = "user1",
        uid = "user1",
        displayname = "User 1",
        type = 0
    ),
    permissions = PermissionsDTO(
        read = true,
        edit = true,
        manage = false,
        share = false
    ),
    lastModified = lastModified,
    etag = "etag$id",
    shared = 0,
    deletedAt = 0,
    labels = emptyList(),
    acl = emptyList(),
    users = emptyList(),
    stacks = emptyList(),
    settings = BoardSettingsDTO(
        notifyDue = "all",
        calendar = false
    )
)

fun createTestStack(
    id: Int,
    boardId: Int,
    title: String = "Test Stack",
    order: Int = 0
): Stack = Stack(
    id = id,
    boardId = boardId,
    title = title,
    order = order,
    etag = "etag$id",
    lastModified = 1000L,
    deletedAt = 0,
    cards = emptyList()
)

fun createTestCard(
    id: Int,
    stackId: Int,
    title: String = "Test Card",
    description: String = "",
    order: Int = 0,
    duedate: String? = null,
    archived: Boolean = false,
    done: String? = null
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
    overdue = if (duedate != null) 1 else 0,
    etag = "etag$id",
    labels = null,
    assignedUsers = null,
    attachments = null
)

// Base Fake Repositories with common functionality
open class BaseFakeBoardRepository : BoardRepository {
    val pendingCreateBoards = mutableListOf<Board>()
    val pendingUpdateBoards = mutableListOf<Board>()
    val pendingDeleteBoards = mutableListOf<Board>()
    val replacedBoards = mutableListOf<Pair<Int, Board>>()
    val syncedBoardIds = mutableListOf<Int>()
    val deletedBoardIds = mutableListOf<Int>()
    val storedBoards = mutableMapOf<Int, Board>()
    val shareRequests = mutableListOf<Triple<NextcloudAccount, Int, String>>()
    val removeUserRequests = mutableListOf<Triple<NextcloudAccount, Int, Int>>()
    val permissionUpdates = mutableListOf<PermissionUpdateRequest>()
    val ownershipTransfers = mutableListOf<Pair<NextcloudAccount, Pair<Int, String>>>()

    data class PermissionUpdateRequest(
        val account: NextcloudAccount,
        val boardId: Int,
        val aclId: Int,
        val canEdit: Boolean,
        val canShare: Boolean,
        val canManage: Boolean
    )
    
    override suspend fun getPendingCreateBoards() = pendingCreateBoards
    override suspend fun getPendingUpdateBoards() = pendingUpdateBoards
    override suspend fun getPendingDeleteBoards() = pendingDeleteBoards

    override suspend fun getPendingCreateBoardsCount() = pendingCreateBoards.size
    override suspend fun getPendingUpdateBoardsCount() = pendingUpdateBoards.size
    override suspend fun getPendingDeleteBoardsCount() = pendingDeleteBoards.size
    
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {
        replacedBoards.add(oldId to newBoard)
        storedBoards[newBoard.id] = newBoard
    }
    
    override suspend fun markBoardAsSynced(boardId: Int) {
        syncedBoardIds.add(boardId)
    }

    /** QA-A5-01: ids a los que se les deshizo el borrado. */
    val borradosDeshechos = mutableListOf<Int>()
    override suspend fun undoPendingBoardDelete(boardId: Int) {
        borradosDeshechos += boardId
    }
    
    override suspend fun deletePendingBoard(boardId: Int) {
        deletedBoardIds.add(boardId)
        storedBoards.remove(boardId)
    }
    
    override fun observePendingCreateBoards() = flowOf(pendingCreateBoards)
    override fun observePendingUpdateBoards() = flowOf(pendingUpdateBoards)
    override fun observePendingDeleteBoards() = flowOf(pendingDeleteBoards)
    
    override fun observeBoards(account: NextcloudAccount) = flowOf(emptyList<Board>())
    override fun observeBoard(account: NextcloudAccount, boardId: Int) = flowOf(null)
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board? {
        return pendingCreateBoards.find { it.id == boardId }
            ?: pendingUpdateBoards.find { it.id == boardId }
            ?: pendingDeleteBoards.find { it.id == boardId }
            ?: storedBoards[boardId]
    }
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount) = Result.success(emptyList<Board>())
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>) = Result.success(Unit)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int) = Result.success(true)
    override suspend fun hasPendingOperations() = false
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String) = Result.failure<Board>(NotImplementedError())
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest) = Result.failure<Board>(NotImplementedError())
    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun cloneBoard(account: NextcloudAccount, boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean) = Result.failure<Board>(NotImplementedError())
    override suspend fun clearBoardsCache() {}
    override suspend fun clearLocalCache() {}
    override suspend fun shareBoard(account: NextcloudAccount, boardId: Int, userName: String): Result<Unit> {
        shareRequests.add(Triple(account, boardId, userName))
        return Result.success(Unit)
    }
    override suspend fun removeUserFromBoard(account: NextcloudAccount, boardId: Int, aclId: Int): Result<Unit> {
        removeUserRequests.add(Triple(account, boardId, aclId))
        return Result.success(Unit)
    }
    override suspend fun updateBoardPermissions(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ): Result<Unit> {
        permissionUpdates.add(PermissionUpdateRequest(account, boardId, aclId, canEdit, canShare, canManage))
        return Result.success(Unit)
    }
    override suspend fun transferBoardOwnership(account: NextcloudAccount, boardId: Int, newOwnerUid: String): Result<Unit> {
        ownershipTransfers.add(account to (boardId to newOwnerUid))
        return Result.success(Unit)
    }

    // Label operations
    override suspend fun createLabel(account: NextcloudAccount, boardId: Int, title: String, color: String) = Result.failure<Label>(NotImplementedError())
    override suspend fun updateLabel(account: NextcloudAccount, boardId: Int, labelId: Int, title: String, color: String) = Result.failure<Label>(NotImplementedError())
    override suspend fun deleteLabel(account: NextcloudAccount, boardId: Int, labelId: Int) = Result.failure<Unit>(NotImplementedError())

    // Label sync
    override suspend fun getPendingCreateLabels() = emptyList<Label>()
    override suspend fun getPendingUpdateLabels() = emptyList<Label>()
    override suspend fun getPendingDeleteLabels() = emptyList<Label>()
    override suspend fun replacePendingLabel(oldId: Int, newLabel: Label) {}
    override suspend fun markLabelAsSynced(labelId: Int) {}
    override suspend fun deletePendingLabel(labelId: Int) {}
    
    override fun observePendingCreateLabels() = flowOf(emptyList<Label>())
    override fun observePendingUpdateLabels() = flowOf(emptyList<Label>())
    override fun observePendingDeleteLabels() = flowOf(emptyList<Label>())

    // Activity
    override suspend fun getBoardActivity(boardId: Int) = Result.success(emptyList<Activity>())
    override suspend fun getCardActivity(cardId: Int) = Result.success(emptyList<Activity>())

    // Cache check
    override suspend fun hasCachedBoards(): Boolean = storedBoards.isNotEmpty()
}

open class BaseFakeStackRepository : StackRepository {

    /** COMMON-8: contador de llamadas al barrido de ETag de stacks en el logout. */
    var clearAllStacksEtagsCalls = 0
    override suspend fun clearAllStacksEtags() { clearAllStacksEtagsCalls++ }
    val pendingCreateStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    val pendingUpdateStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    val pendingDeleteStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    val replacedStacks = mutableListOf<Pair<Int, Stack>>()
    val syncedStackIds = mutableListOf<Int>()
    val deletedStackIds = mutableListOf<Int>()
    
    override suspend fun getPendingCreateStacks(boardId: Int) = pendingCreateStacksByBoard[boardId] ?: emptyList()
    override suspend fun getPendingUpdateStacks(boardId: Int) = pendingUpdateStacksByBoard[boardId] ?: emptyList()
    override suspend fun getPendingDeleteStacks(boardId: Int) = pendingDeleteStacksByBoard[boardId] ?: emptyList()

    override suspend fun getPendingCreateStacksCount(boardId: Int) = pendingCreateStacksByBoard[boardId]?.size ?: 0
    override suspend fun getPendingUpdateStacksCount(boardId: Int) = pendingUpdateStacksByBoard[boardId]?.size ?: 0
    override suspend fun getPendingDeleteStacksCount(boardId: Int) = pendingDeleteStacksByBoard[boardId]?.size ?: 0

    override suspend fun getTotalPendingCreateStacksCount() = pendingCreateStacksByBoard.values.sumOf { it.size }
    override suspend fun getTotalPendingUpdateStacksCount() = pendingUpdateStacksByBoard.values.sumOf { it.size }
    override suspend fun getTotalPendingDeleteStacksCount() = pendingDeleteStacksByBoard.values.sumOf { it.size }
    
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {
        replacedStacks.add(oldId to newStack)
    }
    
    override suspend fun markStackAsSynced(stackId: Int) {
        syncedStackIds.add(stackId)
    }

    /** QA-A5-02: listas a las que se les deshizo el borrado. */
    val borradosDeListaDeshechos = mutableListOf<Int>()
    override suspend fun undoPendingStackDelete(stackId: Int) {
        borradosDeListaDeshechos += stackId
    }
    
    override suspend fun deletePendingStack(stackId: Int) {
        deletedStackIds.add(stackId)
    }
    
    override suspend fun getStacks(account: NextcloudAccount, boardId: Int) = Result.success(emptyList<Stack>())
    override fun observeStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override suspend fun refreshStacks(account: NextcloudAccount, boardId: Int) = Result.success(Unit)
    override suspend fun createStack(account: NextcloudAccount, boardId: Int, title: String, order: Int) = Result.failure<Stack>(NotImplementedError())
    override suspend fun updateStack(account: NextcloudAccount, boardId: Int, stackId: Int, request: UpdateStackRequest) = Result.failure<Stack>(NotImplementedError())
    override suspend fun deleteStack(account: NextcloudAccount, boardId: Int, stackId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun hasPendingOperations(boardId: Int) = false
    override fun observePendingCreateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingUpdateStacks(boardId: Int) = flowOf(emptyList<Stack>())
    override fun observePendingDeleteStacks(boardId: Int) = flowOf(emptyList<Stack>())
    
    override fun observeAllPendingCreateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingUpdateStacks() = flowOf(emptyList<Stack>())
    override fun observeAllPendingDeleteStacks() = flowOf(emptyList<Stack>())

    override suspend fun clearStacksCache(boardId: Int) {}
    override suspend fun hasLocalCards(boardId: Int): Boolean = false
    override suspend fun getStackIdForCard(cardId: Int): Int = 1
    /** DATA-20: los stacks que el móvil ya tiene guardados; un test los siembra para probar la adopción. */
    val localStacksByBoard = mutableMapOf<Int, MutableList<Stack>>()
    override suspend fun getLocalStackIds(boardId: Int): Set<Int> =
        (localStacksByBoard[boardId] ?: emptyList<Stack>()).map { it.id }.toSet()
    override suspend fun fetchArchivedCards(boardId: Int): Result<Unit> = Result.success(Unit)
}

open class BaseFakeCardRepository : CardRepository {
    val pendingCreateCards = mutableListOf<Card>()
    val pendingUpdateCards = mutableListOf<Card>()
    val pendingDeleteCards = mutableListOf<Card>()
    val boardIdByStackId = mutableMapOf<Int, Int>()
    val replacedCards = mutableListOf<Pair<Int, Card>>()
    val syncedCardIds = mutableListOf<Int>()

    /** QA17-07-01: qué campos tocó el usuario sin red, por tarjeta. */
    val pendingFieldsByCard = mutableMapOf<Int, Set<String>>()
    val deletedCardIds = mutableListOf<Int>()
    
    override suspend fun hasPendingOperations(): Boolean =
        pendingCreateCards.isNotEmpty() || pendingUpdateCards.isNotEmpty() || pendingDeleteCards.isNotEmpty()
    override suspend fun getPendingCreateCards() = pendingCreateCards
    override suspend fun getPendingUpdateCards() = pendingUpdateCards
    override suspend fun getPendingUpdateFields(cardId: Int): Set<String> = pendingFieldsByCard[cardId].orEmpty()
    override suspend fun getPendingDeleteCards() = pendingDeleteCards
    override suspend fun getBoardIdForStack(stackId: Int) = boardIdByStackId[stackId] ?: 1

    override suspend fun getPendingCreateCardsCount(): Int = pendingCreateCards.size
    override suspend fun getPendingUpdateCardsCount(): Int = pendingUpdateCards.size
    override suspend fun getPendingDeleteCardsCount(): Int = pendingDeleteCards.size

    
    override suspend fun replacePendingCard(oldId: Int, newCard: Card) {
        replacedCards.add(oldId to newCard)
    }

    /** Como el real: la tarjeta reconciliada vuelve a la cola de UPDATE con esos campos. */
    override suspend fun encolarCampos(cardId: Int, campos: Set<String>) {
        val card = replacedCards.lastOrNull { it.second.id == cardId }?.second ?: return
        pendingUpdateCards.add(card)
        pendingFieldsByCard[cardId] = pendingFieldsByCard[cardId].orEmpty() + campos
    }
    
    override suspend fun markCardAsSynced(cardId: Int) {
        syncedCardIds.add(cardId)
    }
    
    override suspend fun deletePendingCard(cardId: Int) {
        deletedCardIds.add(cardId)
    }
    
    override fun observePendingCreateCards() = flowOf(pendingCreateCards)
    override fun observePendingUpdateCards() = flowOf(pendingUpdateCards)
    override fun observePendingDeleteCards() = flowOf(pendingDeleteCards)
    
    override suspend fun getCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) = Result.failure<Card>(NotImplementedError())
    override suspend fun createCard(account: NextcloudAccount, boardId: Int, stackId: Int, request: CreateCardRequest) = Result.failure<Card>(NotImplementedError())
    override suspend fun cloneCard(account: NextcloudAccount, targetBoardId: Int, targetStackId: Int, cardId: Int) = Result.failure<Card>(NotImplementedError())
    override suspend fun updateCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, request: UpdateCardRequest) = Result.failure<Card>(NotImplementedError())
    override suspend fun deleteCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun reorderCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int
    ) = Result.failure<List<Card>>(NotImplementedError())
    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String) = Result.failure<AssignedUser>(NotImplementedError())
    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String) = Result.failure<Unit>(NotImplementedError())
    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int) = Result.failure<Unit>(NotImplementedError())
    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int) = Result.failure<Unit>(NotImplementedError())

    override fun observeCardsWithDueDate() = flowOf(emptyList<Card>())
    override suspend fun getCardsWithDueDate() = emptyList<Card>()
    override fun observeAllCards() = flowOf(emptyList<Card>())
    /** DATA-20: las cards que el móvil ya tiene; se usan para no adoptar una que ya es fila local. */
    val allLocalCards = mutableListOf<Card>()
    override suspend fun getAllCards(): List<Card> = allLocalCards

    // Assigned user sync methods
    override suspend fun getPendingAssignUsers(): List<AssignedUser> = emptyList()
    override suspend fun getPendingUnassignUsers(): List<AssignedUser> = emptyList()
    override fun observePendingAssignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>> = flowOf(emptyList())
    override fun observePendingUnassignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>> = flowOf(emptyList())
    override suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String) {}
    override suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String) {}
}

// Base Fake Comments Api
open class BaseFakeCommentsApi : DeckCommentsApi {
    override suspend fun getComments(cardId: Int, limit: Int, offset: Int): List<com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO> = emptyList()
    override suspend fun createComment(cardId: Int, message: String, parentId: Int?): com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO = throw NotImplementedError()
    override suspend fun updateComment(cardId: Int, commentId: Int, message: String): com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO = throw NotImplementedError()
    override suspend fun deleteComment(cardId: Int, commentId: Int) = throw NotImplementedError()
}

// Base Fake Comment Repository
open class BaseFakeCommentRepository : CommentRepository {
    override fun observeComments(cardId: Int): Flow<List<Comment>> = flowOf(emptyList())
    override suspend fun getComments(account: NextcloudAccount, cardId: Int, limit: Int, offset: Int): Result<List<Comment>> = Result.success(emptyList())
    override suspend fun refreshComments(account: NextcloudAccount, cardId: Int): Result<List<Comment>> = Result.success(emptyList())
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
}

// Custom exceptions for error testing
class NetworkTimeoutException : Exception("Network timeout")
class UnauthorizedException : Exception("401 Unauthorized")
class ServerErrorException : Exception("500 Server Error")
