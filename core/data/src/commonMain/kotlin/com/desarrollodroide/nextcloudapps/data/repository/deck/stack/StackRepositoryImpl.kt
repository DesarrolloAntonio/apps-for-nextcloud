package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
            
            stacks.forEach { stack ->
                stackDao.insertStack(stack.toDomain().toEntity(boardId))
                
                stack.cards?.forEach { card ->
                    cardDao.insertCard(card.toDomain().toEntity())
                    
                    card.labels?.forEach { label ->
                        labelDao.insertLabel(label.toDomain().toEntity(boardId))
                    }
                }
            }
            
            Result.success(stacks.map { it.toDomain() })
        } catch (e: Exception) {
            logger.e(e) { "Failed to get stacks from API, trying cache" }
            
            try {
                val cachedStacks = stackDao.getStacksByBoardId(boardId)
                    .map { it.toDomain() }
                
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
        return stackDao.observeStacksByBoardId(boardId)
            .map { stackEntities -> 
                stackEntities.map { stackEntity ->
                    val cards = cardDao.getCardsByStackId(stackEntity.id)
                        .map { it.toDomain() }
                    stackEntity.toDomain().copy(cards = cards)
                }
            }
    }
    
    override suspend fun refreshStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit> {
        return try {
            val stacks = deckApi.getStacks(boardId = boardId)
            
            stacks.forEach { stack ->
                stackDao.insertStack(stack.toDomain().toEntity(boardId))
                
                stack.cards?.forEach { card ->
                    cardDao.insertCard(card.toDomain().toEntity())
                    
                    card.labels?.forEach { label ->
                        labelDao.insertLabel(label.toDomain().toEntity(boardId))
                    }
                }
            }
            
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to refresh stacks" }
            Result.failure(e)
        }
    }
    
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
            
            stackDao.insertStack(stack.toDomain().toEntity(boardId))
            
            Result.success(stack.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to create stack" }
            Result.failure(e)
        }
    }
    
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
            
            stackDao.insertStack(stack.toDomain().toEntity(boardId))
            
            Result.success(stack.toDomain())
        } catch (e: Exception) {
            logger.e(e) { "Failed to update stack" }
            Result.failure(e)
        }
    }
    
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
            
            val stack = stackDao.getStackById(stackId)
            stack?.let { 
                stackDao.deleteStack(it) 
            }
            
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to delete stack" }
            Result.failure(e)
        }
    }
}
