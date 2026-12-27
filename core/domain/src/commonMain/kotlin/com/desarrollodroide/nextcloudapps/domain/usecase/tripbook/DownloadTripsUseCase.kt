package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripDownloadsRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDownload
import kotlinx.coroutines.flow.Flow

/** The trips that are kept on the device to use them without a connection. */
class DownloadTripsUseCase(private val repository: TripDownloadsRepository) {

    fun observe(account: NextcloudAccount): Flow<Map<String, TripDownload>> = repository.observeDownloads(account)

    suspend fun download(account: NextcloudAccount, tripId: String): Result<Unit> =
        suspendRunCatching { repository.download(account, tripId) }

    /** Brings what is new in the trips that are already here. */
    suspend fun refresh(account: NextcloudAccount): Result<Unit> = suspendRunCatching { repository.refresh(account) }

    suspend fun remove(account: NextcloudAccount, tripId: String): Result<Unit> =
        suspendRunCatching { repository.remove(account, tripId) }
}
