package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage

class LoadBoardUseCase(
    private val authRepository: AuthRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("LoadBoardUseCase")

    /**
     * Brings the lists and cards of a board into Room.
     *
     * They are always requested, even if `GET /boards?details=true` has just answered 304: that
     * response carries neither the cards nor their labels, so its ETag says nothing about them. Only
     * `GET /boards/{id}/stacks` does, and `getStacks` already sends that one's own `If-None-Match`.
     */
    suspend operator fun invoke(boardId: Int): Result<Unit> {
        val account = authRepository.getCurrentSession()
            ?: return Result.failure(NotPossibleException(UiMessage.NOT_SIGNED_IN))

        // Decides below whether a network failure is propagated or there is local data to work with.
        val hasLocalCards = stackRepository.hasLocalCards(boardId)

        val fetch = stackRepository.getStacks(account, boardId)

        // With cards in Room, a network failure is not an error for the user: the board is perfectly
        // usable. It is only propagated when there is nothing to show.
        return fetch.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error ->
                if (hasLocalCards) {
                    logger.d { "getStacks failed for board $boardId but a local cache exists: ${error.message}" }
                    Result.success(Unit)
                } else {
                    logger.w(error) { "getStacks failed for board $boardId and there is no local cache" }
                    Result.failure(error)
                }
            }
        )
    }

    /**
     * Fetches archived cards from the server and saves them to the local database.
     * Should be called when the user enables "Show archived cards".
     */
    suspend fun fetchArchivedCards(boardId: Int): Result<Unit> {
        return stackRepository.fetchArchivedCards(boardId)
    }
}
