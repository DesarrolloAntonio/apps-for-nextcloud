package com.desarrollodroide.nextcloudapps.data.repository.deck.card

import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldSet
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldsAfter
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.share.appendShared
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.PendingCloneOp
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.orElse
import com.desarrollodroide.nextcloudapps.model.deck.orNull
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class CardRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) },
    /** In seconds. */
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : CardRepository {

    private val logger = Logger.withTag("CardRepository")
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()
    private val assignedUserDao = database.assignedUserDao()
    private val pendingCloneOpDao = database.pendingCloneOpDao()
    private val commentDao = database.commentDao()

    /**
     * Deck's PUT replaces the whole card, takes it to the list it is sent to and brings it back if it was deleted. So
     * two changes of the same card cannot overlap, whatever they are.
     */
    private val updateMutex = Mutex()

    /**
     * Saves card-label relationships to the database.
     * This ensures labels are persisted when cards are created or updated.
     */
    private suspend fun saveCardLabelRelations(card: Card, boardId: Int) {
        card.labels?.let { labels ->
            try {
                // Delete + re-insert in one transaction so a mid-way failure
                // can't leave the card with no labels in cache. IGNORE on the
                // label insert avoids CASCADE deletes when it already exists.
                labelDao.replaceCardLabelRelations(
                    cardId = card.id,
                    labels = labels.map { it.toEntity(boardId) },
                    refs = labels.map { CardLabelCrossRef(cardId = card.id, labelId = it.id) }
                )
            } catch (e: Exception) {
                logger.w(e) { "Failed to replace label relations for card ${card.id}" }
            }
        }
    }

    override suspend fun createCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: CreateCardRequest
    ): Result<Card> {
        // Optimistic UI: insert card locally FIRST so it appears immediately
        val currentTime = now()
        val optimisticCard = Card(
            id = TempIds.next(),
            stackId = stackId,
            title = request.title,
            description = request.description,
            type = request.type ?: "plain",
            order = request.order,
            archived = false,
            done = null,
            duedate = request.duedate,
            owner = account.username,
            lastModified = currentTime,
            createdAt = currentTime,
            deletedAt = 0,
            commentsUnread = 0,
            attachmentCount = 0,
            overdue = 0,
            etag = null,
            labels = null,
            assignedUsers = null,
            attachments = null
        )
        // The mark is set BEFORE inserting the row and kept until it has its real id: in that gap the
        // queue drain would take it for pending and upload it again (see InFlightUploads).
        return InFlightUploads.track(InFlightUploads.DECK, optimisticCard.id) {
            createCardOnline(boardId, stackId, request, optimisticCard)
        }
    }

    private suspend fun createCardOnline(
        boardId: Int,
        stackId: Int,
        request: CreateCardRequest,
        optimisticCard: Card
    ): Result<Card> {
        val optimisticEntity = optimisticCard.toEntity().copy(syncStatus = SyncStatus.PENDING_CREATE)
        cardDao.insertCard(optimisticEntity)
        logger.d { "📝 Optimistic card created locally: ${optimisticCard.id} (${request.title})" }

        // The server does not know the list yet, and it would answer the same 403 as to someone without permission.
        // The queue uploads the card behind it.
        if (stackId < 0) return Result.success(optimisticCard)

        return try {
            val card = deckApi.createCard(
                boardId = boardId,
                stackId = stackId,
                title = request.title,
                type = request.type ?: "plain",
                description = request.description,
                order = request.order,
                duedate = request.duedate
            )

            val domainCard = card.toDomain()
            replacePendingCard(optimisticCard.id, domainCard, sent = optimisticCard)

            logger.d { "✅ Card synced: ${optimisticCard.id} → ${domainCard.id}" }
            Result.success(domainCard)
        } catch (e: Exception) {
            // A 403 is not being offline: on a read-only shared board it will always say no. The optimistic
            // card is thrown away and the failure is returned.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server refuses to create the card on board $boardId" }
                cardDao.deleteCardById(optimisticCard.id)
                return Result.failure(e)
            }
            logger.w(e) { "Failed to create card online, keeping local optimistic card as pending" }
            // Optimistic card is already in DB with PENDING_CREATE status
            Result.success(optimisticCard)
        }
    }

    override suspend fun cloneCard(
        account: NextcloudAccount,
        targetBoardId: Int,
        targetStackId: Int,
        cardId: Int
    ): Result<Card> {
        // Optimistic, offline-first copy (mirrors createCard): drop a placeholder card into the
        // target stack right away so the copy shows up immediately — including the due date, which
        // the server's native clone endpoint drops. The real POST /cards/{id}/clone runs inline
        // when online; otherwise DeckSyncManager drains it on reconnect. A bridge row in
        // pending_clone_ops links the placeholder to its source so the sync can reconcile the
        // temporary id with the real cloned card.
        val source = cardDao.getCardById(cardId)?.toDomain()
        val copiedAt = now()
        val tempId = TempIds.next()
        val optimisticCard = Card(
            id = tempId,
            stackId = targetStackId,
            title = source?.title ?: "",
            description = source?.description,
            type = source?.type ?: "plain",
            order = source?.order ?: 0,
            archived = false,
            done = null,
            duedate = source?.duedate,
            owner = account.username,
            lastModified = copiedAt,
            createdAt = copiedAt,
            deletedAt = 0,
            commentsUnread = 0,
            attachmentCount = 0,
            overdue = 0,
            etag = null,
            labels = null,
            assignedUsers = null,
            attachments = null
        )
        val op = PendingCloneOp(
            tempCardId = tempId,
            sourceCardId = cardId,
            targetBoardId = targetBoardId,
            targetStackId = targetStackId,
            restoreDuedate = source?.duedate
        )
        // The mark is set before the queue has it: a drain that runs in between would copy the card again.
        return InFlightUploads.track(InFlightUploads.DECK, tempId) { cloneCardOnline(op, optimisticCard) }
    }

    private suspend fun cloneCardOnline(op: PendingCloneOp, optimisticCard: Card): Result<Card> {
        val cardId = op.sourceCardId
        val targetStackId = op.targetStackId
        val tempId = op.tempCardId
        cardDao.insertCard(optimisticCard.toEntity().copy(syncStatus = SyncStatus.PENDING_CLONE))
        pendingCloneOpDao.insert(op.toEntity())
        logger.d { "📝 Optimistic clone of $cardId → temp $tempId (stack $targetStackId)" }

        // The server cannot copy a card, or copy into a list, that it does not know yet: the queue will do it
        // once they are uploaded.
        if (cardId < 0 || targetStackId < 0) return Result.success(optimisticCard)

        return try {
            Result.success(executeClone(op))
        } catch (e: Exception) {
            // Without permission on the target board it will never work: no placeholder is left behind.
            if (e.isServerRejection()) {
                logger.w(e) { "The server refuses to copy card $cardId to board ${op.targetBoardId}" }
                discardPendingClone(tempId)
                return Result.failure(e)
            }
            logger.w(e) { "Clone of $cardId deferred (offline); kept temp $tempId as PENDING_CLONE" }
            Result.success(optimisticCard)
        }
    }

    /**
     * Run the server clone for [op], reconcile the local placeholder with the real card and persist the assignees the
     * server attached (those with target-board access). Throws if the copy could not be made, so callers can leave
     * the placeholder pending. Shared by the inline [cloneCard] path and the DeckSyncManager drain.
     */
    private suspend fun executeClone(op: PendingCloneOp, made: Card? = null): Card {
        val serverClone = made ?: deckApi.cloneCard(
            cardId = op.sourceCardId,
            targetStackId = op.targetStackId
        ).toDomain()
        // The server copies the card as it has it. What was written in it here and has not got there goes in the copy.
        val source = cardDao.getCardById(op.sourceCardId)?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
        val written = source?.pendingFieldSet().orEmpty().intersect(setOf("title", "description"))
        if (written.isNotEmpty()) {
            cardDao.getCardById(op.tempCardId)?.let {
                cardDao.updateCard(it.copy(pendingFields = it.pendingFieldsWith(written)))
            }
        }
        // The copy already exists, so the operation is over whatever happens below: repeating it would copy the card
        // again. Both at once: without the operation, nobody would replace the placeholder.
        inTransaction {
            pendingCloneOpDao.deleteByTempCardId(op.tempCardId)
            // Replace the optimistic placeholder with the real cloned card (saves its label relations).
            replacePendingCard(op.tempCardId, serverClone)
        }
        serverClone.assignedUsers?.forEach { user ->
            assignedUserDao.insertAssignedUser(user.toEntity(SyncStatus.SYNCED))
        }
        logger.d { "✅ Clone reconciled: temp ${op.tempCardId} → ${serverClone.id}" }
        return restoreWhatTheCloneDropped(op, serverClone, isNew = made == null)
    }

    /**
     * The Deck clone copies neither the due date nor the color nor the start date: they are set with a change of the
     * card. It goes to the queue first, so if it fails the copy is still complete in the end.
     */
    private suspend fun restoreWhatTheCloneDropped(op: PendingCloneOp, serverClone: Card, isNew: Boolean): Card {
        // Read from the source card in Room: it is still there when the queue drains this too.
        val source = cardDao.getCardById(op.sourceCardId)
        val complete = serverClone.copy(
            duedate = op.restoreDuedate ?: serverClone.duedate,
            color = serverClone.color ?: source?.color,
            startdate = serverClone.startdate ?: source?.startdate
        )
        val dropped = buildSet {
            if (complete.duedate != serverClone.duedate) add("duedate")
            if (complete.color != serverClone.color) add("color")
            if (complete.startdate != serverClone.startdate) add("startdate")
        }
        if (dropped.isEmpty()) return serverClone

        val waiting = cardDao.getCardById(serverClone.id)?.takeIf { it.syncStatus != SyncStatus.PENDING_DELETE }
            ?: return complete
        val editedHere = if (waiting.syncStatus == SyncStatus.SYNCED) emptySet() else waiting.pendingFieldSet()
        cardDao.updateCard(
            waiting.copy(
                duedate = if ("duedate" in editedHere) waiting.duedate else complete.duedate,
                color = if ("color" in editedHere) waiting.color else complete.color,
                startdate = if ("startdate" in editedHere) waiting.startdate else complete.startdate,
                syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = waiting.pendingFieldsWith(dropped)
            )
        )
        // It was edited before being copied, or somebody may have changed it since it was made: the queue uploads it
        // over what the server has.
        if (editedHere.isNotEmpty() || !isNew) return complete
        try {
            // Title, description and owner go too: Deck's PUT is a FULL REPLACE, and an omitted field would be RESET.
            // The response is not stored: it comes without labels, and saving it would take the copied ones off.
            deckApi.updateCard(
                boardId = op.targetBoardId,
                stackId = op.targetStackId,
                cardId = serverClone.id,
                title = serverClone.title,
                description = serverClone.description,
                type = serverClone.type,
                owner = serverClone.owner,
                order = null,
                duedate = complete.duedate,
                archived = null,
                done = null,
                color = complete.color,
                startdate = complete.startdate
            )
            if (!isDeletedHere(serverClone.id)) markCardAsSynced(serverClone.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Card ${serverClone.id} was copied without its dates and color; the queue will set them" }
        }
        return complete
    }

    override suspend fun updateCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        request: UpdateCardRequest
    ): Result<Card> = withContext(NonCancellable) {
        // What was typed is not in Room until its turn comes, and whoever leaves the screen meanwhile has saved it.
        updateMutex.withLock { mergeAndUpdateCard(boardId, stackId, cardId, request) }
    }

    private suspend fun mergeAndUpdateCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        request: UpdateCardRequest
    ): Result<Card> {
        // Deck's card PUT is a FULL REPLACE, not a patch (see [Patch]): what is not sent is lost. So we send
        // the cached card's complete current state, with only the caller's patches applied. This is the single
        // merge point — no call site can forget a field.
        val cachedEntity = cardDao.getCardById(cardId)
            ?: return Result.failure(
                IllegalStateException("Cannot update card $cardId: it is not in the local cache")
            )
        val cached = cachedEntity.toDomain()
        // What the queue has not uploaded yet for this card. It goes ON TOP of the server copy; otherwise,
        // marking it done as soon as the network is back would lose a title changed offline.
        // `null` = pending with no record of its fields: the local copy is sent.
        val pendingSet: Set<String>? = if (cachedEntity.syncStatus == SyncStatus.PENDING_UPDATE) {
            cachedEntity.pendingFields?.let { cachedEntity.pendingFieldSet() }
        } else {
            emptySet()
        }
        fun <T> pendingOrServer(fieldName: String, serverValue: T, local: T): T =
            if (pendingSet == null || fieldName in pendingSet) local else serverValue

        return try {
            requireOnServer(cardId)
            // The base of the merge is the card **as it is on the server now**, not the local copy: that one
            // would resend an old description and erase what has been written on the web in the meantime. If it
            // cannot be read, the change is queued.
            val current = deckApi.getCard(boardId = boardId, stackId = stackId, cardId = cardId).toDomain()
            val card = deckApi.updateCard(
                boardId = boardId,
                // The PUT also moves the card to the list it is sent to, and somebody may have moved it.
                stackId = pendingOrServer("order", listOnTheServer(boardId, current, cached), cached.stackId),
                cardId = cardId,
                title = request.title.orElse(pendingOrServer("title", current.title, cached.title)),
                description = request.descriptionOver(
                    pendingOrServer("description", current.description, cached.description)
                ),
                type = current.type,
                // The owner is the CARD's, not the session's: sending the session's would make whoever edits a
                // colleague's card appear as its author, and the original would be lost.
                owner = current.owner,
                order = request.order.orElse(pendingOrServer("order", current.order, cached.order)),
                duedate = request.duedate.orElse(pendingOrServer("duedate", current.duedate, cached.duedate)),
                done = request.done.orElse(pendingOrServer("done", current.done, cached.done)),
                color = request.color.orElse(pendingOrServer("color", current.color, cached.color)),
                startdate = request.startdate.orElse(
                    pendingOrServer("startdate", current.startdate, cached.startdate)
                ),
                // Guarded server-side, so omitting it preserves it. Never auto-fill: sending
                // archived=true for an already-archived card makes the server throw. A pending archive
                // is sent, but only if the server does not have it yet.
                archived = request.archived.orElse(pendingOrServer("archived", current.archived, cached.archived))
                    .takeIf { it != current.archived }
            )

            // Update in database as synced
            val domainCard = card.toDomain()
            val saved = domainCard.toEntity().inAListOfHere(cached.stackId)
            inTransaction {
                cardDao.updateCard(
                    if (isDeletedHere(cardId)) saved.copy(syncStatus = SyncStatus.PENDING_DELETE) else saved
                )
            }

            // Save label relationships
            saveCardLabelRelations(domainCard, boardId)

            Result.success(domainCard)
        } catch (e: Exception) {
            // Not every failure means "I am offline". Queueing something the server REJECTS will not fix it, it
            // only makes the user believe their text is safe.
            if (e.isServerRejection()) {
                logger.w(e) { "The server rejected the update of card $cardId; not queued" }
                return Result.failure(e)
            }

            logger.w(e) { "Failed to update card on server, updating locally" }

            // If network fails, update locally with pending status
            val existingCard = cardDao.getCardById(cardId)
            if (existingCard != null) {
                val currentTime = now()
                val newSyncStatus = existingCard.statusAfterAnEdit()
                // Same merge semantics as the online path: apply the patches on top of the cached
                // row, leave everything else untouched. `type` is never patched.
                // And record WHAT was touched. Deck's PUT replaces the whole card, so when draining the rest
                // has to be resent as it is on the server; otherwise this edit overwrites what was changed
                // elsewhere while there was no network.
                val touchedFields = buildSet {
                    if (request.title is Patch.Set) add("title")
                    if (request.description is Patch.Set || request.appendToDescription != null) add("description")
                    if (request.order is Patch.Set) add("order")
                    if (request.duedate is Patch.Set) add("duedate")
                    if (request.archived is Patch.Set) add("archived")
                    if (request.done is Patch.Set) add("done")
                    if (request.color is Patch.Set) add("color")
                    if (request.startdate is Patch.Set) add("startdate")
                }
                val updatedCard = existingCard.copy(
                    pendingFields = existingCard.pendingFieldsWith(touchedFields),
                    title = request.title.orElse(existingCard.title),
                    description = request.descriptionOver(existingCard.description),
                    order = request.order.orElse(existingCard.order),
                    duedate = request.duedate.orElse(existingCard.duedate),
                    archived = request.archived.orElse(existingCard.archived),
                    done = request.done.orElse(existingCard.done),
                    color = request.color.orElse(existingCard.color),
                    startdate = request.startdate.orElse(existingCard.startdate),
                    syncStatus = newSyncStatus,
                    lastModified = currentTime
                )
                cardDao.updateCard(updatedCard)
                Result.success(updatedCard.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun deleteCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Unit> {
        // A card created offline that has not been uploaded yet does not exist on the server: it is deleted
        // here and that is it.
        if (cardId < 0) {
            cardDao.deleteCardById(cardId)
            pendingCloneOpDao.deleteByTempCardId(cardId)
            return Result.success(Unit)
        }
        // Optimistic UI: mark as PENDING_DELETE locally FIRST so the card disappears
        // immediately from any view that reads via getVisibleCardsByStackId(...) (which
        // filters PENDING_DELETE). Room emits the change → ViewModels re-render instantly.
        val card = cardDao.getCardById(cardId)
        if (card != null) {
            val currentTime = now()
            cardDao.updateCard(
                card.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    lastModified = currentTime
                )
            )
            logger.d { "🗑️ Optimistic delete: card $cardId marked PENDING_DELETE" }
        }

        // The queue would take it for one that was deleted offline, and the second one to get there is refused.
        return InFlightUploads.track(InFlightUploads.DECK, cardId) {
            updateMutex.withLock { deleteCardOnline(boardId, stackId, cardId, before = card) }
        }
    }

    private suspend fun deleteCardOnline(boardId: Int, stackId: Int, cardId: Int, before: CardEntity?): Result<Unit> {
        return try {
            deckApi.deleteCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId
            )

            // Server confirmed → hard-delete from Room
            cardDao.deleteCardById(cardId)
            logger.d { "✅ Card $cardId deleted on server and locally" }
            Result.success(Unit)
        } catch (e: Exception) {
            // A server rejection is NOT "I am offline": the delete is undone and the user is told.
            if (before != null && e.isServerRejection()) {
                logger.w(e) { "The server rejected deleting card $cardId; not queued" }
                cardDao.updateCard(before)
                return Result.failure(e)
            }
            logger.w(e) { "Failed to delete card $cardId on server; staying PENDING_DELETE for SyncManager retry" }
            // Card is already hidden from UI thanks to the optimistic mark above.
            // SyncManager will retry the server delete later.
            if (before != null) {
                Result.success(Unit) // From user perspective, it's deleted
            } else {
                // No local card to fall back to → propagate the error
                Result.failure(e)
            }
        }
    }
    
    override suspend fun reorderCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int
    ): Result<List<Card>> {
        // Optimistic update: move card in Room immediately so UI reflects the change
        val existingCard = cardDao.getCardById(cardId)
        val shiftedCards = mutableListOf<CardEntity>()
        if (existingCard != null) {
            val currentTime = now()
            val newSyncStatus = existingCard.statusAfterAnEdit()

            // Shift orders of other cards in the target stack to make room
            val targetStackCards = cardDao.getCardsByStackId(newStackId)
                .sortedBy { it.order }
                .filter { it.id != cardId }
            targetStackCards.forEachIndexed { index, card ->
                val newOrder = if (index >= order) index + 1 else index
                if (card.order != newOrder) {
                    shiftedCards += card
                    cardDao.updateCard(card.copy(order = newOrder))
                }
            }

            val optimisticCard = existingCard.copy(
                stackId = newStackId,
                order = order,
                // Recorded like any other edit, so the queue uploads the position and nothing else.
                pendingFields = existingCard.pendingFieldsWith(setOf("order")),
                syncStatus = newSyncStatus,
                lastModified = currentTime
            )
            cardDao.updateCard(optimisticCard)
        }

        return updateMutex.withLock {
            reorderCardOnline(boardId, stackId, cardId, order, newStackId, existingCard, shiftedCards)
        }
    }

    /** [before] and [shifted] are the card and the ones that made room for it, as they were. */
    private suspend fun reorderCardOnline(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int,
        before: CardEntity?,
        shifted: List<CardEntity>
    ): Result<List<Card>> {
        return try {
            requireOnServer(cardId)
            val cards = deckApi.reorderCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                order = order,
                newStackId = if (newStackId != stackId) newStackId else null
            )

            // Server responded: update Room with authoritative data
            val domainCards = cards.map { it.toDomain() }
            domainCards.forEach { card ->
                // The reorder returns ALL the cards of the stack, not just the moved one, and
                // `Card.toEntity()` forces SYNCED: the ones with an offline edit are left alone.
                val existing = cardDao.getCardById(card.id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED &&
                    card.id != cardId
                ) {
                    logger.d { "⏭️ Card ${card.id} pending sync; not overwriting on reorder" }
                } else if (existing?.syncStatus == SyncStatus.PENDING_UPDATE) {
                    // The moved card may carry an offline edit and the reorder only uploads the position, so it
                    // takes the server's position, keeps what is pending and stays queued.
                    cardDao.updateCard(card.toEntity().withPendingFieldsFrom(existing, butNotItsPosition = true))
                } else if (existing?.syncStatus == SyncStatus.PENDING_DELETE) {
                    logger.d { "Card ${card.id} was deleted while it was being moved" }
                } else {
                    cardDao.updateCard(card.toEntity())
                }
                // Save label relationships
                saveCardLabelRelations(card, boardId)
            }

            Result.success(domainCards)
        } catch (e: Exception) {
            // Without permission to move the card, the optimistic move is undone.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server refuses to move card $cardId" }
                shifted.forEach { cardDao.updateCard(it) }
                before?.let { cardDao.updateCard(it) }
                return Result.failure(e)
            }
            logger.w(e) { "Failed to reorder card on server, saved locally as pending" }
            // Card already updated locally with PENDING status, just return it
            val localCard = cardDao.getCardById(cardId)
            if (localCard != null) {
                Result.success(listOf(localCard.toDomain()))
            } else {
                Result.failure(e)
            }
        }
    }

    /**
     * The list where the server has the card. One that is not here is new, or it was deleted, and nobody would see the
     * card again in it: then it goes back to the one where it is seen here.
     */
    private suspend fun listOnTheServer(boardId: Int, current: Card, cached: Card): Int {
        if (current.stackId == cached.stackId) return current.stackId
        val list = database.stackDao().getStackById(current.stackId)
        if (list != null) {
            // It goes to one that was deleted here, and that one is going to be deleted there too.
            return if (list.syncStatus == SyncStatus.PENDING_DELETE) cached.stackId else current.stackId
        }
        val isThere = deckApi.getStacks(boardId = boardId, ifNoneMatch = null).stacks.any { it.id == current.stackId }
        return if (isThere) current.stackId else cached.stackId
    }

    /** A list that somebody has just created is not here until the board is downloaded. */
    private suspend fun CardEntity.inAListOfHere(otherwise: Int): CardEntity =
        if (database.stackDao().getStackById(stackId) != null) this else copy(stackId = otherwise)

    /** It can be deleted while the server answers to something else about it, and that is what the user did last. */
    private suspend fun isDeletedHere(cardId: Int): Boolean =
        cardDao.getCardById(cardId)?.syncStatus == SyncStatus.PENDING_DELETE

    /** One that is not on the server yet still has to be created there, or copied. And a deleted one is still deleted. */
    private fun CardEntity.statusAfterAnEdit(): SyncStatus = when (syncStatus) {
        SyncStatus.PENDING_CREATE, SyncStatus.PENDING_CLONE, SyncStatus.PENDING_DELETE -> syncStatus
        else -> SyncStatus.PENDING_UPDATE
    }

    /** The description that [this] leaves over [current]. */
    private fun UpdateCardRequest.descriptionOver(current: String?): String? {
        val description = description.orElse(current)
        return appendToDescription?.let { appendShared(description, it) } ?: description
    }

    /** The fields edited here that the server does not have yet. */
    private fun CardEntity.pendingFieldSet(): Set<String> = pendingFields.pendingFieldSet()

    private fun CardEntity.pendingFieldsWith(fields: Set<String>): String? =
        pendingFieldsAfter(pendingFields, syncStatus, fields)

    /**
     * This row (just arrived from the server) with the fields [local] has pending upload, and still queued. A
     * null `pendingFields` = a row with no record of its fields: everything local is kept except the position.
     */
    private fun CardEntity.withPendingFieldsFrom(local: CardEntity, butNotItsPosition: Boolean = false): CardEntity {
        val pendingSet = local.pendingFields?.let { local.pendingFieldSet() }
            ?.let { if (butNotItsPosition) it - "order" else it }
        val isMoved = pendingSet != null && "order" in pendingSet
        fun <T> fieldOf(name: String, serverValue: T, theirs: T): T =
            if (pendingSet == null || name in pendingSet) theirs else serverValue
        return copy(
            title = fieldOf("title", title, local.title),
            description = fieldOf("description", description, local.description),
            duedate = fieldOf("duedate", duedate, local.duedate),
            archived = fieldOf("archived", archived, local.archived),
            done = fieldOf("done", done, local.done),
            color = fieldOf("color", color, local.color),
            startdate = fieldOf("startdate", startdate, local.startdate),
            stackId = if (isMoved) local.stackId else stackId,
            order = if (isMoved) local.order else order,
            pendingFields = pendingSet?.joinToString(","),
            syncStatus = if (pendingSet?.isEmpty() == true) SyncStatus.SYNCED else SyncStatus.PENDING_UPDATE
        )
    }

    override suspend fun assignUserToCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<AssignedUser> {
        return try {
            requireOnServer(cardId)
            val userDto = deckApi.assignUser(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                userId = userId
            )
            val user = userDto.toDomain()

            // Save to local database as synced
            assignedUserDao.insertAssignedUser(user.toEntity(SyncStatus.SYNCED))

            Result.success(user)
        } catch (e: Exception) {
            // A 400 ("already assigned", "not on the board") is not fixed by retrying.
            if (e.isServerRejection()) {
                logger.w(e) { "The server rejected assigning $userId to card $cardId; not queued" }
                return Result.failure(e)
            }
            logger.w(e) { "Failed to assign user online, creating offline" }

            // The user may be waiting to be unassigned (PENDING_DELETE).
            val existingUser = assignedUserDao.getAssignedUserByCardAndUser(cardId, userId)
            if (existingUser != null && existingUser.syncStatus == SyncStatus.PENDING_DELETE) {
                // User was unassigned offline, now re-assigned - revert to SYNCED (cancel both operations)
                assignedUserDao.updateSyncStatus(cardId, userId, SyncStatus.SYNCED)
                Result.success(existingUser.toDomain())
            } else {
                // Create offline assignment with temporary ID
                val localUser = AssignedUser(
                    id = TempIds.next(),
                    participant = Owner(
                        primaryKey = userId,
                        uid = userId,
                        displayname = userId // Will be updated when synced
                    ),
                    cardId = cardId
                )

                assignedUserDao.insertAssignedUser(localUser.toEntity(SyncStatus.PENDING_CREATE))
                Result.success(localUser)
            }
        }
    }

    override suspend fun unassignUserFromCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<Unit> {
        return try {
            requireOnServer(cardId)
            deckApi.unassignUser(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                userId = userId
            )

            // Delete from local database
            assignedUserDao.deleteAssignedUser(cardId, userId)

            Result.success(Unit)
        } catch (e: Exception) {
            // The same when removing it — a queued 4xx would fail on every sync.
            if (e.isServerRejection()) {
                logger.w(e) { "The server rejected removing $userId from card $cardId; not queued" }
                return Result.failure(e)
            }
            logger.w(e) { "Failed to unassign user online, marking for deletion locally" }

            val existingUser = assignedUserDao.getAssignedUserByCardAndUser(cardId, userId)
            if (existingUser != null) {
                // If it's pending create (never synced), just delete it
                if (existingUser.syncStatus == SyncStatus.PENDING_CREATE) {
                    assignedUserDao.deleteAssignedUser(cardId, userId)
                } else {
                    // Mark for deletion
                    assignedUserDao.updateSyncStatus(cardId, userId, SyncStatus.PENDING_DELETE)
                }
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }
    
    override suspend fun assignLabelToCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit> {
        return try {
            requireOnServer(cardId, labelId)
            deckApi.assignLabel(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                labelId = labelId
            )
            // Update local DB
            labelDao.insertCardLabelCrossRef(CardLabelCrossRef(cardId, labelId, SyncStatus.SYNCED))
            Result.success(Unit)
        } catch (e: Exception) {
            // A 403 is not being offline: the server said no (read-only shared board). Queueing it would
            // be retrying it forever against the same refusal.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Server rejected the label for card $cardId; not queueing" }
                return Result.failure(e)
            }
            logger.w(e) { "Queueing label $labelId for card $cardId (offline)" }
            val queuedRow = labelDao.getCardLabelCrossRef(cardId, labelId)
            if (queuedRow?.syncStatus == SyncStatus.PENDING_DELETE) {
                // Removed offline and put back before syncing: the server still has it, so there is nothing to
                // send.
                labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.SYNCED)
            } else {
                labelDao.insertCardLabelCrossRef(
                    CardLabelCrossRef(cardId, labelId, SyncStatus.PENDING_CREATE)
                )
            }
            Result.success(Unit)
        }
    }
    
    override suspend fun removeLabelFromCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit> {
        return try {
            requireOnServer(cardId, labelId)
            deckApi.removeLabel(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                labelId = labelId
            )
            // Update local DB
            labelDao.deleteCardLabel(cardId, labelId)
            Result.success(Unit)
        } catch (e: Exception) {
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Server rejected removing the label from card $cardId; not queueing" }
                return Result.failure(e)
            }
            logger.w(e) { "Queueing label $labelId removal for card $cardId (offline)" }
            val queuedRow = labelDao.getCardLabelCrossRef(cardId, labelId)
            when (queuedRow?.syncStatus) {
                // Added offline and removed before syncing: the server never saw it.
                SyncStatus.PENDING_CREATE -> labelDao.deleteCardLabel(cardId, labelId)
                // It is not local, so there is nothing to remove on the server either.
                null -> Unit
                else -> labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.PENDING_DELETE)
            }
            Result.success(Unit)
        }
    }
    
    // Sync-specific methods
    override suspend fun getPendingCreateCards(): List<Card> {
        return cardDao.getCardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingUpdateFields(cardId: Int): Set<String> =
        cardDao.getCardById(cardId)?.pendingFieldSet().orEmpty()

    override suspend fun getPendingUpdateCards(): List<Card> {
        return cardDao.getCardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingDeleteCards(): List<Card> {
        return cardDao.getCardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }
    
    override fun observePendingCreateCards(): Flow<List<Card>> {
        return cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { cards -> cards.map { it.toDomain() } }
    }
    
    override fun observePendingUpdateCards(): Flow<List<Card>> {
        return cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { cards -> cards.map { it.toDomain() } }
    }
    
    override fun observePendingDeleteCards(): Flow<List<Card>> {
        return cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { cards -> cards.map { it.toDomain() } }
    }
    
    /** All or nothing: with both cards here, the temporary one would go up again as another card. */
    override suspend fun replacePendingCard(oldId: Int, newCard: Card, sent: Card?) = inTransaction {
        // What was edited while the card was being uploaded stays queued on top of the server's copy.
        val local = cardDao.getCardById(oldId)
        val edited = when {
            local == null -> emptySet()
            // The copy only says of what it is a copy, so what is written down is all that has been edited.
            local.syncStatus == SyncStatus.PENDING_CLONE -> local.pendingFieldSet()
            sent != null -> local.fieldsChangedSince(sent)
            else -> emptySet()
        }
        val newEntity = newCard.toEntity()

        // First the new parent, then re-point the children, and only then delete the old one: they hang from
        // `cardId` with `onDelete = CASCADE`, so deleting the temporary card first would take the comments,
        // labels and assignees added offline with it.
        cardDao.insertCard(
            // It was deleted while it was going up.
            if (local == null && newCard.id != oldId) newEntity.copy(syncStatus = SyncStatus.PENDING_DELETE)
            else if (local == null || edited.isEmpty()) newEntity
            else newEntity.withPendingFieldsFrom(local.copy(pendingFields = edited.joinToString(",")))
        )
        if (newCard.id != oldId) {
            UploadedIds.record(UploadedIds.DECK, oldId, newCard.id)
            commentDao.reassignCardId(oldId, newCard.id)
            labelDao.reassignCardId(oldId, newCard.id)
            assignedUserDao.reassignCardId(oldId, newCard.id)
        }
        cardDao.deleteCardById(oldId)

        // Save label relationships if the card has labels
        if (!newCard.labels.isNullOrEmpty()) {
            val boardId = getBoardIdForStack(newCard.stackId)
            saveCardLabelRelations(newCard, boardId)
        }

        // If a queued offline clone referenced this card by its old (temporary) id, repoint it to
        // the real server id so the clone can run once its source exists on the server.
        if (oldId < 0 && newCard.id != oldId) {
            pendingCloneOpDao.reassignSourceId(oldId, newCard.id)
        }
    }

    override fun uploadedCardId(tempId: Int): Int? = UploadedIds.of(UploadedIds.DECK, tempId)

    private fun CardEntity.fieldsChangedSince(sent: Card): Set<String> = buildSet {
        if (title != sent.title) add("title")
        if (description.orEmpty() != sent.description.orEmpty()) add("description")
        if (duedate != sent.duedate) add("duedate")
        if (startdate != sent.startdate) add("startdate")
        if (color != sent.color) add("color")
        if (done != sent.done) add("done")
        if (archived != sent.archived) add("archived")
        // Not the position alone: it also changes when another card is put in the list.
        if (stackId != sent.stackId) add("order")
    }

    override suspend fun markCardAsSynced(cardId: Int) {
        val card = cardDao.getCardById(cardId)
        if (card != null) {
            // It has been uploaded, so what was recorded no longer applies.
            cardDao.updateCard(card.copy(syncStatus = SyncStatus.SYNCED, pendingFields = null))
        }
    }
    
    override suspend fun cardUploaded(sent: Card, saved: Card) {
        val local = cardDao.getCardById(sent.id) ?: return
        // Deleted while it was going up.
        if (local.syncStatus != SyncStatus.PENDING_UPDATE) return
        val edited = local.fieldsChangedSince(sent)
        val wasIn = local.stackId
        val onServer = local.copy(
            title = saved.title, description = saved.description, duedate = saved.duedate, startdate = saved.startdate,
            color = saved.color, done = saved.done, archived = saved.archived, stackId = saved.stackId,
            order = saved.order, lastModified = saved.lastModified, syncStatus = SyncStatus.SYNCED, pendingFields = null
        ).inAListOfHere(wasIn)
        cardDao.updateCard(
            if (edited.isEmpty()) onServer
            else onServer.withPendingFieldsFrom(local.copy(pendingFields = edited.joinToString(",")))
        )
    }

    override suspend fun oneUploadAtATime(block: suspend () -> Unit) = updateMutex.withLock { block() }

    override suspend fun deletePendingCard(cardId: Int) {
        cardDao.deleteCardById(cardId)
    }

    override suspend fun enqueueFields(cardId: Int, fields: Set<String>) {
        val card = cardDao.getCardById(cardId) ?: return
        // Deleted while it was going up.
        if (card.syncStatus == SyncStatus.PENDING_DELETE) return
        cardDao.updateCard(
            card.copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = card.pendingFieldsWith(fields))
        )
    }

    /**
     * A card or a label with a temporary id does not exist on the server yet, and any call with that id returns a 403
     * that would be taken for a rejection. Throwing this makes those operations take their offline path
     * (save here and queue): the drain uploads them behind it.
     */
    private class NotUploaded(id: Int) : Exception("$id isn't on the server yet")

    private fun requireOnServer(vararg ids: Int) {
        ids.firstOrNull { it < 0 }?.let { throw NotUploaded(it) }
    }
    
    override suspend fun findBoardIdOfStack(stackId: Int): Int? = database.stackDao().getStackById(stackId)?.boardId

    override suspend fun getBoardIdForStack(stackId: Int): Int {
        val boardId = findBoardIdOfStack(stackId)
        if (boardId == null || boardId <= 0) {
            logger.e { "Stack $stackId not found or has invalid boardId, cannot sync card" }
            throw IllegalStateException("Stack $stackId not found or has invalid boardId")
        }
        return boardId
    }

    // ── Offline copy-card-to-board (PENDING_CLONE) ──────────────────────────────
    override suspend fun getPendingCloneOps(): List<PendingCloneOp> =
        pendingCloneOpDao.getAll().map { it.toDomain() }

    override suspend fun executePendingClone(op: PendingCloneOp, made: Card?): Result<Card> =
        runCatching { executeClone(op, made) }

    override fun observePendingCloneCards(): Flow<List<Card>> =
        cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_CLONE)
            .map { cards -> cards.map { it.toDomain() } }

    override suspend fun copyBecomesNewCard(tempCardId: Int) {
        pendingCloneOpDao.deleteByTempCardId(tempCardId)
        val copy = cardDao.getCardById(tempCardId) ?: return
        cardDao.updateCard(copy.copy(syncStatus = SyncStatus.PENDING_CREATE, pendingFields = null))
    }

    override suspend fun discardPendingClone(tempCardId: Int) {
        cardDao.deleteCardById(tempCardId)
        pendingCloneOpDao.deleteByTempCardId(tempCardId)
    }

    // Upcoming cards

    override fun observeAllCards(): Flow<List<Card>> {
        return cardDao.observeAllCards()
            .map { cards -> cards.map { it.toDomain() } }
    }

    override suspend fun getAllCards(): List<Card> {
        return cardDao.getAllCards().map { it.toDomain() }
    }

    /**
     * The visible cards **with their assignees**, which the ⋮ menu of *Upcoming* needs to choose between
     * "Assign to me" and "Unassign myself". `PENDING_DELETE` rows are excluded, as on the board.
     */
    override fun observeVisibleCards(): Flow<List<Card>> {
        // Combined with `assigned_users`: Room only re-emits a query when a table it reads changes, and
        // the cards one does not read the assignees.
        return combine(
            cardDao.observeVisibleCards(),
            assignedUserDao.observeVisibleAssignedUsers()
        ) { cards, assigned ->
            val byCard = assigned.groupBy { it.cardId }
            cards.map { entity ->
                val card = entity.toDomain()
                card.copy(assignedUsers = byCard[card.id].orEmpty().map { it.toDomain() })
            }
        }
    }

    // AssignedUsers sync methods
    override suspend fun getPendingAssignUsers(): List<AssignedUser> {
        return assignedUserDao.getAssignedUsersBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { it.toDomain() }
    }

    override suspend fun getPendingUnassignUsers(): List<AssignedUser> {
        return assignedUserDao.getAssignedUsersBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }

    override fun observePendingAssignUsers(): Flow<List<AssignedUser>> {
        return assignedUserDao.observeAssignedUsersBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { users -> users.map { it.toDomain() } }
    }

    override fun observePendingUnassignUsers(): Flow<List<AssignedUser>> {
        return assignedUserDao.observeAssignedUsersBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { users -> users.map { it.toDomain() } }
    }

    override suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String) {
        assignedUserDao.updateSyncStatus(cardId, participantUid, SyncStatus.SYNCED)
    }

    override suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String) {
        assignedUserDao.deleteAssignedUser(cardId, participantUid)
    }

    override suspend fun isUserAssignedOnServer(cardId: Int, participantUid: String): Boolean =
        assignedUserDao.hasAssignedUserWithStatus(cardId, participantUid, SyncStatus.SYNCED)

    override suspend fun discardPendingAssign(cardId: Int, participantUid: String) {
        assignedUserDao.deleteAssignedUserWithStatus(cardId, participantUid, SyncStatus.PENDING_CREATE)
    }

    // ---- Card labels in the queue ----

    override suspend fun getPendingLabelAssignments(): List<PendingCardLabel> =
        labelDao.getCardLabelsBySyncStatus(SyncStatus.PENDING_CREATE).map { it.toPending() }

    override suspend fun getPendingLabelRemovals(): List<PendingCardLabel> =
        labelDao.getCardLabelsBySyncStatus(SyncStatus.PENDING_DELETE).map { it.toPending() }

    override fun observePendingLabelAssignments(): Flow<List<PendingCardLabel>> =
        labelDao.observeCardLabelsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { refs -> refs.map { it.toPending() } }

    override fun observePendingLabelRemovals(): Flow<List<PendingCardLabel>> =
        labelDao.observeCardLabelsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { refs -> refs.map { it.toPending() } }

    override suspend fun markCardLabelAsSynced(cardId: Int, labelId: Int) {
        labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.SYNCED)
    }

    override suspend fun deletePendingCardLabel(cardId: Int, labelId: Int) {
        labelDao.deleteCardLabel(cardId, labelId)
    }

    /** The titles are for the "Pending Sync" sheet; if the row is gone, the id works just the same. */
    private suspend fun CardLabelCrossRef.toPending(): PendingCardLabel = PendingCardLabel(
        cardId = cardId,
        labelId = labelId,
        cardTitle = cardDao.getCardById(cardId)?.title ?: "Card #$cardId",
        labelTitle = labelDao.getLabelsForCard(cardId).find { it.id == labelId }?.title
            ?: "Label #$labelId"
    )
}
