package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

/**
 * Uploads who each card was assigned to or taken from. The repository uploads with it what has just been done, one by
 * one, and the queue what was left for later: there the result is how many went up.
 *
 * Each function returns why the server does not accept it, once the card is as it is there, or null if all went well.
 * Any other failure is thrown, and it is still waiting.
 */
internal class DeckAssignmentsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) {
    private val logger = Logger.withTag("DeckAssignmentsUpload")

    suspend fun upload(): Int =
        cardRepository.getPendingAssignUsers().count { isDone(it) { assign(it.cardId, it.participant.uid) } } +
            cardRepository.getPendingUnassignUsers().count { isDone(it) { unassign(it.cardId, it.participant.uid) } }

    private suspend fun isDone(user: AssignedUser, upload: suspend () -> Unit): Boolean {
        if (user.cardId < 0) {
            logger.w { "Whoever has card ${user.cardId} waits for it: it has not gone up yet" }
            return false
        }
        return try {
            upload()
            true
        } catch (e: Exception) {
            logger.e("Failed to change who has card ${user.cardId}", e)
            false
        }
    }

    suspend fun assign(cardId: Int, uid: String): HttpException? {
        var refusal: HttpException? = null
        cardRepository.oneUploadAtATime {
            // It may have been undone, or have gone up, while it was waiting.
            if (cardRepository.getPendingAssignUsers().none { it.isOf(cardId, uid) }) return@oneUploadAtATime
            // The server has it already: sending it would only earn a 400.
            if (cardRepository.isUserAssignedOnServer(cardId, uid)) {
                cardRepository.discardPendingAssign(cardId, uid)
                return@oneUploadAtATime
            }
            val stackId = stackRepository.getStackIdForCard(cardId)
            try {
                val assigned = deckApi.assignUser(cardRepository.getBoardIdForStack(stackId), stackId, cardId, uid)
                cardRepository.userAssigned(cardId, assigned.toDomain())
            } catch (e: HttpException) {
                if (!e.isAssignmentRefused()) throw e
                logger.w(e) { "The server refuses to assign someone to card $cardId; dropping it" }
                cardRepository.discardPendingAssign(cardId, uid)
                refusal = e
            }
        }
        return refusal
    }

    suspend fun unassign(cardId: Int, uid: String): HttpException? {
        var refusal: HttpException? = null
        cardRepository.oneUploadAtATime {
            if (cardRepository.getPendingUnassignUsers().none { it.isOf(cardId, uid) }) return@oneUploadAtATime
            val stackId = stackRepository.getStackIdForCard(cardId)
            try {
                deckApi.unassignUser(cardRepository.getBoardIdForStack(stackId), stackId, cardId, uid)
                cardRepository.userUnassigned(cardId, uid)
            } catch (e: HttpException) {
                when {
                    !e.isAssignmentRefused() -> throw e
                    // Without permission that person is still assigned on the server, so they are shown again.
                    e.isAuthorizationFailure() -> {
                        logger.w(e) { "The server refuses to unassign someone from card $cardId" }
                        cardRepository.markAssignedUserAsSynced(cardId, uid)
                        refusal = e
                    }
                    // They were not assigned any more: it is done.
                    else -> cardRepository.userUnassigned(cardId, uid)
                }
            }
        }
        return refusal
    }

    private fun AssignedUser.isOf(cardId: Int, uid: String) = this.cardId == cardId && participant.uid == uid

    /** 400 = that person is not in the board any more; 404 = they were not assigned; 403 = no permission. */
    private fun HttpException.isAssignmentRefused(): Boolean = statusCode in setOf(400, 403, 404)
}
