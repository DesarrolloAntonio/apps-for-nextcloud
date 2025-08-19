//package com.desarrollodroide.nextcloudapps.data.repository
//
//import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
//import com.desarrollodroide.nextcloudapps.model.deck.*
//import com.desarrollodroide.nextcloudapps.network.ktor.api.DeckApi
//import com.desarrollodroide.nextcloudapps.network.ktor.api.DeckAttachmentsApi
//import com.desarrollodroide.nextcloudapps.network.ktor.api.DeckCommentsApi
//import com.desarrollodroide.nextcloudapps.network.ktor.api.DeckSessionApi
//import com.desarrollodroide.nextcloudapps.network.ktor.api.DeckConfigApi
//import kotlinx.coroutines.flow.Flow
//import kotlinx.coroutines.flow.flow
//
//class DeckRepositoryImpl(
//    private val deckApi: DeckApi,
//    private val commentsApi: DeckCommentsApi,
//    private val attachmentsApi: DeckAttachmentsApi,
//    private val sessionApi: DeckSessionApi,
//    private val configApi: DeckConfigApi
//) : DeckRepository {
//
//    override suspend fun getBoards(account: NextcloudAccount, details: Boolean): Result<List<Board>> {
//        return try {
//            val boards = deckApi.getBoards(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                details = details
//            )
//            Result.success(boards)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
//        return try {
//            val request = com.desarrollodroide.nextcloudapps.network.model.CreateBoardRequest(
//                title = title,
//                color = color
//            )
//            val board = deckApi.createBoard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                request = request
//            )
//            Result.success(board)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun getBoard(account: NextcloudAccount, boardId: Long): Result<Board> {
//        return try {
//            val board = deckApi.getBoard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId
//            )
//            Result.success(board)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun updateBoard(account: NextcloudAccount, boardId: Long, request: UpdateBoardRequest): Result<Board> {
//        return try {
//            val networkRequest = com.desarrollodroide.nextcloudapps.network.model.UpdateBoardRequest(
//                title = request.title,
//                color = request.color,
//                archived = request.archived
//            )
//            val board = deckApi.updateBoard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                request = networkRequest
//            )
//            Result.success(board)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Long): Result<Unit> {
//        return try {
//            deckApi.deleteBoard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun getStacks(account: NextcloudAccount, boardId: Long): Result<List<Stack>> {
//        return try {
//            val stacks = deckApi.getStacks(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId
//            )
//            Result.success(stacks)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun createStack(account: NextcloudAccount, boardId: Long, title: String, order: Int): Result<Stack> {
//        return try {
//            val request = com.desarrollodroide.nextcloudapps.network.model.CreateStackRequest(
//                title = title,
//                order = order
//            )
//            val stack = deckApi.createStack(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                request = request
//            )
//            Result.success(stack)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun updateStack(account: NextcloudAccount, boardId: Long, stackId: Long, request: UpdateStackRequest): Result<Stack> {
//        return try {
//            val networkRequest = com.desarrollodroide.nextcloudapps.network.model.UpdateStackRequest(
//                title = request.title,
//                order = request.order
//            )
//            val stack = deckApi.updateStack(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                request = networkRequest
//            )
//            Result.success(stack)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun deleteStack(account: NextcloudAccount, boardId: Long, stackId: Long): Result<Unit> {
//        return try {
//            deckApi.deleteStack(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun getCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Card> {
//        return try {
//            val card = deckApi.getCard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId
//            )
//            Result.success(card)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun createCard(account: NextcloudAccount, boardId: Long, stackId: Long, request: CreateCardRequest): Result<Card> {
//        return try {
//            val networkRequest = com.desarrollodroide.nextcloudapps.network.model.CreateCardRequest(
//                title = request.title,
//                description = request.description,
//                order = request.order,
//                duedate = request.duedate
//            )
//            val card = deckApi.createCard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                request = networkRequest
//            )
//            Result.success(card)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun updateCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, request: UpdateCardRequest): Result<Card> {
//        return try {
//            val networkRequest = com.desarrollodroide.nextcloudapps.network.model.UpdateCardRequest(
//                title = request.title,
//                description = request.description,
//                order = request.order,
//                duedate = request.duedate,
//                archived = request.archived
//            )
//            val card = deckApi.updateCard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                request = networkRequest
//            )
//            Result.success(card)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun deleteCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<Unit> {
//        return try {
//            deckApi.deleteCard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun reorderCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, order: Int, newStackId: Long): Result<Card> {
//        return try {
//            val request = com.desarrollodroide.nextcloudapps.network.model.ReorderCardRequest(
//                order = order,
//                stackId = newStackId
//            )
//            val card = deckApi.reorderCard(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                request = request
//            )
//            Result.success(card)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun assignUserToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<AssignedUser> {
//        return try {
//            val user = deckApi.assignUser(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                userId = userId
//            )
//            Result.success(user)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun unassignUserFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, userId: String): Result<Unit> {
//        return try {
//            deckApi.unassignUser(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                userId = userId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun assignLabelToCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit> {
//        return try {
//            deckApi.assignLabel(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                labelId = labelId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun removeLabelFromCard(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, labelId: Long): Result<Unit> {
//        return try {
//            deckApi.removeLabel(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                labelId = labelId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun getComments(account: NextcloudAccount, cardId: Long, limit: Int, offset: Int): Result<List<Comment>> {
//        return try {
//            val comments = commentsApi.getComments(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                cardId = cardId,
//                limit = limit,
//                offset = offset
//            )
//            Result.success(comments)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun createComment(account: NextcloudAccount, cardId: Long, message: String, parentId: Long?): Result<Comment> {
//        return try {
//            val request = com.desarrollodroide.nextcloudapps.network.model.CreateCommentRequest(
//                message = message,
//                parentId = parentId
//            )
//            val comment = commentsApi.createComment(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                cardId = cardId,
//                request = request
//            )
//            Result.success(comment)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun updateComment(account: NextcloudAccount, cardId: Long, commentId: Long, message: String): Result<Comment> {
//        return try {
//            val request = com.desarrollodroide.nextcloudapps.network.model.UpdateCommentRequest(
//                message = message
//            )
//            val comment = commentsApi.updateComment(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                cardId = cardId,
//                commentId = commentId,
//                request = request
//            )
//            Result.success(comment)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun deleteComment(account: NextcloudAccount, cardId: Long, commentId: Long): Result<Unit> {
//        return try {
//            commentsApi.deleteComment(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                cardId = cardId,
//                commentId = commentId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun getAttachments(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long): Result<List<Attachment>> {
//        return try {
//            val attachments = attachmentsApi.getAttachments(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId
//            )
//            Result.success(attachments)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun uploadAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, fileName: String, fileData: ByteArray): Result<Attachment> {
//        return try {
//            val attachment = attachmentsApi.uploadAttachment(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                fileName = fileName,
//                fileData = fileData
//            )
//            Result.success(attachment)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override suspend fun deleteAttachment(account: NextcloudAccount, boardId: Long, stackId: Long, cardId: Long, attachmentId: Long): Result<Unit> {
//        return try {
//            attachmentsApi.deleteAttachment(
//                serverUrl = account.serverUrl,
//                username = account.username,
//                appPassword = account.appPassword,
//                boardId = boardId,
//                stackId = stackId,
//                cardId = cardId,
//                attachmentId = attachmentId
//            )
//            Result.success(Unit)
//        } catch (e: Exception) {
//            Result.failure(e)
//        }
//    }
//
//    override fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
//        return flow {
//            getBoards(account, details = false).onSuccess { boards ->
//                emit(boards)
//            }
//        }
//    }
//
//    override fun observeBoard(account: NextcloudAccount, boardId: Long): Flow<Board?> {
//        return flow {
//            getBoard(account, boardId).onSuccess { board ->
//                emit(board)
//            }.onFailure {
//                emit(null)
//            }
//        }
//    }
//}
