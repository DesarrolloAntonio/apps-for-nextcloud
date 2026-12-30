package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.CancellationException

/**
 * Uploads the labels of the boards. The repository uploads with it what has just been done, one by one, and the queue
 * what was left for later: there the result is how many went up.
 *
 * Whatever fails without the server refusing it is thrown, and the label is still waiting.
 */
internal class DeckLabelsUpload(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository
) {
    private val logger = Logger.withTag("DeckLabelsUpload")

    suspend fun upload(): Int =
        boardRepository.getPendingCreateLabels().count { label ->
            isDone(label) { create(label.id, isRetry = true) }
        } + boardRepository.getPendingUpdateLabels().count { label ->
            isDone(label) { change(label.id) }
        } + boardRepository.getPendingDeleteLabels().count { label ->
            isDone(label) {
                if (delete(label.id) != null) {
                    logger.w { "Deleting label ${label.id} refused by the server, removing it locally" }
                    boardRepository.deletePendingLabel(label.id)
                    boardRepository.clearBoardsCache()
                }
            }
        }

    private suspend fun isDone(label: Label, upload: suspend () -> Unit): Boolean {
        if (label.boardId < 0) {
            logger.w { "Label ${label.id} waits for its board, which has not gone up yet" }
            return false
        }
        return try {
            upload()
            true
        } catch (e: Exception) {
            logger.e("Failed to sync label ${label.id}: ${e.message}", e)
            false
        }
    }

    /**
     * Creates it on the server, and gives its row the real id.
     *
     * @param isRetry it may have got there before, without an answer.
     */
    suspend fun create(labelId: Int, isRetry: Boolean = false) = boardRepository.oneLabelAtATime {
        // As it is now: it may have gone up, or have been deleted, while this one was waiting.
        val label = boardRepository.getPendingCreateLabels().firstOrNull { it.id == labelId } ?: return@oneLabelAtATime
        val created = try {
            deckApi.createLabel(boardId = label.boardId, title = label.title, color = label.color).toDomain()
        } catch (e: HttpException) {
            // The name of a label is unique in its board: the one that has it is this one, made in a request that
            // did not get the answer, or one that does the same.
            if (!isRetry || e.statusCode != 400) throw e
            serverLabels(label.boardId).firstOrNull { it.title == label.title } ?: throw e
        }
        boardRepository.labelUploaded(sent = label, saved = created)
    }

    /**
     * @param undo leaves the label without the change that somebody is waiting for. What was left for later is left as
     *   the server has it.
     * @return why the server refuses it, once that is done.
     */
    suspend fun change(labelId: Int, undo: (suspend () -> Unit)? = null): HttpException? {
        var refusal: HttpException? = null
        boardRepository.oneLabelAtATime {
            val label = boardRepository.getPendingUpdateLabels().firstOrNull { it.id == labelId }
                ?: return@oneLabelAtATime
            try {
                val saved = deckApi.updateLabel(label.boardId, label.id, title = label.title, color = label.color)
                boardRepository.labelUploaded(sent = label, saved = saved.toDomain())
            } catch (e: HttpException) {
                if (!e.isServerRejection()) throw e
                logger.w(e) { "The server refuses the change of label ${label.id}" }
                if (undo != null) undo() else takeFromServer(label)
                refusal = e
            }
        }
        return refusal
    }

    /** Somebody deleted it, or gave its new name to another one. */
    private suspend fun takeFromServer(label: Label) {
        val current = try {
            serverLabels(label.boardId).firstOrNull { it.id == label.id }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Could not read the labels of board ${label.boardId}" }
            return
        }
        if (current == null) boardRepository.deletePendingLabel(label.id)
        else boardRepository.takeLabelOfServer(label, current)
    }

    /** @return why the server refuses it. The label is still marked: what to do then depends on who asks. */
    suspend fun delete(labelId: Int): HttpException? {
        var refusal: HttpException? = null
        boardRepository.oneLabelAtATime {
            val label = boardRepository.getPendingDeleteLabels().firstOrNull { it.id == labelId }
                ?: return@oneLabelAtATime
            try {
                deckApi.deleteLabel(boardId = label.boardId, labelId = label.id)
            } catch (e: HttpException) {
                if (e.isAuthorizationFailure()) refusal = e
                // It is not there any more.
                else if (e.statusCode != 404) throw e
            }
            if (refusal == null) boardRepository.deletePendingLabel(label.id)
        }
        return refusal
    }

    private suspend fun serverLabels(boardId: Int): List<Label> = deckApi.getBoard(boardId).toDomain().labels
}
