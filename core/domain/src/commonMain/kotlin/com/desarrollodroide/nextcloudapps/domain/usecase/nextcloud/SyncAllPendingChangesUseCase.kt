package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.BookmarksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.NotesSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import kotlinx.coroutines.flow.first

/** Lo que dejó [SyncAllPendingChangesUseCase]: cuántos cambios subió y qué módulos fallaron. */
data class PendingSyncOutcome(
    val synced: Int,
    val failedModules: List<String>
) {
    val allSucceeded: Boolean get() = failedModules.isEmpty()
}

/**
 * Sube lo que quede en la cola sin red de **los cuatro módulos**, uno detrás de otro.
 *
 * Cada módulo ya sabe subir lo suyo, pero sólo lo hacía desde su pantalla: un marcador guardado
 * sin red desde la hoja de compartir se quedaba en el móvil hasta abrir Bookmarks (visto en el
 * Pixel 6a, 2026-09-29). Esto no duplica esa lógica: llama a las mismas subidas que usan las
 * pantallas (los `SyncPending*UseCase` de cada módulo son envoltorios finos de estos mismos
 * gestores). Lo disparan fuera de ellas Android (WorkManager, cuando vuelve la red, aunque la app
 * esté cerrada) e iOS (al volver a primer plano y en segundo plano con `BGTaskScheduler`).
 *
 * Un módulo que falla no para a los demás. Es la pareja de [ObservePendingOfflineChangesUseCase]:
 * un módulo nuevo con cola offline tiene que entrar en los dos.
 */
class SyncAllPendingChangesUseCase(
    private val authRepository: AuthRepository,
    private val observePendingChanges: ObservePendingOfflineChangesUseCase,
    private val deckSyncManager: SyncManager,
    private val notesSyncManager: NotesSyncManagerContract,
    private val bookmarksSyncManager: BookmarksSyncManagerContract,
    private val newsSyncManager: NewsSyncManagerContract
) {
    /** Cuántos cambios quedan sin subir, sumando los cuatro módulos. 0 sin sesión. */
    suspend fun pendingCount(): Int {
        val account = authRepository.getCurrentSession() ?: return 0
        return observePendingChanges(account).first()
    }

    suspend operator fun invoke(): PendingSyncOutcome {
        val account = authRepository.getCurrentSession() ?: return PendingSyncOutcome(0, emptyList())
        var synced = 0
        val failed = mutableListOf<String>()

        suspend fun run(module: String, push: suspend () -> Result<Int>) {
            val result = try {
                push()
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { synced += it }.onFailure { failed += module }
        }

        run("bookmarks") { bookmarksSyncManager.pushPending(account) }
        run("notes") { notesSyncManager.pushPending(account) }
        run("deck") { deckSyncManager.syncPendingOperations(account) }
        run("news") { newsSyncManager.pushPendingChanges(account.id, waitForInFlight = true) }

        return PendingSyncOutcome(synced, failed)
    }
}
