package com.desarrollodroide.nextcloudapps.data.repository.deck.card

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.model.deck.Owner
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.NonCancellable
import com.desarrollodroide.nextcloudapps.data.sync.CardChange
import com.desarrollodroide.nextcloudapps.data.sync.DeckAssignmentsUpload
import com.desarrollodroide.nextcloudapps.data.sync.DeckCardLabelsUpload
import com.desarrollodroide.nextcloudapps.data.sync.DeckCardsUpload
import com.desarrollodroide.nextcloudapps.data.sync.DeckServerLists
import com.desarrollodroide.nextcloudapps.data.sync.InFlightUploads
import com.desarrollodroide.nextcloudapps.data.sync.RefusedChanges
import com.desarrollodroide.nextcloudapps.data.sync.RowChange
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldSet
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldsAfter
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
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
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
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
    private val stackRepository: StackRepository,
    private val signOutGuard: SignOutGuard,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val transaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) },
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

    /** All or nothing, and nothing if the session is over. */
    private suspend fun inTransaction(write: suspend () -> Unit) = signOutGuard.save { transaction(write) }

    private val uploader = DeckCardsUpload(deckApi, stackRepository, this)
    private val labels = DeckCardLabelsUpload(deckApi, stackRepository, this)
    private val people = DeckAssignmentsUpload(deckApi, stackRepository, this)

    /** What the server has, for one change that somebody is waiting for. */
    private val serverLists = { DeckServerLists(deckApi, stackRepository) }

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
        // On the device FIRST, so it appears immediately and does not depend on the network.
        val currentTime = now()
        val card = Card(
            id = TempIds.next(),
            stackId = listNow(stackId),
            title = request.title,
            description = request.description,
            type = request.type ?: "plain",
            order = request.order,
            archived = false,
            done = null,
            duedate = request.duedate,
            owner = account.uid,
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
        return signOutGuard.during(NonCancellable) {
            InFlightUploads.track(InFlightUploads.DECK, card.id) {
                cardDao.insertCard(card.toEntity().copy(syncStatus = SyncStatus.PENDING_CREATE))
                createOnServer(card)
            }
        }
    }

    private suspend fun createOnServer(card: Card): Result<Card> = try {
        // Its list may be going up right now.
        if (card.stackId < 0) stackRepository.oneUploadAtATime { }
        // As it is by now.
        val written = cardDao.getCardById(card.id)?.toDomain()
        if (written == null || written.stackId < 0) {
            // The server does not know the list yet, and it would answer the same 403 as to someone without
            // permission. The queue uploads the card behind it.
            Result.success(card)
        } else {
            val created = uploader.create(written, getBoardIdForStack(written.stackId), written.stackId)
            logger.d { "✅ Card synced: ${card.id} → ${created.id}" }
            Result.success(created)
        }
    } catch (e: Exception) {
        logger.w(e) { "Card ${card.id} could not be created now" }
        // A 403 is not being offline: on a read-only shared board it will always say no. The card is thrown away and
        // the failure is returned.
        if (e.isAuthorizationFailure()) {
            cardDao.deleteCardById(card.id)
            Result.failure(e)
        } else {
            Result.success(card)
        }
    }

    /** See [cardNow]. */
    private suspend fun listNow(stackId: Int): Int =
        if (database.stackDao().getStackById(stackId) != null) stackId else UploadedIds.deck(stackId)

    private suspend fun labelNow(labelId: Int): Int =
        if (labelDao.getLabelById(labelId) != null) labelId else UploadedIds.deck(labelId)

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
        val sourceId = cardNow(cardId)
        val listId = listNow(targetStackId)
        val source = cardDao.getCardById(sourceId)?.toDomain()
        val copiedAt = now()
        val tempId = TempIds.next()
        val optimisticCard = Card(
            id = tempId,
            stackId = listId,
            title = source?.title ?: "",
            description = source?.description,
            type = source?.type ?: "plain",
            order = source?.order ?: 0,
            archived = false,
            done = null,
            duedate = source?.duedate,
            owner = account.uid,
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
            sourceCardId = sourceId,
            targetBoardId = targetBoardId,
            targetStackId = listId,
            restoreDuedate = source?.duedate
        )
        // The mark is set before the queue has it: a drain that runs in between would copy the card again.
        return signOutGuard.during(NonCancellable) {
            InFlightUploads.track(InFlightUploads.DECK, tempId) { cloneCardOnline(op, optimisticCard) }
        }
    }

    private suspend fun cloneCardOnline(op: PendingCloneOp, optimisticCard: Card): Result<Card> {
        val cardId = op.sourceCardId
        val targetStackId = op.targetStackId
        val tempId = op.tempCardId
        inTransaction {
            cardDao.insertCard(optimisticCard.toEntity().copy(syncStatus = SyncStatus.PENDING_CLONE))
            pendingCloneOpDao.insert(op.toEntity())
        }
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
        // The copy already exists, so the operation is over whatever happens below: repeating it would copy the card
        // again. All at once: without the operation, nobody would replace the placeholder.
        inTransaction {
            // The server copies the card as it has it. What was written in it here and has not got there goes in the
            // copy.
            val source = cardDao.getCardById(op.sourceCardId)?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
            val written = source?.pendingFieldSet().orEmpty().intersect(setOf("title", "description"))
            if (written.isNotEmpty()) {
                cardDao.getCardById(op.tempCardId)?.let {
                    cardDao.updateCard(it.copy(pendingFields = it.pendingFieldsWith(written)))
                }
            }
            pendingCloneOpDao.deleteByTempCardId(op.tempCardId)
            // Replace the optimistic placeholder with the real cloned card (saves its label relations).
            replacePendingCard(op.tempCardId, serverClone)
        }
        inTransaction {
            serverClone.assignedUsers?.forEach { assignedUserDao.insertAssignedUser(it.toEntity(SyncStatus.SYNCED)) }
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

        var isEditedHere = false
        inTransaction {
            val copy = cardDao.getCardById(serverClone.id)?.takeIf { it.syncStatus != SyncStatus.PENDING_DELETE }
                ?: return@inTransaction
            val edited = if (copy.syncStatus == SyncStatus.SYNCED) emptySet() else copy.pendingFieldSet()
            isEditedHere = edited.isNotEmpty()
            cardDao.updateCard(
                copy.copy(
                    duedate = if ("duedate" in edited) copy.duedate else complete.duedate,
                    color = if ("color" in edited) copy.color else complete.color,
                    startdate = if ("startdate" in edited) copy.startdate else complete.startdate,
                    syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = copy.pendingFieldsWith(dropped)
                )
            )
        }
        // It was edited before being copied, or somebody may have changed it since it was made: the queue uploads it.
        if (isEditedHere || !isNew) return complete
        try {
            uploader.uploadChange(serverClone.id, serverLists())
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
    ): Result<Card> = signOutGuard.during(NonCancellable) {
        // Whoever leaves the screen while it goes up has saved it.
        val change = save(cardNow(cardId), request)
            ?: return@during Result.failure(
                IllegalStateException("Cannot update card $cardId: it is not in the local cache")
            )
        upload(change)
    }

    /** The screen may still have the id that it had before going up. */
    private suspend fun cardNow(cardId: Int): Int =
        if (cardDao.getCardById(cardId) != null) cardId else UploadedIds.deck(cardId)

    /**
     * Writes [request] on the device, before asking anybody: what was typed cannot depend on the network.
     *
     * It notes down what has been touched, because Deck's PUT replaces the whole card and the rest has to go as it is
     * on the server by then.
     */
    private suspend fun save(cardId: Int, request: UpdateCardRequest): CardChange? {
        var change: CardChange? = null
        inTransaction {
            val before = cardDao.getCardById(cardId) ?: return@inTransaction
            val touched = request.touchedFields()
            val written = if (touched.isEmpty()) before else before.copy(
                title = request.title.orElse(before.title),
                description = request.descriptionOver(before.description),
                order = request.order.orElse(before.order),
                duedate = request.duedate.orElse(before.duedate),
                archived = request.archived.orElse(before.archived),
                done = request.done.orElse(before.done),
                color = request.color.orElse(before.color),
                startdate = request.startdate.orElse(before.startdate),
                pendingFields = before.pendingFieldsWith(touched),
                syncStatus = before.statusAfterAnEdit(),
                lastModified = now()
            )
            cardDao.updateCard(written)
            // Over what was written here without a connection there is nothing to add: it goes up as it is.
            val wasAsOnTheServer = before.syncStatus == SyncStatus.SYNCED || (
                before.pendingFields != null && "description" !in before.pendingFieldSet()
            )
            change = CardChange(
                before = before.toDomain(),
                written = written.toDomain(),
                isAdded = request.appendToDescription != null && request.description !is Patch.Set && wasAsOnTheServer,
                undo = { undo(RowChange(before, written, touched)) }
            )
        }
        return change
    }

    /** @return the card as it is left here. If it cannot go up now it is saved too: the queue has it. */
    private suspend fun upload(change: CardChange): Result<Card> {
        val card = change.written
        // One that is not on the server yet goes up with what it says by then.
        if (card.id > 0) {
            try {
                uploader.uploadChange(card.id, serverLists(), change)?.let { return Result.failure(it) }
            } catch (e: Exception) {
                logger.w(e) { "The change of card ${card.id} waits in the queue" }
            }
        }
        return Result.success(cardDao.getCardById(card.id)?.toDomain() ?: card)
    }

    private fun UpdateCardRequest.touchedFields(): Set<String> = buildSet {
        if (title is Patch.Set) add("title")
        if (description is Patch.Set || appendToDescription != null) add("description")
        if (order is Patch.Set) add("order")
        if (duedate is Patch.Set) add("duedate")
        if (archived is Patch.Set) add("archived")
        if (done is Patch.Set) add("done")
        if (color is Patch.Set) add("color")
        if (startdate is Patch.Set) add("startdate")
    }

    override suspend fun deleteCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        val id = cardNow(cardId)
        // A card created offline that has not been uploaded yet does not exist on the server: it is deleted
        // here and that is it.
        if (id < 0) {
            discardPendingClone(id)
            return@during Result.success(Unit)
        }
        // The card disappears at once from everything that is on the screen, and the queue would take it for one that
        // was deleted offline: the second one to get there is refused.
        InFlightUploads.track(InFlightUploads.DECK, id) {
            val before = markAsDeleted(id)
            try {
                if (before == null) uploader.delete(boardId, stackId, id)
                else uploader.delete(getBoardIdForStack(before.stackId), before.stackId, id)
                logger.d { "✅ Card $id deleted on server and locally" }
                Result.success(Unit)
            } catch (e: Exception) {
                // A server rejection is NOT "I am offline": the delete is undone and the user is told.
                val isRefused = e.isServerRejection()
                if (before != null && isRefused) undoDeletion(before)
                logger.w(e) { "Failed to delete card $id on server" }
                // Without the card here there is nothing left for the queue.
                if (before == null || isRefused) Result.failure(e) else Result.success(Unit)
            }
        }
    }

    /** @return the card as it was. */
    private suspend fun markAsDeleted(cardId: Int): CardEntity? {
        var before: CardEntity? = null
        inTransaction {
            before = cardDao.getCardById(cardId)?.also {
                cardDao.updateCard(it.copy(syncStatus = SyncStatus.PENDING_DELETE, lastModified = now()))
            }
        }
        return before
    }

    /** What was written in it may have gone up, or have been undone, while it was being deleted. */
    private suspend fun undoDeletion(before: CardEntity) = inTransaction {
        val card = cardDao.getCardById(before.id) ?: return@inTransaction
        val isAllWaiting = before.syncStatus == SyncStatus.PENDING_UPDATE && before.pendingFields == null
        val isWaiting = isAllWaiting || card.pendingFieldSet().isNotEmpty()
        cardDao.updateCard(
            card.copy(
                syncStatus = if (isWaiting) SyncStatus.PENDING_UPDATE else SyncStatus.SYNCED,
                lastModified = before.lastModified
            )
        )
    }

    override suspend fun reorderCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int
    ): Result<List<Card>> {
        // Whoever leaves the screen while it goes up has moved it.
        return signOutGuard.during(NonCancellable) {
            val change = place(cardNow(cardId), order, listNow(newStackId))
                ?: return@during Result.failure(IllegalStateException("Card $cardId is not here"))
            upload(change).map {
                cardDao.getVisibleCardsByStackId(it.stackId).map { card -> card.toDomain() }.ifEmpty { listOf(it) }
            }
        }
    }

    /** Puts the card in its place on the device, and makes room for it among the others. */
    private suspend fun place(cardId: Int, order: Int, stackId: Int): CardChange? {
        var change: CardChange? = null
        inTransaction {
            val before = cardDao.getCardById(cardId) ?: return@inTransaction
            // The ones that make room for it, and the place that each one had.
            val shifted = mutableMapOf<CardEntity, Int>()
            cardDao.getCardsByStackId(stackId).filter { it.id != cardId }.sortedBy { it.order }
                .forEachIndexed { index, card ->
                    val newOrder = if (index >= order) index + 1 else index
                    if (card.order != newOrder) {
                        val moved = card.copy(order = newOrder)
                        shifted[moved] = card.order
                        cardDao.updateCard(moved)
                    }
                }
            val written = before.copy(
                stackId = stackId,
                order = order,
                pendingFields = before.pendingFieldsWith(setOf("order")),
                syncStatus = before.statusAfterAnEdit(),
                lastModified = now()
            )
            cardDao.updateCard(written)
            change = CardChange(before.toDomain(), written.toDomain()) {
                undo(RowChange(before, written, setOf("order")))
                undoShift(shifted)
            }
        }
        return change
    }

    /** The ones that made room for a card that cannot be there go back, unless they have been moved since then. */
    private suspend fun undoShift(shifted: Map<CardEntity, Int>) = inTransaction {
        for ((moved, order) in shifted) {
            val card = cardDao.getCardById(moved.id) ?: continue
            if (card.stackId == moved.stackId && card.order == moved.order) cardDao.updateCard(card.copy(order = order))
        }
    }

    /**
     * The answer brings ALL the cards of the list, and not only the moved one. What is waiting in any of them stays,
     * and so does the place of the moved one if it has been moved again.
     */
    override suspend fun cardMoved(sent: Card, inItsList: List<Card>) = inTransaction {
        for (card in inItsList) {
            val local = cardDao.getCardById(card.id) ?: continue
            val isMovedAgain = local.stackId != sent.stackId || local.order != sent.order
            when {
                local.syncStatus == SyncStatus.SYNCED -> cardDao.updateCard(card.toEntity())
                local.id != sent.id || local.syncStatus != SyncStatus.PENDING_UPDATE -> {
                    logger.d { "⏭️ Card ${card.id} has something waiting; not overwriting on reorder" }
                    continue
                }
                isMovedAgain -> Unit
                else -> cardDao.updateCard(card.toEntity().withPendingFieldsFrom(local, butNotItsPosition = true))
            }
            // Save label relationships
            findBoardIdOfStack(card.stackId)?.let { saveCardLabelRelations(card, it) }
        }
    }

    /** A list that somebody has just created is not here until the board is downloaded. */
    private suspend fun CardEntity.inAListOfHere(otherwise: Int): CardEntity =
        if (database.stackDao().getStackById(stackId) != null) this else copy(stackId = otherwise)

    /**
     * One that is not on the server yet still has to be created there, or copied. And a deleted one is still deleted.
     */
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
        return taking(pendingSet ?: (ALL_FIELDS - "order"), from = local).copy(
            pendingFields = pendingSet?.joinToString(","),
            syncStatus = if (pendingSet?.isEmpty() == true) SyncStatus.SYNCED else SyncStatus.PENDING_UPDATE
        )
    }

    /** This card with some of its fields as [from] has them. */
    private fun CardEntity.taking(fields: Set<String>, from: CardEntity): CardEntity {
        fun <T> of(field: String, theirs: T, mine: T): T = if (field in fields) theirs else mine
        return copy(
            title = of("title", from.title, title),
            description = of("description", from.description, description),
            duedate = of("duedate", from.duedate, duedate),
            archived = of("archived", from.archived, archived),
            done = of("done", from.done, done),
            color = of("color", from.color, color),
            startdate = of("startdate", from.startdate, startdate),
            stackId = of("order", from.stackId, stackId),
            order = of("order", from.order, order)
        )
    }

    override suspend fun assignUserToCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<AssignedUser> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val card = cardNow(cardId)
            val name = nameOf(userId, card)
            inTransaction {
                val waiting = assignedUserDao.getAssignedUserByCardAndUser(card, userId)
                when (waiting?.syncStatus) {
                    // Taken off and put back before it went up: the server still has them, so there is nothing to send.
                    SyncStatus.PENDING_DELETE -> assignedUserDao.updateSyncStatus(card, userId, SyncStatus.SYNCED)
                    null -> {
                        val participant = Owner(primaryKey = userId, uid = userId, displayname = name)
                        val user = AssignedUser(id = TempIds.next(), participant = participant, cardId = card)
                        assignedUserDao.insertAssignedUser(user.toEntity(SyncStatus.PENDING_CREATE))
                    }
                    else -> Unit
                }
            }
            orLater("Assigning $userId to card $card", card) { people.assign(card, userId) }?.let { throw it }
            assignedUserDao.getAssignedUserByCardAndUser(card, userId)?.toDomain()
                ?: throw IllegalStateException("$userId is not on card $card")
        }
    }

    /** What the server says it is. Until then, what is known here. */
    private suspend fun nameOf(uid: String, cardId: Int): String {
        val boardId = cardDao.getCardById(cardId)?.let { findBoardIdOfStack(it.stackId) } ?: return uid
        val board = database.boardDao().getBoardById(boardId)
        val rule = database.aclRuleDao().getAclRulesByBoardId(boardId).find { it.participantUid == uid }
        return board?.ownerDisplayName?.takeIf { board.ownerUid == uid } ?: rule?.participantDisplayname ?: uid
    }

    override suspend fun unassignUserFromCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val card = cardNow(cardId)
            inTransaction {
                when (assignedUserDao.getAssignedUserByCardAndUser(card, userId)?.syncStatus) {
                    // It never went up.
                    SyncStatus.PENDING_CREATE -> assignedUserDao.deleteAssignedUser(card, userId)
                    null -> throw IllegalStateException("$userId is not on card $card")
                    else -> assignedUserDao.updateSyncStatus(card, userId, SyncStatus.PENDING_DELETE)
                }
            }
            val refusal = orLater("Taking $userId off card $card", card) { people.unassign(card, userId) }
            if (refusal != null) throw refusal
        }
    }

    override suspend fun assignLabelToCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val card = cardNow(cardId)
            val label = labelNow(labelId)
            inTransaction {
                when (labelDao.getCardLabelCrossRef(card, label)?.syncStatus) {
                    // Taken off and put back before it went up: the server still has it, so there is nothing to send.
                    SyncStatus.PENDING_DELETE -> labelDao.updateCardLabelSyncStatus(card, label, SyncStatus.SYNCED)
                    null -> labelDao.insertCardLabelCrossRef(CardLabelCrossRef(card, label, SyncStatus.PENDING_CREATE))
                    else -> Unit
                }
            }
            val refusal = orLater("Putting label $label on card $card", card, label) { labels.put(card, label) }
            if (refusal?.isAuthorizationFailure() == true) throw refusal
        }
    }

    override suspend fun removeLabelFromCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val card = cardNow(cardId)
            val label = labelNow(labelId)
            inTransaction {
                when (labelDao.getCardLabelCrossRef(card, label)?.syncStatus) {
                    // It never went up.
                    SyncStatus.PENDING_CREATE -> labelDao.deleteCardLabel(card, label)
                    // It is not here, so there is nothing to take off on the server either.
                    null -> Unit
                    else -> labelDao.updateCardLabelSyncStatus(card, label, SyncStatus.PENDING_DELETE)
                }
            }
            val refusal = orLater("Taking label $label off card $card", card, label) { labels.takeOff(card, label) }
            if (refusal?.isAuthorizationFailure() == true) throw refusal
        }
    }

    /**
     * What is already written here goes up now, or later with the queue: if there is no answer, or if one of the [ids]
     * is not on the server yet. It would answer the same to a temporary one as to someone without permission.
     *
     * @return why the server refuses it.
     */
    private suspend fun orLater(what: String, vararg ids: Int, upload: suspend () -> HttpException?): HttpException? {
        if (ids.any { it < 0 }) return null
        return try {
            upload()
        } catch (e: Exception) {
            logger.w(e) { "$what waits in the queue" }
            null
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
        // First the id: whoever has the card open looks for it as soon as the row changes.
        if (oldId < 0) UploadedIds.record(UploadedIds.DECK, oldId, newCard.id)
        replace(oldId, newCard, sent)
    }

    private suspend fun replace(oldId: Int, newCard: Card, sent: Card?) {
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

    override suspend fun markCardAsSynced(cardId: Int) = inTransaction {
        val card = cardDao.getCardById(cardId)
        if (card != null) {
            // It has been uploaded, so what was recorded no longer applies.
            cardDao.updateCard(card.copy(syncStatus = SyncStatus.SYNCED, pendingFields = null))
        }
    }
    
    override suspend fun cardUploaded(
        sent: Card,
        saved: Card,
        fields: Set<String>,
        isTextMerged: Boolean
    ) = inTransaction {
        // Deleted while it was going up.
        val local = cardDao.getCardById(sent.id)?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
            ?: return@inTransaction
        refused.forget(sent.id)
        val unsent = if (fields.isEmpty()) emptySet() else local.pendingFieldSet() - fields
        val left = local.fieldsChangedSince(sent) + unsent
        // What has been added meanwhile goes on behind.
        val isBehind = isTextMerged && local.description.orEmpty().startsWith(sent.description.orEmpty())
        val text = if (!isBehind) local.description
            else saved.description.orEmpty() + local.description.orEmpty().removePrefix(sent.description.orEmpty())
        val wasIn = local.stackId
        val onServer = local.copy(
            title = saved.title, description = saved.description, duedate = saved.duedate, startdate = saved.startdate,
            color = saved.color, done = saved.done, archived = saved.archived, stackId = saved.stackId,
            order = saved.order, overdue = saved.overdue, etag = saved.etag, lastModified = saved.lastModified,
            // It is of a link in the title.
            referenceData = saved.referenceData ?: local.referenceData.takeIf { local.title == saved.title },
            syncStatus = SyncStatus.SYNCED, pendingFields = null
        ).inAListOfHere(wasIn)
        cardDao.updateCard(
            if (left.isEmpty()) onServer
            else onServer.withPendingFieldsFrom(local.copy(description = text, pendingFields = left.joinToString(",")))
        )
    }

    private val refused = RefusedChanges<CardEntity>(
        taking = { card, fields, from -> card.taking(fields, from) },
        changed = { one, other -> one.fieldsChangedSince(other.toDomain()) },
        waiting = { if (it.syncStatus == SyncStatus.SYNCED) emptySet() else it.pendingFieldSet() }
    )

    private suspend fun undo(change: RowChange<CardEntity>) = inTransaction {
        val now = cardDao.getCardById(change.written.id) ?: return@inTransaction
        val (card, left) = refused.undo(now.id, now, change)
        // Without a record of what is waiting, all of it is.
        val isDone = now.pendingFields != null && left.isEmpty()
        cardDao.updateCard(
            card.copy(
                pendingFields = left.joinToString(",").takeIf { left.isNotEmpty() },
                syncStatus = if (isDone && now.syncStatus == SyncStatus.PENDING_UPDATE) SyncStatus.SYNCED
                    else now.syncStatus,
                lastModified = if (isDone) change.before.lastModified else now.lastModified
            )
        )
    }

    override suspend fun oneUploadAtATime(block: suspend () -> Unit) = updateMutex.withLock { block() }

    override suspend fun deletePendingCard(cardId: Int) {
        cardDao.deleteCardById(cardId)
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
        suspendRunCatching { executeClone(op, made) }

    override fun observePendingCloneCards(): Flow<List<Card>> =
        cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_CLONE)
            .map { cards -> cards.map { it.toDomain() } }

    override suspend fun copyBecomesNewCard(tempCardId: Int) = inTransaction {
        pendingCloneOpDao.deleteByTempCardId(tempCardId)
        val copy = cardDao.getCardById(tempCardId) ?: return@inTransaction
        cardDao.updateCard(copy.copy(syncStatus = SyncStatus.PENDING_CREATE, pendingFields = null))
    }

    override suspend fun discardPendingClone(tempCardId: Int) = inTransaction {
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

    override suspend fun userAssigned(cardId: Int, user: AssignedUser) = inTransaction {
        // With the card go the ones who had it.
        if (cardDao.getCardById(cardId) == null) return@inTransaction
        val uid = user.participant.uid
        val isStillOn = assignedUserDao.getAssignedUserByCardAndUser(cardId, uid) != null
        // The one that was here has another id, so it would stay next to this one.
        assignedUserDao.deleteAssignedUser(cardId, uid)
        assignedUserDao.insertAssignedUser(
            user.toEntity(if (isStillOn) SyncStatus.SYNCED else SyncStatus.PENDING_DELETE)
        )
    }

    override suspend fun userUnassigned(cardId: Int, participantUid: String) = inTransaction {
        val isBack = assignedUserDao.getAssignedUserByCardAndUser(cardId, participantUid)
            ?.let { it.syncStatus != SyncStatus.PENDING_DELETE } ?: false
        if (isBack) assignedUserDao.updateSyncStatus(cardId, participantUid, SyncStatus.PENDING_CREATE)
        else assignedUserDao.deleteAssignedUser(cardId, participantUid)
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

    override suspend fun cardLabelPut(cardId: Int, labelId: Int) = inTransaction {
        val isStillOn = labelDao.getCardLabelCrossRef(cardId, labelId) != null
        // The label itself may have been deleted.
        if (isStillOn) labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.SYNCED)
        else if (labelDao.getLabelById(labelId) != null && cardDao.getCardById(cardId) != null) {
            labelDao.insertCardLabelCrossRef(CardLabelCrossRef(cardId, labelId, SyncStatus.PENDING_DELETE))
        }
    }

    override suspend fun cardLabelTakenOff(cardId: Int, labelId: Int) = inTransaction {
        val isBack = labelDao.getCardLabelCrossRef(cardId, labelId)
            ?.let { it.syncStatus != SyncStatus.PENDING_DELETE } ?: false
        if (isBack) labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.PENDING_CREATE)
        else labelDao.deleteCardLabel(cardId, labelId)
    }

    /** The titles are for the "Pending Sync" sheet; if the row is gone, the id works just the same. */
    private suspend fun CardLabelCrossRef.toPending(): PendingCardLabel = PendingCardLabel(
        cardId = cardId,
        labelId = labelId,
        cardTitle = cardDao.getCardById(cardId)?.title ?: "Card #$cardId",
        labelTitle = labelDao.getLabelsForCard(cardId).find { it.id == labelId }?.title
            ?: "Label #$labelId"
    )

    private companion object {
        /** What the user can change in a card. Its list and its place in it are only one thing: `order`. */
        val ALL_FIELDS =
            setOf("title", "description", "duedate", "archived", "done", "color", "startdate", "order")
    }
}
