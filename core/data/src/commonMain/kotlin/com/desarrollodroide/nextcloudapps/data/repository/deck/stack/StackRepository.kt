package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import kotlinx.coroutines.flow.Flow

interface StackRepository {
    suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>>

    fun observeStacks(
        boardId: Int
    ): Flow<List<Stack>>

    suspend fun refreshStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit>

    suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack>

    suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest
    ): Result<Stack>

    suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit>
}
