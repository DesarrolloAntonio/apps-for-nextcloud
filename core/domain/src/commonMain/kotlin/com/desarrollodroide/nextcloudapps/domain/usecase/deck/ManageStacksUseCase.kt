package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.*
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text

class ManageStacksUseCase(
    private val stackRepository: StackRepository
) {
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
            return Result.failure(InvalidInputException(UiMessage.LIST_TITLE_EMPTY))
        }
        if (title.length > 100) {
            return Result.failure(InvalidInputException(UiMessage.LIST_TITLE_TOO_LONG.text(100)))
        }

        return stackRepository.createStack(account, boardId, title, order)
    }

    suspend fun renameStack(account: NextcloudAccount, boardId: Int, stackId: Int, title: String): Result<Stack> {
        if (title.isBlank()) {
            return Result.failure(InvalidInputException(UiMessage.LIST_TITLE_EMPTY))
        }
        if (title.length > 100) {
            return Result.failure(InvalidInputException(UiMessage.LIST_TITLE_TOO_LONG.text(100)))
        }
        return stackRepository.updateStack(account, boardId, stackId, UpdateStackRequest(title = title))
    }

    /**
     * Leaves the lists in the order of [reordered], which are all the ones of the board, as they were before moving.
     *
     * @return one result for each list that has had to be uploaded.
     */
    suspend fun reorderStacks(account: NextcloudAccount, boardId: Int, reordered: List<Stack>): List<Result<Stack>> {
        // The whole order goes to local storage at once BEFORE uploading anything. Otherwise each PUT would save its
        // response separately and the screen would go through intermediate orders.
        stackRepository.applyLocalOrder(boardId, reordered.map { it.id })
        // Once for all of them, instead of each one reading them again.
        val onServer = stackRepository.getServerStacks(boardId).getOrDefault(emptyList()).associateBy { it.id }
        // Every column whose `order` is not already its position, not only the ones that moved: real boards have ties
        // and gaps (0, 0, 999).
        return reordered.mapIndexedNotNull { place, stack ->
            if (stack.order == place) return@mapIndexedNotNull null
            stackRepository.updateStack(
                account, boardId, stack.id, UpdateStackRequest(order = place), onServer = onServer[stack.id]
            )
        }
    }

    suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit> {
        return stackRepository.deleteStack(account, boardId, stackId)
    }
}
