package com.desarrollodroide.nextcloudapps.domain.sync

import kotlinx.coroutines.flow.Flow

/**
 * Interface for News sync operations, decoupled from concrete implementation.
 */
interface NewsSyncManagerContract {
    suspend fun pushPendingChanges(accountId: String, waitForInFlight: Boolean = false): Result<Int>

    suspend fun performFullSync(accountId: String, waitForInFlight: Boolean = false): Result<Unit>
    fun observePendingSyncCount(accountId: String): Flow<Int>
}
