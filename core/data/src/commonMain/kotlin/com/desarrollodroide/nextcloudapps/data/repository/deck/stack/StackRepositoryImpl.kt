package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlin.time.ExperimentalTime

class StackRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase
) : StackRepository {
    
    private val logger = Logger.withTag("StackRepository")
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()
    
    override suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>> {
        return try {
            val stacks = deckApi.getStacks(boardId = boardId)
            saveStacksToDatabase(stacks, boardId)
            
            // SSOT: Return from database, not from API
            val savedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
            Result.success(savedStacks)
        } catch (e: Exception) {
            logger.e(e) { "Failed to get stacks from API, trying cache" }
            
            try {
                val cachedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
                if (cachedStacks.isNotEmpty()) {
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
        logger.d { "👀 Starting to observe stacks for board $boardId" }
        
        // Combine both stack changes AND card changes to trigger updates
        return combine(
            stackDao.observeStacksByBoardId(boardId),
            cardDao.observeCardsByBoardId(boardId)
        ) { stackEntities, _ ->
            logger.d { "🗄️ DB emitted ${stackEntities.size} stack entities for board $boardId" }
            stackEntities.map { stackEntity ->
                val cardEntities = cardDao.getCardsByStackId(stackEntity.id)
                val cards = cardEntities.map { cardEntity ->
                    val labels = labelDao.getLabelsForCard(cardEntity.id).map { it.toDomain() }
                    val assignedUsers = database.assignedUserDao()
                        .getAssignedUsersForCard(cardEntity.id)
                        .map { it.toDomain() }
                    
                    cardEntity.toDomain().copy(
                        labels = labels.takeIf { it.isNotEmpty() },
                        assignedUsers = assignedUsers.takeIf { it.isNotEmpty() }
                    )
                }
                logger.d { "  Stack ${stackEntity.title}: ${cards.size} cards" }
                stackEntity.toDomain().copy(cards = cards)
            }
        }
    }
    
    override suspend fun refreshStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit> {
        return try {
            logger.d { "🔄 Refreshing stacks for board $boardId from API" }
            val stacksDTO = deckApi.getStacks(boardId = boardId)
            logger.d { "✅ Got ${stacksDTO.size} stacks from API for board $boardId" }
            
            val remoteStacks = stacksDTO.map { it.toDomain() }
            
            // Merge with local changes
            mergeAndSaveStacks(remoteStacks, boardId)
            
            logger.d { "💾 Merge and save completed for board $boardId" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "❌ Failed to refresh stacks for board $boardId" }
            Result.failure(e)
        }
    }
    
    private suspend fun mergeAndSaveStacks(
        remoteStacks: List<Stack>,
        boardId: Int
    ) {
        val remoteStackEntities = remoteStacks.map { it.toEntity(boardId) }
        val localStacks = stackDao.getStacksByBoardId(boardId)
        
        val mergedStacks = mergeStacksWithLocalChanges(localStacks, remoteStackEntities)
        
        // PRIMERO: Save merged stacks (insert/update)
        mergedStacks.forEach { stackEntity ->
            stackDao.insertStack(stackEntity)
        }
        
        // Save cards for each remote stack with their relationships
        remoteStacks.forEach { remoteStack ->
            remoteStack.cards.forEach { card ->
                try {
                    cardDao.insertCard(card.toEntity())
                    
                    // Save labels and card-label relationships
                    card.labels?.forEach { label ->
                        try {
                            labelDao.insertLabel(label.toEntity(boardId))
                            labelDao.insertCardLabelCrossRef(
                                CardLabelCrossRef(
                                    cardId = card.id,
                                    labelId = label.id
                                )
                            )
                        } catch (e: Exception) {
                            logger.w(e) { "Failed to save label for card ${card.id}" }
                        }
                    }
                    
                    // Save assigned users
                    card.assignedUsers?.forEach { assignedUser ->
                        try {
                            database.assignedUserDao().insertAssignedUser(assignedUser.toEntity())
                        } catch (e: Exception) {
                            logger.w(e) { "Failed to save assigned user for card ${card.id}" }
                        }
                    }
                } catch (e: Exception) {
                    logger.e(e) { "Failed to save card ${card.title}" }
                }
            }
        }
        
        // DESPUÉS: Delete stacks that are no longer on server (ahora que los nuevos ya están guardados)
        val mergedIds = mergedStacks.map { it.id }.toSet()
        val localIds = localStacks.map { it.id }.toSet()
        val toDelete = localIds - mergedIds
        
        logger.d { "Stacks to delete for board $boardId: $toDelete" }
        
        toDelete.forEach { stackId ->
            logger.d { "Deleting stack $stackId (not in server response)" }
            stackDao.deleteStackById(stackId)
        }
    }
    
    private fun mergeStacksWithLocalChanges(
        localStacks: List<com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity>,
        remoteStacks: List<com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity>
    ): List<com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity> {
        val localById = localStacks.associateBy { it.id }
        val remoteById = remoteStacks.associateBy { it.id }
        val merged = mutableListOf<com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity>()
        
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
        
        logger.d { "Merged ${merged.size} stacks from ${localStacks.size} local and ${remoteStacks.size} remote" }
        return merged
    }
    
    private fun handleLocalOnlyStack(
        local: com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
    ): com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity? {
        if (local.id < 0) {
            return when (local.syncStatus) {
                com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE -> {
                    logger.d { "Keeping local pending create for stack ${local.id}" }
                    local
                }
                else -> {
                    logger.d { "Stack ${local.id} has negative ID but not PENDING_CREATE, removing" }
                    null
                }
            }
        }
        
        return when (local.syncStatus) {
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE -> {
                logger.d { "Keeping local pending create for stack ${local.id}" }
                local
            }
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_DELETE -> {
                logger.d { "Stack ${local.id} marked for deletion" }
                null
            }
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED,
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_UPDATE -> {
                logger.d { "Stack ${local.id} was deleted on server, removing locally" }
                null
            }
        }
    }
    
    private fun handleRemoteOnlyStack(
        remote: com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
    ): com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity? {
        return if (remote.deletedAt > 0) {
            logger.d { "Stack ${remote.id} is deleted on server (deletedAt=${remote.deletedAt})" }
            null
        } else {
            logger.d { "New stack ${remote.id} from server" }
            remote.copy(syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED)
        }
    }
    
    private fun handleStackInBothPlaces(
        local: com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity,
        remote: com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
    ): com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity? {
        return when (local.syncStatus) {
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE -> {
                logger.d { "Stack ${local.id}: PENDING_CREATE but exists on server, using server version" }
                remote.copy(syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED)
            }
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_UPDATE -> {
                logger.d { "Stack ${local.id}: has pending local changes, keeping local version" }
                local
            }
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_DELETE -> {
                logger.d { "Stack ${local.id}: marked for deletion, keeping pending delete" }
                local
            }
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED -> {
                if (remote.lastModified > local.lastModified || remote.deletedAt != local.deletedAt) {
                    logger.d { "Server version newer for stack ${local.id}" }
                    remote.copy(syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED)
                } else {
                    logger.d { "Local version same or newer for stack ${local.id}" }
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
            
            val pendingStacks = stackDao.getStacksBySyncStatus(
                com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE
            )
            pendingStacks.filter { 
                it.title == title && it.boardId == boardId 
            }.forEach { pendingStack ->
                stackDao.deleteStackById(pendingStack.id)
            }
            
            val syncedEntity = stack.toDomain().toEntity(boardId).copy(
                syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED
            )
            stackDao.insertStack(syncedEntity)
            
            Result.success(stack.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to create stack online, creating offline" }
            try {
                val currentTime = kotlin.time.Clock.System.now().epochSeconds
                val localStack = Stack(
                    id = -currentTime.toInt(),
                    boardId = boardId,
                    title = title,
                    order = order,
                    etag = null,
                    lastModified = currentTime,
                    deletedAt = 0,
                    cards = emptyList()
                )
                
                val localEntity = localStack.toEntity(boardId).copy(
                    syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE
                )
                
                stackDao.insertStack(localEntity)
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
                syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED
            )
            stackDao.insertStack(syncedEntity)
            
            Result.success(stack.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to update stack online, updating offline" }
            val existingStack = stackDao.getStackById(stackId)
            if (existingStack != null) {
                val currentTime = kotlin.time.Clock.System.now().epochSeconds
                val updatedStack = existingStack.copy(
                    title = request.title ?: existingStack.title,
                    order = request.order ?: existingStack.order,
                    syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_UPDATE,
                    lastModified = currentTime
                )
                stackDao.insertStack(updatedStack)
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
            logger.e(e) { "Failed to delete stack online, marking for deletion" }
            val existingStack = stackDao.getStackById(stackId)
            if (existingStack != null) {
                val currentTime = kotlin.time.Clock.System.now().epochSeconds
                val deletedStack = existingStack.copy(
                    syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_DELETE,
                    deletedAt = currentTime.toInt(),
                    lastModified = currentTime
                )
                stackDao.insertStack(deletedStack)
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }
    
    // Private helper: Save stacks to database (similar to BoardRepository.saveBoardWithDetails)
    private suspend fun saveStacksToDatabase(
        stacks: List<StackDTO>,
        boardId: Int
    ) {
        logger.d { "💾 Saving ${stacks.size} stacks to database for board $boardId" }
        
        // Insert stacks first to respect FOREIGN KEY constraints
        stacks.forEach { stackDto ->
            try {
                stackDao.insertStack(stackDto.toDomain().toEntity(boardId))
                logger.d { "  ✅ Inserted stack: ${stackDto.title} (id=${stackDto.id})" }
            } catch (e: Exception) {
                logger.e(e) { "  ❌ Failed to insert stack ${stackDto.title}" }
            }
        }
        
        // Then insert cards (they reference stacks)
        var totalCards = 0
        stacks.forEach { stackDto ->
            stackDto.cards?.forEach { cardDto ->
                try {
                    cardDao.insertCard(cardDto.toDomain().toEntity())
                    totalCards++
                    
                    // Save labels (they reference board)
                    cardDto.labels?.forEach { labelDto ->
                        try {
                            labelDao.insertLabel(labelDto.toDomain().toEntity(boardId))
                            // Save card-label relationship
                            labelDao.insertCardLabelCrossRef(
                                CardLabelCrossRef(
                                    cardId = cardDto.id,
                                    labelId = labelDto.id
                                )
                            )
                        } catch (e: Exception) {
                            logger.w(e) { "Failed to insert label ${labelDto.title}" }
                        }
                    }
                    
                    // Save assigned users
                    cardDto.assignedUsers?.forEach { assignedUserDto ->
                        try {
                            database.assignedUserDao().insertAssignedUser(
                                assignedUserDto.toDomain().toEntity()
                            )
                        } catch (e: Exception) {
                            logger.w(e) { "Failed to insert assigned user" }
                        }
                    }
                } catch (e: Exception) {
                    logger.e(e) { "  ❌ Failed to insert card ${cardDto.title}" }
                }
            }
        }
        
        logger.d { "✅ Saved $totalCards total cards across ${stacks.size} stacks" }
    }
    
    // Sync-specific methods
    override suspend fun hasPendingOperations(boardId: Int): Boolean {
        val allStacks = stackDao.getStacksByBoardId(boardId)
        val pendingCreate = allStacks.any { 
            it.syncStatus == com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE 
        }
        val pendingUpdate = allStacks.any { 
            it.syncStatus == com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_UPDATE 
        }
        val pendingDelete = allStacks.any { 
            it.syncStatus == com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_DELETE 
        }
        
        return pendingCreate || pendingUpdate || pendingDelete
    }
    
    override suspend fun getPendingCreateStacks(boardId: Int): List<Stack> {
        return stackDao.getStacksBySyncStatus(
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE
        ).filter { it.boardId == boardId }.map { it.toDomain() }
    }
    
    override suspend fun getPendingUpdateStacks(boardId: Int): List<Stack> {
        return stackDao.getStacksBySyncStatus(
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_UPDATE
        ).filter { it.boardId == boardId }.map { it.toDomain() }
    }
    
    override suspend fun getPendingDeleteStacks(boardId: Int): List<Stack> {
        return stackDao.getStacksBySyncStatus(
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_DELETE
        ).filter { it.boardId == boardId }.map { it.toDomain() }
    }
    
    override fun observePendingCreateStacks(boardId: Int): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_CREATE
        ).map { stacks -> 
            stacks.filter { it.boardId == boardId }.map { it.toDomain() }
        }
    }
    
    override fun observePendingUpdateStacks(boardId: Int): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_UPDATE
        ).map { stacks -> 
            stacks.filter { it.boardId == boardId }.map { it.toDomain() }
        }
    }
    
    override fun observePendingDeleteStacks(boardId: Int): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.PENDING_DELETE
        ).map { stacks -> 
            stacks.filter { it.boardId == boardId }.map { it.toDomain() }
        }
    }
    
    override suspend fun markStackAsSynced(stackId: Int) {
        stackDao.updateSyncStatus(
            stackId,
            com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED
        )
    }
    
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) {
        // CRITICAL: Update child cards to use new stack ID BEFORE deleting old stack
        // to prevent CASCADE DELETE from destroying user's offline work
        val cardsToUpdate = cardDao.getCardsByStackId(oldId)
        
        cardsToUpdate.forEach { card ->
            val updatedCard = card.copy(stackId = newStack.id)
            cardDao.insertCard(updatedCard)
        }
        
        // Now safe to delete old stack (children already point to new ID)
        stackDao.deleteStackById(oldId)
        stackDao.insertStack(
            newStack.toEntity(newStack.boardId).copy(
                syncStatus = com.desarrollodroide.nextcloudapps.model.deck.SyncStatus.SYNCED
            )
        )
    }
    
    override suspend fun deletePendingStack(stackId: Int) {
        stackDao.deleteStackById(stackId)
    }
}
