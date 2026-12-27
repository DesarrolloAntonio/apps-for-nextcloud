package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What the user does. Each change shows at once and leaves its entry in the outbox, in the same transaction, so it works
 * the same with or without a connection.
 */
internal class TripbookEdits(
    private val store: TripbookStore,
    private val now: () -> Long = ::nowMillis,
    private val newId: () -> String = { uuidV7(now()) },
) {
    suspend fun <T> change(accountId: String, block: suspend Changes.() -> T): T {
        val epoch = store.epoch
        return store.write(accountId) {
            // The session was closed while this waited for its turn: it would be left for whoever signs in next.
            if (store.epoch != epoch) throw CancellationException("The session has been closed")
            Changes(this, now(), newId).block()
        }
    }
}

internal class Changes(
    private val tx: TripbookTx,
    private val now: Long,
    private val newId: () -> String,
) {
    suspend fun row(type: TripbookType, id: String): TripbookRow? =
        tx.row(type, id)?.takeIf { it.visibility == RowVisibility.SHOWN }

    suspend fun rows(type: TripbookType): List<TripbookRow> =
        tx.rows(type).filter { it.visibility == RowVisibility.SHOWN }

    suspend fun create(type: TripbookType, fields: Map<String, JsonElement>, id: String = newId()): String {
        val sent = JsonObject(fields.filterValues { it !is JsonNull })
        val date = JsonPrimitive(isoDate(now))
        val identity = JsonObject(mapOf("id" to JsonPrimitive(id), "createdAt" to date, "updatedAt" to date))
        tx.putRow(TripbookRow(type, id, parentIdOf(type, sent), version = 0, identity.with(sent), serverFields = null))
        tx.putEntry(
            OutboxEntry(
                type = type, entityId = id, isCreate = true, baseVersion = null, fields = sent, touchedAt = now
            )
        )
        return id
    }

    /**
     * Only what is really different is kept as a change. False if the row is not there any more.
     *
     * @param before what the user had in front when they started to write. What they did not touch is not a change of
     *   theirs, also if the server has changed it since; and what both have changed is handled as any other clash.
     * @param base what the change is made on, if it is not what is shown.
     */
    suspend fun update(
        type: TripbookType,
        id: String,
        changes: Map<String, JsonElement>,
        before: Map<String, JsonElement>? = null,
        base: JsonObject? = null
    ): Boolean {
        val row = row(type, id) ?: return false
        val written = if (before == null) changes else {
            val touched = changes.filterKeys { !sameValue(before[it], changes[it]) }
            val own = tx.entriesOf(type, id).flatMap { it.fields.keys }.toSet()
            val moved = touched.keys.filter { it !in own && !sameValue(row.fields[it], before[it]) }.toSet()
            val rebased = rebase(JsonObject(touched).only(moved), JsonObject(before), row.fields)
            tx.queueRebased(row, Rebased(send = EMPTY, ask = rebased.ask), touchedAt = now)
            touched - moved + rebased.send
        }
        val different = written.filter { (key, value) -> !sameValue(row.fields[key], value) }.keys
        if (different.isNotEmpty()) {
            // The other date, or the other half of the position: as it is now, not as it was when the form was opened.
            val others = if (before == null) row.fields.with(changes) else row.fields
            val wanted = withCoupled(different, row.fields.keys + changes.keys)
                .associateWith { written[it] ?: others[it] ?: JsonNull }
            val left = intoWaitingEntries(row, JsonObject(wanted))
            if (left.isNotEmpty()) queue(row, left, base ?: row.fields)
        }
        tx.refreshRow(type, id)
        return true
    }

    /**
     * The note of one day. The server takes the notes of all the days in one piece, so the ones that wait for an answer
     * of the user go as the server has them: with the text of here, one side would win without anybody choosing it.
     */
    suspend fun updateDayNote(tripId: String, date: String, note: JsonElement, before: JsonElement?): Boolean {
        val trip = row(TripbookType.TRIP, tripId) ?: return false
        val key = DAY_NOTE_PREFIX + date
        val clash = tx.entriesOf(TripbookType.TRIP, tripId).firstOrNull { it.state == EntryState.CONFLICT }
        val current = trip.fields.valueOf(key)
        val server = trip.serverFields ?: EMPTY
        val hasMovedThere = before != null && !sameValue(current, before) && sameValue(current, server.valueOf(key))
        when {
            clash != null && key in clash.fields ->
                tx.putEntry(clash.copy(fields = clash.fields.with(mapOf(key to note)), touchedAt = now))
            sameValue(current, note) -> return true
            hasMovedThere -> tx.queueRebased(trip, Rebased(EMPTY, JsonObject(mapOf(key to note))), touchedAt = now)
            else -> {
                val waiting = clash?.fields.orEmpty().keys.filter { it.startsWith(DAY_NOTE_PREFIX) }
                // They are what it is made on too. With the text of here as if it had been there before, answering "mine"
                // later would not count as a change, and it would be lost without a word.
                val base = trip.fields.applying(JsonObject(waiting.associateWith { server.valueOf(it) ?: JsonNull }))
                val whole = base.applying(JsonObject(mapOf(key to note)))[DAY_NOTES] ?: JsonNull
                return update(TripbookType.TRIP, tripId, mapOf(DAY_NOTES to whole), base = base)
            }
        }
        tx.refreshRow(TripbookType.TRIP, tripId)
        return true
    }

    /**
     * A field that is waiting for an answer of the user is answered by writing it again. Returns what is still to be
     * queued.
     */
    private suspend fun intoWaitingEntries(row: TripbookRow, wanted: JsonObject): JsonObject {
        var left = wanted
        tx.entriesOf(row.type, row.id).filter { it.state.needsUser && !it.isDelete }.forEach { entry ->
            val shared = entry.fields.keys intersect left.keys
            when {
                entry.isCreate -> {
                    // The whole row was refused: with the change it may be right.
                    tx.putEntry(entry.copy(fields = entry.fields.with(left), touchedAt = now).requeued())
                    // What was written before this and goes behind it would cover it.
                    tx.entriesOf(row.type, row.id).filter { it.seq > entry.seq && it.state == EntryState.QUEUED }
                        .forEach { tx.takeOut(left.keys, it) }
                    left = EMPTY
                }
                shared.isEmpty() -> Unit
                entry.state == EntryState.CONFLICT -> {
                    tx.putEntry(entry.copy(fields = entry.fields.with(left.only(shared)), touchedAt = now))
                    left = left.without(shared)
                }
                else -> tx.takeOut(shared, entry)
            }
        }
        return left
    }

    private suspend fun queue(row: TripbookRow, changes: JsonObject, base: JsonObject) {
        val before = JsonObject(changes.keys.associateWith { base[it] ?: JsonNull })
        val open = tx.entriesOf(row.type, row.id).lastOrNull { it.state == EntryState.QUEUED && !it.isDelete }
        if (open != null && !pointsToSomethingNewer(open, changes)) {
            tx.putEntry(
                open.copy(
                    fields = open.fields.with(changes),
                    baseFields = before.with(open.madeOn(open.fields.keys)),
                    touchedAt = now
                )
            )
        } else {
            tx.putEntry(
                OutboxEntry(
                    type = row.type,
                    entityId = row.id,
                    baseVersion = row.version.takeIf { it > 0 },
                    fields = changes,
                    baseFields = before,
                    touchedAt = now
                )
            )
        }
    }

    /**
     * Joined to an older entry, the change would go before what it needs: a photo that is shown again and then made the
     * cover. Or wait for a row that waits for that entry: a new place, its photo, and the photo as its cover.
     */
    private suspend fun pointsToSomethingNewer(open: OutboxEntry, changes: JsonObject): Boolean {
        val targets = open.type.referencesIn(changes).values
        return targets.isNotEmpty() && tx.entries().any { entry ->
            entry.seq > open.seq && (entry.type to entry.entityId) in targets
        }
    }

    suspend fun delete(type: TripbookType, id: String) {
        val row = row(type, id) ?: return
        tx.childrenOf(type, id).forEach { hide(it) }
        // What never left the phone is not worth telling the server.
        val sent = hide(row)
        if (sent) {
            tx.putEntry(
                OutboxEntry(
                    type = type,
                    entityId = id,
                    isDelete = true,
                    baseVersion = row.version.takeIf { it > 0 },
                    touchedAt = now
                )
            )
        }
        // Nothing that is still to be sent may point to what has just been deleted.
        tx.letGoOf(row)
    }

    /** Out of sight with its pending changes. False if the server never heard of it: then nothing is left of it. */
    private suspend fun hide(row: TripbookRow): Boolean {
        val entries = tx.entriesOf(row.type, row.id)
        val mayBeOnServer = row.version > 0 || entries.any { it.mayHaveArrived }
        if (!mayBeOnServer) {
            tx.removeRowAndEntries(row.type, row.id)
            return false
        }
        entries.filter { !it.mayHaveArrived }.forEach { tx.removeEntry(it.seq) }
        tx.putRow(row.copy(visibility = RowVisibility.DELETING))
        return true
    }
}

/** Back to the queue as a new change: with its old id the server would answer that it had already handled it. */
internal fun OutboxEntry.requeued() =
    copy(state = EntryState.QUEUED, mutationId = null, reason = null, sendCount = 0, failures = 0)

/** What there was in [keys] when the change was written. That there was nothing also counts. */
internal fun OutboxEntry.madeOn(keys: Set<String>): Map<String, JsonElement> =
    keys.associateWith { baseFields[it] ?: JsonNull }

/** Back to the queue too, but nobody knows whether the server had taken it. */
internal fun OutboxEntry.requeuedInDoubt() = requeued().copy(reason = REASON_IN_DOUBT)

/** What was created with it can be on the server already: if it is deleted now, the server has to be told. */
internal val OutboxEntry.mayHaveArrived: Boolean
    get() = state == EntryState.SENT || isCreate && reason == REASON_IN_DOUBT
