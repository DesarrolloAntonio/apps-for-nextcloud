package com.desarrollodroide.nextcloudapps.domain.repository.cospend

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import kotlinx.coroutines.flow.Flow

/**
 * The shared expenses of an account. It reads and writes on the device only: what changes here goes up with
 * [com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract].
 */
interface CospendRepository {

    /** By name, with their balances counting what has not gone up yet. */
    fun observeProjects(account: NextcloudAccount): Flow<List<CospendProject>>

    /** The latest first, with the ones in the bin among them. */
    fun observeBills(account: NextcloudAccount, projectId: String): Flow<List<CospendBill>>

    /**
     * Returns the id of the expense.
     *
     * @param insteadOf one that is gone and whose changes are in this one. Nothing more is asked about it.
     */
    suspend fun addBill(
        account: NextcloudAccount,
        projectId: String,
        draft: CospendBillDraft,
        insteadOf: Long? = null
    ): Long

    /**
     * Saves what the user has changed.
     *
     * @param before what they had in front when they started. Without it, saving would put back everything that has
     * changed on the server meanwhile.
     */
    suspend fun changeBill(account: NextcloudAccount, draft: CospendBillDraft, before: CospendBillDraft)

    suspend fun moveToBin(account: NextcloudAccount, billId: Long)

    suspend fun putBack(account: NextcloudAccount, billId: Long)

    suspend fun clearLocalCache()
}
