package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class ObserveBoardsUseCase(
    private val authRepository: AuthRepository,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository
) {
    /**
     * Observe all non-archived boards for the current session.
     */
    fun observeAvailableBoards(): Flow<List<Board>> = flow {
        val account = authRepository.getCurrentSession()
        if (account != null) {
            boardRepository.observeBoards(account)
                .map { boards -> boards.filter { !it.archived } }
                .collect { emit(it) }
        } else {
            emit(emptyList())
        }
    }

    /**
     * Get a specific board by ID.
     */
    suspend fun getBoard(boardId: Int): Board? {
        val account = authRepository.getCurrentSession() ?: return null
        return boardRepository.getBoard(account, boardId)
    }

    /**
     * Returns `Result`, because "there are no lists" and "I could not read them" are not the same.
     *
     * With an `emptyList()` on failure, the picker for moving or copying a card would say "No lists
     * available", and the user would take the board for an empty one.
     */
    suspend fun getStacksForBoard(boardId: Int): Result<List<Stack>> {
        val account = authRepository.getCurrentSession()
            ?: return Result.failure(NotPossibleException(UiMessage.NOT_SIGNED_IN))
        return stackRepository.getStacks(account, boardId)
    }

    /**
     * Observe stacks for a specific board.
     */
    fun observeStacks(boardId: Int): Flow<List<Stack>> {
        return stackRepository.observeStacks(boardId)
    }
}
