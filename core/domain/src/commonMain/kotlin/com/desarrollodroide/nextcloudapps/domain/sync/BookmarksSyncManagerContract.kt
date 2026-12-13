package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

/**
 * Sync of the Bookmarks changes queued offline. [pushPending] drains the queue; [pullUpdates]
 * refreshes from the server without overwriting unsynced local changes.
 *
 * Owns no coroutine scope; the caller decides when to sync.
 */
interface BookmarksSyncManagerContract {
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /**
     * Motivos de los envíos que el servidor RECHAZÓ en el último push, para que la UI pueda
     * contarlo. `pushPending` devuelve cuántos elementos subieron, y hasta ahora los que fallaban
     * solo dejaban un `logger.e`: el usuario veía «todo bien» mientras su carpeta se quedaba en la
     * cola reintentándose para siempre. Vacía = el push fue limpio.
     */
    val lastPushErrors: List<String>
    suspend fun pullUpdates(account: NextcloudAccount): Result<Unit>
    suspend fun performFullSync(account: NextcloudAccount): Result<Unit>
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>
    /** F22 (QA 2026-11-13): qué marcadores esperan a subir, para marcarlos en la lista como Notes. */
    fun observePendingBookmarkIds(account: NextcloudAccount): Flow<Set<Int>> =
        kotlinx.coroutines.flow.flowOf(emptySet())
}
