package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Uploads the labels of the boards, and which card has each one. The result is how many went up. */
internal class DeckLabelsUpload(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) {
    private val logger = Logger.withTag("DeckLabelsUpload")

    suspend fun upload(): Int {
        var synced = 0

        boardRepository.getPendingCreateLabels().forEach { label ->
            try {
                // A negative id here means that the board could not be uploaded either.
                if (label.boardId < 0) {
                     logger.w { "Skipping label sync for board ${label.boardId} (board not synced yet)" }
                     return@forEach
                }

                val created = try {
                    deckApi.createLabel(boardId = label.boardId, title = label.title, color = label.color).toDomain()
                } catch (e: HttpException) {
                    // The name of a label is unique in its board: the one that has it is this one, made in a drain that
                    // did not get the answer, or one that does the same.
                    if (e.statusCode != 400) throw e
                    serverLabels(label.boardId).firstOrNull { it.title == label.title } ?: throw e
                }
                boardRepository.replacePendingLabel(label.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync label ${label.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateLabels().forEach { label ->
            try {
                if (label.boardId < 0) return@forEach
                
                deckApi.updateLabel(
                    boardId = label.boardId,
                    labelId = label.id,
                    title = label.title,
                    color = label.color
                )
                boardRepository.markLabelAsSynced(label.id)
                synced++
            } catch (e: Exception) {
                if (e.isServerRejection()) {
                    logger.w(e) { "The server refuses the change of label ${label.id}; leaving it as it is there" }
                    takeFromServer(label)
                    synced++
                } else {
                    logger.e("Failed to update label ${label.id}", e)
                }
            }
        }

        boardRepository.getPendingDeleteLabels().forEach { label ->
            try {
                if (label.boardId < 0) {
                    // If board is local-only and deleted, we just delete the label locally
                    boardRepository.deletePendingLabel(label.id)
                    synced++
                    return@forEach
                }

                deckApi.deleteLabel(
                    boardId = label.boardId,
                    labelId = label.id
                )
                boardRepository.deletePendingLabel(label.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting label ${label.id} refused by the server, removing it locally" }
                    boardRepository.deletePendingLabel(label.id)
                    boardRepository.clearBoardsCache()
                    synced++
                } else {
                    logger.e("Failed to delete label ${label.id}", e)
                }
            }
        }

        return synced
    }

    private suspend fun serverLabels(boardId: Int): List<Label> = deckApi.getBoard(boardId).toDomain().labels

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
        else boardRepository.replacePendingLabel(label.id, current)
    }

    /**
     * Labels added or removed offline. Same as user assignments: what the server rejects leaves the queue
     * instead of being retried forever.
     */
    suspend fun uploadOnCards(): Int {
        var synced = 0

        cardRepository.getPendingLabelAssignments().forEach { pendingLabel ->
            try {
                if (pendingLabel.cardId < 0 || pendingLabel.labelId < 0) {
                    // One of the two does not exist on the server yet: it has to upload first.
                    logger.w { "Skipping label ${pendingLabel.labelId} of card ${pendingLabel.cardId}: not synced yet" }
                    return@forEach
                }
                val stackId = stackRepository.getStackIdForCard(pendingLabel.cardId)
                deckApi.assignLabel(
                    boardId = cardRepository.getBoardIdForStack(stackId),
                    stackId = stackId,
                    cardId = pendingLabel.cardId,
                    labelId = pendingLabel.labelId
                )
                cardRepository.markCardLabelAsSynced(pendingLabel.cardId, pendingLabel.labelId)
                synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure() || isArchived(pendingLabel.cardId)) {
                    // Shared board without permission, or a card that was archived: the label will never go in. It is
                    // removed from the queue and from the card, instead of retrying it on every sync.
                    logger.w(e) { "Server rejected label ${pendingLabel.labelId}; dropping it" }
                    cardRepository.deletePendingCardLabel(pendingLabel.cardId, pendingLabel.labelId)
                } else {
                    logger.e("Failed to sync label ${pendingLabel.labelId} for card ${pendingLabel.cardId}", e)
                }
            }
        }

        cardRepository.getPendingLabelRemovals().forEach { pendingLabel ->
            try {
                if (pendingLabel.cardId < 0) {
                    cardRepository.deletePendingCardLabel(pendingLabel.cardId, pendingLabel.labelId)
                    synced++
                    return@forEach
                }
                val stackId = stackRepository.getStackIdForCard(pendingLabel.cardId)
                deckApi.removeLabel(
                    boardId = cardRepository.getBoardIdForStack(stackId),
                    stackId = stackId,
                    cardId = pendingLabel.cardId,
                    labelId = pendingLabel.labelId
                )
                cardRepository.deletePendingCardLabel(pendingLabel.cardId, pendingLabel.labelId)
                synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure() || isArchived(pendingLabel.cardId)) {
                    // It cannot be removed: the label is still on the server, so the row goes back to SYNCED and
                    // the card shows it again, which is the truth.
                    logger.w(e) { "Server rejected removing label ${pendingLabel.labelId}; keeping it" }
                    cardRepository.markCardLabelAsSynced(pendingLabel.cardId, pendingLabel.labelId)
                } else {
                    logger.e("Failed to sync label removal ${pendingLabel.labelId} for card ${pendingLabel.cardId}", e)
                }
            }
        }

        return synced
    }

    /** The server answers a 500 to who changes the labels of an archived card, as if it were unwell. */
    private suspend fun isArchived(cardId: Int): Boolean = try {
        val stackId = stackRepository.getStackIdForCard(cardId)
        deckApi.getCard(cardRepository.getBoardIdForStack(stackId), stackId, cardId).archived
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.w(e) { "Could not read card $cardId" }
        false
    }
}
