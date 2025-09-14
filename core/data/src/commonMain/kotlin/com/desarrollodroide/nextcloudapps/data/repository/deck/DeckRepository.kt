package com.desarrollodroide.nextcloudapps.data.repository.deck

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import kotlinx.coroutines.flow.Flow

interface DeckRepository {
    suspend fun getBoards(account: NextcloudAccount, details: Boolean = false): Result<List<Board>>
    suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board>
    suspend fun getBoard(account: NextcloudAccount, boardId: Int): Result<Board>
    suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board>
    suspend fun deleteBoard(account: NextcloudAccount, boardId: Int): Result<Unit>

    suspend fun getStacks(account: NextcloudAccount, boardId: Int): Result<List<Stack>>
    suspend fun createStack(account: NextcloudAccount, boardId: Int, title: String, order: Int = 999): Result<Stack>
    suspend fun updateStack(account: NextcloudAccount, boardId: Int, stackId: Int, request: UpdateStackRequest): Result<Stack>
    suspend fun deleteStack(account: NextcloudAccount, boardId: Int, stackId: Int): Result<Unit>

    suspend fun getCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int): Result<Card>
    suspend fun createCard(account: NextcloudAccount, boardId: Int, stackId: Int, request: CreateCardRequest): Result<Card>
    suspend fun updateCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, request: UpdateCardRequest): Result<Card>
    suspend fun deleteCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int): Result<Unit>
    suspend fun reorderCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, order: Int, newStackId: Int): Result<Card>

    suspend fun assignUserToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String): Result<AssignedUser>
    suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, userId: String): Result<Unit>
    suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int): Result<Unit>
    suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, labelId: Int): Result<Unit>

    suspend fun getComments(account: NextcloudAccount, cardId: Int, limit: Int = 20, offset: Int = 0): Result<List<Comment>>
    suspend fun createComment(account: NextcloudAccount, cardId: Int, message: String, parentId: Int? = null): Result<Comment>
    suspend fun updateComment(account: NextcloudAccount, cardId: Int, commentId: Int, message: String): Result<Comment>
    suspend fun deleteComment(account: NextcloudAccount, cardId: Int, commentId: Int): Result<Unit>

    suspend fun getAttachments(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int): Result<List<Attachment>>
    suspend fun uploadAttachment(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, fileName: String, fileData: ByteArray): Result<Attachment>
    suspend fun deleteAttachment(account: NextcloudAccount, boardId: Int, stackId: Int, cardId: Int, attachmentId: Int): Result<Unit>

    fun observeBoards(account: NextcloudAccount): Flow<List<Board>>
    fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?>
    
    suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Int,
        withCards: Boolean = false,
        withAssignments: Boolean = false,
        withLabels: Boolean = false,
        withDueDate: Boolean = false,
        moveCardsToLeftStack: Boolean = false,
        restoreArchivedCards: Boolean = false
    ): Result<Board>
    
    /**
     * Clear the cache for boards to force a fresh request on next getBoards call
     */
    fun clearBoardsCache()
}
