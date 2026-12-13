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
                // M6: delete + re-insert in one transaction so a mid-way failure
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
        // La marca va desde ANTES de insertar la fila hasta que tiene su id real: en ese hueco el
        // drenaje de la cola la tomaría por pendiente y la subiría otra vez (ver InFlightCreates).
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
            // QA-A5-09: un 403/401 no es estar sin red. En un tablero compartido de sólo lectura
            // esto fingía éxito —la tarjeta se quedaba en pantalla como `PENDING_CREATE`— y la cola
            // la reintentaba para siempre contra un servidor que siempre iba a decir que no. Se
            // tira la tarjeta optimista y se devuelve el fallo, que es lo que ha pasado.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "El servidor rechaza crear la tarjeta en el tablero $boardId" }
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
        // DATA-4 (autopass 2026-10-07, medido contra el NAS): el clon de Deck tampoco copia `color`
        // ni `startdate`. Se leen de la tarjeta de origen en Room —sigue ahí también cuando esto lo
        // drena la cola— y se reponen en el mismo PUT que la fecha de vencimiento.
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
                // DATA-4 / CARD-PUT-001: el PUT de Deck es un REEMPLAZO TOTAL, así que todo campo
                // omitido se RESETEA en el servidor. Este call site esquiva el merge point de
                // updateCard() y ya se acordaba de title/description/type/owner, pero no de color
                // ni startdate: restaurar la fecha del clon borraba su color y su fecha de inicio.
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
        // CARD-PUT-001: Deck's card PUT is a FULL REPLACE, not a patch. `CardService::update`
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
        // QA17-07b-04: lo que la cola aún no ha subido de esta tarjeta. Va ENCIMA de la copia del
        // servidor; si no, marcarla hecha en cuanto volvía la red mandaba el título del servidor y
        // se perdía el que se había cambiado sin red (medido). `null` = pendiente desde una versión
        // anterior, que no apuntaba los campos: se manda la copia local, como antes.
        val pendientes: Set<String>? = if (cachedEntity.syncStatus == SyncStatus.PENDING_UPDATE) {
            cachedEntity.pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()
        } else {
            emptySet()
        }
        fun <T> pendienteOServidor(campo: String, servidor: T, local: T): T =
            if (pendientes == null || campo in pendientes) local else servidor

        return try {
            exigeQueEsteEnElServidor(cardId)
            // QA17-03-01: la base del merge es la tarjeta **tal como está en el servidor ahora**, no
            // la copia local. Con la copia local, cambiar sólo el título reenviaba la descripción
            // de hace un rato y borraba en silencio lo que otro dispositivo o la web habían escrito
            // entretanto (medido: la descripción editada en la web volvió a la vieja). Si el GET
            // falla, se sigue con la copia local: sin red, el PUT también fallará y se encola.
            val current = try {
                deckApi.getCard(boardId = boardId, stackId = stackId, cardId = cardId).toDomain()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.w(e) { "No se pudo leer la card $cardId antes de guardarla; se usa la copia local" }
                cached
            }
            val card = deckApi.updateCard(
                boardId = boardId,
                stackId = stackId,
                cardId = cardId,
                title = request.title.orElse(pendienteOServidor("title", current.title, cached.title)),
                description = request.description.orElse(
                    pendienteOServidor("description", current.description, cached.description)
                ),
                type = current.type,
                // DATA-26: el dueño es el de la CARD, no el de la sesión.
                //
                // El PUT es full-replace (ver CARD-PUT-001 arriba), así que mandar
                // `account.username` reescribía el `owner` en el servidor: bastaba con editarle el
                // título a una tarjeta de un compañero en un tablero compartido para figurar como
                // su autor. Y no se recupera: el original se ha perdido. Aquí solo se reenvía lo
                // que ya había.
                owner = current.owner,
                order = request.order.orElse(pendienteOServidor("order", current.order, cached.order)),
                duedate = request.duedate.orElse(pendienteOServidor("duedate", current.duedate, cached.duedate)),
                done = request.done.orElse(pendienteOServidor("done", current.done, cached.done)),
                color = request.color.orElse(pendienteOServidor("color", current.color, cached.color)),
                startdate = request.startdate.orElse(
                    pendienteOServidor("startdate", current.startdate, cached.startdate)
                ),
                // Guarded server-side, so omitting it preserves it. Never auto-fill: sending
                // archived=true for an already-archived card makes the server throw. Un archivado
                // pendiente sí se manda, pero sólo si el servidor aún no lo tiene.
                archived = request.archived.orNull()
                    ?: cached.archived.takeIf {
                        pendienteOServidor("archived", false, true) && it != current.archived
                    }
            )

            // Update in database as synced
            val domainCard = card.toDomain()
            cardDao.updateCard(domainCard.toEntity())

            // Save label relationships
            saveCardLabelRelations(domainCard, boardId)

            Result.success(domainCard)
        } catch (e: Exception) {
            // DATA-5: no todo fallo es "estoy sin red".
            //
            // Antes, CUALQUIER excepción —incluido un 403 por haber perdido el permiso de
            // escritura en un tablero compartido, o un 400 por payload inválido— escribía la fila
            // como PENDING_UPDATE y devolvía Result.success: la app decía "guardado" y mostraba el
            // badge de pendiente. Encolar algo que el servidor RECHAZA no lo va a arreglar, solo
            // difiere el problema y hace creer al usuario que su texto está a salvo.
            if (e.isServerRejection()) {
                logger.w(e) { "El servidor rechazó la actualización de la card $cardId; no se encola" }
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
                // QA17-07-01: y se apunta QUÉ se tocó. El PUT de Deck reemplaza la tarjeta entera,
                // así que al drenar hay que reenviar lo demás tal y como esté en el servidor; si no,
                // esta edición pisa lo que se haya cambiado desde otro sitio mientras no había red.
                val camposTocados = buildSet {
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
                    pendingFields = camposTocados.joinToString(","),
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
        // QA17-07b-07: una tarjeta creada sin red que aún no ha subido no existe en el servidor. Se
        // borra aquí y ya, como hacen Notes y Bookmarks. Antes se mandaba el DELETE con el id
        // temporal, el servidor contestaba 403 y —desde QA17-08-01, que no encola los rechazos— la
        // app decía «Failed to delete card: 403», la tarjeta se quedaba y el siguiente drenaje la
        // subía (medido).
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
            // QA17-08-01: un rechazo del servidor NO es «estoy sin red». En un tablero compartido de
            // sólo lectura el 403 dejaba la tarjeta escondida del móvil y PENDING_DELETE para
            // siempre, sin decir nada, mientras en el servidor seguía ahí (medido en el device). Es
            // la misma regla que DATA-5 en crear y actualizar: lo que el servidor rechaza no se
            // encola, se deshace y se cuenta.
            if (card != null && e.isServerRejection()) {
                logger.w(e) { "El servidor rechazó el borrado de la card $cardId; no se encola" }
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
            exigeQueEsteEnElServidor(cardId)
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
                // DATA-3: mismo anti-clobber que en saveCardsWithRelationsInTransaction. El
                // reorder devuelve TODAS las cards del stack, no solo la movida, así que sin este
                // guard una edición offline de cualquier OTRA tarjeta del mismo stack se perdía
                // por el simple hecho de arrastrar una card. `Card.toEntity()` fuerza SYNCED.
                val existing = cardDao.getCardById(card.id)
                if (existing != null && existing.syncStatus != SyncStatus.SYNCED &&
                    card.id != cardId
                ) {
                    logger.d { "⏭️ Card ${card.id} pendiente de sync; no se pisa al reordenar" }
                } else if (card.id == cardId && existingCard?.syncStatus == SyncStatus.PENDING_UPDATE) {
                    // QA17-07b-05: la movida traía una edición hecha sin red que la cola aún no
                    // había subido. El reorder sólo sube la posición, así que pisarla con la copia
                    // del servidor tiraba esa edición (medido: mover la tarjeta al volver la red
                    // devolvía el título viejo). Se queda con la posición del servidor y con lo
                    // pendiente, y sigue en cola para que el drenaje lo suba.
                    cardDao.updateCard(card.toEntity().conLoPendienteDe(existingCard))
                } else {
                    cardDao.updateCard(card.toEntity())
                }
                // Save label relationships
                saveCardLabelRelations(card, boardId)
            }

            Result.success(domainCards)
        } catch (e: Exception) {
            // QA-A5-09: idem. Mover o reordenar una tarjeta donde no tienes permiso dejaba el
            // cambio en local y `PENDING_UPDATE` para siempre; el tablero se veía distinto de como
            // está en el servidor y la cola nunca drenaba.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "El servidor rechaza mover la tarjeta $cardId" }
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
     * QA17-07b-05: esta fila (recién llegada del servidor) con los campos que [local] tiene
     * pendientes de subir, y todavía en cola. `pendingFields` nulo = fila de una versión anterior:
     * se conserva todo lo local salvo la posición.
     */
    private fun CardEntity.conLoPendienteDe(local: CardEntity): CardEntity {
        val pendientes = local.pendingFields?.split(",")?.filter { it.isNotBlank() }?.toSet()
        fun <T> campo(nombre: String, servidor: T, suyo: T): T =
            if (pendientes == null || nombre in pendientes) suyo else servidor
        return copy(
            title = campo("title", title, local.title),
            description = campo("description", description, local.description),
            duedate = campo("duedate", duedate, local.duedate),
            archived = campo("archived", archived, local.archived),
            done = campo("done", done, local.done),
            color = campo("color", color, local.color),
            startdate = campo("startdate", startdate, local.startdate),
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
            exigeQueEsteEnElServidor(cardId)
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
            // DATA-5, como en updateCard. Un 400 («ya está asignado», «no es del tablero») no se
            // arregla reintentando: encolado, se quedaba en «Pending Sync» fallando en cada Sync. Así
            // nació la asignación duplicada de la card 818 (2026-09-11).
            if (e.isServerRejection()) {
                logger.w(e) { "El servidor rechazó asignar $userId a la card $cardId; no se encola" }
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
            exigeQueEsteEnElServidor(cardId)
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
            // DATA-5: lo mismo al quitarla — un 4xx encolado fallaría en cada Sync.
            if (e.isServerRejection()) {
                logger.w(e) { "El servidor rechazó quitar a $userId de la card $cardId; no se encola" }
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
            exigeQueEsteEnElServidor(cardId)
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
            // 401/403 no es estar sin red: el servidor ha dicho que no (tablero compartido de sólo
            // lectura). Encolarlo sería reintentarlo para siempre contra la misma negativa.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Server rejected the label for card $cardId; not queueing" }
                return Result.failure(e)
            }
            logger.w(e) { "Queueing label $labelId for card $cardId (offline)" }
            val enCola = labelDao.getCardLabelCrossRef(cardId, labelId)
            if (enCola?.syncStatus == SyncStatus.PENDING_DELETE) {
                // La tenía el servidor, la quitó sin red y la vuelve a poner: se queda como estaba
                // y no hay nada que mandar.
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
            exigeQueEsteEnElServidor(cardId)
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
            val enCola = labelDao.getCardLabelCrossRef(cardId, labelId)
            when (enCola?.syncStatus) {
                // La puso sin red y la quita antes de sincronizar: el servidor nunca la vio.
                SyncStatus.PENDING_CREATE -> labelDao.deleteCardLabel(cardId, labelId)
                // No está en local, así que tampoco hay nada que quitar en el servidor.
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
        // DATA-19: primero el padre nuevo, luego re-apuntar los hijos, y sólo entonces borrar el
        // viejo. El orden importa: los comentarios cuelgan de `cardId` con `onDelete = CASCADE`,
        // así que borrar la card temporal antes **se llevaba los comentarios escritos sin
        // conexión** — y justo al sincronizar, que es cuando el usuario cree que ya están a salvo.
        // Es el mismo orden que arreglaron DATA-10/11 en `replacePendingBoard`/`Stack`.
        cardDao.insertCard(newCard.toEntity())
        if (newCard.id != oldId) {
            commentDao.reassignCardId(oldId, newCard.id)
            // QA17-07-04: y las etiquetas, por lo mismo. Colgaban del `cardId` temporal y el CASCADE
            // se las llevaba al borrarlo: la etiqueta puesta sin red desaparecía del móvil y no
            // llegaba nunca al servidor (medido en el device).
            labelDao.reassignCardId(oldId, newCard.id)
            // QA17-07b-09: y las asignaciones, por lo mismo.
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
            // QA17-07-01: ya subió, así que lo apuntado deja de valer.
            cardDao.updateCard(card.copy(syncStatus = SyncStatus.SYNCED, pendingFields = null))
        }
    }
    
    override suspend fun deletePendingCard(cardId: Int) {
        cardDao.deleteCardById(cardId)
    }

    override suspend fun encolarCampos(cardId: Int, campos: Set<String>) {
        val card = cardDao.getCardById(cardId) ?: return
        val todos = campos + card.pendingFields?.split(",")?.filter { it.isNotBlank() }.orEmpty()
        cardDao.updateCard(card.copy(syncStatus = SyncStatus.PENDING_UPDATE, pendingFields = todos.joinToString(",")))
    }

    /**
     * QA17-07b-08: una tarjeta con id temporal aún no existe en el servidor. Cualquier llamada con
     * ese id vuelve con un 403, que desde DATA-5 se toma por un rechazo: renombrarla, moverla,
     * etiquetarla o asignarla con red, antes de que drenase, se negaba con «403 Forbidden» y lo
     * hecho se tiraba (medido). Esto hace que esas operaciones tomen su camino sin red —guardar
     * aquí y encolar—, que es lo que son: el drenaje las sube detrás de la tarjeta.
     */
    private class TarjetaSinSubir(cardId: Int) : Exception("La tarjeta $cardId aún no está en el servidor")

    private fun exigeQueEsteEnElServidor(cardId: Int) {
        if (cardId < 0) throw TarjetaSinSubir(cardId)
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
     * Las tarjetas visibles **con sus asignados**.
     *
     * QA-A5-04: esto mapeaba la fila a secas, así que toda tarjeta de *Upcoming* llegaba con
     * `assignedUsers` vacío: el ⋮ ofrecía siempre «Assign to me» —también en las que ya tienes, y
     * volver a asignarte devuelve 400— y nunca «Unassign myself». Se excluyen los `PENDING_DELETE`,
     * igual que hace el tablero.
     */
    override fun observeVisibleCards(): kotlinx.coroutines.flow.Flow<List<Card>> {
        // Combinado con `assigned_users`: Room sólo reemite una consulta cuando cambia una tabla que
        // lee, y la de tarjetas no lee los asignados. Antes se leían de una vez por emisión y tras
        // «Assign to me» la lista de Upcoming seguía ofreciendo «Assign to me» (autopass 2026-10-07).
        return kotlinx.coroutines.flow.combine(
            cardDao.observeVisibleCards(),
            assignedUserDao.observeVisibleAssignedUsers()
        ) { cards, asignados ->
            val porTarjeta = asignados.groupBy { it.cardId }
            cards.map { entity ->
                val card = entity.toDomain()
                card.copy(assignedUsers = porTarjeta[card.id].orEmpty().map { it.toDomain() })
            }
        }
    }

    override suspend fun getVisibleCards(): List<Card> {
        return cardDao.getVisibleCards().map { it.toDomain().conAsignados() }
    }

    private suspend fun Card.conAsignados(): Card = copy(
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

    // ---- Etiquetas de tarjeta en cola (QA-A13-05) ----

    override suspend fun getPendingLabelAssignments(): List<PendingCardLabel> =
        labelDao.getCardLabelsBySyncStatus(SyncStatus.PENDING_CREATE).map { it.aPendiente() }

    override suspend fun getPendingLabelRemovals(): List<PendingCardLabel> =
        labelDao.getCardLabelsBySyncStatus(SyncStatus.PENDING_DELETE).map { it.aPendiente() }

    override fun observePendingLabelAssignments(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        labelDao.observeCardLabelsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { refs -> refs.map { it.aPendiente() } }

    override fun observePendingLabelRemovals(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        labelDao.observeCardLabelsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { refs -> refs.map { it.aPendiente() } }

    override suspend fun markCardLabelAsSynced(cardId: Int, labelId: Int) {
        labelDao.updateCardLabelSyncStatus(cardId, labelId, SyncStatus.SYNCED)
    }

    override suspend fun deletePendingCardLabel(cardId: Int, labelId: Int) {
        labelDao.deleteCardLabel(cardId, labelId)
    }

    /** Los títulos son para la hoja de «Pending Sync»; si la fila ya no está, el id sirve igual. */
    private suspend fun CardLabelCrossRef.aPendiente(): PendingCardLabel = PendingCardLabel(
        cardId = cardId,
        labelId = labelId,
        cardTitle = cardDao.getCardById(cardId)?.title ?: "Card #$cardId",
        labelTitle = labelDao.getLabelsForCard(cardId).find { it.id == labelId }?.title
            ?: "Label #$labelId"
    )
}

/**
 * ¿El servidor RECHAZÓ la petición, en vez de no haber podido llegar a él?
 *
 * DATA-5. Un rechazo del cliente (4xx) no se arregla reintentando: encolarlo como cambio pendiente
 * solo sirve para decirle al usuario "guardado" sobre algo que nunca se va a guardar. Se excluyen
 * el 408 y el 429, que sí son transitorios y merecen la cola offline igual que un fallo de red.
 *
 * Los 5xx también se encolan: el servidor está mal en ese momento, pero la petición era válida.
 */
private fun Throwable.isServerRejection(): Boolean {
    val http = this as? HttpException ?: return false
    // 401 tampoco: es la sesión, no la tarjeta (QA17-07b-10, ver `isAuthorizationFailure`).
    if (http.statusCode == 401 || http.statusCode == 408 || http.statusCode == 429) return false
    return http.statusCode in 400..499
}
