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
                // The LISTS arrive with the board list (`details=true`), without cards. Having lists in Room
                // does not mean the board was downloaded: opening offline one that was never opened showed its
                // lists empty ("No cards yet") instead of the error with "Retry". The cache is only valid if
                // this board was downloaded at some point, or if it already has cards in Room.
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
                    // getVisible*: a label removed offline stays in the table so the DELETE can be
                    // sent, but it is not drawn.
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
        // In one transaction: Room notifies observers once, with the order already complete.
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction { applyLocalOrderInTransaction(boardId, orderedStackIds) }
        }
    }

    /** The body of [applyLocalOrder], outside the transaction so it can be tested. */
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
     * The body of [mergeAndSaveStacks], outside the transaction so it can be tested.
     *
     * `useWriterConnection` needs Room's real connection manager, so with a fake database it blows up
     * — and since `refreshStacks` swallows the exception into a `Result.failure`, a test written
     * against the transaction **would pass without running anything**. Splitting out the body is what
     * allows covering the part that matters: what is saved and, above all, what is deleted.
     * Atomicity is still where it was; that one does need to be tested in an instrumented test.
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

        // Save EVERYTHING first and clean up AFTERWARDS, comparing against the whole board.
        //
        // Before, saving and cleaning happened stack by stack inside the same loop, and the cleanup
        // only compared against the cards of THAT stack. If someone moves a card from stack A to B on
        // the server, when processing A the card is no longer in its remote list but is still in the
        // local table pointing at A: it was **deleted**, and its comments with it by CASCADE. Then B
        // reinserted it, so the card "reappeared" and the user only noticed that the comments had
        // vanished. And it depended on iteration order, so it sometimes happened and sometimes did not.
        remoteStacks.forEach { remoteStack ->
            saveCardsWithRelationsInTransaction(remoteStack.cards, boardId)
        }

        // The reference set is EVERYTHING the server has on this board, not that of a single stack: so
        // a card that has only moved never counts as deleted.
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
            // A 403/401 is NOT being offline: the server rejected it and retrying will never work.
            // Queueing it would leave a "pending" column forever. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Cannot create the column: the server rejected it (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to create stack online, creating offline" }
            try {
                val currentTime = Clock.System.now().epochSeconds
                // Behind the last one on the board. The use case sends 999 by default, and with two columns
                // created offline in a row they tied and the second one ended up IN FRONT of the first. The
                // server assigns its own order when they are uploaded.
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
            // A 403/401 is NOT being offline: the server rejected it and retrying will never work.
            // Queueing it would leave a "pending" column forever. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Cannot rename the column: the server rejected it (${(e as HttpException).statusCode})" }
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
            // A 403/401 is NOT being offline: the server rejected it and retrying will never work.
            // Queueing it would leave a "pending" column forever. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Cannot delete the column: the server rejected it (${(e as HttpException).statusCode})" }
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
                    // Anti-clobber. `Card.toEntity()` writes syncStatus = SYNCED
                    // unconditionally (DatabaseDeckMappers.kt:167), so overwriting here a row with a pending
                    // offline edit erased it from the screen AND lost the state the sync needs to upload it.
                    // Worse with PENDING_DELETE: a card deleted offline CAME BACK when opening the board.
                    //
                    // It is the same criterion already applied to stacks in handleStackInBothPlaces
                    // (PENDING_UPDATE/PENDING_DELETE → the local one wins); cards were left without it.
                    val existing = cardDao.getCardById(card.id)
                    if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
                        logger.d {
                            "⏭️ Card ${card.id} has local changes (${existing.syncStatus}); " +
                                "not overwriting with the server version"
                        }
                    } else {
                        // Card already exists, update it (preserves attachments/comments)
                        cardDao.updateCard(card.toEntity())
                    }
                }
                // Prune the ones the server no longer has, leaving what is queued — same as the
                // assignments below.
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

        // Same id = nothing to replace. Without the guard, the deleteStackById below would delete the
        // stack just re-pointed and take its cards with it by CASCADE.
        if (oldId == newStack.id) {
            upsertStack(syncedStack)
            return
        }

        // The new list goes FIRST. Before, the cards were re-pointed to a stackId that did not yet
        // exist in the stacks table: an FK violation right before deleting the stack they hung from.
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
        // Swept by prefix because there is one key per board and, when this is called from logout, the
        // boards table is already empty: there is nowhere left to get the ids from.
        val prefix = getStacksEtagKey(0).removeSuffix("0")
        val stale = settings.keys.filter { it.startsWith(prefix) }
        stale.forEach { settings.remove(it) }
        // Also the "downloaded" marks: they belong to the account that is leaving.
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
