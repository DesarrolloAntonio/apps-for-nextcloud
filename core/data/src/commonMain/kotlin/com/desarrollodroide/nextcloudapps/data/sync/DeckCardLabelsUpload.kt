package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import kotlinx.coroutines.CancellationException

/**
 * Uploads the labels put on the cards or taken off them. The repository uploads with it what has just been done, one by
 * one, and the queue what was left for later: there the result is how many went up.
 *
 * Each function returns why the server does not accept it, once the card is as it is there, or null if all went well.
 * Any other failure is thrown, and it is still waiting.
 */
internal class DeckCardLabelsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) {
    private val logger = Logger.withTag("DeckCardLabelsUpload")

    suspend fun upload(): Int =
        cardRepository.getPendingLabelAssignments().count { isDone(it) { put(it.cardId, it.labelId) } } +
            cardRepository.getPendingLabelRemovals().count { isDone(it) { takeOff(it.cardId, it.labelId) } }

    private suspend fun isDone(label: PendingCardLabel, upload: suspend () -> HttpException?): Boolean {
        if (label.cardId < 0 || label.labelId < 0) {
            logger.w { "Label ${label.labelId} of card ${label.cardId} waits: one of the two has not gone up yet" }
            return false
        }
        return try {
            upload() == null
        } catch (e: Exception) {
            logger.e("Failed to sync label ${label.labelId} of card ${label.cardId}", e)
            false
        }
    }

    suspend fun put(cardId: Int, labelId: Int): HttpException? {
        var refusal: HttpException? = null
        cardRepository.oneUploadAtATime {
            // It may have been undone, or have gone up, while it was waiting.
            if (cardRepository.getPendingLabelAssignments().none { it.isOf(cardId, labelId) }) return@oneUploadAtATime
            val stackId = stackRepository.getStackIdForCard(cardId)
            try {
                deckApi.assignLabel(cardRepository.getBoardIdForStack(stackId), stackId, cardId, labelId)
                cardRepository.cardLabelPut(cardId, labelId)
            } catch (e: HttpException) {
                if (!isRefused(e, cardId)) throw e
                // Shared board without permission, or a card that was archived: the label will never go in. It is
                // removed from the queue and from the card, instead of retrying it on every sync.
                logger.w(e) { "Server rejected label $labelId; dropping it" }
                cardRepository.deletePendingCardLabel(cardId, labelId)
                refusal = e
            }
        }
        return refusal
    }

    suspend fun takeOff(cardId: Int, labelId: Int): HttpException? {
        var refusal: HttpException? = null
        cardRepository.oneUploadAtATime {
            if (cardRepository.getPendingLabelRemovals().none { it.isOf(cardId, labelId) }) return@oneUploadAtATime
            val stackId = stackRepository.getStackIdForCard(cardId)
            try {
                deckApi.removeLabel(cardRepository.getBoardIdForStack(stackId), stackId, cardId, labelId)
                cardRepository.cardLabelTakenOff(cardId, labelId)
            } catch (e: HttpException) {
                if (!isRefused(e, cardId)) throw e
                // It cannot be removed: the label is still on the server, so the row goes back to SYNCED and
                // the card shows it again, which is the truth.
                logger.w(e) { "Server rejected removing label $labelId; keeping it" }
                cardRepository.markCardLabelAsSynced(cardId, labelId)
                refusal = e
            }
        }
        return refusal
    }

    private fun PendingCardLabel.isOf(cardId: Int, labelId: Int) = this.cardId == cardId && this.labelId == labelId

    /** The server answers a 500 to who changes the labels of an archived card, as if it were unwell. */
    private suspend fun isRefused(error: HttpException, cardId: Int): Boolean =
        error.isAuthorizationFailure() || (error.statusCode == 500 && isArchived(cardId))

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
