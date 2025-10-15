package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository

class LoadBoardUseCase(
    private val authRepository: AuthRepository,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("LoadBoardUseCase")
    
    suspend operator fun invoke(boardId: Int): Result<Unit> {
        val account = authRepository.getCurrentSession() 
            ?: return Result.failure(Exception("No active session"))
        
        logger.d { "Loading board $boardId" }
        
        boardRepository.refreshBoard(account, boardId)
            .onFailure { error ->
                logger.e(error) { "Failed to refresh board $boardId" }
                return Result.failure(error)
            }
        
        stackRepository.refreshStacks(account, boardId)
            .onFailure { error ->
                logger.e(error) { "Failed to refresh stacks for board $boardId" }
                return Result.failure(error)
            }
        
        logger.d { "Board $boardId loaded successfully" }
        return Result.success(Unit)
    }
}
