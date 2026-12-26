package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.PendingCloneOp
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.CancellationException
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Uploads the cards created, changed, deleted or copied offline. The result is how many went up. */
internal class DeckCardsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository
) {
    private val logger = Logger.withTag("DeckCardsUpload")

    suspend fun upload(lists: DeckServerLists): Int {
        releaseCopiesOfNothing(lists)
        return uploadCreated(lists) + uploadChanged(lists)
    }

    // ── Created ──

    private suspend fun uploadCreated(lists: DeckServerLists): Int {
        var synced = 0
        // The one the repository is uploading right now is not ours (see InFlightUploads).
        val pending = cardRepository.getPendingCreateCards()
            .filterNot { InFlightUploads.isInFlight(InFlightUploads.DECK, it.id) }
        if (pending.isEmpty()) return 0
        // Same as with stacks: a POST whose response got lost has a twin on the server.
        val localCardIds = cardRepository.getAllCards().map { it.id }.toSet()
        val adoptedCardIds = mutableSetOf<Int>()

        pending.forEach { listed ->
            // Its list may have been made again for one of the ones before.
            val card = cardRepository.getPendingCreateCards().firstOrNull { it.id == listed.id } ?: return@forEach
            if (card.stackId < 0) {
                logger.w { "Skipping card ${card.id}: its list has not been uploaded yet" }
                return@forEach
            }
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                val stackId = if (lists.isGone(boardId, card.stackId)) {
                    lists.bringBack(boardId, card.stackId)
                } else {
                    card.stackId
                }
                val twin = lists.cardsOf(boardId).firstOrNull {
                    it.id !in localCardIds && it.id !in adoptedCardIds &&
                        it.stackId == stackId && it.saysTheSameAs(card) && !it.isOlderThan(card)
                }
                if (twin != null) {
                    logger.d { "Card ${card.id}: the server already has '${twin.title}' (${twin.id}), adopting it" }
                    adoptedCardIds.add(twin.id)
                }
                val created = twin ?: deckApi.createCard(
                    boardId = boardId,
                    stackId = stackId,
                    title = card.title,
                    type = card.type,
                    description = card.description,
                    order = card.order,
                    duedate = card.duedate
                ).toDomain()
                save(created, of = card)
                synced++
            } catch (e: HttpException) {
                // Whatever the server says, the card stays: it has text that is nowhere else.
                logger.e("Failed to sync card ${card.id} (${e.statusCode})", e)
            } catch (e: Exception) {
                logger.e("Failed to sync card ${card.id}", e)
            }
        }
        return synced
    }

    /**
     * The Deck POST only carries title, type, description, order and due date. The rest of what was done offline on
     * the card (marking it done, archiving it, color, start date) stays in the row and in the queue, and it goes up
     * with the changes in this same drain.
     */
    private suspend fun save(created: Card, of: Card) {
        val left = buildSet {
            // Only one that was there already can have another one.
            if (!isTheSameMoment(of.duedate, created.duedate)) add("duedate")
            if (of.done != null && of.done != created.done) add("done")
            if (of.archived && !created.archived) add("archived")
            if (of.color != null && of.color != created.color) add("color")
            if (of.startdate != null && !isTheSameMoment(of.startdate, created.startdate)) add("startdate")
        }
        cardRepository.replacePendingCard(
            of.id,
            if (left.isEmpty()) created else created.copy(
                duedate = of.duedate,
                done = of.done ?: created.done,
                archived = of.archived || created.archived,
                color = of.color ?: created.color,
                startdate = of.startdate ?: created.startdate
            ),
            sent = of
        )
        if (left.isNotEmpty()) cardRepository.enqueueFields(created.id, left)
    }

    // ── Changed ──

    private suspend fun uploadChanged(lists: DeckServerLists): Int {
        var synced = 0
        cardRepository.getPendingUpdateCards().map { it.id }.forEach { cardId ->
            try {
                // An edit made now would read the card in the middle of this, and one of the two would be lost.
                cardRepository.oneUploadAtATime {
                    // Read again: it may have gone up on its own while the ones before were being uploaded.
                    val card = cardRepository.getPendingUpdateCards().firstOrNull { it.id == cardId }
                    if (card != null && card.stackId < 0) {
                        logger.w { "Skipping card $cardId: the list it was moved to has not been uploaded yet" }
                    } else {
                        if (card != null) uploadChange(card, lists)
                        synced++
                    }
                }
            } catch (e: HttpException) {
                // A 403 can be a loss of write permission on a shared board, and the row carries text the user has
                // just written.
                logger.e("Failed to update card $cardId (${e.statusCode}); keeping it pending", e)
            } catch (e: Exception) {
                logger.e("Failed to update card $cardId", e)
            }
        }
        return synced
    }

    /**
     * The PUT replaces the whole card, so the server copy is resent and only what the user touched here is
     * overwritten: uploading the whole local row would erase what had been changed from the web. Without a record of
     * what was touched, the local one is uploaded. If the server copy cannot be read, the card waits for the next
     * drain.
     */
    private suspend fun uploadChange(card: Card, lists: DeckServerLists) {
        val boardId = cardRepository.getBoardIdForStack(card.stackId)
        val touched = cardRepository.getPendingUpdateFields(card.id)
        val server = if (touched.isEmpty()) null else readFromServer(boardId, card, lists)
        val hasText = touched.isEmpty() || "title" in touched || "description" in touched

        val stackId = if (touched.isEmpty()) card.stackId else listFor(boardId, card, server, "order" in touched, lists)
            ?: if (hasText) lists.bringBack(boardId, card.stackId) else null
        // Somebody deleted it, and nothing was written here that is worth bringing it back.
        if (stackId == null || (server == null && !hasText)) {
            logger.d { "Card ${card.id} was deleted elsewhere, and only its state was changed here" }
            cardRepository.deletePendingCard(card.id)
            return
        }

        fun <T> mineOr(field: String, mine: T, theirs: T): T =
            if (server == null || field in touched) mine else theirs
        suspend fun put(archived: Boolean?) = deckApi.updateCard(
            boardId = boardId,
            stackId = stackId,
            cardId = card.id,
            title = mineOr("title", card.title, server?.title ?: card.title),
            description = mineOr("description", card.description, server?.description),
            type = card.type,
            owner = card.owner,
            order = mineOr("order", card.order, server?.order ?: card.order),
            duedate = mineOr("duedate", card.duedate, server?.duedate),
            archived = archived,
            done = mineOr("done", card.done, server?.done),
            color = mineOr("color", card.color, server?.color),
            startdate = mineOr("startdate", card.startdate, server?.startdate)
        ).toDomain()

        // The server refuses to archive what is archived, and leaves it as it is if nothing is said. How one that was
        // deleted is, it only says when it comes back.
        val saved = when {
            touched.isEmpty() -> put(card.archived)
            "archived" !in touched -> put(null)
            server != null -> put(card.archived.takeIf { it != server.archived })
            else -> put(null).let { if (it.archived == card.archived) it else put(card.archived) }
        }
        cardRepository.cardUploaded(sent = card, saved = saved)
    }

    /** `null` = it was deleted. Deck answers the same to who has no permission, but then the board cannot be read. */
    private suspend fun readFromServer(boardId: Int, card: Card, lists: DeckServerLists): Card? = try {
        deckApi.getCard(boardId, card.stackId, card.id).toDomain()
    } catch (e: HttpException) {
        if (e.statusCode !in setOf(403, 404) || !lists.canRead(boardId)) throw e
        null
    }

    /**
     * The PUT also moves the card to the list it is sent to, so it is the one where the server has it unless it was
     * moved here. `null` = all the ones it could go to have been deleted.
     */
    private suspend fun listFor(
        boardId: Int,
        card: Card,
        server: Card?,
        movedHere: Boolean,
        lists: DeckServerLists
    ): Int? = listOfNotNull(card.stackId.takeIf { movedHere }, server?.stackId, card.stackId)
        .firstOrNull { !lists.isGone(boardId, it) }

    // ── Deleted ──

    /** Before the lists: a card that was in one that is deleted too may be in another one on the server. */
    suspend fun uploadDeleted(): Int {
        var synced = 0
        val pending = cardRepository.getPendingDeleteCards()
            .filterNot { InFlightUploads.isInFlight(InFlightUploads.DECK, it.id) }
        pending.forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                cardRepository.oneUploadAtATime {
                    deckApi.deleteCard(
                        boardId = boardId,
                        stackId = card.stackId,
                        cardId = card.id
                    )
                }
                cardRepository.deletePendingCard(card.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting card ${card.id} refused by the server, removing it locally" }
                    cardRepository.deletePendingCard(card.id)
                    cardRepository.findBoardIdOfStack(card.stackId)?.let { stackRepository.clearStacksCache(it) }
                    synced++
                } else {
                    logger.e("Failed to delete card ${card.id}", e)
                }
            }
        }
        return synced
    }

    // ── Copied ──

    /** If there is nothing to copy any more, or nowhere to, what it says is here: it goes up as one more card. */
    private suspend fun releaseCopiesOfNothing(lists: DeckServerLists) {
        val pending = cardRepository.getPendingCloneOps()
            .filterNot { InFlightUploads.isInFlight(InFlightUploads.DECK, it.tempCardId) }
        if (pending.isEmpty()) return
        val here = cardRepository.getAllCards().map { it.id }.toSet()
        pending.map { it.toWhereItIsNow() }.forEach { op ->
            try {
                val isNowhere = op.sourceCardId < 0 && op.sourceCardId !in here
                if (isNowhere || (op.targetStackId > 0 && lists.isGone(op.targetBoardId, op.targetStackId))) {
                    logger.d { "Copy ${op.tempCardId} goes up on its own" }
                    cardRepository.copyBecomesNewCard(op.tempCardId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.w(e) { "It is not known where copy ${op.tempCardId} goes" }
            }
        }
    }

    /**
     * Drain queued offline copy-card-to-board operations. Each bridge row is replayed against the
     * server (clone + due-date restore + assignee persist) by the repository, which reconciles the
     * optimistic placeholder with the real cloned card. Runs after [upload] so a source
     * card created offline in the same pass already has its real server id.
     */
    suspend fun uploadCopies(lists: DeckServerLists): Int {
        var synced = 0
        val adoptedCardIds = mutableSetOf<Int>()
        cardRepository.getPendingCloneOps().map { it.toWhereItIsNow() }.forEach { op ->
            try {
                if (uploadCopy(op, lists, adoptedCardIds)) synced++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e("Failed to drain pending clone ${op.tempCardId}", e)
                if (e.isServerRejection()) when (isGone(op.sourceCardId, op.targetBoardId, lists)) {
                    true -> cardRepository.copyBecomesNewCard(op.tempCardId)
                    // This account cannot write there: it will never be copied.
                    false -> cardRepository.discardPendingClone(op.tempCardId)
                    null -> Unit
                }
            }
        }
        return synced
    }

    private suspend fun uploadCopy(op: PendingCloneOp, lists: DeckServerLists, adopted: MutableSet<Int>): Boolean {
        // Defer until the source card and target stack exist on the server: a card or stack
        // created offline still carries a negative temporary id (replacePendingCard repoints
        // the bridge row's sourceCardId once the source create is reconciled).
        if (op.targetStackId < 0) {
            logger.d { "Deferring clone temp ${op.tempCardId}: its list is not synced yet" }
            return false
        }
        if (op.sourceCardId < 0) {
            logger.d { "Deferring clone temp ${op.tempCardId}: its card is not synced yet" }
            return false
        }
        // The one the repository is copying right now is not ours (see InFlightUploads).
        if (InFlightUploads.isInFlight(InFlightUploads.DECK, op.tempCardId)) return false
        val twin = copyAlreadyMade(op, lists, adopted)?.also { adopted += it.id }
        cardRepository.executePendingClone(op, twin).getOrThrow()
        return true
    }

    /**
     * The server answers the same to who cannot write in the board, so it is asked if it can be read. `null` = it does
     * not say.
     */
    private suspend fun isGone(cardId: Int, boardId: Int, lists: DeckServerLists): Boolean? = try {
        val stackId = stackRepository.getStackIdForCard(cardId)
        deckApi.getCard(cardRepository.getBoardIdForStack(stackId), stackId, cardId)
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        if (e.isDeleteRefused()) lists.canRead(boardId) else null
    } catch (e: IllegalStateException) {
        // It is not here either.
        true
    } catch (e: Exception) {
        logger.w(e) { "It is not known if card $cardId is still there" }
        null
    }

    /** The list may have got its real id since it was copied, and the copy may have been moved. */
    private suspend fun PendingCloneOp.toWhereItIsNow(): PendingCloneOp {
        val placeholder = cardRepository.getAllCards().firstOrNull { it.id == tempCardId } ?: return this
        val boardId = cardRepository.findBoardIdOfStack(placeholder.stackId) ?: return this
        return copy(targetStackId = placeholder.stackId, targetBoardId = boardId)
    }

    /** The copy that the server made in a drain that did not get the answer. */
    private suspend fun copyAlreadyMade(op: PendingCloneOp, lists: DeckServerLists, adopted: Set<Int>): Card? {
        val here = cardRepository.getAllCards()
        val placeholder = here.firstOrNull { it.id == op.tempCardId } ?: return null
        val known = here.map { it.id }.toSet()
        val there = lists.cardsOf(op.targetBoardId)
        // The server copied the card as it had it, which may not be how it was seen here.
        val source = there.firstOrNull { it.id == op.sourceCardId }
        return there.firstOrNull {
            it.id !in known && it.id !in adopted && it.stackId == op.targetStackId && !it.isOlderThan(placeholder) &&
                (it.saysTheSameAs(placeholder) || (source != null && it.saysTheSameAs(source)))
        }
    }

    /** One that was there before cannot be it. The clocks may not be on time, so there is room. */
    private fun Card.isOlderThan(made: Card): Boolean = createdAt < made.createdAt - CLOCKS_APART

    private fun Card.saysTheSameAs(other: Card): Boolean =
        title == other.title && description.orEmpty() == other.description.orEmpty()

    private companion object {
        /** In seconds. */
        const val CLOCKS_APART = 600
    }
}

/** The server writes the dates that it is given in its own way: `Z` comes back as `+00:00`. */
@OptIn(ExperimentalTime::class)
private fun isTheSameMoment(one: String?, other: String?): Boolean {
    if (one == other) return true
    val moment = Instant.parseOrNull(one ?: return false) ?: return false
    return moment == Instant.parseOrNull(other ?: return false)
}
