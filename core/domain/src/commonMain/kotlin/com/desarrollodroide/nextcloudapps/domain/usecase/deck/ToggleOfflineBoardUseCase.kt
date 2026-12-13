package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository

class ToggleOfflineBoardUseCase(
    private val authRepository: AuthRepository,
    private val preferencesRepository: DeckPreferencesRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("ToggleOfflineBoardUseCase")
    
    suspend operator fun invoke(boardId: Int, isCurrentlyOffline: Boolean): Result<Unit> {
        return if (isCurrentlyOffline) {
            logger.d { "Removing board $boardId from offline" }
            preferencesRepository.removeOfflineBoard(boardId)
            Result.success(Unit)
        } else {
            logger.d { "Downloading board $boardId for offline" }
            downloadForOffline(boardId)
        }
    }
    
    private suspend fun downloadForOffline(boardId: Int): Result<Unit> {
        val account = authRepository.getCurrentSession() 
            ?: return Result.failure(Exception("No active session"))
        
        return stackRepository.refreshStacks(account, boardId)
            .onSuccess {
                preferencesRepository.addOfflineBoard(boardId)
                logger.d { "Board $boardId downloaded for offline" }
            }
            .onFailure { error ->
                logger.e(error) { "Failed to download board $boardId for offline" }
            }
    }
}
