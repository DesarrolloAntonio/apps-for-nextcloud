package com.desarrollodroide.nextcloudapps.data.cospend

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.sync.key
import com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import com.desarrollodroide.nextcloudapps.model.cospend.CospendField
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProblem
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal class CospendSyncManager(
    private val api: CospendApi,
    private val store: CospendStore,
    private val engine: CospendSyncEngine = CospendSyncEngine(api, store),
    private val answers: CospendAnswers = CospendAnswers(store),
) : CospendSyncManagerContract {

    private val logger = Logger.withTag("CospendSyncManager")

    /** The accounts whose server is known to have Cospend: it is asked once each time the app starts. */
    private val available = mutableSetOf<String>()

    override suspend fun sync(account: NextcloudAccount): Result<CospendAvailability> {
        val availability = suspendRunCatching {
            if (account.key in available) CospendAvailability.AVAILABLE else availabilityOf(account)
        }.getOrElse {
            logger.w(it) { "Could not ask the server for Cospend" }
            return Result.failure(it)
        }
        if (availability != CospendAvailability.AVAILABLE) return Result.success(availability)
        return engine.sync(account.key).map { availability }.onFailure {
            // It may have been taken away since.
            available -= account.key
        }
    }

    private suspend fun availabilityOf(account: NextcloudAccount): CospendAvailability {
        val epoch = store.epoch
        val version = api.version() ?: return CospendAvailability.NOT_INSTALLED
        if (!isAtLeast(version, 3, 0, 4)) return CospendAvailability.SERVER_TOO_OLD
        val userId = store.observeAccount(account.key).first()?.userId ?: api.userId()
        store.write(account.key) {
            // The session has been closed meanwhile: it would leave the data of an account that is gone.
            if (store.epoch == epoch) putAccount(AccountRow(userId, version))
        }
        available += account.key
        return CospendAvailability.AVAILABLE
    }

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = engine.push(account.key)

    /** With the ones that went out and have no answer: it takes a while to know whether the server has them. */
    override fun observeUploadCount(account: NextcloudAccount): Flow<Int> =
        combine(store.observeEntries(account.key), store.observeProjects(account.key)) { entries, projects ->
            entries.sendable(projects).distinctBy { it.billId }.size
        }.distinctUntilChanged()

    /** By expense: changing its amount and its name is one thing that waits, and not two. */
    override fun observePendingSyncCount(account: NextcloudAccount): Flow<Int> =
        store.observeEntries(account.key).map { entries -> entries.distinctBy { it.billId }.size }
            .distinctUntilChanged()

    override suspend fun refreshBin(account: NextcloudAccount, projectId: String) =
        engine.pullBin(account.key, projectId)

    override suspend fun deleteForGood(account: NextcloudAccount, projectId: String, billId: Long) =
        engine.deleteForGood(account.key, projectId, billId)

    override suspend fun emptyBin(account: NextcloudAccount, projectId: String) =
        engine.emptyBin(account.key, projectId)

    // ==================== What needs the user ====================

    override fun observeAttention(account: NextcloudAccount): Flow<List<CospendAttention>> = combine(
        store.observeEntries(account.key),
        store.observeBills(account.key),
        store.observeProjects(account.key)
    ) { entries, bills, projects ->
        val gone = projects.filter { it.isGone }.mapNotNull { project ->
            val waiting = entries.filter { it.projectId == project.id }.distinctBy { it.billId }.size
            CospendAttention(
                ref = GONE + project.id,
                problem = CospendProblem.PROJECT_GONE,
                projectId = project.id,
                projectName = project.info.name,
                count = waiting
            ).takeIf { waiting > 0 }
        }
        val billById = bills.associateBy { it.id }
        val names = projects.filter { !it.isGone }.associate { it.id to it.info.name }
        gone + entries.filter { it.state.needsUser && it.projectId in names }.mapNotNull { entry ->
            val bill = billById[entry.billId] ?: return@mapNotNull null
            CospendAttention(
                ref = entry.seq.toString(),
                problem = PROBLEMS.getValue(entry.state),
                projectId = entry.projectId,
                projectName = names.getValue(entry.projectId),
                mine = bill.toBill(bill.shown),
                server = bill.server?.let { bill.toBill(it) },
                fields = if (entry.isCreate) emptySet() else entry.fields.keys.mapNotNull { FIELDS[it] }.toSet(),
                reason = entry.reason
            )
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override suspend fun answer(account: NextcloudAccount, attention: CospendAttention, answer: CospendAnswer) {
        if (attention.problem == CospendProblem.PROJECT_GONE) {
            answers.forgetProject(account.key, attention.projectId)
        } else {
            attention.ref.toLongOrNull()?.let { answers.answer(account.key, it, answer) }
        }
    }

    private companion object {
        const val GONE = "gone:"
        val PROBLEMS = mapOf(
            EntryState.CLASH to CospendProblem.CLASH,
            EntryState.IN_BIN to CospendProblem.IN_BIN,
            EntryState.ERASED to CospendProblem.ERASED,
            EntryState.REFUSED to CospendProblem.REFUSED,
            EntryState.NOT_ALLOWED to CospendProblem.NOT_ALLOWED,
            EntryState.STUCK to CospendProblem.STUCK
        )
        val FIELDS = mapOf(
            WHAT to CospendField.WHAT,
            COMMENT to CospendField.COMMENT,
            AMOUNT to CospendField.AMOUNT,
            PAYER to CospendField.PAYER,
            PAYED_FOR to CospendField.OWERS
        )
    }
}
