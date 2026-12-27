package com.desarrollodroide.nextcloudapps.data.tripbook

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.desarrollodroide.nextcloudapps.data.database.TripbookDatabase
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRowEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookSyncStateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal class RoomTripbookStore(private val database: TripbookDatabase) : TripbookStore {

    private val dao = database.tripbookDao()

    override suspend fun <T> write(accountId: String, block: suspend TripbookTx.() -> T): T =
        database.useWriterConnection { connection ->
            connection.immediateTransaction { RoomTx(dao, accountId).block() }
        }

    // Room tells about every write to the table, whichever its type: what did not change is not decoded again.
    override fun observeRows(accountId: String, type: TripbookType): Flow<List<TripbookRow>> =
        dao.observeRows(accountId, type.name).distinctUntilChanged().map { rows -> rows.map { it.toRow() } }

    override fun observeChildren(accountId: String, type: TripbookType, parentId: String): Flow<List<TripbookRow>> =
        dao.observeChildren(accountId, type.name, parentId).distinctUntilChanged().map { rows -> rows.map { it.toRow() } }

    override fun observeEntries(accountId: String): Flow<List<OutboxEntry>> =
        dao.observeOutbox(accountId).distinctUntilChanged().map { entries -> entries.map { it.toEntry() } }

    override fun observeUnconfirmed(accountId: String): Flow<Set<Pair<TripbookType, String>>> =
        dao.observeUnconfirmed(accountId).distinctUntilChanged()
            .map { rows -> rows.map { TripbookType.valueOf(it.type) to it.id }.toSet() }

    override fun observeState(accountId: String): Flow<SyncState?> =
        dao.observeState(accountId).distinctUntilChanged().map { it?.toState() }

    override var epoch: Int = 0
        private set

    override suspend fun clear() {
        database.useWriterConnection { connection ->
            connection.immediateTransaction {
                // Inside: whoever writes after this one has to see it.
                epoch++
                dao.deleteRows()
                dao.deleteOutbox()
                dao.deleteState()
                dao.deleteRoutes()
                dao.deleteUploads()
                dao.deleteDownloads()
                dao.deleteOfflinePhotos()
            }
        }
    }
}

private class RoomTx(private val dao: TripbookDao, private val accountId: String) : TripbookTx {
    override suspend fun row(type: TripbookType, id: String) = dao.row(accountId, type.name, id)?.toRow()
    override suspend fun rows(type: TripbookType) = dao.rows(accountId, type.name).map { it.toRow() }
    override suspend fun children(type: TripbookType, parentId: String) =
        dao.children(accountId, type.name, parentId).map { it.toRow() }

    override suspend fun putRow(row: TripbookRow) = dao.putRow(
        TripbookRowEntity(
            accountId = accountId,
            type = row.type.name,
            id = row.id,
            parentId = row.parentId,
            version = row.version,
            fields = row.fields.toString(),
            serverFields = row.serverFields?.toString(),
            visibility = row.visibility.name
        )
    )

    override suspend fun removeRow(type: TripbookType, id: String) = dao.removeRow(accountId, type.name, id)
    override suspend fun entries() = dao.outbox(accountId).map { it.toEntry() }
    override suspend fun entriesOf(type: TripbookType, id: String) =
        dao.outboxOf(accountId, type.name, id).map { it.toEntry() }

    override suspend fun putEntry(entry: OutboxEntry) = dao.putEntry(
        TripbookOutboxEntity(
            seq = entry.seq,
            accountId = accountId,
            type = entry.type.name,
            entityId = entry.entityId,
            isCreate = entry.isCreate,
            isDelete = entry.isDelete,
            baseVersion = entry.baseVersion,
            fields = entry.fields.toString(),
            baseFields = entry.baseFields.toString(),
            mutationId = entry.mutationId,
            state = entry.state.name,
            reason = entry.reason,
            sendCount = entry.sendCount,
            failures = entry.failures,
            touchedAt = entry.touchedAt
        )
    )

    override suspend fun removeEntry(seq: Long) = dao.removeEntry(seq)
    override suspend fun state() = dao.state(accountId)?.toState()
    override suspend fun putState(state: SyncState) = dao.putState(
        TripbookSyncStateEntity(
            accountId, state.clientId, state.nextMutationId, state.cursor, state.lastSyncAt, state.purgedVersion
        )
    )
}

private fun String.toFields(): JsonObject = Json.parseToJsonElement(this).jsonObject

private fun TripbookRowEntity.toRow() = TripbookRow(
    type = TripbookType.valueOf(type),
    id = id,
    parentId = parentId,
    version = version,
    fields = fields.toFields(),
    serverFields = serverFields?.toFields(),
    visibility = RowVisibility.valueOf(visibility)
)

private fun TripbookOutboxEntity.toEntry() = OutboxEntry(
    seq = seq,
    type = TripbookType.valueOf(type),
    entityId = entityId,
    isCreate = isCreate,
    isDelete = isDelete,
    baseVersion = baseVersion,
    fields = fields.toFields(),
    baseFields = baseFields.toFields(),
    mutationId = mutationId,
    state = EntryState.valueOf(state),
    reason = reason,
    sendCount = sendCount,
    failures = failures,
    touchedAt = touchedAt
)

private fun TripbookSyncStateEntity.toState() =
    SyncState(clientId, nextMutationId, cursor, lastSyncAt, purgedVersion)
