package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.data.sync.key
import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAccess
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.balancesOf
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

internal class CospendRepositoryImpl(
    private val store: CospendStore,
    private val now: () -> Long = ::currentMillis,
) : CospendRepository {

    override fun observeProjects(account: NextcloudAccount): Flow<List<CospendProject>> = combine(
        store.observeAccount(account.key),
        store.observeProjects(account.key),
        store.observeBills(account.key),
        store.observeEntries(account.key)
    ) { me, projects, bills, entries ->
        val byProject = bills.groupBy { it.projectId }
        val userId = me?.userId ?: account.username
        projects.map { it.toProject(userId, me, byProject[it.id].orEmpty().shown(entries)) }
            .sortedBy { it.name.lowercase() }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    override fun observeBills(account: NextcloudAccount, projectId: String): Flow<List<CospendBill>> = combine(
        store.observeBills(account.key),
        store.observeEntries(account.key)
    ) { bills, entries ->
        bills.filter { it.projectId == projectId }.shown(entries)
            .sortedWith(compareByDescending<CospendBill> { it.timestamp }.thenByDescending { it.id })
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    /** Without the ones that someone deleted for good: what to do with them is asked somewhere else. */
    private fun List<BillRow>.shown(entries: List<BillEntry>): List<CospendBill> {
        val byBill = entries.groupBy { it.billId }
        return mapNotNull { row ->
            val waiting = byBill[row.id].orEmpty()
            if (waiting.any { it.state == EntryState.ERASED }) null else row.toBill(row.shown, waiting)
        }
    }

    private fun ProjectRow.toProject(userId: String, account: AccountRow?, bills: List<CospendBill>): CospendProject {
        val isRead = cursor > 0
        val counted = bills.filter { !it.isInBin }
        val balances = if (!isRead) info.balance else {
            val until = (now() / 1000).takeIf { onlyPast }
            balancesOf(info.members, counted, until, account?.zeroCountsAsOne ?: false)
                .mapValues { (id, value) -> value + (corrections[id] ?: 0.0) }
        }
        return CospendProject(
            id = id,
            name = info.name,
            currency = info.currency,
            members = info.members,
            categories = info.categories,
            paymentModes = info.paymentModes,
            access = CospendAccess.of(info.accessLevel),
            isArchived = info.isArchived,
            isDeletionDisabled = info.isDeletionDisabled,
            balances = balances,
            totalSpent = if (isRead) counted.sumOf { it.amount } else info.totalSpent,
            billCount = if (isRead) counted.size else info.billCount,
            binCount = maxOf(info.binCount, bills.count { it.isInBin }),
            myMemberId = info.members.firstOrNull { it.userId == userId }?.id,
            isRead = isRead,
            isGone = isGone,
            maxComment = account?.maxComment ?: 300,
            zeroCountsAsOne = account?.zeroCountsAsOne ?: false
        )
    }

    override suspend fun addBill(
        account: NextcloudAccount,
        projectId: String,
        draft: CospendBillDraft,
        insteadOf: Long?
    ): Long = store.write(account.key) {
        if (project(projectId) == null) throw NotPossibleException(UiMessage.PROJECT_NOT_ALLOWED)
        insteadOf?.let { bill(it) }?.let { takePlaceOf(it) }
        addBill(projectId, CospendBillFields(timestamp = now() / 1000).with(draft))
    }

    override suspend fun changeBill(account: NextcloudAccount, draft: CospendBillDraft, before: CospendBillDraft) =
        store.write(account.key) {
            val bill = bill(draft.id ?: 0)
            // Saving it anyway would leave it where nobody looks, with the user thinking that it is done.
            if (bill == null || bill.shown.deleted == 1 || entriesOf(bill.id).any { it.state == EntryState.ERASED }) {
                throw NotPossibleException(UiMessage.EXPENSE_IS_GONE)
            }
            // Someone who is there twice is only once in the form: the ones the user has not touched stay as they are.
            val owers = bill.shown.owerIds
            fun CospendBillDraft.asThere() = if (owerIds.toSet() == owers.toSet()) copy(owerIds = owers) else this
            val start = bill.shown.with(before.asThere())
            val fields = changesBetween(start, bill.shown.with(draft.asThere()))
            changeBill(bill, fields, start.toJson().only(fields.keys))
        }

    override suspend fun moveToBin(account: NextcloudAccount, billId: Long) = store.write(account.key) {
        bill(billId)?.takeIf { it.shown.deleted == 0 }?.let { binBill(it) } ?: Unit
    }

    override suspend fun putBack(account: NextcloudAccount, billId: Long) = store.write(account.key) {
        bill(billId)?.takeIf { it.shown.deleted == 1 }?.let { takeOutOfBin(it) } ?: Unit
    }

    override suspend fun clearLocalCache() = store.clear()
}
