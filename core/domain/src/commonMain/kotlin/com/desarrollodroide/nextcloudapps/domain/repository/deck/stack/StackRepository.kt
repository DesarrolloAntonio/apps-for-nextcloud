package com.desarrollodroide.nextcloudapps.domain.repository.deck.stack

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import kotlinx.coroutines.flow.Flow

interface StackRepository {
    // Fetch and observe
    suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>>

    fun observeStacks(
        boardId: Int
    ): Flow<List<Stack>>

    suspend fun refreshStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit>

    // CRUD operations
    suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack>

    suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest
    ): Result<Stack>

    suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit>
    
    // Sync-specific methods for offline support
    suspend fun hasPendingOperations(boardId: Int): Boolean
    
    suspend fun getPendingCreateStacks(boardId: Int): List<Stack>
    suspend fun getPendingUpdateStacks(boardId: Int): List<Stack>
    suspend fun getPendingDeleteStacks(boardId: Int): List<Stack>
    
    // Pending count operations (by boardId)
    suspend fun getPendingCreateStacksCount(boardId: Int): Int
    suspend fun getPendingUpdateStacksCount(boardId: Int): Int
    suspend fun getPendingDeleteStacksCount(boardId: Int): Int

    // Total pending count operations (across all boards)
    suspend fun getTotalPendingCreateStacksCount(): Int
    suspend fun getTotalPendingUpdateStacksCount(): Int
    suspend fun getTotalPendingDeleteStacksCount(): Int
    
    fun observePendingCreateStacks(boardId: Int): Flow<List<Stack>>
    fun observePendingUpdateStacks(boardId: Int): Flow<List<Stack>>
    fun observePendingDeleteStacks(boardId: Int): Flow<List<Stack>>

    // Global pending stacks observation (all boards)
    fun observeAllPendingCreateStacks(): Flow<List<Stack>>
    fun observeAllPendingUpdateStacks(): Flow<List<Stack>>
    fun observeAllPendingDeleteStacks(): Flow<List<Stack>>

    /**
     * Escribe en local, de una vez, el orden que acaba de dejar el usuario (posición = índice).
     * Se llama antes de subir el reordenado: si no, cada respuesta del servidor llegaba por
     * separado y la pantalla pasaba por órdenes intermedios (la columna «volvía» y luego saltaba).
     */
    suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) {}

    suspend fun markStackAsSynced(stackId: Int)

    /** Como `BoardRepository.discardPendingBoardUpdate`, para una lista. */
    suspend fun discardPendingStackUpdate(stackId: Int) = markStackAsSynced(stackId)

    /** Deshace un borrado local pendiente: la lista vuelve a estar (QA-A5-02). */
    suspend fun undoPendingStackDelete(stackId: Int)
    suspend fun replacePendingStack(oldId: Int, newStack: Stack)
    suspend fun deletePendingStack(stackId: Int)

    /**
     * Clear the ETag cache for stacks of a specific board.
     * This forces a full refresh on the next sync.
     */
    suspend fun clearStacksCache(boardId: Int)

    /**
     * Borra los ETag de stacks de TODOS los tableros (`deck_stacks_etag_*`).
     *
     * COMMON-8: esos ETag viven en Settings, no en Room, así que `clearLocalCache()` vacía la base
     * de datos y los deja intactos. Tras un logout + login, el cliente sigue mandando el
     * `If-None-Match` de la sesión anterior, el servidor responde 304 y los tableros se ven VACÍOS
     * hasta que algo invalide la caché. [clearStacksCache] no sirve aquí porque necesita el id de
     * cada tablero y para entonces la tabla de boards ya está borrada.
     */
    suspend fun clearAllStacksEtags()

    suspend fun hasLocalCards(boardId: Int): Boolean

    /**
     * Fetches archived cards from the server and saves them to the local database.
     * The regular /stacks endpoint does not return archived cards, so this method
     * calls the /stacks/archived endpoint separately.
     */
    suspend fun fetchArchivedCards(boardId: Int): Result<Unit>

    // Helper method to get stack ID for a card
    suspend fun getStackIdForCard(cardId: Int): Int

    /**
     * Ids de los stacks que este tablero tiene guardados en el móvil.
     *
     * DATA-20: al drenar una columna creada sin conexión hay que mirar si el servidor ya tiene una
     * igual (el POST anterior pudo llegar y perderse la respuesta) y adoptarla en vez de duplicar.
     * Un stack del servidor que YA es una fila local no vale como gemelo: adoptarlo fusionaría dos
     * columnas distintas en una.
     */
    suspend fun getLocalStackIds(boardId: Int): Set<Int>
}
