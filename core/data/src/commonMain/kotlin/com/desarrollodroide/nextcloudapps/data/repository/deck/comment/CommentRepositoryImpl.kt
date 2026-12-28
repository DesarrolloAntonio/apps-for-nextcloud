package com.desarrollodroide.nextcloudapps.data.repository.deck.comment

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomainWithReplyTo
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.sync.DeckCommentsUpload
import com.desarrollodroide.nextcloudapps.data.sync.RefusedChanges
import com.desarrollodroide.nextcloudapps.data.sync.RowChange
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.data.sync.canBe
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
class CommentRepositoryImpl(
    private val commentsApi: DeckCommentsApi,
    private val database: DeckDatabase,
    private val signOutGuard: SignOutGuard,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val transaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) },
    /** In seconds. */
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : CommentRepository {

    private val logger = Logger.withTag("CommentRepository")
    private val commentDao = database.commentDao()
    private val uploader = DeckCommentsUpload(commentsApi, this)
    private val uploadMutex = Mutex()

    /** All or nothing, and nothing if the session is over. */
    private suspend fun inTransaction(write: suspend () -> Unit) = signOutGuard.save { transaction(write) }

    override suspend fun oneUploadAtATime(block: suspend () -> Unit) = uploadMutex.withLock { block() }

    override suspend fun getComments(
        account: NextcloudAccount,
        cardId: Int
    ): Result<List<Comment>> = signOutGuard.during {
        val card = UploadedIds.deck(cardId)
        val isUpToDate = suspendRunCatching {
            // The server does not know the card yet: all its comments are here.
            if (card > 0) {
                val before = commentsHere(card)
                save(card, downloadComments(card), before)
            }
        }
        val here = suspendRunCatching { commentDao.getVisibleCommentsByCardId(card).toDomainWithReplyTo() }
        val failure = isUpToDate.exceptionOrNull() ?: return@during here
        logger.w(failure) { "Failed to get comments from server, using cached data" }
        // The cache only replaces the server if it has something. Returned empty as a success, it
        // would say "no comments" for a card that could not be queried.
        if (here.getOrNull().isNullOrEmpty()) Result.failure(failure) else here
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

    private suspend fun commentsHere(cardId: Int): Map<Int, CommentEntity> =
        (commentDao.getVisibleCommentsByCardId(cardId) + commentDao.getPendingComments().filter { it.cardId == cardId })
            .associateBy { it.id }

    /**
     * What is waiting to go up stays as it is here, and so does what has changed since the server was asked: [before]
     * is how it was then.
     */
    private suspend fun save(cardId: Int, received: List<Comment>, before: Map<Int, CommentEntity>) = inTransaction {
        val here = commentsHere(cardId)
        val waiting = here.values.filter { it.syncStatus == SyncStatus.PENDING_CREATE }.map { it.toDomain() }
        val isOnTheServer = received.map { it.id }.toSet()
        fun isAsBefore(id: Int) =
            here[id] == before[id] && (here[id]?.syncStatus ?: SyncStatus.SYNCED) == SyncStatus.SYNCED

        here.keys.filter { it !in isOnTheServer && isAsBefore(it) }.forEach { commentDao.deleteCommentById(it) }
        commentDao.insertComments(
            received.filter { comment ->
                // One that says the same as another that is still waiting is that one, which got there without an
                // answer. The queue looks for it among the ones that are not here.
                isAsBefore(comment.id) && (comment.id in here || waiting.none { comment.canBe(it) })
            }.map { it.toEntity() }
        )
    }

    override suspend fun createComment(
        account: NextcloudAccount,
        cardId: Int,
        message: String,
        parentId: Int?
    ): Result<Comment> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val parent = parentId?.let { idNow(it) }
            val written = Comment(
                id = TempIds.next(),
                objectId = UploadedIds.deck(cardId),
                message = message,
                actorId = account.uid,
                actorType = "users",
                actorDisplayName = account.displayName ?: account.username,
                creationDateTime = Instant.fromEpochSeconds(now()).toString(),
                replyTo = parent?.let { commentDao.getCommentById(it) }?.toDomain()
            )
            commentDao.insertComment(written.toEntity().copy(replyTo = parent, syncStatus = SyncStatus.PENDING_CREATE))
            try {
                uploader.create(written.id)
            } catch (e: Exception) {
                // The server rejected it: queueing it would leave a comment pending forever that will never upload.
                if (e.isAuthorizationFailure()) {
                    commentDao.deleteCommentById(written.id)
                    throw e
                }
                logger.w(e) { "Comment ${written.id} waits in the queue" }
            }
            commentDao.getCommentById(idNow(written.id))?.toDomain()?.copy(replyTo = written.replyTo) ?: written
        }
    }

    override suspend fun updateComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int,
        message: String
    ): Result<Comment> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val id = idNow(commentId)
            var edit: RowChange<CommentEntity>? = null
            inTransaction {
                val before = commentDao.getCommentById(id)?.takeIf { it.syncStatus != SyncStatus.PENDING_DELETE }
                    ?: return@inTransaction
                // One that has not gone up yet is still a new one.
                val isNew = before.syncStatus == SyncStatus.PENDING_CREATE
                commentDao.updateCommentMessage(
                    id, message, if (isNew) SyncStatus.PENDING_CREATE else SyncStatus.PENDING_UPDATE
                )
                edit = commentDao.getCommentById(id)?.let { RowChange(before, written = it, fields = TEXT) }
            }
            val done = edit ?: throw IllegalStateException("Comment $id is not here")
            val refusal = orLater(id) { uploader.edit(id) { undo(done) } }
            if (refusal != null) throw refusal
            // It may have got its real id meanwhile, or have been deleted.
            (commentDao.getCommentById(idNow(id)) ?: done.written).toDomain()
        }
    }

    private val refused = RefusedChanges<CommentEntity>(
        taking = { comment, fields, from -> if (fields.isEmpty()) comment else comment.copy(message = from.message) },
        changed = { one, other -> if (one.message == other.message) emptySet() else TEXT },
        waiting = { if (it.syncStatus == SyncStatus.PENDING_UPDATE) TEXT else emptySet() }
    )

    private suspend fun undo(edit: RowChange<CommentEntity>) = inTransaction {
        val now = commentDao.getCommentById(edit.written.id) ?: return@inTransaction
        val (comment, left) = refused.undo(now.id, now, edit)
        val status = if (now.syncStatus == SyncStatus.PENDING_UPDATE) SyncStatus.SYNCED else now.syncStatus
        commentDao.insertComment(
            if (left.isEmpty()) comment.copy(serverMessage = null, syncStatus = status) else comment
        )
    }

    override suspend fun deleteComment(
        account: NextcloudAccount,
        cardId: Int,
        commentId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val id = idNow(commentId)
            inTransaction {
                val comment = commentDao.getCommentById(id) ?: throw IllegalStateException("Comment $id is not here")
                // The server does not have it.
                if (comment.syncStatus == SyncStatus.PENDING_CREATE) commentDao.deleteCommentById(id)
                else commentDao.updateSyncStatus(id, SyncStatus.PENDING_DELETE)
            }
            // The menu offers the trash on ALL comments, other people's too.
            val refusal = orLater(id) { uploader.delete(id) }
            if (refusal != null) {
                undoDeletion(id)
                throw refusal
            }
        }
    }

    /** @return why the server refuses it. Without an answer it stays in the queue. */
    private suspend fun orLater(commentId: Int, upload: suspend () -> HttpException?): HttpException? = try {
        upload()
    } catch (e: Exception) {
        logger.w(e) { "Comment $commentId waits in the queue" }
        null
    }

    private suspend fun undoDeletion(commentId: Int) = inTransaction {
        val comment = commentDao.getCommentById(commentId) ?: return@inTransaction
        val isEdited = comment.serverMessage != null
        commentDao.updateSyncStatus(commentId, if (isEdited) SyncStatus.PENDING_UPDATE else SyncStatus.SYNCED)
    }

    /** The screen may still have the temporary id of one that has gone up. */
    private suspend fun idNow(commentId: Int): Int =
        if (commentId > 0 || commentDao.getCommentById(commentId) != null) commentId else UploadedIds.deck(commentId)

    // Pending sync methods
    override suspend fun getPendingCreateComments(): List<Comment> =
        commentDao.getPendingComments()
            .filter { it.syncStatus == SyncStatus.PENDING_CREATE }
            // Each one's own lookup: the comment it answers is usually on the server already, so it is not in the
            // queue.
            .map { it.toDomain().copy(replyTo = it.replyTo?.let { id -> commentDao.getCommentById(id) }?.toDomain()) }

    override suspend fun isHere(commentId: Int): Boolean = commentDao.getCommentById(commentId) != null

    override suspend fun getPendingUpdateComments(): List<Comment> =
        commentDao.getPendingComments().filter { it.syncStatus == SyncStatus.PENDING_UPDATE }.toDomainWithReplyTo()

    override suspend fun getPendingDeleteComments(): List<Comment> =
        commentDao.getPendingComments().filter { it.syncStatus == SyncStatus.PENDING_DELETE }.toDomainWithReplyTo()

    override fun observePendingCreateComments(): Flow<List<Comment>> = observePending(SyncStatus.PENDING_CREATE)

    override fun observePendingUpdateComments(): Flow<List<Comment>> = observePending(SyncStatus.PENDING_UPDATE)

    override fun observePendingDeleteComments(): Flow<List<Comment>> = observePending(SyncStatus.PENDING_DELETE)

    private fun observePending(status: SyncStatus): Flow<List<Comment>> =
        commentDao.observeCommentsBySyncStatus(status).map { it.toDomainWithReplyTo() }

    override suspend fun deletePendingComment(commentId: Int) = commentDao.deleteCommentById(commentId)

    override suspend fun discardPendingComment(commentId: Int) = inTransaction {
        val comment = commentDao.getCommentById(commentId) ?: return@inTransaction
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

    override suspend fun undoRefusedEdit(commentId: Int, written: String) = inTransaction {
        val comment = commentDao.getCommentById(commentId) ?: return@inTransaction
        val isTheSame = comment.syncStatus == SyncStatus.PENDING_UPDATE && comment.message == written
        if (isTheSame) discardPendingComment(commentId)
    }

    override suspend fun commentUploaded(sent: Comment, saved: Comment) {
        val isNew = saved.id != sent.id
        inTransaction {
            // First the id: whoever has the card open looks for it as soon as the row changes.
            if (sent.id < 0) UploadedIds.record(UploadedIds.DECK, sent.id, saved.id)
            refused.forget(sent.id)
            val local = commentDao.getCommentById(sent.id)
            if (isNew) {
                commentDao.reassignReplyTo(sent.id, saved.id)
                commentDao.deleteCommentById(sent.id)
            }
            val synced = saved.toEntity()
            when {
                // Deleted while it was going up.
                local == null -> if (isNew) {
                    commentDao.insertComment(synced.copy(syncStatus = SyncStatus.PENDING_DELETE))
                }
                local.syncStatus == SyncStatus.PENDING_DELETE -> Unit
                // Edited while it was going up.
                local.message != sent.message -> commentDao.insertComment(
                    synced.copy(
                        message = local.message, serverMessage = saved.message, syncStatus = SyncStatus.PENDING_UPDATE
                    )
                )
                else -> commentDao.insertComment(synced)
            }
        }
    }

    private companion object {
        val TEXT = setOf("message")
        const val PAGE_SIZE = 100
        /** A guard against a server that ignores the offset and repeats the same page forever. */
        const val MAX_PAGES = 50
    }
}
