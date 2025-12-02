package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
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
     * Observe all boards (including archived) for the current session.
     */
    fun observeAllBoards(): Flow<List<Board>> = flow {
        val account = authRepository.getCurrentSession()
        if (account != null) {
            boardRepository.observeBoards(account).collect { emit(it) }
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
     * Get stacks for a specific board.
     */
    suspend fun getStacksForBoard(boardId: Int): List<Stack> {
        val account = authRepository.getCurrentSession() ?: return emptyList()
        return stackRepository.getStacks(account, boardId).getOrNull() ?: emptyList()
    }

    /**
     * Observe stacks for a specific board.
     */
    fun observeStacks(boardId: Int): Flow<List<Stack>> {
        return stackRepository.observeStacks(boardId)
    }
}
