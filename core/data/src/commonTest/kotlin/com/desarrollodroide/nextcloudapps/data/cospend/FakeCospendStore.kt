package com.desarrollodroide.nextcloudapps.data.cospend

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In memory, for a single account. What fails halfway leaves nothing behind, as in the database. */
internal class FakeCospendStore : CospendStore {

    private data class Tables(
        val account: AccountRow? = null,
        val projects: Map<String, ProjectRow> = emptyMap(),
        val bills: Map<Long, BillRow> = emptyMap(),
        val entries: Map<Long, BillEntry> = emptyMap(),
    )

    private val tables = MutableStateFlow(Tables())
    private val mutex = Mutex()
    private var lastId = 0L

    val account: AccountRow? get() = tables.value.account
    val projects: Collection<ProjectRow> get() = tables.value.projects.values
    val bills: Collection<BillRow> get() = tables.value.bills.values
    val entries: Collection<BillEntry> get() = tables.value.entries.values

    override var epoch: Int = 0
        private set

    override suspend fun <T> write(accountId: String, block: suspend CospendTx.() -> T): T = mutex.withLock {
        val tx = Tx(tables.value)
        tx.block().also { tables.value = tx.now }
    }

    override fun observeAccount(accountId: String): Flow<AccountRow?> = tables.map { it.account }.distinctUntilChanged()
    override fun observeProjects(accountId: String): Flow<List<ProjectRow>> =
        tables.map { it.projects.values.toList() }.distinctUntilChanged()
    override fun observeBills(accountId: String): Flow<List<BillRow>> =
        tables.map { it.bills.values.toList() }.distinctUntilChanged()
    override fun observeEntries(accountId: String): Flow<List<BillEntry>> =
        tables.map { it.entries.values.sortedBy { entry -> entry.seq } }.distinctUntilChanged()

    override suspend fun clear() = mutex.withLock {
        epoch++
        tables.value = Tables()
    }

    private inner class Tx(var now: Tables) : CospendTx {
        override suspend fun account() = now.account
        override suspend fun putAccount(account: AccountRow) { now = now.copy(account = account) }
        override suspend fun projects() = now.projects.values.toList()
        override suspend fun project(id: String) = now.projects[id]
        override suspend fun putProject(project: ProjectRow) { now = now.copy(projects = now.projects + (project.id to project)) }
        override suspend fun removeProject(id: String) {
            now = now.copy(
                projects = now.projects - id,
                bills = now.bills.filterValues { it.projectId != id },
                entries = now.entries.filterValues { it.projectId != id }
            )
        }

        override suspend fun bills(projectId: String) = now.bills.values.filter { it.projectId == projectId }
        override suspend fun bill(id: Long) = now.bills[id]
        override suspend fun putBill(bill: BillRow): Long {
            val id = if (bill.id == 0L) ++lastId else bill.id
            now = now.copy(bills = now.bills + (id to bill.copy(id = id)))
            return id
        }

        override suspend fun removeBill(id: Long) {
            now = now.copy(bills = now.bills - id, entries = now.entries.filterValues { it.billId != id })
        }

        override suspend fun entries() = now.entries.values.sortedBy { it.seq }
        override suspend fun entriesOf(billId: Long) = entries().filter { it.billId == billId }
        override suspend fun putEntry(entry: BillEntry) {
            val seq = if (entry.seq == 0L) ++lastId else entry.seq
            now = now.copy(entries = now.entries + (seq to entry.copy(seq = seq)))
        }

        override suspend fun removeEntry(seq: Long) { now = now.copy(entries = now.entries - seq) }
    }
}
