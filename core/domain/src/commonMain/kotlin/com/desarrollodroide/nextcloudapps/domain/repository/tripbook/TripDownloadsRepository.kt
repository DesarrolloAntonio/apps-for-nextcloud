package com.desarrollodroide.nextcloudapps.domain.repository.tripbook

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDownload
import kotlinx.coroutines.flow.Flow

/** The trips that are kept on the device to use them without a connection. */
interface TripDownloadsRepository {

    /** By the id of the trip. */
    fun observeDownloads(account: NextcloudAccount): Flow<Map<String, TripDownload>>

    /** Starts, or goes on where it was left. It goes on by itself: whoever asks for it can go away. */
    suspend fun download(account: NextcloudAccount, tripId: String)

    /** Goes on with what was left halfway, and brings what is new in the trips that are already here. */
    suspend fun refresh(account: NextcloudAccount)

    suspend fun remove(account: NextcloudAccount, tripId: String)

    /** Stops what is being downloaded, and comes back once nothing of it is alive. */
    suspend fun stopAll()
}
