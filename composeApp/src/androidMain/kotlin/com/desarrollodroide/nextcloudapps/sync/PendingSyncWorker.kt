package com.desarrollodroide.nextcloudapps.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SyncAllPendingChangesUseCase
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

/**
 * Sube lo que quedó sin red en cuanto vuelve la conexión, **aunque la app esté cerrada**.
 *
 * Toda la lógica está en [SyncAllPendingChangesUseCase], compartido con iOS: aquí sólo se decide
 * cuándo. Lo programa [PendingSyncScheduler] al guardar sin red desde la hoja de compartir y al
 * irse la app a segundo plano con algo pendiente; WorkManager lo lanza con la condición «hay red»
 * y sobrevive a cerrar la app y a reiniciar el móvil.
 */
class PendingSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val syncAllPendingChanges: SyncAllPendingChangesUseCase by inject()

    override suspend fun doWork(): Result {
        val outcome = syncAllPendingChanges()
        logger.d { "Subida en segundo plano: ${outcome.synced} cambios, fallaron ${outcome.failedModules}" }
        return when {
            outcome.allSucceeded -> Result.success()
            // Con red y aun así falla: el servidor no contesta o se ha caído la red a medias. Se
            // reintenta con espera creciente, pero no para siempre: la próxima vez que la app pase
            // a segundo plano con pendientes se vuelve a programar.
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.success()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
        val logger = Logger.withTag("PendingSyncWorker")
    }
}

/** Programa [PendingSyncWorker]. Una sola tarea en cola a la vez: repetir no la duplica. */
object PendingSyncScheduler {

    private const val WORK_NAME = "pending-sync"

    fun schedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<PendingSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            // Urgente: sin esto, al volver la red WorkManager la arrancaba dentro del proceso recién
            // despertado, la tarea del sistema se daba por terminada y Android CONGELABA el proceso
            // (caché, adj 905 ≥ 900) a mitad de la petición de Deck — medido en el Pixel 6a,
            // 2026-09-29. Una tarea urgente mantiene el proceso activo mientras dura. Si se acaba la
            // cuota de urgentes, corre como normal.
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // KEEP: si ya hay una esperando a que vuelva la red, esa misma subirá también lo nuevo.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
