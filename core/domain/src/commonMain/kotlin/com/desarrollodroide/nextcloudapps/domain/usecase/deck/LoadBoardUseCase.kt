package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository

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

        // **QA-12 RESUELTO (2026-09-03).** Aquí había un atajo: si el último `syncBoards` había
        // devuelto 304 y ya había cards en Room, se daba por bueno el contenido del tablero y **no
        // se pedían los stacks**. El comentario que lo justificaba decía que «el ETag de
        // `/boards?details=true` cubre lo que hay dentro del tablero».
        //
        // No lo cubre, y la medición de entonces se quedó a medias. Contra el NAS, hoy:
        //
        //   GET /boards?details=true  → los `stacks` vienen **sin la clave `cards`**.
        //   GET /boards/{id}/stacks   → las cards vienen **con sus `labels`**.
        //
        // Es decir: la respuesta que el atajo daba por suficiente **no contiene ni una tarjeta ni
        // una etiqueta**. Da igual que su ETag cambie: por ahí no entra nada. La única llamada que
        // trae las etiquetas es justo la que el atajo se saltaba.
        //
        // Eso explica el síntoma que QA-12 daba por «una escritura anterior se dejó las
        // etiquetas»: 125 cards en Room y **0 filas** en `card_label_cross_ref`. La escritura
        // estaba bien —forzando un «Refresh board» aparecen al instante—; lo que no ocurría nunca
        // era la **lectura**. Con las etiquetas ausentes de Room, en Android no se pintaban en las
        // tarjetas del tablero y las secciones «Tags» y «Assigned Users» del panel de filtros **no
        // llegaban a existir** (se derivan de `card.labels`), mientras iOS sí las tenía.
        //
        // El atajo se quita entero. No hace falta ninguna heurística: `getStacks` **ya** manda su
        // propio `If-None-Match` y devuelve `NotModifiedException` si el servidor contesta 304, así
        // que la petición condicional ya existe y está a la granularidad correcta. Ahorrar ese 304
        // costaba una funcionalidad completa.
        if (forceRefresh) {
            logger.d { "🔄 Force-refreshing stacks for board $boardId" }
        } else {
            logger.d { "🔄 Fetching stacks for board $boardId (el ETag de stacks decide)" }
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
