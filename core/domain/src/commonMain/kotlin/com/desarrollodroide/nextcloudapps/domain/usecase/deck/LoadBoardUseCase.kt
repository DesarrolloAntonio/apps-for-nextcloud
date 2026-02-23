package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class LoadBoardUseCase(
    private val authRepository: AuthRepository,
    private val preferencesRepository: DeckPreferencesRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("LoadBoardUseCase")

    companion object {
        // If the last 304 was more than 5 minutes ago, fetch from server anyway
        private const val MAX_CACHE_AGE_SECONDS = 300L
    }

    /**
     * Checks if there is local data available for this board.
     * For SSOT: only show loading when there's no local data at all.
     */
    suspend fun hasLocalData(boardId: Int): Boolean {
        return stackRepository.hasLocalCards(boardId)
    }

    /**
     * Loads board data, using cache when valid.
     * @param forceRefresh if true, bypasses cache and always fetches from server.
     *        Use after local mutations (create/delete stack) that need server reconciliation.
     * @return Result<Unit>
     */
    @OptIn(ExperimentalTime::class)
    suspend operator fun invoke(boardId: Int, forceRefresh: Boolean = false): Result<Unit> {
        val account = authRepository.getCurrentSession()
            ?: return Result.failure(Exception("No active session"))

        // Mark board as offline
        preferencesRepository.addOfflineBoard(boardId)

        if (!forceRefresh) {
            // Check if we already have cards locally
            val hasLocalCards = stackRepository.hasLocalCards(boardId)

            // Check if we recently got a 304 from syncBoards
            val lastNotModified = preferencesRepository.getLastBoardsSyncNotModified()
            val currentTime = Clock.System.now().epochSeconds
            val cacheAge = currentTime - lastNotModified
            val cacheIsValid = lastNotModified > 0 && cacheAge < MAX_CACHE_AGE_SECONDS

            if (hasLocalCards && cacheIsValid) {
                // We have local cards AND the last syncBoards returned 304 recently
                // No need to call getStacks - data is already up to date
                logger.d { "⏭️ Skipping getStacks for board $boardId - cache valid (304 was ${cacheAge}s ago)" }
                return Result.success(Unit)
            }

            // Either we don't have local cards, or the cache is stale - fetch from server
            val reason = when {
                !hasLocalCards -> "no local cards"
                !cacheIsValid -> "cache expired (${cacheAge}s old)"
                else -> "unknown"
            }
            logger.d { "🔄 Fetching stacks for board $boardId - $reason" }
        } else {
            logger.d { "🔄 Force-refreshing stacks for board $boardId" }
        }

        stackRepository.getStacks(account, boardId)

        return Result.success(Unit)
    }

    /**
     * Fetches archived cards from the server and saves them to the local database.
     * Should be called when the user enables "Show archived cards".
     */
    suspend fun fetchArchivedCards(boardId: Int): Result<Unit> {
        return stackRepository.fetchArchivedCards(boardId)
    }
}
