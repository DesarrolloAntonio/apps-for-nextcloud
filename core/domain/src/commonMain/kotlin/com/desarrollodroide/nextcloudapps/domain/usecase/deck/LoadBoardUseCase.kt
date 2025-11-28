package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository

class LoadBoardUseCase(
    private val authRepository: AuthRepository,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val preferencesRepository: DeckPreferencesRepository
) {
    private val logger = Logger.withTag("LoadBoardUseCase")
    
    suspend operator fun invoke(boardId: Int): Result<Unit> {
        val account = authRepository.getCurrentSession() 
            ?: return Result.failure(Exception("No active session"))
        
        logger.d { "Loading board $boardId" }
        
        val boardRefreshResult = boardRepository.refreshBoard(account, boardId)
            .onFailure { error ->
                logger.e(error) { "Failed to refresh board $boardId" }
                return Result.failure(error)
            }
        
        val boardHasChanged = boardRefreshResult.getOrElse { true }
        
        val shouldRefreshStacks = if (boardHasChanged) {
            logger.d { "Board $boardId changed, will refresh stacks" }
            true
        } else {
            val hasCards = stackRepository.hasLocalCards(boardId)
            if (hasCards) {
                logger.d { "📦 Board $boardId not modified and has local cards, skipping stacks refresh" }
                false
            } else {
                logger.d { "⚠️ Board $boardId not modified but no local cards, will refresh stacks" }
                true
            }
        }
        
        if (shouldRefreshStacks) {
            stackRepository.refreshStacks(account, boardId)
                .onFailure { error ->
                    logger.e(error) { "Failed to refresh stacks for board $boardId" }
                    return Result.failure(error)
                }
        }
        
        preferencesRepository.addOfflineBoard(boardId)
        logger.d { "Board $boardId loaded and marked as offline" }
        return Result.success(Unit)
    }
}
