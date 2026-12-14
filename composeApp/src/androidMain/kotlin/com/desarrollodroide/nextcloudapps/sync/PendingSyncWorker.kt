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
 * Uploads what was left without network as soon as the connection comes back, **even if the app
 * is closed**.
 *
 * All the logic is in [SyncAllPendingChangesUseCase], shared with iOS: here we only decide when.
 * [PendingSyncScheduler] schedules it when saving without network from the share sheet and when
 * the app goes to the background with something pending; WorkManager launches it with the
 * "network available" condition and it survives closing the app and rebooting the phone.
 */
class PendingSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val syncAllPendingChanges: SyncAllPendingChangesUseCase by inject()

    override suspend fun doWork(): Result {
        val outcome = syncAllPendingChanges()
        logger.d { "Background upload: ${outcome.synced} changes, failed ${outcome.failedModules}" }
        return when {
            outcome.allSucceeded -> Result.success()
            // With network and still failing: the server does not answer or the network dropped
            // halfway. Retry with growing delay, but not forever: the next time the app goes to
            // the background with pending changes it is scheduled again.
            runAttemptCount < MAX_ATTEMPTS -> Result.retry()
            else -> Result.success()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
        val logger = Logger.withTag("PendingSyncWorker")
    }
}

/** Schedules [PendingSyncWorker]. Only one task is queued at a time: repeating it does not duplicate it. */
object PendingSyncScheduler {

    private const val WORK_NAME = "pending-sync"

    fun schedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<PendingSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            // Expedited: without this, when the network came back WorkManager started it inside the
            // freshly woken process, the system task was considered finished and Android FROZE the
            // process (cached, adj 905 ≥ 900) in the middle of the Deck request (measured on a
            // real device). An expedited job keeps the process active while it runs. If the
            // expedited quota runs out, it runs as a normal job.
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // KEEP: if one is already waiting for the network to come back, that same one will also
        // upload the new changes.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}
