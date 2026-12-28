package com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class FakeCospendRepository : CospendRepository {
    val projects = MutableStateFlow<List<CospendProject>>(emptyList())
    val bills = MutableStateFlow<List<CospendBill>>(emptyList())
    val saved = mutableListOf<Pair<CospendBillDraft, CospendBillDraft?>>()

    /** The ones that are gone and have another one in their place. */
    val replaced = mutableListOf<Long>()
    var failure: Exception? = null

    override fun observeProjects(account: NextcloudAccount): Flow<List<CospendProject>> = projects
    override fun observeBills(account: NextcloudAccount, projectId: String): Flow<List<CospendBill>> =
        bills.map { all -> all.filter { it.projectId == projectId } }.distinctUntilChanged()

    override suspend fun addBill(
        account: NextcloudAccount, projectId: String, draft: CospendBillDraft, insteadOf: Long?
    ): Long {
        failure?.let { throw it }
        saved += draft to null
        insteadOf?.let { replaced += it }
        return 100
    }

    override suspend fun changeBill(account: NextcloudAccount, draft: CospendBillDraft, before: CospendBillDraft) {
        failure?.let { throw it }
        saved += draft to before
    }

    private fun setInBin(billId: Long, isInBin: Boolean) {
        failure?.let { throw it }
        bills.value = bills.value.map { if (it.id == billId) it.copy(isInBin = isInBin) else it }
    }

    override suspend fun moveToBin(account: NextcloudAccount, billId: Long) = setInBin(billId, true)
    override suspend fun putBack(account: NextcloudAccount, billId: Long) = setInBin(billId, false)
    override suspend fun clearLocalCache() = Unit
}

class FakeCospendSyncManager : CospendSyncManagerContract {
    var result: Result<CospendAvailability> = Result.success(CospendAvailability.AVAILABLE)
    var binResult: Result<Unit> = Result.success(Unit)
    val attention = MutableStateFlow<List<CospendAttention>>(emptyList())
    val answers = mutableListOf<Pair<String, CospendAnswer>>()
    val binCalls = mutableListOf<String>()
    var syncs = 0
    var pushes = 0

    /** Runs in the middle of each sync. */
    var whileSyncing: suspend () -> Unit = {}

    override suspend fun sync(account: NextcloudAccount): Result<CospendAvailability> {
        syncs++
        whileSyncing()
        return result
    }

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> {
        pushes++
        return Result.success(1)
    }

    override fun observeUploadCount(account: NextcloudAccount): Flow<Int> = attention.map { 0 }
    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> = attention.map { it.size }
    override fun observeAttention(account: NextcloudAccount): Flow<List<CospendAttention>> = attention
    override suspend fun answer(account: NextcloudAccount, attention: CospendAttention, answer: CospendAnswer) {
        answers += attention.ref to answer
        this.attention.value -= attention
    }

    override suspend fun refreshBin(account: NextcloudAccount, projectId: String): Result<Unit> {
        binCalls += "refresh $projectId"
        return binResult
    }

    override suspend fun deleteForGood(account: NextcloudAccount, projectId: String, billId: Long): Result<Unit> {
        binCalls += "delete $projectId $billId"
        return binResult
    }

    override suspend fun emptyBin(account: NextcloudAccount, projectId: String): Result<Unit> {
        binCalls += "empty $projectId"
        return binResult
    }
}
