package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import kotlinx.coroutines.CancellationException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Uploads the comments written, changed or deleted. The repository uploads with it what has just been done, one by one,
 * and the queue what was left for later: there the result is how many went up.
 *
 * Whatever fails without the server refusing it is thrown, and the comment is still waiting.
 */
internal class DeckCommentsUpload(
    private val commentsApi: DeckCommentsApi,
    private val commentRepository: CommentRepository
) {
    private val logger = Logger.withTag("DeckCommentsUpload")

    suspend fun upload(): Int {
        var synced = 0

        // The oldest first, so a comment goes up before its answers.
        commentRepository.getPendingCreateComments().sortedBy { it.creationDateTime }.forEach { comment ->
            try {
                if (create(comment.id, isRetry = true)) synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure() && isGone(comment.objectId)) {
                    logger.w(e) { "Card ${comment.objectId} was deleted elsewhere, with its comments" }
                    commentRepository.deletePendingComment(comment.id)
                    synced++
                } else {
                    logger.e("Failed to sync comment ${comment.id}: ${e.message}", e)
                }
            }
        }

        commentRepository.getPendingUpdateComments().forEach { comment ->
            try {
                edit(comment.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update comment ${comment.id}", e)
            }
        }

        commentRepository.getPendingDeleteComments().forEach { comment ->
            try {
                // There is nobody to tell. If it is still there, it comes back the next time the card is opened.
                if (delete(comment.id) != null) commentRepository.deletePendingComment(comment.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to delete comment ${comment.id}", e)
            }
        }

        return synced
    }

    /**
     * Creates it on the server, and gives its row the real id.
     *
     * @param isRetry it may have got there before, without an answer.
     * @return false if its card, or the comment that it answers, has not gone up yet.
     */
    suspend fun create(commentId: Int, isRetry: Boolean = false): Boolean {
        var isDone = true
        commentRepository.oneUploadAtATime {
            // As it is now: its card or the one it answers may have got their real id, and it may have gone up.
            val comment = commentRepository.getPendingCreateComments().firstOrNull { it.id == commentId }
                ?: return@oneUploadAtATime
            val parentId = comment.replyTo?.id
            if (comment.objectId < 0 || (parentId != null && parentId < 0)) {
                logger.w { "Comment ${comment.id} waits for its card or for the one that it answers" }
                isDone = false
                return@oneUploadAtATime
            }
            val twin = if (isRetry) alreadyThere(comment) else null
            commentRepository.commentUploaded(sent = comment, saved = twin ?: send(comment, parentId).toDomain())
        }
        return isDone
    }

    /**
     * @param undo leaves the comment without the edit that somebody is waiting for.
     * @return why the server refuses it, once its text is here again: it is gone, or it cannot be changed.
     */
    suspend fun edit(commentId: Int, undo: (suspend () -> Unit)? = null): HttpException? {
        var refusal: HttpException? = null
        commentRepository.oneUploadAtATime {
            val comment = commentRepository.getPendingUpdateComments().firstOrNull { it.id == commentId }
                ?: return@oneUploadAtATime
            try {
                val saved = commentsApi.updateComment(comment.objectId, comment.id, comment.message).toDomain()
                commentRepository.commentUploaded(sent = comment, saved = saved)
            } catch (e: HttpException) {
                if (!e.isDeleteRefused()) throw e
                logger.w(e) { "Comment ${comment.id} is gone or cannot be changed; its edit is dropped" }
                if (undo != null) undo() else commentRepository.undoRefusedEdit(comment.id, comment.message)
                refusal = e
            }
        }
        return refusal
    }

    /** @return why the server refuses it. The comment is still marked: what to do then depends on who asks. */
    suspend fun delete(commentId: Int): HttpException? {
        var refusal: HttpException? = null
        commentRepository.oneUploadAtATime {
            val comment = commentRepository.getPendingDeleteComments().firstOrNull { it.id == commentId }
                ?: return@oneUploadAtATime
            try {
                commentsApi.deleteComment(cardId = comment.objectId, commentId = comment.id)
            } catch (e: HttpException) {
                if (e.isAuthorizationFailure()) refusal = e
                // It is not there any more.
                else if (e.statusCode != 404) throw e
            }
            if (refusal == null) commentRepository.deletePendingComment(comment.id)
        }
        return refusal
    }

    /**
     * The comment as the server has it, if it got there in a request that did not get the answer.
     */
    private suspend fun alreadyThere(comment: Comment): Comment? = try {
        commentsApi.getComments(cardId = comment.objectId, limit = 20, offset = 0).map { it.toDomain() }
            .firstOrNull { it.canBe(comment) && !commentRepository.isHere(it.id) }
    } catch (e: HttpException) {
        // Without an answer it waits: it could end up there twice.
        logger.w(e) { "The server does not give the comments of card ${comment.objectId}; creating without looking" }
        null
    }

    private suspend fun isGone(cardId: Int): Boolean = try {
        commentsApi.getComments(cardId = cardId, limit = 1, offset = 0)
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.isDeleteRefused()
    }

    /** If the comment it answers has been deleted, the server refuses the answer: it goes up as one more comment. */
    private suspend fun send(comment: Comment, parentId: Int?): CommentDTO =
        try {
            commentsApi.createComment(cardId = comment.objectId, message = comment.message, parentId = parentId)
        } catch (e: HttpException) {
            if (parentId == null || e.statusCode != 400) throw e
            logger.w(e) { "Comment $parentId is gone; uploading its answer on its own" }
            commentsApi.createComment(cardId = comment.objectId, message = comment.message, parentId = null)
        }
}

/**
 * This one of the server can be the one that was [written] here and got there without an answer.
 *
 * The same text may have been written before, so the clocks count, with room for one that is not on time.
 */
@OptIn(ExperimentalTime::class)
internal fun Comment.canBe(written: Comment): Boolean {
    // The server cuts the spaces off.
    if (message.trim() != written.message.trim() || actorId != written.actorId) return false
    val here = Instant.parseOrNull(written.creationDateTime) ?: return true
    val there = Instant.parseOrNull(creationDateTime) ?: return true
    return there >= here - 10.minutes
}
