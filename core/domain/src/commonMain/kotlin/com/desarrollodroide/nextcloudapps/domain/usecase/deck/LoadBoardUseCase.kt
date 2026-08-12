package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository

class LoadBoardUseCase(
    private val authRepository: AuthRepository,
    private val preferencesRepository: DeckPreferencesRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("LoadBoardUseCase")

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
    suspend operator fun invoke(boardId: Int, forceRefresh: Boolean = false): Result<Unit> {
        val account = authRepository.getCurrentSession()
            ?: return Result.failure(Exception("No active session"))

        // Mark board as offline
        preferencesRepository.addOfflineBoard(boardId)

        // Se calcula SIEMPRE (no solo en la rama de caché): abajo decide si un fallo de red debe
        // propagarse o si hay datos locales con los que seguir funcionando.
        val hasLocalCards = stackRepository.hasLocalCards(boardId)

        // El atajo: si el último `syncBoards` devolvió 304 y ya hay cards en Room, no hace falta
        // pedir los stacks. **El ETag de `/boards?details=true` sí cubre lo que hay dentro del
        // tablero** — comprobado contra el NAS: asignando una etiqueta a una tarjeta y mandando el
        // mismo `If-None-Match` de antes, el servidor pasó de 304 a 200. Así que un 304 es
        // respuesta suficiente y no hay nada que volver a preguntar.
        //
        // QA 2026-08-12: aquí había una ventana de 5 minutos que **no expiraba nunca**, porque
        // `ManageBoardUseCase` reescribe la marca del 304 a «ahora» en cada 304, y eso pasa en cada
        // arranque. Con cards en Room, `getStacks` no volvía a ejecutarse jamás. Eso destapó otra
        // cosa: había 125 cards en Room y 0 filas en `card_label_cross_ref`, o sea que **una
        // escritura anterior se dejó las etiquetas**, y sin releer no había forma de arreglarlo.
        //
        // Llegué a poner un reloj que sí envejecía, para que se reparase solo cada 5 minutos. Se
        // ha quitado: es un parche sobre un fallo que no está identificado, y encima lo **esconde**
        // —se arregla solo antes de que a nadie le dé tiempo a verlo—. El ETag basta; lo que falta
        // es encontrar por qué se perdieron las etiquetas al escribir. Ver QA-12 en
        // `docs/TESTING_PENDING.md`.
        if (!forceRefresh) {
            val boardsUnchanged = preferencesRepository.getLastBoardsSyncNotModified() > 0
            if (hasLocalCards && boardsUnchanged) {
                logger.d { "⏭️ Skipping getStacks for board $boardId - boards devolvió 304" }
                return Result.success(Unit)
            }
            logger.d { "🔄 Fetching stacks for board $boardId" }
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
