package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.data.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlin.math.pow

/**
 * UseCase for synchronizing pending offline operations with the server.
 * Adds business logic layer on top of SyncManager:
 * - Retry with exponential backoff
 * - Error handling and recovery
 * - Business validations
 */
class SyncPendingOperationsUseCase(
    private val syncManager: SyncManager
) {
    
    /**
     * Sync all pending operations with the server.
     * Simple one-shot sync without retry.
     */
    suspend fun syncPendingOperations(account: NextcloudAccount): Result<Int> {
        return syncManager.syncPendingOperations(account)
    }
    
    /**
     * Sync with automatic retry on failure.
     * Uses exponential backoff: 1s, 2s, 4s, 8s...
     */
    suspend fun syncWithRetry(
        account: NextcloudAccount,
        maxRetries: Int = 3
    ): Result<Int> {
        repeat(maxRetries) { attempt ->
            val result = syncManager.syncPendingOperations(account)
            
            if (result.isSuccess) {
                return result
            }
            
            // Don't delay after last attempt
            if (attempt < maxRetries - 1) {
                val delayMs = 2.0.pow(attempt).toLong() * 1000
                delay(delayMs)
            }
        }
        
        return Result.failure(
            Exception("Failed to sync after $maxRetries attempts")
        )
    }
    
    /**
     * Get count of pending sync operations
     */
    suspend fun getPendingSyncCount(): Int {
        return syncManager.getPendingSyncCount()
    }
    
    /**
     * Observe count of pending sync operations reactively
     */
    fun observePendingSyncCount(): Flow<Int> {
        return syncManager.observePendingSyncCount()
    }
    
    /**
     * Observe list of pending operations reactively
     */
    fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return syncManager.observePendingSyncItems()
    }
}
