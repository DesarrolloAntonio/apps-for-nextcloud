package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The store in memory, with real transactions: a write that fails leaves nothing behind.
 *
 * @param dao the tables that are not of the store, which are in the same database and are deleted with it.
 */
internal class FakeTripbookStore(private val dao: FakeTripbookDao = FakeTripbookDao()) : TripbookStore {

    data class Data(
        val rows: Map<Pair<TripbookType, String>, TripbookRow> = emptyMap(),
        val entries: Map<Long, OutboxEntry> = emptyMap(),
        val state: SyncState? = null,
        val lastSeq: Long = 0,
    )

    val data = MutableStateFlow(Data())
    private val lock = Mutex()

    override suspend fun <T> write(accountId: String, block: suspend TripbookTx.() -> T): T = lock.withLock {
        val tx = Tx(data.value)
        val result = tx.block()
        data.value = tx.data
        result
    }

    override fun observeRows(accountId: String, type: TripbookType): Flow<List<TripbookRow>> =
        data.map { all -> all.rows.values.filter { it.type == type } }

    override fun observeChildren(accountId: String, type: TripbookType, parentId: String): Flow<List<TripbookRow>> =
        data.map { all -> all.rows.values.filter { it.type == type && it.parentId == parentId } }

    override fun observeEntries(accountId: String): Flow<List<OutboxEntry>> =
        data.map { all -> all.entries.values.sortedBy { it.seq } }

    override fun observeUnconfirmed(accountId: String): Flow<Set<Pair<TripbookType, String>>> =
        data.map { all -> all.rows.filterValues { it.version == 0L }.keys }

    override fun observeState(accountId: String): Flow<SyncState?> = data.map { it.state }

    override var epoch = 0

    override suspend fun clear() = lock.withLock {
        epoch++
        data.value = Data()
        dao.clear()
    }

    private class Tx(var data: Data) : TripbookTx {
        override suspend fun row(type: TripbookType, id: String) = data.rows[type to id]
        override suspend fun rows(type: TripbookType) = data.rows.values.filter { it.type == type }
        override suspend fun children(type: TripbookType, parentId: String) = rows(type).filter { it.parentId == parentId }
        override suspend fun putRow(row: TripbookRow) {
            data = data.copy(rows = data.rows + ((row.type to row.id) to row))
        }

        override suspend fun removeRow(type: TripbookType, id: String) {
            data = data.copy(rows = data.rows - (type to id))
        }

        override suspend fun entries() = data.entries.values.sortedBy { it.seq }
        override suspend fun entriesOf(type: TripbookType, id: String) = entries().filter { it.type == type && it.entityId == id }
        override suspend fun putEntry(entry: OutboxEntry) {
            val seq = if (entry.seq == 0L) data.lastSeq + 1 else entry.seq
            data = data.copy(entries = data.entries + (seq to entry.copy(seq = seq)), lastSeq = maxOf(seq, data.lastSeq))
        }

        override suspend fun removeEntry(seq: Long) {
            data = data.copy(entries = data.entries - seq)
        }

        override suspend fun state() = data.state
        override suspend fun putState(state: SyncState) {
            data = data.copy(state = state)
        }
    }
}
