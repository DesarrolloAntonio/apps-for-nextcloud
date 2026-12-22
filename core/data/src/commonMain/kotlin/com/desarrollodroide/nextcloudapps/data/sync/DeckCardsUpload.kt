package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.map

/** Uploads the cards created, changed, deleted or copied offline. The result is how many went up. */
internal class DeckCardsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) {
    private val logger = Logger.withTag("DeckCardsUpload")

    suspend fun upload(): Int {
        var synced = 0

        // The one the repository is uploading right now is not ours (see InFlightUploads).
        val pendingCreateCards = cardRepository.getPendingCreateCards()
            .filterNot { InFlightUploads.isInFlight(InFlightUploads.DECK, it.id) }
        // Same as with stacks: a POST whose response got lost has a twin on the server. Here the server does
        // have to be asked, because the board list does not carry the cards — but only if something is pending,
        // and once per board.
        val localCardIds = if (pendingCreateCards.isEmpty()) {
            emptySet()
        } else {
            cardRepository.getAllCards().map { it.id }.toSet()
        }
        val serverCardsByBoard = mutableMapOf<Int, List<Card>>()
        val adoptedCardIds = mutableSetOf<Int>()

        pendingCreateCards.forEach { card ->
            if (card.stackId < 0) {
                logger.w { "Skipping card ${card.id}: its list has not been uploaded yet" }
                return@forEach
            }
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                val serverCards = serverCardsByBoard.getOrPut(boardId) {
                    try {
                        deckApi.getStacks(boardId = boardId, ifNoneMatch = null)
                            .stacks.flatMap { it.toDomain().cards }
                    } catch (e: Exception) {
                        logger.w(e) { "Could not read board $boardId to deduplicate; creating without adoption" }
                        emptyList()
                    }
                }
                val twin = serverCards.firstOrNull {
                    it.id !in localCardIds && it.id !in adoptedCardIds &&
                        it.stackId == card.stackId &&
                        it.title == card.title &&
                        it.description == card.description
                }
                if (twin != null) {
                    logger.d { "Card ${card.id}: the server already has '${twin.title}' (${twin.id}), adopting it" }
                    adoptedCardIds.add(twin.id)
                }
                val created = twin ?: deckApi.createCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    title = card.title,
                    type = card.type,
                    description = card.description,
                    order = card.order,
                    duedate = card.duedate
                ).toDomain()
                // The Deck POST only carries title, type, description, order and due date. The rest of what was
                // done offline on the card (marking it done, archiving it, color, start date) stays in the row
                // and in the queue, and the UPDATE branch below sends it in this same drain.
                val pendingFieldSet = buildSet {
                    if (card.done != null && card.done != created.done) add("done")
                    if (card.archived && !created.archived) add("archived")
                    if (card.color != null && card.color != created.color) add("color")
                    if (card.startdate != null && card.startdate != created.startdate) add("startdate")
                }
                cardRepository.replacePendingCard(
                    card.id,
                    if (pendingFieldSet.isEmpty()) created else created.copy(
                        done = card.done ?: created.done,
                        archived = card.archived || created.archived,
                        color = card.color ?: created.color,
                        startdate = card.startdate ?: created.startdate
                    ),
                    sent = card
                )
                if (pendingFieldSet.isNotEmpty()) cardRepository.enqueueFields(created.id, pendingFieldSet)
                synced++
            } catch (e: HttpException) {
                // For CREATE operations, only delete if 404 (stack definitely doesn't exist)
                // Keep the card for 403 (might be temporary permission issue) so user can retry
                if (e.statusCode == 404) {
                    logger.d { "Cannot create card ${card.id} - stack doesn't exist (404), removing pending card" }
                    cardRepository.deletePendingCard(card.id)
                } else {
                    logger.e("Failed to sync card ${card.id} (${e.statusCode})", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to sync card ${card.id}", e)
            }
        }

        cardRepository.getPendingUpdateCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                // The PUT replaces the whole card, so the server copy is resent and only what the user touched
                // here is overwritten: uploading the whole local row would erase what had been changed from the
                // web. Without a record of what was touched, the local one is uploaded. If the server copy cannot be
                // read, the card waits for the next drain.
                val touchedFields = cardRepository.getPendingUpdateFields(card.id)
                val serverCard = if (touchedFields.isEmpty()) null else {
                    deckApi.getCard(boardId, card.stackId, card.id).toDomain()
                }
                fun <T> theirsOrMine(fieldName: String, mine: T, theirs: T): T =
                    if (serverCard == null || fieldName in touchedFields) mine else theirs
                deckApi.updateCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id,
                    title = theirsOrMine("title", card.title, serverCard?.title ?: card.title),
                    description = theirsOrMine(
                        "description", card.description, serverCard?.description ?: card.description
                    ),
                    type = card.type,
                    owner = card.owner,
                    order = theirsOrMine("order", card.order, serverCard?.order ?: card.order),
                    duedate = theirsOrMine("duedate", card.duedate, serverCard?.duedate),
                    archived = theirsOrMine("archived", card.archived, serverCard?.archived ?: card.archived),
                    done = theirsOrMine("done", card.done, serverCard?.done),
                    color = theirsOrMine("color", card.color, serverCard?.color),
                    startdate = theirsOrMine("startdate", card.startdate, serverCard?.startdate)
                )
                cardRepository.markCardAsSynced(card.id)
                synced++
            } catch (e: HttpException) {
                // ONLY a 404 deletes. A 403 can be a loss of write permission on a shared board, and the row
                // carries text the user has just written. If the card really is gone, the next refresh will
                // remove it; lost text does not come back.
                if (e.statusCode == 404) {
                    logger.d { "Card ${card.id} no longer exists on server (404), removing locally" }
                    cardRepository.deletePendingCard(card.id)
                } else {
                    logger.e("Failed to update card ${card.id} (${e.statusCode}); keeping it pending", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to update card ${card.id}", e)
            }
        }

        cardRepository.getPendingDeleteCards().forEach { card ->
            val boardId = cardRepository.getBoardIdForStack(card.stackId)
            try {
                deckApi.deleteCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id
                )
                cardRepository.deletePendingCard(card.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting card ${card.id} refused by the server, removing it locally" }
                    cardRepository.deletePendingCard(card.id)
                    stackRepository.clearStacksCache(boardId)
                    synced++
                } else {
                    logger.e("Failed to delete card ${card.id}", e)
                }
            }
        }

        return synced
    }

    /**
     * Drain queued offline copy-card-to-board operations. Each bridge row is replayed against the
     * server (clone + due-date restore + assignee persist) by the repository, which reconciles the
     * optimistic placeholder with the real cloned card. Runs after [syncPendingCards] so a source
     * card created offline in the same pass already has its real server id.
     */
    suspend fun uploadCopies(): Int {
        var synced = 0
        cardRepository.getPendingCloneOps().forEach { op ->
            // Defer until the source card and target stack exist on the server: a card or stack
            // created offline still carries a negative temporary id (replacePendingCard repoints
            // the bridge row's sourceCardId once the source create is reconciled).
            if (op.sourceCardId < 0 || op.targetStackId < 0) {
                logger.d { "Deferring clone temp ${op.tempCardId}: source/target not yet synced" }
                return@forEach
            }
            // The one the repository is copying right now is not ours (see InFlightUploads).
            if (InFlightUploads.isInFlight(InFlightUploads.DECK, op.tempCardId)) return@forEach
            cardRepository.executePendingClone(op)
                .onSuccess { synced++ }
                .onFailure { logger.e("Failed to drain pending clone ${op.tempCardId}", it) }
        }
        return synced
    }
}
