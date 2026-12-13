package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*

class ManageStacksUseCase(
    private val stackRepository: StackRepository
) {
    /** Ver `StackRepository.applyLocalOrder`. */
    suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) =
        stackRepository.applyLocalOrder(boardId, orderedStackIds)

    suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>> {
        return stackRepository.getStacks(account, boardId)
    }

    suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int = 999
    ): Result<Stack> {
        if (title.isBlank()) {
            return Result.failure(IllegalArgumentException("Stack title cannot be empty"))
        }
        if (title.length > 100) {
            return Result.failure(IllegalArgumentException("Stack title cannot exceed 100 characters"))
        }

        return stackRepository.createStack(account, boardId, title, order)
    }

    suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        title: String? = null,
        order: Int? = null
    ): Result<Stack> {
        title?.let {
            if (it.isBlank()) {
                return Result.failure(IllegalArgumentException("Stack title cannot be empty"))
            }
            if (it.length > 100) {
                return Result.failure(IllegalArgumentException("Stack title cannot exceed 100 characters"))
            }
        }

        val request = UpdateStackRequest(
            title = title,
            order = order
        )

        return stackRepository.updateStack(account, boardId, stackId, request)
    }

    suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit> {
        return stackRepository.deleteStack(account, boardId, stackId)
    }
}
