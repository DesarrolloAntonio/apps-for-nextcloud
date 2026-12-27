package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * The operations on the rows and the outbox that the edits, the engine and the answers of the user have in common.
 * Every one of them runs inside a transaction: a row and its pending changes never disagree.
 */

/** As the server writes its dates, so that both can be compared as text. */
@OptIn(ExperimentalTime::class)
internal fun isoDate(millis: Long): String =
    Instant.fromEpochSeconds(millis / 1000).toString().removeSuffix("Z") + "+00:00"

/** What is shown: the server's row with every unconfirmed change on top, in the order they were made. */
internal fun shownFields(row: TripbookRow, entries: List<OutboxEntry>): JsonObject {
    // What waits for an answer goes on top: the user still sees what they wrote.
    val changes = entries.filter { !it.isDelete && it.isOf(row) }
        .sortedWith(compareBy({ it.state == EntryState.CONFLICT }, { it.seq }))
    val start = row.serverFields ?: row.fields.only(setOf("id", "createdAt"))
    if (changes.isEmpty()) return start
    val shown = changes.fold(start) { fields, entry -> fields.applying(entry.fields) }
    return shown.with(mapOf("updatedAt" to JsonPrimitive(isoDate(changes.maxOf { it.touchedAt }))))
}

/** Redraws a row after its outbox changed. */
internal suspend fun TripbookTx.refreshRow(type: TripbookType, id: String) {
    val row = row(type, id) ?: return
    putRow(row.copy(fields = shownFields(row, entriesOf(type, id))))
}

internal fun parentIdOf(type: TripbookType, fields: JsonObject): String? =
    type.parentField?.let { fields.string(it) }

/** The built-in categories are words; everything else is a UUID v7. */
private fun String.isId(): Boolean = length == 36 && this[8] == '-' && this[14] == '7'

/** The rows [fields] points to, by field. */
internal fun TripbookType.referencesIn(fields: JsonObject): Map<String, Pair<TripbookType, String>> =
    fields.keys.mapNotNull { field ->
        val target = referenceOf(field) ?: return@mapNotNull null
        fields.string(field)?.takeIf { it.isId() }?.let { field to (target to it) }
    }.toMap()

/**
 * The changes that can go up if the user answers nothing: something new goes, and then what was waiting for it. It
 * decides the same as [TripbookSyncEngine] when it makes its batches.
 */
internal fun uploadable(
    entries: List<OutboxEntry>,
    unconfirmed: Set<Pair<TripbookType, String>>
): List<OutboxEntry> {
    val missing = unconfirmed.toMutableSet()
    val going = mutableListOf<OutboxEntry>()
    var left = entries.filter { !it.state.needsUser }
    while (true) {
        val held = mutableSetOf<Pair<TripbookType, String>>()
        val (now, later) = left.partition { entry ->
            val own = entry.type to entry.entityId
            val needed = entry.type.referencesIn(entry.fields).values + listOfNotNull(own.takeIf { !entry.isCreate })
            val goes = entry.state == EntryState.SENT || own !in held && needed.none { it in missing }
            // Its later changes wait too, or they would overtake it.
            if (!goes) held += own
            goes
        }
        if (now.isEmpty()) return going
        going += now
        now.filter { it.isCreate }.forEach { missing -= it.type to it.entityId }
        left = later
    }
}

internal suspend fun TripbookTx.childrenOf(type: TripbookType, id: String): List<TripbookRow> =
    type.children.flatMap { child ->
        if (type == TripbookType.COLLECTION) rows(child).filter { it.fields.string("collectionId") == id }
        else children(child, id)
    }

/** The outbox entries of a row go away with it. */
internal suspend fun TripbookTx.removeRowAndEntries(type: TripbookType, id: String) {
    entriesOf(type, id).forEach { removeEntry(it.seq) }
    removeRow(type, id)
}

/**
 * The server does not have this row any more. If the user had changed it, or something inside it, it stays out of sight
 * with everything they wrote until they say what to do; if not, it goes away.
 */
