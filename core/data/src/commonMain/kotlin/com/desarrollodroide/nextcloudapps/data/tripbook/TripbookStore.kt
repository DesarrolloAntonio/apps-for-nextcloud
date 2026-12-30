package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * A row of any type.
 *
 * @property version the one of the server, or 0 while the server has never confirmed the row.
 * @property fields what is shown: [serverFields] with every change that is not confirmed on top.
 * @property serverFields the last row the server gave. It is what is left when a change is discarded.
 */
internal data class TripbookRow(
    val type: TripbookType,
    val id: String,
    val parentId: String?,
    val version: Long,
    val fields: JsonObject,
    val serverFields: JsonObject?,
    val visibility: RowVisibility = RowVisibility.SHOWN,
)

internal enum class RowVisibility {
    SHOWN,

    /** Deleted here; the server does not know yet. */
    DELETING,

    /** Deleted elsewhere while it had changes of the user, who has to say what to do with them. */
    ORPHAN,
}

internal enum class EntryState {
    QUEUED,

    /** It went out and there is no answer: it goes first next time, with the same id. */
    SENT,

    /** The text also changed on the server, and only the user can choose. */
    CONFLICT,

    /** The server does not take it. */
    REJECTED,

    /** The server never answers it. */
    QUARANTINED;

    /** Waiting for the user, not for the network. */
    val needsUser: Boolean get() = this == CONFLICT || this == REJECTED || this == QUARANTINED
}

/**
 * A change of the user on its way to the server. Nothing the user wrote leaves this table without being confirmed by
 * the server or discarded by the user.
 *
 * @property seq the order in which they were made; 0 for one that is not saved yet.
 * @property baseVersion the version of the row the change was made on; null if the server never had it.
 * @property baseFields what each field of [fields] had before the change.
 * @property sendCount how many times it has gone out with its [mutationId].
 */
internal data class OutboxEntry(
    val seq: Long = 0,
    val type: TripbookType,
    val entityId: String,
    val isCreate: Boolean = false,
    val isDelete: Boolean = false,
    val baseVersion: Long?,
    val fields: JsonObject = EMPTY,
    val baseFields: JsonObject = EMPTY,
    val mutationId: Long? = null,
    val state: EntryState = EntryState.QUEUED,
    val reason: String? = null,
    val sendCount: Int = 0,
    val failures: Int = 0,
    val touchedAt: Long,
) {
    fun isOf(row: TripbookRow) = type == row.type && entityId == row.id
}

/** The identity of this installation for one account. It lives and dies with the outbox: see [TripbookSyncEngine]. */
internal data class SyncState(
    val clientId: String,
    val nextMutationId: Long = 1,
    val cursor: Long = 0,
    val lastSyncAt: Long = 0,
    /**
     * Comes with [cursor] and goes back with it. Without it, a download in several pages that goes through what was
     * deleted long ago would be told to start over for ever.
     */
    val purgedVersion: Long? = null,
)

/** Where Tripbook keeps its data. Room in the app and memory in the tests. */
internal interface TripbookStore {
    /** Changes when everything is deleted: what was started before that must not write any more. */
    val epoch: Int

    /** All or nothing. */
    suspend fun <T> write(accountId: String, block: suspend TripbookTx.() -> T): T

    fun observeRows(accountId: String, type: TripbookType): Flow<List<TripbookRow>>
    fun observeChildren(accountId: String, type: TripbookType, parentId: String): Flow<List<TripbookRow>>
    fun observeEntries(accountId: String): Flow<List<OutboxEntry>>

    /** The rows the server has never confirmed: what is about them, or points to them, waits for them. */
    fun observeUnconfirmed(accountId: String): Flow<Set<Pair<TripbookType, String>>>
    fun observeState(accountId: String): Flow<SyncState?>

    /** Everything, of every account. */
    suspend fun clear()
}

internal interface TripbookTx {
    suspend fun row(type: TripbookType, id: String): TripbookRow?
    suspend fun rows(type: TripbookType): List<TripbookRow>
    suspend fun children(type: TripbookType, parentId: String): List<TripbookRow>
    suspend fun putRow(row: TripbookRow)
    suspend fun removeRow(type: TripbookType, id: String)

    /** In the order they were made. */
    suspend fun entries(): List<OutboxEntry>
    suspend fun entriesOf(type: TripbookType, id: String): List<OutboxEntry>

    /** Adds it, or replaces the one with its [OutboxEntry.seq]. */
    suspend fun putEntry(entry: OutboxEntry)
    suspend fun removeEntry(seq: Long)

    suspend fun state(): SyncState?
    suspend fun putState(state: SyncState)
}
