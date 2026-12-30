package com.desarrollodroide.nextcloudapps.data.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPullPage
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResponse
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * The client side of the sync protocol of Tripbook: uploads the outbox and then downloads what changed.
 *
 * The server remembers the highest `mutationId` of each `clientId` and answers any id at or below it with the result it
 * stored, **without applying it**. So the order in which the ids arrive is what keeps changes from being lost:
 *
 * - An id is given and saved before sending, in the transaction that advances the counter.
 * - What went out and has no answer goes first next time, with the same id.
 * - Only one upload at a time, and only one unanswered change per row: the next one is put on top of the answer.
 * - A counter that went back (a restored backup) cannot be used again: see [counterWentBack].
 */
internal class TripbookSyncEngine(
    private val api: TripbookApi,
    private val store: TripbookStore,
    private val now: () -> Long = ::nowMillis,
    private val newId: () -> String = { uuidV7(now()) },
    private val pageSize: Int = PAGE_SIZE,
    private val maxBatchBytes: Int = MAX_BATCH_BYTES,
) {
    private val logger = Logger.withTag("TripbookSyncEngine")
    private val mutex = Mutex()

    /** When each account was asked which of its trips are shared: that answer is the whole list every time. */
    private val sharedAskedAt = mutableMapOf<String, Long>()

    /** Uploads and downloads. Returns how many changes the server took. */
    suspend fun sync(accountId: String): Result<Int> = running {
        var sent = pushAll(accountId)
        pullAll(accountId)
        // What the download or a conflict put back in the queue.
        sent += pushAll(accountId)
        sent
    }

    suspend fun push(accountId: String): Result<Int> = running { pushAll(accountId) }

    /** The one of the store when this sync started. */
    private var epoch = 0

    private suspend fun running(block: suspend () -> Int): Result<Int> = mutex.withLock {
        try {
            // Another session starts without knowing anything, also with the same account.
            if (epoch != store.epoch) sharedAskedAt.clear()
            epoch = store.epoch
            // Reading and writing hundreds of rows is not for the thread of the screen.
            Result.success(withContext(Dispatchers.Default) { block() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Sync interrupted" }
            Result.failure(e)
        }
    }

    /**
     * The session can be closed while an answer is on its way. What comes after that is not written: it would leave the
     * data of an account that is gone, or a cursor without its rows, and the library would come back empty.
     */
    private suspend fun <T> write(accountId: String, block: suspend TripbookTx.() -> T): T = store.write(accountId) {
        if (store.epoch != epoch) throw SyncStoppedException()
        block()
    }

    // ==================== Upload ====================

    private suspend fun pushAll(accountId: String): Int {
        var taken = 0
        var bytes = maxBatchBytes
        // After the server refuses a whole request, one at a time: that tells which one it is.
        var alone = false
        var isNewClient = false
        while (true) {
            val batch = write(accountId) { nextBatch(bytes, alone) } ?: return taken
            // A request that has gone out is finished even if whoever asked for it is gone: cut halfway, the server
            // would have the change and the phone would not know.
            val answered = withContext(NonCancellable) {
                try {
                    val response = api.push(batch.clientId, batch.mutations)
                    write(accountId) { settle(batch, response) }
                } catch (e: HttpException) {
                    when (e.statusCode) {
                        400 -> {
                            if (batch.entries.size == 1) write(accountId) { failed(batch.entries.single()) }
                            alone = true
                            null
                        }
                        403 -> {
                            // Only once: if it is not about the client, being another one changes nothing.
                            if (isNewClient) throw e
                            isNewClient = true
                            write(accountId) { startOverAsNewClient() }
                            null
                        }
                        413 -> {
                            if (batch.entries.size == 1) write(accountId) { tooLarge(batch.entries.single()) }
                            bytes /= 2
                            null
                        }
                        else -> throw e
                    }
                }
            } ?: continue
            taken += answered.taken
            alone = false
            if (answered.stopped) throw SyncStoppedException()
        }
    }

    private class Batch(val clientId: String, val entries: List<OutboxEntry>) {
        val mutations = entries.map { it.toMutation() }
    }

    private class Answered(val taken: Int, val stopped: Boolean)

    private suspend fun TripbookTx.nextBatch(maxBytes: Int, alone: Boolean): Batch? {
        val state = ensureState()
        val all = entries()
        val sent = all.filter { it.state == EntryState.SENT }.sortedBy { it.mutationId }
        var size = 0
        val batch = sent.takeWhile { size += it.size(); size <= maxBytes }.ifEmpty { sent.take(1) }.toMutableList()
        // Nothing new may overtake what is still without an answer.
        if (batch.size < sent.size) return Batch(state.clientId, batch.map { sentAgain(it) })
        if (alone && batch.isNotEmpty()) return Batch(state.clientId, listOf(sentAgain(batch.first())))
        val rows = batch.map { it.type to it.entityId }.toMutableSet()
        var next = state.nextMutationId

        for (entry in all) {
            if (entry.state != EntryState.QUEUED) continue
            val key = entry.type to entry.entityId
            if (key in rows || isWaitingForAnother(entry, batch)) {
                // Its later changes wait too, or they would overtake it.
                rows += key
                continue
            }
            size += entry.size()
            if (batch.size == MAX_MUTATIONS || (batch.isNotEmpty() && size > maxBytes)) break
            rows += key
            batch += entry.copy(state = EntryState.SENT, mutationId = next++)
            if (alone) break
        }
        if (batch.isEmpty()) return null
        if (next != state.nextMutationId) putState(state.copy(nextMutationId = next))
        return Batch(state.clientId, batch.map { sentAgain(it) })
    }

    private suspend fun TripbookTx.sentAgain(entry: OutboxEntry): OutboxEntry =
        entry.copy(sendCount = entry.sendCount + 1).also { putEntry(it) }

    /** It is about a row the server does not have, and that does not go before it in this batch. */
    private suspend fun TripbookTx.isWaitingForAnother(entry: OutboxEntry, batch: List<OutboxEntry>): Boolean {
        val needed = entry.type.referencesIn(entry.fields).values.toMutableList()
        if (!entry.isCreate) needed += entry.type to entry.entityId
        return needed.any { (type, id) ->
            val row = row(type, id) ?: return@any false
            row.version == 0L && batch.none { it.isCreate && it.isOf(row) }
        }
    }

    private suspend fun TripbookTx.ensureState(): SyncState =
        state() ?: SyncState(clientId = newId()).also { putState(it) }

    private suspend fun TripbookTx.settle(batch: Batch, response: TripbookPushResponse): Answered {
        if (counterWentBack(batch, response)) {
            logger.w { "The server knows changes of this client that the phone does not: starting as a new one" }
            startOverAsNewClient()
            return Answered(taken = 0, stopped = false)
        }
        val results = response.results.associateBy { it.mutationId }
        var taken = 0
        batch.entries.forEach { entry ->
            val result = results[entry.mutationId] ?: return@forEach
            // The answer to one can settle others: with its trip gone, a stop has nothing to wait for.
            val waiting = entriesOf(entry.type, entry.entityId).any { it.seq == entry.seq && it.state == EntryState.SENT }
            if (waiting && apply(entry, result)) taken++
        }
        val unanswered = batch.entries.firstOrNull { it.mutationId !in results }
        // The server stopped at this one. The others were not even looked at.
        if (unanswered != null) failed(unanswered)
        return Answered(taken, stopped = unanswered != null)
    }

    /**
     * The phone has less history than the server: its database is an old copy. Its next ids are already taken, and the
     * server answers them with old results without applying anything. That is how it shows: a change that had never gone
     * out comes back as a repeated one.
     */
    private fun counterWentBack(batch: Batch, response: TripbookPushResponse): Boolean {
        val firstTime = batch.entries.filter { it.sendCount == 1 }.map { it.mutationId }.toSet()
        return response.results.any { it.replayed && it.mutationId in firstTime }
    }

    /** Sending a change twice is harmless: the same value never clashes. */
    private suspend fun TripbookTx.startOverAsNewClient() {
        putState(ensureState().copy(clientId = newId(), nextMutationId = 1))
        entries().filter { it.state == EntryState.SENT }.forEach { putEntry(it.requeuedInDoubt()) }
    }

    private suspend fun TripbookTx.failed(entry: OutboxEntry) {
        val failures = entry.failures + 1
        if (failures < MAX_FAILURES) putEntry(entry.copy(failures = failures))
        else park(entry.copy(state = EntryState.QUARANTINED, mutationId = null, failures = failures))
    }

    private suspend fun TripbookTx.tooLarge(entry: OutboxEntry) {
        park(entry.copy(state = EntryState.QUARANTINED, mutationId = null, reason = REASON_TOO_LARGE))
    }

    /** Leaves the change waiting for the user, unless it is about something they would not recognise or have deleted. */
    private suspend fun TripbookTx.park(entry: OutboxEntry) {
        val isDeleted = !entry.isDelete && row(entry.type, entry.entityId)?.visibility == RowVisibility.DELETING
        when {
            isDeleted && !entry.isCreate -> removeEntry(entry.seq)
            // The server never had it: there is nothing to delete there either.
            isDeleted -> removeRowAndEntries(entry.type, entry.entityId)
            entry.type !in SILENT_TYPES -> putEntry(entry)
            entry.isCreate -> removeRowAndEntries(entry.type, entry.entityId)
            else -> {
                removeEntry(entry.seq)
                refreshRow(entry.type, entry.entityId)
            }
        }
    }

    /** True if the server took the change, or part of it. */
    private suspend fun TripbookTx.apply(entry: OutboxEntry, result: TripbookPushResult): Boolean {
        when {
            // Handled so long ago that the server forgot how it ended. Sent again as new, it is applied if it was not.
            result.status == "expired" || result.reason == "already_applied" -> putEntry(entry.requeuedInDoubt())
            entry.isDelete -> {
                // Unknown to the server is deleted too.
                val gone = childrenOf(entry.type, entry.entityId) + listOfNotNull(row(entry.type, entry.entityId))
                gone.forEach { letGoOf(it) }
                gone.forEach { removeRowAndEntries(it.type, it.id) }
                removeRowAndEntries(entry.type, entry.entityId)
                return true
            }
            result.status == "applied" || result.status == "conflict" -> {
                confirmed(entry, result)
                return true
            }
            else -> rejected(entry, result)
        }
        return false
    }

    private suspend fun TripbookTx.confirmed(entry: OutboxEntry, result: TripbookPushResult) {
        removeEntry(entry.seq)
        val row = row(entry.type, entry.entityId) ?: return
        // A long row is not repeated in the answer to a resend: it is what was sent on top of what there was.
        // Not on what is shown, which may have later changes that are still to go up.
        val server = result.server
            ?: (row.serverFields ?: row.fields.only(setOf("id", "createdAt"))).applying(entry.fields)
        // Without the row there may be changes of others that have not been seen: what goes up next is still made on the
        // last version that was.
        val version = result.version?.takeIf { result.server != null || row.version == 0L } ?: row.version
        val fresh = row.copy(version = version, serverFields = server, parentId = parentIdOf(row.type, server))
        putRow(fresh)

        if (row.visibility != RowVisibility.SHOWN) return

        // What was changed while this one was on its way was made on top of it, not of the row before, and it is newer
        // than what clashed.
        val clashed = entry.fields.only(result.conflictFields.toSet())
        val later = entriesOf(row.type, row.id).filter { it.state == EntryState.QUEUED && !it.isDelete }
        val mine = later.fold(clashed) { fields, next -> fields.with(next.fields) }
        val base = later.asReversed().fold(EMPTY) { fields, next -> fields.with(next.madeOn(next.fields.keys)) }
            .with(entry.madeOn(clashed.keys))
        later.forEach { removeEntry(it.seq) }
        queueRebased(fresh, rebase(mine, base, server), touchedAt = (later + entry).maxOf { it.touchedAt })
        refreshRow(row.type, row.id)
    }

    private suspend fun TripbookTx.rejected(entry: OutboxEntry, result: TripbookPushResult) {
        val reason = result.reason.orEmpty()
        when (reason) {
            REASON_DUPLICATE -> alreadyThere(entry, result.server)
            REASON_DELETED -> rowIsGone(entry.type, entry.entityId)
            REASON_VALIDATION -> {
                val blamed = errorFields(result.server)
                // The same as below, said in another way: the server only blames the field.
                if (blamed.any { pointsToSomethingUnsent(entry, it) }) putEntry(entry.requeued())
                else setAside(entry, blamed, reason)
            }
            // What it points to is still only on the phone: it goes after it.
            REASON_NOT_FOUND if pointsToSomethingUnsent(entry) -> putEntry(entry.requeued())
            // What it points to is gone. It is known what to do with it when the download says so: see [letGoOf].
            REASON_NOT_FOUND -> {
                val required = entry.type.requiredFields
                val optional = entry.type.referencesIn(entry.fields).keys - required
                val parent = entry.type.parentField?.let { field -> entry.type.referenceOf(field)?.to(entry.fields.string(field)) }
                val parentIsThere = parent == null || !entry.isCreate || parent.second?.let { row(parent.first, it) }
                    ?.let { it.visibility == RowVisibility.SHOWN } == true
                setAside(entry, if (parentIsThere) optional else emptySet(), reason)
            }
            else -> setAside(entry, emptySet(), reason)
        }
    }

    private suspend fun TripbookTx.pointsToSomethingUnsent(entry: OutboxEntry, field: String? = null): Boolean =
        entry.type.referencesIn(entry.fields).filterKeys { field == null || it == field }.values
            .any { (type, id) -> row(type, id)?.version == 0L }

    /** The place is in the collection already, with another id. What was done last with it here is done to that one. */
    private suspend fun TripbookTx.alreadyThere(entry: OutboxEntry, server: JsonObject?) {
        val id = server?.string("id") ?: return removeRowAndEntries(entry.type, entry.entityId)
        val deletion = entriesOf(entry.type, id).firstOrNull { it.isDelete }
        // It is about to stop being there: then there will be room for this one.
        if (deletion?.state == EntryState.SENT) return putEntry(entry.requeued())
        val visibility = row(entry.type, entry.entityId)?.visibility
        removeRowAndEntries(entry.type, entry.entityId)
        if (visibility == RowVisibility.SHOWN && deletion != null) {
            removeEntry(deletion.seq)
            row(entry.type, id)?.let { putRow(it.copy(visibility = RowVisibility.SHOWN)) }
        }
        putFromServer(entry.type, server)
        if (visibility == RowVisibility.DELETING) Changes(this, now(), newId).delete(entry.type, id)
    }

    /**
     * The server refuses a change whole because of one field. That field stays waiting for the user and the rest goes up
     * again. With no field to blame, or one the row cannot do without, all of it waits.
     */
    private suspend fun TripbookTx.setAside(entry: OutboxEntry, blamed: Set<String>, reason: String) {
        val refused = withCoupled(blamed intersect entry.fields.keys, entry.fields.keys)
        // What has been written again since then is already on its way, and it would end up under what was refused.
        val later = entriesOf(entry.type, entry.entityId)
            .filter { it.seq > entry.seq && it.state == EntryState.QUEUED && !it.isDelete }
        val corrected = later.fold(EMPTY) { fields, next -> fields.with(next.fields.only(refused)) }
        // A new row goes up with it. Left behind too, it would correct the same refusal for ever.
        if (entry.isCreate) later.forEach { takeOut(corrected.keys, it) }
        val bad = refused - corrected.keys
        val good = entry.fields.without(refused).let { if (entry.isCreate) it.with(corrected) else it }
        val cannotGoWithout = entry.isCreate && blamed.any { it in entry.type.requiredFields && it !in corrected }
        if (refused.isEmpty() || cannotGoWithout) {
            val whole = entry.fields.with(corrected)
            park(entry.copy(fields = whole, state = EntryState.REJECTED, reason = reason, mutationId = null))
            return
        }
        if (good.isEmpty() && !entry.isCreate) removeEntry(entry.seq) else putEntry(entry.copy(fields = good).requeued())
        if (bad.isEmpty()) return refreshRow(entry.type, entry.entityId)
        park(
            OutboxEntry(
                type = entry.type,
                entityId = entry.entityId,
                baseVersion = entry.baseVersion,
                fields = entry.fields.only(bad),
                baseFields = entry.baseFields.only(bad),
                state = EntryState.REJECTED,
                reason = reason,
                touchedAt = entry.touchedAt,
            )
        )
        refreshRow(entry.type, entry.entityId)
    }

    private fun errorFields(server: JsonObject?): Set<String> = (server?.get("errors") as? JsonObject)?.keys.orEmpty()

    // ==================== Download ====================

    private suspend fun pullAll(accountId: String) {
        var restarted = false
        while (true) {
            val state = write(accountId) { ensureState().also { if (it.cursor == 0L) expectEverything() } }
            val cursor = state.cursor
            val page = api.pull(cursor, pageSize, state.purgedVersion.takeIf { cursor > 0 })
            if (page.reset) {
                // A server that always asks to start over would keep the phone downloading for ever.
                if (restarted) throw SyncStoppedException()
                restarted = true
                write(accountId) { startOver() }
                continue
            }
            write(accountId) { applyPage(page) }
            if (!page.hasMore) break
            if (page.cursor <= cursor) throw SyncStoppedException()
        }
        // Not part of the sync, and not worth failing it.
        val shared = if (now() - (sharedAskedAt[accountId] ?: 0) < SHARED_EVERY_MS) null else try {
            api.sharedTripIds().also { sharedAskedAt[accountId] = now() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Could not read which trips are shared" }
            null
        }
        write(accountId) {
            shared?.let { putShared(it) }
            if (ensureState().lastSyncAt == 0L) dropWhatDidNotComeBack()
            putState(ensureState().copy(lastSyncAt = now()))
        }
    }

    private suspend fun TripbookTx.applyPage(page: TripbookPullPage) {
        TripbookType.synced.forEach { type ->
            (page.changes[type.plural] as? JsonArray)?.forEach { row -> (row as? JsonObject)?.let { putFromServer(type, it) } }
        }
        (page.changes[TripbookType.SETTINGS.plural] as? JsonObject)?.let { putFromServer(TripbookType.SETTINGS, it) }
        TripbookType.synced.forEach { type ->
            (page.deleted[type.plural] as? JsonArray)?.forEach { id ->
                (id as? JsonPrimitive)?.contentOrNull?.let { rowIsGone(type, it) }
            }
        }
        // In the same transaction: the server does not send the page again.
        putState(ensureState().copy(cursor = page.cursor, purgedVersion = page.purgedVersion))
    }

    private suspend fun TripbookTx.putFromServer(type: TripbookType, server: JsonObject) {
        val id = when (type) {
            TripbookType.TRAVEL -> server.string("placeId")
            TripbookType.SETTINGS -> SETTINGS_ID
            else -> server.string("id")
        } ?: return
        val version = server["version"].long() ?: 0
        val known = row(type, id)
        if (known != null && (known.version > version || known.visibility == RowVisibility.ORPHAN)) return
        val row = TripbookRow(
            type = type,
            id = id,
            parentId = parentIdOf(type, server),
            version = version,
            fields = server,
            serverFields = server,
            visibility = known?.visibility ?: RowVisibility.SHOWN,
        )
        putRow(row)
        // Written the same on both sides: there is nothing left to ask.
        entriesOf(type, id).filter { it.state == EntryState.CONFLICT }.forEach { entry ->
            val open = JsonObject(entry.fields.filter { !sameValue(server.valueOf(it.key), it.value) })
            if (open.isEmpty()) removeEntry(entry.seq) else if (open.size < entry.fields.size) putEntry(entry.copy(fields = open))
        }
        refreshRow(type, id)
    }

    /** The server cannot say what changed since the cursor: everything is downloaded again, on top of what there is. */
    private suspend fun TripbookTx.startOver() {
        // The versions may be lower now, and a row that looks newer than the server's would never be updated.
        (TripbookType.synced + TripbookType.SETTINGS).forEach { type ->
            rows(type).filter { it.version > 0 }.forEach { putRow(it.copy(version = 1)) }
        }
        putState(ensureState().copy(cursor = 0, purgedVersion = null))
    }

    /** The server is about to send all it has. Until the last page is here, this device has never been up to date. */
    private suspend fun TripbookTx.expectEverything() {
        val here = TripbookType.synced.flatMap { rows(it) }.filter { it.version > 0 }
        if (here.isEmpty()) return
        val mark = mapOf(NOT_BACK_YET to JsonPrimitive(true))
        here.forEach { putRow(it.copy(serverFields = (it.serverFields ?: EMPTY).with(mark))) }
        putState(ensureState().copy(lastSyncAt = 0))
    }

    /** It has sent it. What did not come was deleted so long ago that the server has forgotten that too. */
    private suspend fun TripbookTx.dropWhatDidNotComeBack() = TripbookType.synced.forEach { type ->
        rows(type).filter { it.serverFields?.containsKey(NOT_BACK_YET) == true }.forEach { rowIsGone(type, it.id) }
    }

    private suspend fun TripbookTx.putShared(ids: Set<String>) {
        rows(TripbookType.SHARE).filter { it.id !in ids }.forEach { removeRow(TripbookType.SHARE, it.id) }
        ids.forEach { putRow(TripbookRow(TripbookType.SHARE, it, null, version = 1, EMPTY, EMPTY)) }
    }

    companion object {
        const val SETTINGS_ID = "settings"

        /** In the rows that are here while everything is downloaded. The ones of the server come without it. */
        private const val NOT_BACK_YET = "notBackYet"
        const val MAX_FAILURES = 5
        private const val PAGE_SIZE = 500
        private const val SHARED_EVERY_MS = 10 * 60_000L
        private const val MAX_MUTATIONS = 200

        /** The server takes 2 MB for the whole request. */
        private const val MAX_BATCH_BYTES = 1_500_000
    }
}

/** The server left the sync halfway. What is left goes next time. */
internal class SyncStoppedException : Exception("The server did not finish the sync")

private fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.longOrNull

private fun OutboxEntry.size(): Int = fields.toString().encodeToByteArray().size + 250

private fun OutboxEntry.toMutation() = TripbookMutation(
    mutationId = checkNotNull(mutationId),
    type = type.wire,
    id = entityId,
    op = if (isDelete) "delete" else "upsert",
    baseVersion = baseVersion,
    fields = fields,
)