internal suspend fun TripbookTx.rowIsGone(type: TripbookType, id: String) {
    // Whatever was sent about it is settled here: left as it was, it would be sent again for ever.
    val row = row(type, id) ?: return entriesOf(type, id).forEach { removeEntry(it.seq) }
    if (row.visibility == RowVisibility.ORPHAN) return orphan(row)
    // The caption of a photo that is gone, or the collection of a place: there is nothing to ask about.
    if (type in SILENT_TYPES || type == TripbookType.PHOTO) {
        letGoOf(row)
        return removeRowAndEntries(type, id)
    }
    entriesOf(type, id).filter { it.isDelete }.forEach { removeEntry(it.seq) }
    val children = childrenOf(type, id)
    if (row.visibility != RowVisibility.SHOWN || !hasSomethingToAsk(row, children)) {
        (children + row).forEach { letGoOf(it) }
        children.forEach { removeRowAndEntries(it.type, it.id) }
        removeRowAndEntries(type, id)
        return
    }
    // What points to it waits with it: the answer about one is the answer about the others.
    orphan(row)
    children.forEach { child ->
        // Its photos cannot be made again from here: the server creates them when importing. And what the user had
        // already deleted is not made again with the rest.
        val isOver = child.type == TripbookType.TRIP_PHOTO || child.visibility == RowVisibility.DELETING
        if (isOver) removeRowAndEntries(child.type, child.id) else orphan(child)
    }
}

/** That it was put in a collection is not a reason to ask: the user would not know what about. */
private suspend fun TripbookTx.hasSomethingToAsk(row: TripbookRow, children: List<TripbookRow>): Boolean =
    entriesOf(row.type, row.id).isNotEmpty() ||
        children.any { it.type !in SILENT_TYPES && entriesOf(it.type, it.id).any { entry -> !entry.isDelete } }

/** Something gone was waiting for its answer, and what there was to ask about it has gone with something else. */
private suspend fun TripbookTx.dropIfNothingIsLeftToAsk(row: TripbookRow) {
    val parentType = row.type.parentField?.let { row.type.referenceOf(it) }
    val parent = if (parentType == null || row.parentId == null) null else row(parentType, row.parentId)
    val top = parent?.takeIf { it.visibility == RowVisibility.ORPHAN } ?: row
    val children = childrenOf(top.type, top.id)
    if (hasSomethingToAsk(top, children)) return
    (children + top).forEach { removeRowAndEntries(it.type, it.id) }
    (children + top).forEach { letGoOf(it) }
}

private suspend fun TripbookTx.orphan(row: TripbookRow) {
    entriesOf(row.type, row.id).forEach {
        when {
            it.isDelete -> removeEntry(it.seq)
            // It goes on top of what was written after it, and as another state it would be covered.
            it.state == EntryState.CONFLICT -> Unit
            else -> putEntry(it.copy(state = EntryState.REJECTED, reason = REASON_DELETED, mutationId = null))
        }
    }
    putRow(row.copy(visibility = RowVisibility.ORPHAN, fields = shownFields(row, entriesOf(row.type, row.id))))
}

/**
 * Nothing that is still to go up may point to [gone]: the server would refuse it whole, and there is nothing the user
 * can decide about it. A stop that was put at a place keeps what it took from it, its name and where it is.
 */
internal suspend fun TripbookTx.letGoOf(gone: TripbookRow) = entriesPointingTo(gone.type, gone.id) { entry, pointing ->
    // Without what it cannot do without, it would be another thing: as it is, the server says that there is no such row.
    val optional = pointing - entry.type.requiredFields
    val left = entry.fields.without(withCoupled(optional, entry.fields.keys))
    val wasThere = entry.type == TripbookType.STOP && gone.type == TripbookType.PLACE &&
        entry.fields.string("match") != Stop.MATCH_REJECTED
    if (wasThere) left.with(ofThePlace(row(entry.type, entry.entityId)?.fields ?: EMPTY, gone.fields)) else left
}

/** The change goes on without some of its fields, or away if that was all of it. */
internal suspend fun TripbookTx.takeOut(fields: Set<String>, entry: OutboxEntry) {
    val rest = entry.fields.without(fields)
    when {
        entry.isDelete || rest.size == entry.fields.size -> Unit
        rest.isEmpty() -> removeEntry(entry.seq)
        else -> putEntry(entry.copy(fields = rest))
    }
}

