package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import kotlinx.coroutines.flow.Flow

/**
 * Sync of Tripbook with the server. Owns no coroutine scope; the caller decides when to sync.
 *
 * What cannot be saved by itself is never dropped: it waits in [observeAttention] until the user answers.
 */
interface TripbookSyncManagerContract {

    /** Uploads and downloads, if the server has Tripbook. */
    suspend fun sync(account: NextcloudAccount): Result<TripbookAvailability>

    /** Only uploads. Without anything to upload it does not even ask the server, which may not have Tripbook. */
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /** [pushPending] and [sync] without the images, which can take minutes: for when somebody is waiting. */
    suspend fun pushChanges(account: NextcloudAccount): Result<Int>
    suspend fun syncChanges(account: NextcloudAccount): Result<Int>

    /**
     * What [pushPending] can still take to the server. Not what waits for the user, nor what waits behind it: the stop
     * at a place that the server has refused, for example.
     */
    fun observeUploadCount(account: NextcloudAccount): Flow<Int>

    /** Everything that is not on the server yet, including what waits for the user. */
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    fun observeAttention(account: NextcloudAccount): Flow<List<TripbookAttention>>

    /** Returns the id of what is made again with [AttentionAnswer.CREATE_AGAIN]. */
    suspend fun answer(account: NextcloudAccount, attention: TripbookAttention, answer: AttentionAnswer): String?
}
