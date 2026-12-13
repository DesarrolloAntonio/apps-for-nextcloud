package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class StackRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase,
    private val settings: Settings
) : StackRepository {

    private val logger = Logger.withTag("StackRepository")
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()

    /**
     * Upsert a stack without triggering CASCADE deletes.
     * Uses IGNORE + UPDATE instead of REPLACE to preserve foreign key relations
     * (cards, and subsequently attachments/comments that cascade from cards).
     */
    private suspend fun upsertStack(stack: StackEntity) {
        val insertResult = stackDao.insertStackIfNotExists(stack)
        if (insertResult == -1L) {
            // Stack already exists, update it (preserves cards/attachments/comments)
            stackDao.updateStack(stack)
        }
    }

    override suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>> {
        return try {
            val response = deckApi.getStacks(
                boardId = boardId,
                ifNoneMatch = getStacksEtag(boardId)
            )
            saveStacksEtag(boardId, response.etag)
            saveStacksToDatabase(response.stacks, boardId)
            marcarDescargado(boardId)

            val savedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
            Result.success(savedStacks)
        } catch (e: NotModifiedException) {
            logger.d { "Stacks for board $boardId already up to date" }
            marcarDescargado(boardId)
            val cachedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
            Result.success(cachedStacks)
        } catch (e: Exception) {
            logger.e(e) { "Failed to get stacks from API, trying cache" }

            try {
                val cachedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
                // COMMON-9 (autopass 2026-10-07): las LISTAS llegan con la lista de tableros
                // (`details=true`), sin tarjetas. Que haya listas en Room no quiere decir que el
                // tablero se haya descargado: abrir sin red uno que nunca se abrió enseñaba sus
                // listas vacías («No cards yet») en vez del error con «Retry». Sólo vale la caché
                // si este tablero se descargó alguna vez, o si ya tiene tarjetas en Room.
                val descargado = settings.hasKey(claveDescargado(boardId)) ||
                    hasLocalCards(boardId)
                if (cachedStacks.isNotEmpty() && descargado) {
                    Result.success(cachedStacks)
                } else {
                    Result.failure(Exception("No cached stacks available"))
                }
            } catch (dbError: Exception) {
                logger.e(dbError) { "Failed to get stacks from cache" }
                Result.failure(e)
            }
        }
    }
    
    override fun observeStacks(boardId: Int): Flow<List<Stack>> {
        return combine(
            stackDao.observeStacksByBoardId(boardId),
            cardDao.observeCardsByBoardId(boardId),
            database.attachmentDao().observeAttachmentsByBoardId(boardId),
            labelDao.observeCardLabelCrossRefs(),
            database.assignedUserDao().observeAssignedUsersByBoardId(boardId)
        ) { stackEntities, allCards, allAttachments, _, _ ->
            logger.d { "📊 observeStacks combine triggered - ${stackEntities.size} stacks, ${allCards.size} cards, ${allAttachments.size} attachments in DB" }
            val result = stackEntities.map { stackEntity ->
                val cardEntities = cardDao.getVisibleCardsByStackId(stackEntity.id)
                val cards = cardEntities.map { cardEntity ->
                    // getVisible*: la etiqueta quitada sin red sigue en la tabla para poder
                    // mandar el DELETE, pero no se pinta (QA-A13-05).
                    val labels = labelDao.getVisibleLabelsForCard(cardEntity.id).map { it.toDomain() }
                    // Use getVisibleAssignedUsersForCard to exclude PENDING_DELETE users
                    val assignedUsers = database.assignedUserDao()
                        .getVisibleAssignedUsersForCard(cardEntity.id)
                        .map { it.toDomain() }
                    val attachments = database.attachmentDao()
                        .getAttachmentsForCard(cardEntity.id)
                        .map { it.toDomain() }

                    if (cardEntity.attachmentCount > 0) {
                        logger.d { "📎 Card ${cardEntity.id} (${cardEntity.title}): attachmentCount=${cardEntity.attachmentCount}, loaded=${attachments.size}" }
                    }

                    cardEntity.toDomain().copy(
                        labels = labels.takeIf { it.isNotEmpty() },
                        assignedUsers = assignedUsers.takeIf { it.isNotEmpty() },
                        attachments = attachments.takeIf { it.isNotEmpty() }
                    )
                }
                stackEntity.toDomain().copy(cards = cards)
            }
            logger.d { "📊 observeStacks returning ${result.size} stacks with total ${result.sumOf { it.cards.size }} cards" }
            result
        }
        .distinctUntilChanged()
    }
    
    override suspend fun refreshStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit> {
        return try {
            val response = deckApi.getStacks(
                boardId = boardId,
                ifNoneMatch = null
            )
            saveStacksEtag(boardId, response.etag)
            val remoteStacks = response.stacks.map { it.toDomain() }
            mergeAndSaveStacks(remoteStacks, boardId)
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to refresh stacks for board $boardId" }
            Result.failure(e)
        }
    }
    
    override suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) {
        // En una transacción: Room avisa a los observadores una vez, con el orden ya entero.
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction { applyLocalOrderInTransaction(boardId, orderedStackIds) }
        }
    }

    /** El cuerpo de [applyLocalOrder], fuera de la transacción para poder testearlo. */
    internal suspend fun applyLocalOrderInTransaction(boardId: Int, orderedStackIds: List<Int>) {
        val position = orderedStackIds.withIndex().associate { (index, id) -> id to index }
        stackDao.getStacksByBoardId(boardId).forEach { stack ->
            val newOrder = position[stack.id] ?: return@forEach
            if (stack.order != newOrder) stackDao.updateStack(stack.copy(order = newOrder))
        }
    }

    private suspend fun mergeAndSaveStacks(
        remoteStacks: List<Stack>,
        boardId: Int
    ) {
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                mergeAndSaveStacksInTransaction(remoteStacks, boardId)
            }
        }
    }

    /**
     * El cuerpo de [mergeAndSaveStacks], fuera de la transacción para poder testearlo.
     *
     * `useWriterConnection` necesita el gestor de conexiones real de Room, así que con una base
     * falsa revienta — y como `refreshStacks` traga la excepción en un `Result.failure`, un test
     * escrito contra la transacción **pasaría sin ejecutar nada**. Separar el cuerpo es lo que
     * permite cubrir la parte que importa: qué se guarda y, sobre todo, qué se borra (`DATA-23`).
     * La atomicidad sigue estando donde estaba; eso sí que hace falta probarlo en un instrumentado.
     */
    internal suspend fun mergeAndSaveStacksInTransaction(
        remoteStacks: List<Stack>,
        boardId: Int
    ) {
        val remoteStackEntities = remoteStacks.map { it.toEntity(boardId) }
        val localStacks = stackDao.getStacksByBoardId(boardId)

        val mergedStacks = mergeStacksWithLocalChanges(localStacks, remoteStackEntities)

        mergedStacks.forEach { stackEntity ->
            upsertStack(stackEntity)
        }

        // Collect all remote card IDs per stack for cleanup
        val remoteCardIdsByStack = remoteStacks.associate { stack ->
            stack.id to stack.cards.map { it.id }.toSet()
        }

        // DATA-23: guardar TODO primero y limpiar DESPUÉS, comparando contra el tablero
        // entero.
        //
        // Antes se guardaba y se limpiaba stack por stack dentro del mismo bucle, y la
        // limpieza comparaba sólo contra las cards de ESE stack. Si alguien mueve una card
        // del stack A al B en el servidor, al procesar A la card ya no está en su lista
        // remota pero sigue en la tabla local apuntando a A: se **borraba**, y con ella sus
        // comentarios por CASCADE. Luego B la reinsertaba, así que la card «reaparecía» y
        // el usuario solo notaba que se habían esfumado los comentarios. Y dependía del
        // orden de iteración, o sea que a veces pasaba y a veces no.
        remoteStacks.forEach { remoteStack ->
            saveCardsWithRelationsInTransaction(remoteStack.cards, boardId)
        }

        // El conjunto de referencia es TODO lo que el servidor tiene en este tablero, no lo
        // de un stack suelto: así una card que sólo ha cambiado de sitio nunca cuenta como
        // borrada.
        val allRemoteCardIds = remoteCardIdsByStack.values.flatten().toSet()

        remoteStacks.forEach { remoteStack ->
            val localCardsInStack = cardDao.getCardsByStackId(remoteStack.id)
            val remoteCardIds = allRemoteCardIds

            localCardsInStack.forEach { localCard ->
                // Only delete if:
                // 1. Card is not in remote response (deleted on server)
                // 2. Card is SYNCED (not a local pending operation)
                // 3. Card has positive ID (not a local-only card)
                // 4. Card is NOT archived (archived cards are not returned by the
                //    regular /stacks endpoint, so their absence doesn't mean deletion)
                if (localCard.id !in remoteCardIds &&
                    localCard.syncStatus == SyncStatus.SYNCED &&
                    localCard.id > 0 &&
                    !localCard.archived) {
                    logger.d { "Removing card ${localCard.id} (${localCard.title}) - deleted on server" }
                    cardDao.deleteCardById(localCard.id)
                }
            }
        }

        val mergedIds = mergedStacks.map { it.id }.toSet()
        val localIds = localStacks.map { it.id }.toSet()
        val toDelete = localIds - mergedIds

        toDelete.forEach { stackId ->
            stackDao.deleteStackById(stackId)
        }
    }

    private fun mergeStacksWithLocalChanges(
        localStacks: List<StackEntity>,
        remoteStacks: List<StackEntity>
    ): List<StackEntity> {
        val localById = localStacks.associateBy { it.id }
        val remoteById = remoteStacks.associateBy { it.id }
        val merged = mutableListOf<StackEntity>()
        
        val allIds = (localById.keys + remoteById.keys).distinct()
        
        for (id in allIds) {
            val local = localById[id]
            val remote = remoteById[id]
            
            when {
                local != null && remote == null -> {
                    handleLocalOnlyStack(local)?.let { merged.add(it) }
                }
                local == null && remote != null -> {
                    handleRemoteOnlyStack(remote)?.let { merged.add(it) }
                }
                local != null && remote != null -> {
                    handleStackInBothPlaces(local, remote)?.let { merged.add(it) }
                }
            }
        }
        
        return merged
    }
    
    private fun handleLocalOnlyStack(local: StackEntity): StackEntity? {
        if (local.id < 0) {
            return when (local.syncStatus) {
                SyncStatus.PENDING_CREATE -> local
                else -> null
            }
        }
        
        return when (local.syncStatus) {
            SyncStatus.PENDING_CREATE -> local
            SyncStatus.PENDING_DELETE -> null
            SyncStatus.SYNCED,
            SyncStatus.PENDING_UPDATE,
            SyncStatus.PENDING_CLONE -> null
        }
    }
    
    private fun handleRemoteOnlyStack(remote: StackEntity): StackEntity? {
        return if (remote.deletedAt > 0) {
            null
        } else {
            remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }
    
    private fun handleStackInBothPlaces(
        local: StackEntity,
        remote: StackEntity
    ): StackEntity? {
        return when (local.syncStatus) {
            SyncStatus.PENDING_CREATE -> remote.copy(syncStatus = SyncStatus.SYNCED)
            SyncStatus.PENDING_UPDATE -> local
            SyncStatus.PENDING_DELETE -> local
            SyncStatus.SYNCED, SyncStatus.PENDING_CLONE -> {
                if (remote.lastModified > local.lastModified || remote.deletedAt != local.deletedAt) {
                    remote.copy(syncStatus = SyncStatus.SYNCED)
                } else {
                    local
                }
            }
        }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack> {
        return try {
            val stack = deckApi.createStack(
                boardId = boardId,
                title = title,
                order = order
            )
            
            val pendingStacks = stackDao.getStacksBySyncStatus(SyncStatus.PENDING_CREATE)
            pendingStacks.filter { 
                it.title == title && it.boardId == boardId 
            }.forEach { pendingStack ->
                stackDao.deleteStackById(pendingStack.id)
            }
            
            val syncedEntity = stack.toDomain().toEntity(boardId).copy(
                syncStatus = SyncStatus.SYNCED
            )
            upsertStack(syncedEntity)

            Result.success(stack.toDomain())
        } catch (e: Exception) {
            // 403/401 NO es estar sin red: el servidor lo ha rechazado y reintentarlo no va a
            // funcionar nunca. Encolarlo dejaría una columna «pendiente» para siempre. Ver
            // `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "No se puede crear la columna: el servidor lo ha rechazado (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to create stack online, creating offline" }
            try {
                val currentTime = Clock.System.now().epochSeconds
                // Detrás de la última del tablero. El caso de uso manda 999 por defecto, y con dos
                // columnas creadas sin red seguidas empataban y la segunda salía DELANTE de la
                // primera (medido 2026-10-08). El servidor asigna su propio orden al subirlas.
                val lastOrder = stackDao.getStacksByBoardId(boardId).maxOfOrNull { it.order }
                val localOrder = if (lastOrder != null && lastOrder >= order) lastOrder + 1 else order
                val localStack = Stack(
                    id = TempIds.next(),
                    boardId = boardId,
                    title = title,
                    order = localOrder,
                    etag = null,
                    lastModified = currentTime,
                    deletedAt = 0,
                    cards = emptyList()
                )

                val localEntity = localStack.toEntity(boardId).copy(
                    syncStatus = SyncStatus.PENDING_CREATE
                )

                upsertStack(localEntity)
                Result.success(localStack)
            } catch (dbError: Exception) {
                logger.e(dbError) { "Failed to create stack offline" }
                Result.failure(e)
            }
        }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest
    ): Result<Stack> {
        return try {
            val stack = deckApi.updateStack(
                boardId = boardId,
                stackId = stackId,
                title = request.title,
                order = request.order
            )
            
            val syncedEntity = stack.toDomain().toEntity(boardId).copy(
                syncStatus = SyncStatus.SYNCED
            )
            upsertStack(syncedEntity)

            Result.success(stack.toDomain())
        } catch (e: Exception) {
            // 403/401 NO es estar sin red: el servidor lo ha rechazado y reintentarlo no va a
            // funcionar nunca. Encolarlo dejaría una columna «pendiente» para siempre. Ver
            // `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "No se puede renombrar la columna: el servidor lo ha rechazado (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to update stack online, updating offline" }
            val existingStack = stackDao.getStackById(stackId)
            if (existingStack != null) {
                val currentTime = Clock.System.now().epochSeconds
                // Preserve PENDING_CREATE status if the stack was created offline
                val newSyncStatus = if (existingStack.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }
                val updatedStack = existingStack.copy(
                    title = request.title ?: existingStack.title,
                    order = request.order ?: existingStack.order,
                    syncStatus = newSyncStatus,
                    lastModified = currentTime
                )
                upsertStack(updatedStack)
                Result.success(updatedStack.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit> {
        return try {
            deckApi.deleteStack(
                boardId = boardId,
                stackId = stackId
            )
            stackDao.deleteStackById(stackId)
            Result.success(Unit)
        } catch (e: Exception) {
            // 403/401 NO es estar sin red: el servidor lo ha rechazado y reintentarlo no va a
            // funcionar nunca. Encolarlo dejaría una columna «pendiente» para siempre. Ver
            // `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "No se puede borrar la columna: el servidor lo ha rechazado (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to delete stack online, marking for deletion" }
            val existingStack = stackDao.getStackById(stackId)
            if (existingStack != null) {
                val currentTime = Clock.System.now().epochSeconds
                val deletedStack = existingStack.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    deletedAt = currentTime.toInt(),
                    lastModified = currentTime
                )
                upsertStack(deletedStack)
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }
    
    private suspend fun saveStacksToDatabase(
        stacks: List<StackDTO>,
        boardId: Int
    ) {
        // Use a single transaction to batch all database operations
        // This prevents multiple Flow emissions and improves performance
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                // Get local stacks before upserting to identify orphans
                val localStacks = stackDao.getStacksByBoardId(boardId)
                val serverStackIds = stacks.map { it.id }.toSet()

                // Delete local stacks not present in server response (excluding pending creates)
                val localStacksToDelete = localStacks.filter { localStack ->
                    localStack.id !in serverStackIds &&
                    localStack.syncStatus != SyncStatus.PENDING_CREATE &&
                    localStack.id >= 0 // Don't delete offline-created stacks (negative IDs)
                }

                if (localStacksToDelete.isNotEmpty()) {
                    logger.d { "🗑️ Deleting ${localStacksToDelete.size} orphaned stacks for board $boardId" }
                    localStacksToDelete.forEach { stack ->
                        logger.d { "  🗑️ Deleting orphaned stack: ${stack.title} (id=${stack.id})" }
                        stackDao.deleteStackById(stack.id)
                    }
                }

                // Upsert stacks from server
                stacks.forEach { stackDto ->
                    upsertStack(stackDto.toDomain().toEntity(boardId))
                }

                // Collect all remote card IDs per stack for cleanup
                val remoteCardIdsByStack = stacks.associate { stackDto ->
                    stackDto.id to (stackDto.cards?.map { it.id }?.toSet() ?: emptySet())
                }

                // FIRST: Save all cards from all stacks (this updates stackId for moved cards)
                stacks.forEach { stackDto ->
                    stackDto.cards?.let { cards ->
                        saveCardsWithRelationsInTransaction(cards.map { it.toDomain() }, boardId)
                    }
                }

                // THEN: Clean up cards that no longer belong to each stack
                // This must happen AFTER all cards are saved, so moved cards already have their new stackId
                stacks.forEach { stackDto ->
                    val localCardsInStack = cardDao.getCardsByStackId(stackDto.id)
                    val remoteCardIds = remoteCardIdsByStack[stackDto.id] ?: emptySet()

                    localCardsInStack.forEach { localCard ->
                        // Only delete if:
                        // 1. Card is not in remote response for this stack
                        // 2. Card is SYNCED (not a local pending operation)
                        // 3. Card has positive ID (not a local-only card)
                        // 4. Card is NOT archived (archived cards are not returned by the
                        //    regular /stacks endpoint, so their absence doesn't mean deletion)
                        if (localCard.id !in remoteCardIds &&
                            localCard.syncStatus == SyncStatus.SYNCED &&
                            localCard.id > 0 &&
                            !localCard.archived) {
                            logger.d { "🗑️ Removing card ${localCard.id} (${localCard.title}) from stack ${stackDto.id} - deleted on server" }
                            cardDao.deleteCardById(localCard.id)
                        }
                    }
                }
            }
        }
        logger.d { "✅ Saved ${stacks.size} stacks with cards in single transaction" }
    }

    private suspend fun saveCardsWithRelationsInTransaction(cards: List<Card>, boardId: Int) {
        val assignedUserDao = database.assignedUserDao()

        cards.forEach { card ->
            try {
                // Use IGNORE + UPDATE instead of REPLACE to preserve foreign key relations
                // (attachments, comments, etc. that have CASCADE delete on CardEntity)
                val insertResult = cardDao.insertCardIfNotExists(card.toEntity())
                if (insertResult == -1L) {
                    // DATA-3: anti-clobber. `Card.toEntity()` escribe syncStatus = SYNCED
                    // incondicionalmente (DatabaseDeckMappers.kt:167), así que sobrescribir aquí
                    // una fila con edición offline pendiente la borraba de la pantalla Y perdía el
                    // estado que el sync necesita para subirla. Peor con PENDING_DELETE: la
                    // tarjeta borrada sin red RESUCITABA al abrir el tablero.
                    //
                    // Es el mismo criterio que ya se aplica a los stacks en
                    // handleStackInBothPlaces (PENDING_UPDATE/PENDING_DELETE → gana lo local);
                    // las cards se habían quedado sin él.
                    val existing = cardDao.getCardById(card.id)
                    if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
                        logger.d {
                            "⏭️ Card ${card.id} tiene cambios locales (${existing.syncStatus}); " +
                                "no se pisa con la versión del servidor"
                        }
                    } else {
                        // Card already exists, update it (preserves attachments/comments)
                        cardDao.updateCard(card.toEntity())
                    }
                }
                // Poda las que el servidor ya no tiene, dejando en pie lo que está en cola
                // (QA-A13-05) — igual que las asignaciones de abajo.
                labelDao.deleteSyncedCardLabelsForCard(card.id)

                card.labels?.forEach { label ->
                    try {
                        // Use IGNORE to avoid CASCADE deletes when label already exists
                        labelDao.insertLabelIfNotExists(label.toEntity(boardId))
                        labelDao.insertCardLabelCrossRefIfAbsent(
                            CardLabelCrossRef(
                                cardId = card.id,
                                labelId = label.id
                            )
                        )
                    } catch (e: Exception) {
                        logger.e(e) { "❌ Failed to insert label ${label.id} (${label.title}) for card ${card.id}" }
                    }
                }

                // Prune assignments removed on the server: drop the SYNCED rows and
                // re-insert the server's current list below; PENDING_* rows survive
                // (mirrors the labels delete+reinsert above).
                assignedUserDao.deleteSyncedAssignedUsersForCard(card.id)

                card.assignedUsers?.forEach { assignedUser ->
                    try {
                        assignedUserDao.insertAssignedUser(assignedUser.toEntity())
                    } catch (e: Exception) {
                        logger.w(e) { "Failed to insert assigned user" }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to save card ${card.title}" }
            }
        }
    }

    private fun getStacksEtagKey(boardId: Int) = "deck_stacks_etag_$boardId"

    private fun getStacksEtag(boardId: Int): String? =
        settings.getStringOrNull(getStacksEtagKey(boardId))

    private fun saveStacksEtag(boardId: Int, etag: String?) {
        val key = getStacksEtagKey(boardId)
        if (etag.isNullOrBlank()) {
            settings.remove(key)
        } else {
            settings[key] = etag
        }
    }

    override suspend fun hasPendingOperations(boardId: Int): Boolean {
        return stackDao.getStacksByBoardId(boardId)
            .any { it.syncStatus != SyncStatus.SYNCED }
    }

    override suspend fun getPendingCreateStacks(boardId: Int): List<Stack> {
        return getPendingStacks(boardId, SyncStatus.PENDING_CREATE)
    }

    override suspend fun getPendingUpdateStacks(boardId: Int): List<Stack> {
        return getPendingStacks(boardId, SyncStatus.PENDING_UPDATE)
    }

    override suspend fun getPendingDeleteStacks(boardId: Int): List<Stack> {
        return getPendingStacks(boardId, SyncStatus.PENDING_DELETE)
    }

    override fun observePendingCreateStacks(boardId: Int): Flow<List<Stack>> {
        return observePendingStacks(boardId, SyncStatus.PENDING_CREATE)
    }

    override fun observePendingUpdateStacks(boardId: Int): Flow<List<Stack>> {
        return observePendingStacks(boardId, SyncStatus.PENDING_UPDATE)
    }

    override fun observePendingDeleteStacks(boardId: Int): Flow<List<Stack>> {
        return observePendingStacks(boardId, SyncStatus.PENDING_DELETE)
    }

    private suspend fun getPendingStacks(boardId: Int, status: SyncStatus): List<Stack> {
        return stackDao.getStacksBySyncStatus(status)
            .filter { it.boardId == boardId }
            .map { it.toDomain() }
    }

    private fun observePendingStacks(boardId: Int, status: SyncStatus): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(status)
            .map { stacks ->
                stacks.filter { it.boardId == boardId }.map { it.toDomain() }
            }
    }

    override suspend fun markStackAsSynced(stackId: Int) {
        stackDao.updateSyncStatus(stackId, SyncStatus.SYNCED)
    }

    override suspend fun discardPendingStackUpdate(stackId: Int) {
        stackDao.discardLocalUpdate(stackId)
    }

    override suspend fun undoPendingStackDelete(stackId: Int) {
        stackDao.undoLocalDelete(stackId)
    }

    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {
        val syncedStack = newStack.toEntity(newStack.boardId).copy(syncStatus = SyncStatus.SYNCED)

        // DATA-10: mismo id = nada que reemplazar. Sin el guard, el deleteStackById de abajo
        // borraba la lista recién re-apuntada y se llevaba sus tarjetas por CASCADE.
        if (oldId == newStack.id) {
            upsertStack(syncedStack)
            return
        }

        // DATA-11: la lista nueva va PRIMERO. Antes se re-apuntaban las cards a un stackId que
        // todavía no existía en la tabla de stacks: violación de FK justo antes de borrar el stack
        // del que colgaban.
        upsertStack(syncedStack)

        cardDao.getCardsByStackId(oldId).forEach { card ->
            // Use updateCard to preserve foreign key relations (attachments, comments)
            cardDao.updateCard(card.copy(stackId = newStack.id))
        }

        stackDao.deleteStackById(oldId)
    }

    override suspend fun deletePendingStack(stackId: Int) {
        stackDao.deleteStackById(stackId)
    }

    override suspend fun clearStacksCache(boardId: Int) {
        logger.d { "🧹 Clearing stacks ETag cache for board $boardId" }
        saveStacksEtag(boardId, null)
    }

    private fun claveDescargado(boardId: Int) = "deck_stacks_loaded_$boardId"

    private fun marcarDescargado(boardId: Int) {
        settings[claveDescargado(boardId)] = true
    }

    override suspend fun clearAllStacksEtags() {
        // Se barre por prefijo porque hay una clave por tablero y, cuando esto se llama desde el
        // logout, la tabla de boards ya está vacía: no queda de dónde sacar los ids.
        val prefix = getStacksEtagKey(0).removeSuffix("0")
        val stale = settings.keys.filter { it.startsWith(prefix) }
        stale.forEach { settings.remove(it) }
        // También las marcas de «descargado» (COMMON-9): son de la cuenta que se va.
        settings.keys.filter { it.startsWith("deck_stacks_loaded_") }.forEach { settings.remove(it) }
        logger.d { "🧹 Cleared ${stale.size} per-board stacks ETag(s)" }
    }

    override suspend fun fetchArchivedCards(boardId: Int): Result<Unit> {
        return try {
            val archivedStacks = deckApi.getArchivedStacks(boardId)
            logger.d { "📦 Fetched ${archivedStacks.size} archived stacks for board $boardId" }

            // Collect all archived card IDs from server
            val remoteArchivedCardIds = archivedStacks
                .flatMap { it.cards }
                .map { it.id }
                .toSet()

            database.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    archivedStacks.forEach { stackDto ->
                        // Ensure the stack exists in DB (it should, since archived cards
                        // belong to existing stacks)
                        val stackEntity = stackDto.toDomain().toEntity(boardId)
                        val existingStack = stackDao.getStackById(stackEntity.id)
                        if (existingStack == null) {
                            upsertStack(stackEntity)
                        }

                        // Save archived cards with their relations
                        saveCardsWithRelationsInTransaction(
                            stackDto.cards.map { it.toDomain() },
                            boardId
                        )
                    }

                    // Remove archived cards that no longer exist on server
                    // (e.g., deleted via web interface)
                    val stacks = stackDao.getStacksByBoardId(boardId)
                    stacks.forEach { stack ->
                        val localCards = cardDao.getCardsByStackId(stack.id)
                        localCards.forEach { localCard ->
                            if (localCard.archived &&
                                localCard.syncStatus == SyncStatus.SYNCED &&
                                localCard.id > 0 &&
                                localCard.id !in remoteArchivedCardIds
                            ) {
                                logger.d { "🗑️ Removing archived card ${localCard.id} - deleted on server" }
                                cardDao.deleteCardById(localCard.id)
                            }
                        }
                    }
                }
            }

            val totalArchivedCards = archivedStacks.sumOf { it.cards.size }
            logger.d { "✅ Saved $totalArchivedCards archived cards for board $boardId" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to fetch archived cards for board $boardId" }
            Result.failure(e)
        }
    }

    override suspend fun hasLocalCards(boardId: Int): Boolean {
        val stacks = stackDao.getStacksByBoardId(boardId)
        return stacks.any { stack ->
            cardDao.getCardsByStackId(stack.id).isNotEmpty()
        }
    }

    override suspend fun getPendingCreateStacksCount(boardId: Int): Int = stackDao.getPendingCreateStacksCount(boardId)
    override suspend fun getPendingUpdateStacksCount(boardId: Int): Int = stackDao.getPendingUpdateStacksCount(boardId)
    override suspend fun getPendingDeleteStacksCount(boardId: Int): Int = stackDao.getPendingDeleteStacksCount(boardId)

    override suspend fun getTotalPendingCreateStacksCount(): Int = stackDao.getTotalPendingCreateStacksCount()
    override suspend fun getTotalPendingUpdateStacksCount(): Int = stackDao.getTotalPendingUpdateStacksCount()
    override suspend fun getTotalPendingDeleteStacksCount(): Int = stackDao.getTotalPendingDeleteStacksCount()

    override fun observeAllPendingCreateStacks(): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { stacks -> stacks.map { it.toDomain() } }
    }

    override fun observeAllPendingUpdateStacks(): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { stacks -> stacks.map { it.toDomain() } }
    }

    override fun observeAllPendingDeleteStacks(): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { stacks -> stacks.map { it.toDomain() } }
    }

    override suspend fun getLocalStackIds(boardId: Int): Set<Int> =
        stackDao.getStacksByBoardId(boardId).map { it.id }.toSet()

    override suspend fun getStackIdForCard(cardId: Int): Int {
        val card = cardDao.getCardById(cardId)
            ?: throw IllegalStateException("Card $cardId not found")
        return card.stackId
    }
}