/**
 * Something that was set aside goes back to the queue, and to the end of it: what the user writes from now on is added
 * to it, and an older change that is on its way would go on top. A new row keeps its place, before what changes it.
 */
internal suspend fun TripbookTx.tryAgain(entry: OutboxEntry) {
    if (entry.isCreate) return putEntry(entry.requeued())
    removeEntry(entry.seq)
    putEntry(entry.requeued().copy(seq = 0))
}

/** What pointed to something that has been made again points to the new one. */
internal suspend fun TripbookTx.pointToTheNewOne(type: TripbookType, old: String, new: String) =
    entriesPointingTo(type, old) { entry, pointing -> entry.fields.with(pointing.associateWith { JsonPrimitive(new) }) }

/** Changes the fields of what waits and points to a row, which can be sent again. */
private suspend fun TripbookTx.entriesPointingTo(
    type: TripbookType,
    id: String,
    change: suspend (entry: OutboxEntry, pointing: Set<String>) -> JsonObject
) = entries().filter { !it.isDelete && it.state != EntryState.SENT }.forEach { entry ->
    val pointing = entry.type.referencesIn(entry.fields).filterValues { it == (type to id) }.keys
    if (pointing.isEmpty()) return@forEach
    val fields = change(entry, pointing)
    val server = row(entry.type, entry.entityId)
    when {
        fields.isEmpty() && !entry.isCreate -> removeEntry(entry.seq)
        // It is gone too, and it waits for its own answer.
        server?.visibility == RowVisibility.ORPHAN -> putEntry(entry.copy(fields = fields))
        entry.state == EntryState.QUEUED -> putEntry(entry.copy(fields = fields))
        entry.isCreate || server == null || server.version == 0L -> tryAgain(entry.copy(fields = fields))
        // It may have been set aside when the row was new, and the server has it by now.
        else -> tryAgain(
            entry.copy(
                fields = fields,
                baseVersion = server.version,
                baseFields = (server.serverFields ?: EMPTY).only(fields.keys)
            )
        )
    }
    refreshRow(entry.type, entry.entityId)
    if (server?.visibility == RowVisibility.ORPHAN) dropIfNothingIsLeftToAsk(server)
}

private fun ofThePlace(stop: JsonObject, place: JsonObject): Map<String, JsonElement> = buildMap {
    if (stop.string("name").isNullOrBlank()) place["name"]?.let { put("name", it) }
    if (stop.string("latitude") == null && place.string("latitude") != null) {
        listOf("latitude", "longitude").forEach { key -> place[key]?.let { put(key, it) } }
    }
}

/** Puts back in the queue the changes that nobody else touched, and in front of the user the ones that clash. */
internal suspend fun TripbookTx.queueRebased(row: TripbookRow, rebased: Rebased, touchedAt: Long) {
    if (rebased.ask.isNotEmpty()) {
        val open = entriesOf(row.type, row.id).firstOrNull { it.state == EntryState.CONFLICT }
        putEntry(
            OutboxEntry(
                seq = open?.seq ?: 0,
                type = row.type,
                entityId = row.id,
                baseVersion = row.version,
                fields = (open?.fields ?: EMPTY).with(rebased.ask),
                state = EntryState.CONFLICT,
                touchedAt = touchedAt,
            )
        )
    }
    if (rebased.send.isNotEmpty()) {
        val server = row.serverFields ?: EMPTY
        putEntry(
            OutboxEntry(
                type = row.type,
                entityId = row.id,
                baseVersion = row.version,
                fields = rebased.send,
                baseFields = JsonObject(server.filterKeys { it in rebased.send }),
                touchedAt = touchedAt,
            )
        )
    }
}

internal const val REASON_DELETED = "deleted"
internal const val REASON_NOT_FOUND = "not_found"
internal const val REASON_IN_DOUBT = "in_doubt"
internal const val REASON_DUPLICATE = "duplicate"
internal const val REASON_VALIDATION = "validation"
internal const val REASON_TOO_LARGE = "too_large"
