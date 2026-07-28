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

        // Se calcula SIEMPRE (no solo en la rama de caché): abajo decide si un fallo de red debe
        // propagarse o si hay datos locales con los que seguir funcionando.
        val hasLocalCards = stackRepository.hasLocalCards(boardId)

        if (!forceRefresh) {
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

        val fetch = stackRepository.getStacks(account, boardId)

        // COMMON-9: antes el Result se descartaba y esto devolvía SIEMPRE éxito, así que abrir un
        // tablero sin red mostraba una pantalla vacía sin un solo aviso — y el `.onFailure` del
        // ViewModel era código muerto.
        //
        // El matiz importa: si hay cards en Room, un fallo de red NO es un error para el usuario;
        // es el comportamiento offline-first, y propagarlo convertiría un tablero perfectamente
        // usable en una pantalla de error. Solo se propaga cuando no hay nada que mostrar.
        return fetch.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error ->
                if (hasLocalCards) {
                    logger.d { "getStacks falló para el board $boardId pero hay caché local; se sigue offline: ${error.message}" }
                    Result.success(Unit)
                } else {
                    logger.w(error) { "getStacks falló para el board $boardId y no hay caché local" }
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
