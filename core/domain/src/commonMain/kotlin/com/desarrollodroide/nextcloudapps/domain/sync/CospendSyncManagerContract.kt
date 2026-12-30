package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import kotlinx.coroutines.flow.Flow

/**
 * Sync of Cospend with the server. Owns no coroutine scope; the caller decides when to sync.
 *
 * What cannot be saved by itself is never dropped: it waits in [observeAttention] until the user answers.
 */
interface CospendSyncManagerContract {

    /** Downloads and uploads, if the server has Cospend. */
    suspend fun sync(account: NextcloudAccount): Result<CospendAvailability>

    /** Only what is waiting to go up. Without anything it does not even ask the server, which may not have Cospend. */
    suspend fun pushPending(account: NextcloudAccount): Result<Int>

    /** The expenses that [pushPending] can still take to the server, without the ones that wait for the user. */
    fun observeUploadCount(account: NextcloudAccount): Flow<Int>

    /** Everything that is not on the server yet, including what waits for the user. */
    fun observePendingSyncCount(account: NextcloudAccount): Flow<Int>

    fun observeAttention(account: NextcloudAccount): Flow<List<CospendAttention>>

    suspend fun answer(account: NextcloudAccount, attention: CospendAttention, answer: CospendAnswer)

    /*
     * The bin is on the server. What is done here is done there at once, or not at all.
     */

    suspend fun refreshBin(account: NextcloudAccount, projectId: String): Result<Unit>

    /** One that is in the bin. It cannot be undone. */
    suspend fun deleteForGood(account: NextcloudAccount, projectId: String, billId: Long): Result<Unit>

    /** It cannot be undone. */
    suspend fun emptyBin(account: NextcloudAccount, projectId: String): Result<Unit>
}
