package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import kotlinx.coroutines.flow.first

/** Uploads the comments written, changed or deleted offline. The result is how many went up. */
internal class DeckCommentsUpload(
    private val commentsApi: DeckCommentsApi,
    private val commentRepository: CommentRepository
) {
    private val logger = Logger.withTag("DeckCommentsUpload")

    suspend fun upload(): Int {
        var synced = 0

        // The real ids of the comments uploaded in this pass: an answer read before them still has the temporary one.
        val uploadedIds = mutableMapOf<Int, Int>()
        // The oldest first, so a comment goes up before its answers.
        commentRepository.getPendingCreateComments().sortedBy { it.creationDateTime }.forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    logger.w { "Skipping comment sync for card ${comment.objectId} (card not synced yet)" }
                    return@forEach
                }
                val parentId = comment.replyTo?.id?.let { uploadedIds[it] ?: it }
                if (parentId != null && parentId < 0) {
                    logger.w { "Skipping comment ${comment.id}: the one it answers has not been uploaded yet" }
                    return@forEach
                }

                val created = createComment(comment, parentId).toDomain()
                commentRepository.markCommentAsSynced(comment.id, created.id, created)
                uploadedIds[comment.id] = created.id
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync comment ${comment.id}: ${e.message}", e)
            }
        }

        commentRepository.getPendingUpdateComments().forEach { comment ->
            try {
                if (comment.objectId < 0) return@forEach

                val updated = commentsApi.updateComment(
                    cardId = comment.objectId,
                    commentId = comment.id,
                    message = comment.message
                ).toDomain()
                commentRepository.markCommentAsSynced(comment.id, updated.id, updated)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update comment ${comment.id}", e)
            }
        }

        commentRepository.getPendingDeleteComments().forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    commentRepository.deletePendingComment(comment.id)
                    synced++
                    return@forEach
                }

                commentsApi.deleteComment(
                    cardId = comment.objectId,
                    commentId = comment.id
                )
                commentRepository.deletePendingComment(comment.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting comment ${comment.id} refused by the server, removing it locally" }
                    commentRepository.deletePendingComment(comment.id)
                    synced++
                } else {
                    logger.e("Failed to delete comment ${comment.id}", e)
                }
            }
        }

        return synced
    }

    /** If the comment it answers has been deleted, the server refuses the answer: it goes up as one more comment. */
    private suspend fun createComment(comment: Comment, parentId: Int?): CommentDTO =
        try {
            commentsApi.createComment(cardId = comment.objectId, message = comment.message, parentId = parentId)
        } catch (e: HttpException) {
            if (parentId == null || e.statusCode != 400) throw e
            logger.w(e) { "Comment $parentId is gone; uploading its answer on its own" }
            commentsApi.createComment(cardId = comment.objectId, message = comment.message, parentId = null)
        }
}
