package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure

/** Uploads who each card was assigned to or taken from offline. The result is how many went up. */
internal class DeckAssignmentsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) {
    private val logger = Logger.withTag("DeckAssignmentsUpload")

    suspend fun upload(): Int {
        var synced = 0

        // Sync pending user assignments
        cardRepository.getPendingAssignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    logger.w { "Skipping assigned user sync for card ${assignedUser.cardId} (card not synced yet)" }
                    return@forEach
                }

                // Already assigned on the server (there is a SYNCED row for the same card and user): sending it
                // would only earn a 400, so the queue copy is thrown away and nothing else.
                if (cardRepository.isUserAssignedOnServer(assignedUser.cardId, assignedUser.participant.uid)) {
                    cardRepository.discardPendingAssign(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                    return@forEach
                }

                val boardId = cardRepository.getBoardIdForStack(
                    stackRepository.getStackIdForCard(assignedUser.cardId)
                )
                val stackId = stackRepository.getStackIdForCard(assignedUser.cardId)

                deckApi.assignUser(
                    boardId = boardId,
                    stackId = stackId,
                    cardId = assignedUser.cardId,
                    userId = assignedUser.participant.uid
                )
                cardRepository.markAssignedUserAsSynced(assignedUser.cardId, assignedUser.participant.uid)
                synced++
            } catch (e: Exception) {
                if (e.isAssignmentRefused()) {
                    logger.w(e) { "The server refuses to assign someone to card ${assignedUser.cardId}; dropping it" }
                    cardRepository.discardPendingAssign(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                } else {
                    logger.e("Failed to assign someone to card ${assignedUser.cardId}", e)
                }
            }
        }

        // Sync pending user unassignments
        cardRepository.getPendingUnassignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    // If card is local-only, just delete locally
                    cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                    return@forEach
                }

                val boardId = cardRepository.getBoardIdForStack(
                    stackRepository.getStackIdForCard(assignedUser.cardId)
                )
                val stackId = stackRepository.getStackIdForCard(assignedUser.cardId)

                deckApi.unassignUser(
                    boardId = boardId,
                    stackId = stackId,
                    cardId = assignedUser.cardId,
                    userId = assignedUser.participant.uid
                )
                cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                synced++
            } catch (e: Exception) {
                when {
                    !e.isAssignmentRefused() ->
                        logger.e("Failed to unassign someone from card ${assignedUser.cardId}", e)
                    // Without permission that person is still assigned on the server, so they are shown again.
                    e.isAuthorizationFailure() -> {
                        logger.w(e) { "The server refuses to unassign someone from card ${assignedUser.cardId}" }
                        cardRepository.markAssignedUserAsSynced(assignedUser.cardId, assignedUser.participant.uid)
                        synced++
                    }
                    // They were not assigned any more: it is done.
                    else -> {
                        cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                        synced++
                    }
                }
            }
        }

        return synced
    }

    /** 400 = that person is not in the board any more; 404 = they were not assigned; 403 = no permission. */
    private fun Throwable.isAssignmentRefused(): Boolean =
        this is HttpException && statusCode in setOf(400, 403, 404)
}
