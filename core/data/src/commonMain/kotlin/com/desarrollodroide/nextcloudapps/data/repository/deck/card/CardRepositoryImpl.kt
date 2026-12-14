package com.desarrollodroide.nextcloudapps.data.repository.deck.card

import com.desarrollodroide.nextcloudapps.data.sync.InFlightCreates
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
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
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class CardRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase
) : CardRepository {

    private val logger = Logger.withTag("CardRepository")
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()
    private val assignedUserDao = database.assignedUserDao()
    private val pendingCloneOpDao = database.pendingCloneOpDao()
    private val commentDao = database.commentDao()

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
    
    override suspend fun getCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Card> {
        return try {
            val card = deckApi.getCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId
            )
            Result.success(card.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to get card from API" }
            Result.failure(e)
        }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun createCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: CreateCardRequest
    ): Result<Card> {
        // Optimistic UI: insert card locally FIRST so it appears immediately
        val currentTime = Clock.System.now().epochSeconds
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
        // queue drain would take it for pending and upload it again (see InFlightCreates).
        return InFlightCreates.track(InFlightCreates.DECK, optimisticCard.id) {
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

            // Replace optimistic card with server response
            cardDao.deleteCardById(optimisticCard.id)

            // Save to database as synced
            val domainCard = card.toDomain()
            val syncedEntity = domainCard.toEntity().copy(syncStatus = SyncStatus.SYNCED)
            cardDao.insertCard(syncedEntity)

            // Save label relationships
            saveCardLabelRelations(domainCard, boardId)

            logger.d { "✅ Card synced: ${optimisticCard.id} → ${domainCard.id}" }
            Result.success(domainCard)
        } catch (e: Exception) {
            // A 403/401 is not being offline. On a read-only shared board this used to pretend success
            // —the card stayed on screen as `PENDING_CREATE`— and the queue retried it forever against a
            // server that would always say no. The optimistic card is thrown away and the failure is
            // returned, which is what happened.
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

    @OptIn(ExperimentalTime::class)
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
        val now = Clock.System.now().epochSeconds
        val tempId = -now.toInt()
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
            lastModified = now,
            createdAt = now,
            deletedAt = 0,
            commentsUnread = 0,
            attachmentCount = 0,
            overdue = 0,
            etag = null,
            labels = null,
            assignedUsers = null,
            attachments = null
        )
        cardDao.insertCard(optimisticCard.toEntity().copy(syncStatus = SyncStatus.PENDING_CLONE))
        val op = PendingCloneOp(
            tempCardId = tempId,
            sourceCardId = cardId,
            targetBoardId = targetBoardId,
            targetStackId = targetStackId,
            restoreDuedate = source?.duedate
        )
        pendingCloneOpDao.insert(op.toEntity())
        logger.d { "📝 Optimistic clone of $cardId → temp $tempId (stack $targetStackId)" }

        return try {
            Result.success(executeClone(op))
        } catch (e: Exception) {
            logger.w(e) { "Clone of $cardId deferred (offline); kept temp $tempId as PENDING_CLONE" }
            Result.success(optimisticCard)
        }
    }

    /**
     * Run the server clone for [op], reconcile the local placeholder with the real card, persist
     * the assignees the server attached (those with target-board access) and restore the source
     * due date the clone dropped. Throws on network failure so callers can leave the placeholder
     * pending. Shared by the inline [cloneCard] path and the DeckSyncManager drain.
     */
    private suspend fun executeClone(op: PendingCloneOp): Card {
        val serverClone = deckApi.cloneCard(
            cardId = op.sourceCardId,
            targetStackId = op.targetStackId
        ).toDomain()
        // Replace the optimistic placeholder with the real cloned card (saves its label relations).
        replacePendingCard(op.tempCardId, serverClone)
        serverClone.assignedUsers?.forEach { user ->
            assignedUserDao.insertAssignedUser(user.toEntity(SyncStatus.SYNCED))
        }
        var finalCard = serverClone
        // The Deck clone does not copy `color` or `startdate` either. They are read from the source card
        // in Room —it is still there when the queue drains this too— and restored in the same PUT as the
        // due date.
        val origen = cardDao.getCardById(op.sourceCardId)
        val color = serverClone.color ?: origen?.color
        val startdate = serverClone.startdate ?: origen?.startdate
        if (op.restoreDuedate != null || color != serverClone.color || startdate != serverClone.startdate) {
            // The clone dropped the due date — set it on the real card. Pass title/type/description
            // so this partial update doesn't blank what the clone already wrote, and keep the
            // clone's owner so we don't blank it either.
            deckApi.updateCard(
                boardId = op.targetBoardId,
                stackId = op.targetStackId,
                cardId = serverClone.id,
                title = serverClone.title,
                description = serverClone.description,
                type = serverClone.type,
                owner = serverClone.owner,
                order = null,
                duedate = op.restoreDuedate ?: serverClone.duedate,
                archived = null,
                done = null,
                // Deck's PUT is a FULL REPLACE, so any omitted field is RESET on the server. This call site
                // bypasses the merge point of updateCard() and already remembered title/description/type/owner,
                // but not color or startdate: restoring the clone's date erased its color and start date.
                color = color,
                startdate = startdate
            )
            // Reflect the due date locally WITHOUT re-deriving the label relations. The clone
            // response carried the resolved labels (replacePendingCard saved them above), but the
            // updateCard response is a bare card with no labels — feeding it back through
            // saveCardLabelRelations would wipe the copied card's labels from the local cache
            // (the server keeps them, so they only reappeared after a full board re-pull).
            val duedate = op.restoreDuedate ?: serverClone.duedate
            finalCard = serverClone.copy(duedate = duedate, color = color, startdate = startdate)
            cardDao.getCardById(serverClone.id)?.let { entity ->
                cardDao.updateCard(
                    entity.copy(
                        duedate = duedate, color = color, startdate = startdate,
                        syncStatus = SyncStatus.SYNCED
                    )
                )
            }
        }
        pendingCloneOpDao.deleteByTempCardId(op.tempCardId)
        logger.d { "✅ Clone reconciled: temp ${op.tempCardId} → ${serverClone.id}" }
        return finalCard
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun updateCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        request: UpdateCardRequest
    ): Result<Card> {
        // Deck's card PUT is a FULL REPLACE, not a patch. `CardService::update`
        // unconditionally sets title/stackId/type/order/duedate/startdate/color/description, and
        // does `if ($done !== null) setDone(..) else setDone(null)`. Only `deletedAt` and
        // `archived` are guarded. Because we serialise with explicitNulls=false, every field we
        // omit is RESET server-side. So we send the cached card's complete current state, with
        // only the caller's patches applied. This is the single merge point — no call site can
        // forget a field.
        val cachedEntity = cardDao.getCardById(cardId)
            ?: return Result.failure(
                IllegalStateException("Cannot update card $cardId: it is not in the local cache")
            )
        val cached = cachedEntity.toDomain()
        // What the queue has not uploaded yet for this card. It goes ON TOP of the server copy;
        // otherwise, marking it done as soon as the network came back sent the server's title and the
        // one changed offline was lost (measured). `null` = pending from an earlier version, which did not
        // record the fields: the local copy is sent, as before.
        val pendingSet: Set<String>? = if (cachedEntity.syncStatus == SyncStatus.PENDING_UPDATE) {
            cachedEntity.pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()
        } else {
            emptySet()
        }
        fun <T> pendingOrServer(fieldName: String, serverValue: T, local: T): T =
            if (pendingSet == null || fieldName in pendingSet) local else serverValue

        return try {
            requireOnServer(cardId)
            // The base of the merge is the card **as it is on the server now**, not the local copy. With the
            // local copy, changing only the title resent the description from a while ago and silently
            // erased what another device or the web had written in the meantime (measured: a description
            // edited on the web went back to the old one). If the GET fails, it goes on with the local copy:
            // with no network the PUT will fail too and it is queued.
            val current = try {
                deckApi.getCard(boardId = boardId, stackId = stackId, cardId = cardId).toDomain()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.w(e) { "Could not read card $cardId before saving it; using the local copy" }
                cached
            }
            val card = deckApi.updateCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                title = request.title.orElse(pendingOrServer("title", current.title, cached.title)),
                description = request.description.orElse(
                    pendingOrServer("description", current.description, cached.description)
                ),
                type = current.type,
                // The owner is the CARD's, not the session's.
                //
                // The PUT is a full replace (see the note above), so sending `account.username` rewrote the
                // `owner` on the server: just editing the title of a colleague's card on a shared board was
                // enough to appear as its author. And it cannot be recovered: the original is lost. Here only
                // what was already there is resent.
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
                archived = request.archived.orNull()
                    ?: cached.archived.takeIf {
                        pendingOrServer("archived", false, true) && it != current.archived
                    }
            )

            // Update in database as synced
            val domainCard = card.toDomain()
            cardDao.updateCard(domainCard.toEntity())

            // Save label relationships
            saveCardLabelRelations(domainCard, boardId)

            Result.success(domainCard)
        } catch (e: Exception) {
            // Not every failure means "I am offline".
            //
            // Before, ANY exception —including a 403 for having lost write permission on a shared board, or
            // a 400 for an invalid payload— wrote the row as PENDING_UPDATE and returned Result.success: the
            // app said "saved" and showed the pending badge. Queueing something the server REJECTS will not
            // fix it, it only defers the problem and makes the user believe their text is safe.
            if (e.isServerRejection()) {
                logger.w(e) { "The server rejected the update of card $cardId; not queued" }
                return Result.failure(e)
            }

            logger.w(e) { "Failed to update card on server, updating locally" }

            // If network fails, update locally with pending status
            val existingCard = cardDao.getCardById(cardId)
            if (existingCard != null) {
                val currentTime = Clock.System.now().epochSeconds
                // Preserve PENDING_CREATE status if the card was created offline
                val newSyncStatus = if (existingCard.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }
                // Same merge semantics as the online path: apply the patches on top of the cached
                // row, leave everything else untouched. `type` is never patched.
                // And record WHAT was touched. Deck's PUT replaces the whole card, so when draining the rest
                // has to be resent as it is on the server; otherwise this edit overwrites what was changed
                // elsewhere while there was no network.
                val touchedFields = buildSet {
                    if (request.title is Patch.Set) add("title")
                    if (request.description is Patch.Set) add("description")
                    if (request.order is Patch.Set) add("order")
                    if (request.duedate is Patch.Set) add("duedate")
                    if (request.archived is Patch.Set) add("archived")
                    if (request.done is Patch.Set) add("done")
                    if (request.color is Patch.Set) add("color")
                    if (request.startdate is Patch.Set) add("startdate")
                } + existingCard.pendingFields?.split(",")?.filter { it.isNotBlank() }.orEmpty()
                val updatedCard = existingCard.copy(
                    pendingFields = touchedFields.joinToString(","),
                    title = request.title.orElse(existingCard.title),
                    description = request.description.orElse(existingCard.description),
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

    @OptIn(ExperimentalTime::class)
    override suspend fun deleteCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Unit> {
        // A card created offline that has not been uploaded yet does not exist on the server. It is
        // deleted here and that is it, as Notes and Bookmarks do. Before, the DELETE was sent with the
        // temporary id, the server answered 403 and —since rejections are not queued— the app said
        // "Failed to delete card: 403", the card stayed and the next drain uploaded it (measured).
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
            val currentTime = Clock.System.now().epochSeconds
            cardDao.updateCard(
                card.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    lastModified = currentTime
                )
            )
            logger.d { "🗑️ Optimistic delete: card $cardId marked PENDING_DELETE" }
        }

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
            // A server rejection is NOT "I am offline". On a read-only shared board the 403 left the card
            // hidden on the phone and PENDING_DELETE forever, saying nothing, while it was still on the
            // server (seen on a device). Same rule as for create and update: what the server rejects is not
            // queued, it is undone and reported.
            if (card != null && e.isServerRejection()) {
                logger.w(e) { "The server rejected deleting card $cardId; not queued" }
                cardDao.updateCard(card)
                return Result.failure(e)
            }
            logger.w(e) { "Failed to delete card $cardId on server; staying PENDING_DELETE for SyncManager retry" }
            // Card is already hidden from UI thanks to the optimistic mark above.
            // SyncManager will retry the server delete later.
            if (card != null) {
                Result.success(Unit) // From user perspective, it's deleted
            } else {
                // No local card to fall back to → propagate the error
                Result.failure(e)
            }
        }
    }
    
    @OptIn(ExperimentalTime::class)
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
        if (existingCard != null) {
            val currentTime = Clock.System.now().epochSeconds
            val newSyncStatus = if (existingCard.syncStatus == SyncStatus.PENDING_CREATE) {
                SyncStatus.PENDING_CREATE
            } else {
                SyncStatus.PENDING_UPDATE
            }

            // Shift orders of other cards in the target stack to make room
            val targetStackCards = cardDao.getCardsByStackId(newStackId)
                .sortedBy { it.order }
                .filter { it.id != cardId }
            targetStackCards.forEachIndexed { index, card ->
                val newOrder = if (index >= order) index + 1 else index
                if (card.order != newOrder) {
                    cardDao.updateCard(card.copy(order = newOrder))
                }
            }

            val optimisticCard = existingCard.copy(
                stackId = newStackId,
                order = order,
                syncStatus = newSyncStatus,
                lastModified = currentTime
            )
            cardDao.updateCard(optimisticCard)
        }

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
                // Same anti-clobber as in saveCardsWithRelationsInTransaction. The reorder returns ALL the
                // cards of the stack, not just the moved one, so without this guard an offline edit of any OTHER
                // card in the same stack was lost just by dragging a card. `Card.toEntity()` forces SYNCED.
                val existing = cardDao.getCardById(card.id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED &&
                    card.id != cardId
                ) {
                    logger.d { "⏭️ Card ${card.id} pending sync; not overwriting on reorder" }
                } else if (card.id == cardId && existingCard?.syncStatus == SyncStatus.PENDING_UPDATE) {
                    // The moved card carried an offline edit that the queue had not uploaded yet. The reorder only
                    // uploads the position, so overwriting it with the server copy threw that edit away (measured:
                    // moving the card when the network came back returned the old title). It keeps the server's
                    // position and what is pending, and stays queued so the drain uploads it.
                    cardDao.updateCard(card.toEntity().withPendingFieldsFrom(existingCard))
                } else {
                    cardDao.updateCard(card.toEntity())
                }
                // Save label relationships
                saveCardLabelRelations(card, boardId)
            }

            Result.success(domainCards)
        } catch (e: Exception) {
            // Same here. Moving or reordering a card where you have no permission left the change local and
            // `PENDING_UPDATE` forever; the board looked different from the server and the queue never
            // drained.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server refuses to move card $cardId" }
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
     * This row (just arrived from the server) with the fields [local] has pending upload, and still
     * queued. A null `pendingFields` = a row from an earlier version: everything local is kept except
     * the position.
     */
    private fun CardEntity.withPendingFieldsFrom(local: CardEntity): CardEntity {
        val pendingSet = local.pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()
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
            pendingFields = local.pendingFields,
            syncStatus = SyncStatus.PENDING_UPDATE
        )
    }

    @OptIn(ExperimentalTime::class)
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
            // Same as in updateCard. A 400 ("already assigned", "not on the board") is not fixed by
            // retrying: queued, it stayed in "Pending Sync" and failed on every sync. That is how a
            // duplicate assignment came about.
            if (e.isServerRejection()) {
                logger.w(e) { "The server rejected assigning $userId to card $cardId; not queued" }
                return Result.failure(e)
            }
            logger.w(e) { "Failed to assign user online, creating offline" }

            // Check if user was previously marked for deletion (PENDING_DELETE)
            val existingUser = assignedUserDao.getAssignedUserByCardAndUser(cardId, userId)
            if (existingUser != null && existingUser.syncStatus == SyncStatus.PENDING_DELETE) {
                // User was unassigned offline, now re-assigned - revert to SYNCED (cancel both operations)
                assignedUserDao.updateSyncStatus(cardId, userId, SyncStatus.SYNCED)
                Result.success(existingUser.toDomain())
            } else {
                // Create offline assignment with temporary ID
                val currentTime = Clock.System.now().epochSeconds
                val localUser = AssignedUser(
                    id = TempIds.next(),
                    participant = com.desarrollodroide.nextcloudapps.model.deck.Owner(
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
            requireOnServer(cardId)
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
            // 401/403 is not being offline: the server said no (read-only shared board). Queueing it would
            // be retrying it forever against the same refusal.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Server rejected the label for card $cardId; not queueing" }
                return Result.failure(e)
            }
            logger.w(e) { "Queueing label $labelId for card $cardId (offline)" }
            val queuedRow = labelDao.getCardLabelCrossRef(cardId, labelId)
            if (queuedRow?.syncStatus == SyncStatus.PENDING_DELETE) {
                // The server had it, it was removed offline and put back again: it stays as it was
                // and there is nothing to send.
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
            requireOnServer(cardId)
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
                // It was added offline and removed before syncing: the server never saw it.
                SyncStatus.PENDING_CREATE -> labelDao.deleteCardLabel(cardId, labelId)
                // It is not local, so there is nothing to remove on the server either.
                null -> Unit
                else -> labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.PENDING_DELETE)
            }
            Result.success(Unit)
        }
    }
    
    // Sync-specific methods
    override suspend fun hasPendingOperations(): Boolean {
        val pendingCreate = cardDao.getPendingCreateCardsCount() > 0
        val pendingUpdate = cardDao.getPendingUpdateCardsCount() > 0
        val pendingDelete = cardDao.getPendingDeleteCardsCount() > 0
        val pendingClone = pendingCloneOpDao.count() > 0
        return pendingCreate || pendingUpdate || pendingDelete || pendingClone
    }

    override suspend fun getPendingCreateCards(): List<Card> {
        return cardDao.getCardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingUpdateFields(cardId: Int): Set<String> =
        cardDao.getCardById(cardId)?.pendingFields
            ?.split(",")
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

    override suspend fun getPendingUpdateCards(): List<Card> {
        return cardDao.getCardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingDeleteCards(): List<Card> {
        return cardDao.getCardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }
    
    override fun observePendingCreateCards(): kotlinx.coroutines.flow.Flow<List<Card>> {
        return cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { cards -> cards.map { it.toDomain() } }
    }
    
    override fun observePendingUpdateCards(): kotlinx.coroutines.flow.Flow<List<Card>> {
        return cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { cards -> cards.map { it.toDomain() } }
    }
    
    override fun observePendingDeleteCards(): kotlinx.coroutines.flow.Flow<List<Card>> {
        return cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { cards -> cards.map { it.toDomain() } }
    }
    
    override suspend fun replacePendingCard(oldId: Int, newCard: Card) {
        // First the new parent, then re-point the children, and only then delete the old one. The order
        // matters: comments hang from `cardId` with `onDelete = CASCADE`, so deleting the temporary
        // card first **took the comments written offline with it** — right when syncing, which is when
        // the user thinks they are safe. Same order as `replacePendingBoard`/`Stack`.
        cardDao.insertCard(newCard.toEntity())
        if (newCard.id != oldId) {
            commentDao.reassignCardId(oldId, newCard.id)
            // And the labels, for the same reason. They hung from the temporary `cardId` and the CASCADE took
            // them when it was deleted: a label added offline vanished from the phone and never reached the
            // server (seen on a device).
            labelDao.reassignCardId(oldId, newCard.id)
            // And the assignments, for the same reason.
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

    override suspend fun markCardAsSynced(cardId: Int) {
        val card = cardDao.getCardById(cardId)
        if (card != null) {
            // It has been uploaded, so what was recorded no longer applies.
            cardDao.updateCard(card.copy(syncStatus = SyncStatus.SYNCED, pendingFields = null))
        }
    }
    
    override suspend fun deletePendingCard(cardId: Int) {
        cardDao.deleteCardById(cardId)
    }

    override suspend fun enqueueFields(cardId: Int, fields: Set<String>) {
        val card = cardDao.getCardById(cardId) ?: return
        val allFields = fields + card.pendingFields?.split(",")?.filter { it.isNotBlank() }.orEmpty()
        cardDao.updateCard(
            card.copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = allFields.joinToString(","))
        )
    }

    /**
     * A card with a temporary id does not exist on the server yet. Any call with that id returns a
     * 403, which is taken for a rejection: renaming, moving, labelling or assigning it online, before
     * it drained, was refused with "403 Forbidden" and what was done was thrown away (measured). This
     * makes those operations take their offline path —save here and queue—, which is what they are:
     * the drain uploads them behind the card.
     */
    private class CardNotUploaded(cardId: Int) : Exception("Card $cardId isn't on the server yet")

    private fun requireOnServer(cardId: Int) {
        if (cardId < 0) throw CardNotUploaded(cardId)
    }
    
    override suspend fun getBoardIdForStack(stackId: Int): Int {
        val boardId = database.stackDao().getStackById(stackId)?.boardId
        if (boardId == null || boardId <= 0) {
            logger.e { "Stack $stackId not found or has invalid boardId, cannot sync card" }
            throw IllegalStateException("Stack $stackId not found or has invalid boardId")
        }
        return boardId
    }

    override suspend fun getPendingCreateCardsCount(): Int = cardDao.getPendingCreateCardsCount()
    override suspend fun getPendingUpdateCardsCount(): Int = cardDao.getPendingUpdateCardsCount()
    override suspend fun getPendingDeleteCardsCount(): Int = cardDao.getPendingDeleteCardsCount()

    // ── Offline copy-card-to-board (PENDING_CLONE) ──────────────────────────────
    override suspend fun getPendingCloneOps(): List<PendingCloneOp> =
        pendingCloneOpDao.getAll().map { it.toDomain() }

    override suspend fun executePendingClone(op: PendingCloneOp): Result<Card> =
        runCatching { executeClone(op) }

    override suspend fun getPendingCloneCardsCount(): Int = pendingCloneOpDao.count()

    override fun observePendingCloneCards(): kotlinx.coroutines.flow.Flow<List<Card>> =
        cardDao.observeCardsBySyncStatus(SyncStatus.PENDING_CLONE)
            .map { cards -> cards.map { it.toDomain() } }

    override suspend fun discardPendingClone(tempCardId: Int) {
        cardDao.deleteCardById(tempCardId)
        pendingCloneOpDao.deleteByTempCardId(tempCardId)
    }

    // Upcoming cards
    override fun observeCardsWithDueDate(): kotlinx.coroutines.flow.Flow<List<Card>> {
        return cardDao.observeCardsWithDueDate()
            .map { cards -> cards.map { it.toDomain() } }
    }

    override suspend fun getCardsWithDueDate(): List<Card> {
        return cardDao.getCardsWithDueDate().map { it.toDomain() }
    }

    override fun observeAllCards(): kotlinx.coroutines.flow.Flow<List<Card>> {
        return cardDao.observeAllCards()
            .map { cards -> cards.map { it.toDomain() } }
    }

    override suspend fun getAllCards(): List<Card> {
        return cardDao.getAllCards().map { it.toDomain() }
    }

    /**
     * The visible cards **with their assignees**.
     *
     * This used to map the bare row, so every card in *Upcoming* arrived with empty `assignedUsers`:
     * the ⋮ menu always offered "Assign to me" —also on ones you already have, and assigning yourself
     * again returns 400— and never "Unassign myself". `PENDING_DELETE` rows are excluded, as on the
     * board.
     */
    override fun observeVisibleCards(): kotlinx.coroutines.flow.Flow<List<Card>> {
        // Combined with `assigned_users`: Room only re-emits a query when a table it reads changes, and
        // the cards one does not read the assignees. Before, they were read once per emission and after
        // "Assign to me" the Upcoming list kept offering "Assign to me".
        return kotlinx.coroutines.flow.combine(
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

    override suspend fun getVisibleCards(): List<Card> {
        return cardDao.getVisibleCards().map { it.toDomain().withAssignees() }
    }

    private suspend fun Card.withAssignees(): Card = copy(
        assignedUsers = assignedUserDao.getVisibleAssignedUsersForCard(id).map { it.toDomain() }
    )

    // AssignedUsers sync methods
    override suspend fun getPendingAssignUsers(): List<AssignedUser> {
        return assignedUserDao.getAssignedUsersBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { it.toDomain() }
    }

    override suspend fun getPendingUnassignUsers(): List<AssignedUser> {
        return assignedUserDao.getAssignedUsersBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }

    override fun observePendingAssignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>> {
        return assignedUserDao.observeAssignedUsersBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { users -> users.map { it.toDomain() } }
    }

    override fun observePendingUnassignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>> {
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

    override fun observePendingLabelAssignments(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        labelDao.observeCardLabelsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { refs -> refs.map { it.toPending() } }

    override fun observePendingLabelRemovals(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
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

/**
 * Did the server REJECT the request, as opposed to not having been reachable?
 *
 * A client rejection (4xx) is not fixed by retrying: queueing it as a pending change only serves
 * to tell the user "saved" about something that will never be saved. 408 and 429 are excluded:
 * they are transient and deserve the offline queue just like a network failure.
 *
 * 5xx are also queued: the server is unwell at that moment, but the request was valid.
 */
private fun Throwable.isServerRejection(): Boolean {
    val http = this as? HttpException ?: return false
    // Neither is 401: it is the session, not the card (see `isAuthorizationFailure`).
    if (http.statusCode == 401 || http.statusCode == 408 || http.statusCode == 429) return false
    return http.statusCode in 400..499
}
