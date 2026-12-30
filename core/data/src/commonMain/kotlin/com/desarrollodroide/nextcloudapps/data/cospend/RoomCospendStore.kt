package com.desarrollodroide.nextcloudapps.data.cospend

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.desarrollodroide.nextcloudapps.data.database.CospendDatabase
import com.desarrollodroide.nextcloudapps.data.database.dao.CospendDao
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendBillEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendProjectEntity
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjectInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

internal class RoomCospendStore(private val database: CospendDatabase) : CospendStore {

    private val dao = database.cospendDao()

    override suspend fun <T> write(accountId: String, block: suspend CospendTx.() -> T): T =
        database.useWriterConnection { connection ->
            connection.immediateTransaction { RoomTx(dao, accountId).block() }
        }

    // Room tells about every write to the table, whichever its account: what did not change is not decoded again.
    override fun observeAccount(accountId: String): Flow<AccountRow?> =
        dao.observeAccount(accountId).distinctUntilChanged().map { it?.toRow() }

    override fun observeProjects(accountId: String): Flow<List<ProjectRow>> =
        dao.observeProjects(accountId).distinctUntilChanged().map { rows -> rows.map { it.toRow() } }

    override fun observeBills(accountId: String): Flow<List<BillRow>> =
        dao.observeBills(accountId).distinctUntilChanged().map { rows -> rows.map { it.toRow() } }

    override fun observeEntries(accountId: String): Flow<List<BillEntry>> =
        dao.observeOutbox(accountId).distinctUntilChanged().map { rows -> rows.map { it.toEntry() } }

    override var epoch: Int = 0
        private set

    override suspend fun clear() {
        database.useWriterConnection { connection ->
            connection.immediateTransaction {
                // Inside: whoever writes after this one has to see it.
                epoch++
                dao.deleteAccounts()
                dao.deleteProjects()
                dao.deleteBills()
                dao.deleteOutbox()
            }
        }
    }
}

private class RoomTx(private val dao: CospendDao, private val accountId: String) : CospendTx {
    override suspend fun account() = dao.account(accountId)?.toRow()
    override suspend fun putAccount(account: AccountRow) =
        dao.putAccount(CospendAccountEntity(accountId, account.userId, account.version))

    override suspend fun projects() = dao.projects(accountId).map { it.toRow() }
    override suspend fun project(id: String) = dao.project(accountId, id)?.toRow()
    override suspend fun putProject(project: ProjectRow) = dao.putProject(
        CospendProjectEntity(
            accountId = accountId,
            id = project.id,
            info = json.encodeToString(project.info),
            cursor = project.cursor,
            readLastChanged = project.readLastChanged,
            isGone = project.isGone,
            onlyPast = project.onlyPast,
            corrections = json.encodeToString(project.corrections)
        )
    )

    override suspend fun removeProject(id: String) {
        dao.removeEntriesOfProject(accountId, id)
        dao.removeBillsOf(accountId, id)
        dao.removeProject(accountId, id)
    }

    override suspend fun bills(projectId: String) = dao.bills(accountId, projectId).map { it.toRow() }
    override suspend fun bill(id: Long) = dao.bill(accountId, id)?.toRow()
    override suspend fun putBill(bill: BillRow): Long {
        val entity = CospendBillEntity(
            id = bill.id,
            accountId = accountId,
            projectId = bill.projectId,
            serverId = bill.serverId,
            server = bill.server?.let { json.encodeToString(it) },
            changed = bill.changed?.let { json.encodeToString(it) }
        )
        if (bill.id == 0L) return dao.addBill(entity)
        dao.changeBill(entity)
        return bill.id
    }

    override suspend fun removeBill(id: Long) {
        dao.removeEntriesOfBill(id)
        dao.removeBill(id)
    }

    override suspend fun entries() = dao.outbox(accountId).map { it.toEntry() }
    override suspend fun entriesOf(billId: Long) = dao.outboxOf(accountId, billId).map { it.toEntry() }
    override suspend fun putEntry(entry: BillEntry) = dao.putEntry(
        CospendOutboxEntity(
            seq = entry.seq,
            accountId = accountId,
            projectId = entry.projectId,
            billId = entry.billId,
            isCreate = entry.isCreate,
            fields = entry.fields.toString(),
            baseFields = entry.baseFields.toString(),
            state = entry.state.name,
            reason = entry.reason,
            sentAt = entry.sentAt,
            sentAfter = entry.sentAfter,
            failures = entry.failures
        )
    )

    override suspend fun removeEntry(seq: Long) = dao.removeEntry(seq)
}

private val json = Json { ignoreUnknownKeys = true }

private fun CospendAccountEntity.toRow() = AccountRow(userId, version)

private fun CospendProjectEntity.toRow() = ProjectRow(
    info = json.decodeFromString<CospendProjectInfo>(info),
    cursor = cursor,
    readLastChanged = readLastChanged,
    isGone = isGone,
    onlyPast = onlyPast,
    corrections = json.decodeFromString(corrections)
)

private fun CospendBillEntity.toRow() = BillRow(
    id = id,
    projectId = projectId,
    serverId = serverId,
    server = server?.let { json.decodeFromString<CospendBillFields>(it) },
    changed = changed?.let { json.decodeFromString<CospendBillFields>(it) }
)

private fun CospendOutboxEntity.toEntry() = BillEntry(
    seq = seq,
    projectId = projectId,
    billId = billId,
    isCreate = isCreate,
    fields = Json.parseToJsonElement(fields).jsonObject,
    baseFields = Json.parseToJsonElement(baseFields).jsonObject,
    state = EntryState.valueOf(state),
    reason = reason,
    sentAt = sentAt,
    sentAfter = sentAfter,
    failures = failures
)
