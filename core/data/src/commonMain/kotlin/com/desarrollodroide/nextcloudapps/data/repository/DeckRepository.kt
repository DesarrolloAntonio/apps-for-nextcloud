package com.desarrollodroide.nextcloudapps.data.repository

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import kotlinx.coroutines.flow.Flow

interface DeckRepository {
    suspend fun getBoards(account: NextcloudAccount, details: Boolean = false): Result<List<Board>>
    suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board>
    suspend fun getBoard(account: NextcloudAccount, boardId: Long): Result<Board>
    suspend fun updateBoard(account: NextcloudAccount, boardId: Long, request: UpdateBoardRequest): Result<Board>
    suspend fun deleteBoard(account: NextcloudAccount, boardId: Long): Result<Unit>

    suspend fun getStacks(account: NextcloudAccount, boardId: Long): Result<List<Stack>>
    suspend fun createStack(account: NextcloudAccount, boardId: Long, title: String, order: Int = 999): Result<Stack>
    suspend fun updateStack(account: NextcloudAccount, boardId: Long, stackId: Long, request: UpdateStackRequest): Result<Stack>
    suspend fun deleteStack(account: NextcloudAccount, boardId: Long, stackId: Long): Result<Unit>

    suspend fun getCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Card>
    suspend fun createCard(account: NextcloudAccount, boardId: Long, stackId: Long, request: CreateCardRequest): Result<Card>
    suspend fun updateCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, request: UpdateCardRequest): Result<Card>
    suspend fun deleteCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Unit>
    suspend fun reorderCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, order: Int, newStackId: Long): Result<Card>

    suspend fun assignUserToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<AssignedUser>
    suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<Unit>
    suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit>
    suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit>

    suspend fun getComments(account: NextcloudAccount, cardId: Long, limit: Int = 20, offset: Int = 0): Result<List<Comment>>
    suspend fun createComment(account: NextcloudAccount, cardId: Long, message: String, parentId: Long? = null): Result<Comment>
    suspend fun updateComment(account: NextcloudAccount, cardId: Long, commentId: Long, message: String): Result<Comment>
    suspend fun deleteComment(account: NextcloudAccount, cardId: Long, commentId: Long): Result<Unit>

    suspend fun getAttachments(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<List<Attachment>>
    suspend fun uploadAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, fileName: String, fileData: ByteArray): Result<Attachment>
    suspend fun deleteAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, attachmentId: Long): Result<Unit>

    fun observeBoards(account: NextcloudAccount): Flow<List<Board>>
    fun observeBoard(account: NextcloudAccount, boardId: Long): Flow<Board?>
    
    suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Long,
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
