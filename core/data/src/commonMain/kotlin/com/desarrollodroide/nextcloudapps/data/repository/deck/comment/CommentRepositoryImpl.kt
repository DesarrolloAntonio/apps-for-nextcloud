package com.desarrollodroide.nextcloudapps.data.repository.deck.comment

import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.CommentDao
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomainWithReplyTo
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class CommentRepositoryImpl(
    private val commentsApi: DeckCommentsApi,
    private val commentDao: CommentDao
) : CommentRepository {

    private val logger = Logger.withTag("CommentRepository")

    override fun observeComments(cardId: Int): Flow<List<Comment>> {
        return commentDao.observeCommentsByCardId(cardId)
            .map { entities -> entities.toDomainWithReplyTo() }
    }

    override suspend fun getComments(
        account: NextcloudAccount,
        cardId: Int,
        limit: Int,
        offset: Int
    ): Result<List<Comment>> = withContext(Dispatchers.IO) {
        runCatching {
            // First try to get from server
            val comments = commentsApi.getComments(
                cardId = cardId,
                limit = limit,
                offset = offset
            ).map { it.toDomain() }

            // Save to local database (preserve pending changes)
            commentDao.deleteSyncedCommentsByCardId(cardId)
            if (comments.isNotEmpty()) {
                commentDao.insertComments(comments.map { it.toEntity() })
            }

            // Return merged result (server + pending local)
            commentDao.getVisibleCommentsByCardId(cardId).toDomainWithReplyTo()
        }.recoverCatching { e ->
            logger.w(e) { "Failed to get comments from server, using cached data" }
            // F31: la caché sólo sustituye al servidor si tiene algo. Vacía, devolverla como éxito
            // era decir «no hay comentarios» de una tarjeta que no se ha podido consultar.
            val cached = commentDao.getVisibleCommentsByCardId(cardId)
            if (cached.isEmpty()) throw e
            cached.toDomainWithReplyTo()
        }
    }

    override suspend fun refreshComments(
        account: NextcloudAccount,
        cardId: Int
    ): Result<List<Comment>> = getComments(account, cardId)

    @OptIn(ExperimentalTime::class)
    override suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int?
    ): Result<Comment> = withContext(Dispatchers.IO) {
        runCatching {
            val commentDto = commentsApi.createComment(
                cardId = cardId,
                message = message,
                parentId = parentId
            )
            val comment = commentDto.toDomain()

            // Save to local database
            commentDao.insertComment(comment.toEntity().copy(syncStatus = SyncStatus.SYNCED))

            comment
        }.recoverCatching { e ->
            // QA-A5-10: 403/401 = el servidor lo ha rechazado; encolarlo deja un comentario
            // pendiente eterno que nunca va a subir.
            if (e.isAuthorizationFailure()) throw e
            logger.w(e) { "Failed to create comment online, creating offline" }

            // Create offline comment with temporary negative ID
            val currentTime = Clock.System.now()
            val localComment = Comment(
                id = TempIds.next(),
                objectId = cardId,
                message = message,
                actorId = account.username,
                actorType = "users",
                actorDisplayName = account.displayName ?: account.username,
                creationDateTime = currentTime.toString(),
                mentions = emptyList(),
                replyTo = null
            )

            val localEntity = CommentEntity(
                id = localComment.id,
                cardId = cardId,
                message = message,
                actorId = localComment.actorId,
                actorType = localComment.actorType,
                actorDisplayName = localComment.actorDisplayName,
                creationDateTime = localComment.creationDateTime,
                replyTo = parentId,
                syncStatus = SyncStatus.PENDING_CREATE
            )

            commentDao.insertComment(localEntity)
            localComment
        }
    }

    override suspend fun updateComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int,
        message: String
    ): Result<Comment> = withContext(Dispatchers.IO) {
        runCatching {
            val commentDto = commentsApi.updateComment(
                cardId = cardId,
                commentId = commentId,
                message = message
            )
            val comment = commentDto.toDomain()

            // Update in local database
            commentDao.insertComment(comment.toEntity().copy(syncStatus = SyncStatus.SYNCED))

            comment
        }.recoverCatching { e ->
            if (e.isAuthorizationFailure()) throw e
            logger.w(e) { "Failed to update comment online, updating locally" }

            val existingComment = commentDao.getCommentById(commentId)
            if (existingComment != null) {
                // If it's a pending create, keep that status
                val newStatus = if (existingComment.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }

                commentDao.updateCommentMessage(commentId, message, newStatus)
                existingComment.copy(message = message, syncStatus = newStatus).toDomain()
            } else {
                throw e
            }
        }
    }

    override suspend fun deleteComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            commentsApi.deleteComment(
                cardId = cardId,
                commentId = commentId
            )

            // Delete from local database
            commentDao.deleteCommentById(commentId)
        }.recoverCatching { e ->
            // QA-A5-10: el ⋮ ofrece la papelera en TODOS los comentarios, también los ajenos. Con
            // el 403 tratado como «sin red», el comentario de otro desaparecía en local y el
            // drenaje fallaba para siempre.
            if (e.isAuthorizationFailure()) throw e
            logger.w(e) { "Failed to delete comment online, marking for deletion locally" }

            val existingComment = commentDao.getCommentById(commentId)
            if (existingComment != null) {
                // If it's a pending create (never synced), just delete it
                if (existingComment.syncStatus == SyncStatus.PENDING_CREATE) {
                    commentDao.deleteCommentById(commentId)
                } else {
                    // Mark for deletion
                    commentDao.updateSyncStatus(commentId, SyncStatus.PENDING_DELETE)
                }
            } else {
                throw e
            }
        }
    }

    // Pending sync methods
    override suspend fun getPendingCreateComments(): List<Comment> = withContext(Dispatchers.IO) {
        commentDao.getPendingComments()
            .filter { it.syncStatus == SyncStatus.PENDING_CREATE }
            .toDomainWithReplyTo()
    }

    override suspend fun getPendingUpdateComments(): List<Comment> = withContext(Dispatchers.IO) {
        commentDao.getPendingComments()
            .filter { it.syncStatus == SyncStatus.PENDING_UPDATE }
            .toDomainWithReplyTo()
    }

    override suspend fun getPendingDeleteComments(): List<Comment> = withContext(Dispatchers.IO) {
        commentDao.getPendingComments()
            .filter { it.syncStatus == SyncStatus.PENDING_DELETE }
            .toDomainWithReplyTo()
    }

    override fun observePendingCreateComments(): Flow<List<Comment>> {
        return commentDao.observeCommentsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { entities -> entities.toDomainWithReplyTo() }
    }

    override fun observePendingUpdateComments(): Flow<List<Comment>> {
        return commentDao.observeCommentsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { entities -> entities.toDomainWithReplyTo() }
    }

    override fun observePendingDeleteComments(): Flow<List<Comment>> {
        return commentDao.observeCommentsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { entities -> entities.toDomainWithReplyTo() }
    }

    override suspend fun deletePendingComment(commentId: Int) = withContext(Dispatchers.IO) {
        commentDao.deleteCommentById(commentId)
    }

    override suspend fun markCommentAsSynced(oldId: Int, newId: Int, comment: Comment) = withContext(Dispatchers.IO) {
        // Delete the old entry with temporary ID
        commentDao.deleteCommentById(oldId)
        // Insert with new server ID
        commentDao.insertComment(comment.toEntity().copy(syncStatus = SyncStatus.SYNCED))
    }
}
