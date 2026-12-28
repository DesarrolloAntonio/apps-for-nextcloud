package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Remembers what it is asked to save. */
class FakeCospendRepository : CospendRepository {
    val added = mutableListOf<CospendBillDraft>()
    val changed = mutableListOf<Pair<CospendBillDraft, CospendBillDraft>>()
    var clearLocalCacheCalls = 0

    override fun observeProjects(account: NextcloudAccount): Flow<List<CospendProject>> = flowOf(emptyList())
    override fun observeBills(account: NextcloudAccount, projectId: String): Flow<List<CospendBill>> = flowOf(emptyList())
    override suspend fun addBill(
        account: NextcloudAccount, projectId: String, draft: CospendBillDraft, insteadOf: Long?
    ): Long {
        added += draft
        return 7
    }

    override suspend fun changeBill(account: NextcloudAccount, draft: CospendBillDraft, before: CospendBillDraft) {
        changed += draft to before
    }

    override suspend fun moveToBin(account: NextcloudAccount, billId: Long) = Unit
    override suspend fun putBack(account: NextcloudAccount, billId: Long) = Unit
    override suspend fun clearLocalCache() { clearLocalCacheCalls++ }
}
