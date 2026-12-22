package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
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

                val createdDTO = deckApi.createLabel(
                    boardId = label.boardId,
                    title = label.title,
                    color = label.color
                )
                val created = createdDTO.toDomain()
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
                logger.e("Failed to update label ${label.id}", e)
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

    /**
     * Labels added or removed offline. Same as user assignments: what the server rejects leaves the queue
     * instead of being retried forever.
     */
    suspend fun uploadOnCards(): Int {
        var synced = 0

        cardRepository.getPendingLabelAssignments().forEach { pendingLabel ->
            try {
                if (pendingLabel.cardId < 0) {
                    // The card does not exist on the server yet: it has to upload first.
                    logger.w { "Skipping label sync for card ${pendingLabel.cardId} (card not synced yet)" }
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
                if (e.isAuthorizationFailure()) {
                    // Shared board without permission: the label will never go in. It is removed from the queue and
                    // from the card, instead of retrying it on every sync.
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
                if (e.isAuthorizationFailure()) {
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
}
