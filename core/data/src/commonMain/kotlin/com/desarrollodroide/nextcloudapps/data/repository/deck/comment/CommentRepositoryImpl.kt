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

    override suspend fun getComments(
        account: NextcloudAccount,
        cardId: Int
    ): Result<List<Comment>> = withContext(Dispatchers.IO) {
        runCatching {
            // First try to get from server
            val comments = downloadComments(cardId)

            // Save to local database (preserve pending changes)
            commentDao.deleteSyncedCommentsByCardId(cardId)
            if (comments.isNotEmpty()) {
                commentDao.insertComments(comments.map { it.toEntity() })
            }

            // Return merged result (server + pending local)
            commentDao.getVisibleCommentsByCardId(cardId).toDomainWithReplyTo()
        }.recoverCatching { e ->
            logger.w(e) { "Failed to get comments from server, using cached data" }
            // The cache only replaces the server if it has something. Returned empty as a success, it
            // would say "no comments" for a card that could not be queried.
            val cached = commentDao.getVisibleCommentsByCardId(cardId)
            if (cached.isEmpty()) throw e
            cached.toDomainWithReplyTo()
        }
    }

    /** All of them: the server gives them by pages, and what is not asked for here cannot be read anywhere. */
    private suspend fun downloadComments(cardId: Int): List<Comment> {
        val comments = mutableListOf<Comment>()
        repeat(MAX_PAGES) { page ->
            val received = commentsApi.getComments(cardId = cardId, limit = PAGE_SIZE, offset = page * PAGE_SIZE)
            comments += received.map { it.toDomain() }
            if (received.size < PAGE_SIZE) return comments
        }
        return comments
    }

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
            // 403/401 = the server rejected it; queueing it would leave a comment pending forever that
            // will never upload.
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
                replyTo = parentId?.let { commentDao.getCommentById(it) }?.toDomain()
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
            // The ⋮ menu offers the trash on ALL comments, other people's too. With the 403 treated as
            // "offline", someone else's comment would vanish locally and the drain would fail forever.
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
            // Each one's own lookup: the comment it answers is usually on the server already, so it is not in the queue.
            .map { it.toDomain().copy(replyTo = it.replyTo?.let { id -> commentDao.getCommentById(id) }?.toDomain()) }
    }

    override suspend fun isHere(commentId: Int): Boolean = withContext(Dispatchers.IO) {
        commentDao.getCommentById(commentId) != null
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

    override suspend fun discardPendingComment(commentId: Int) = withContext(Dispatchers.IO) {
        val comment = commentDao.getCommentById(commentId) ?: return@withContext
        val before = when (comment.syncStatus) {
            SyncStatus.PENDING_DELETE -> comment.message
            SyncStatus.PENDING_UPDATE -> comment.serverMessage
            else -> null
        }
        if (before == null) {
            // It only existed here, or it was edited without keeping the text: the server has it.
            commentDao.deleteCommentById(commentId)
        } else {
            commentDao.insertComment(
                comment.copy(message = before, serverMessage = null, syncStatus = SyncStatus.SYNCED)
            )
        }
    }

    override suspend fun markCommentAsSynced(oldId: Int, newId: Int, comment: Comment) = withContext(Dispatchers.IO) {
        if (newId != oldId) commentDao.reassignReplyTo(oldId, newId)
        // Delete the old entry with temporary ID
        commentDao.deleteCommentById(oldId)
        // Insert with new server ID
        commentDao.insertComment(comment.toEntity().copy(syncStatus = SyncStatus.SYNCED))
    }

    private companion object {
        const val PAGE_SIZE = 100
        /** A guard against a server that ignores the offset and repeats the same page forever. */
        const val MAX_PAGES = 50
    }
}
