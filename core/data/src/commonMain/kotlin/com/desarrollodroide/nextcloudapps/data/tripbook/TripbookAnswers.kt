package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the user answers to the changes that could not be saved by themselves. */
internal class TripbookAnswers(
    private val store: TripbookStore,
    /** Gives the image of a photo that has not gone up to another one. False if there is none. */
    private val moveImage: suspend (accountId: String, from: String, to: String) -> Boolean = { _, _, _ -> false },
    private val now: () -> Long = ::nowMillis,
    private val newId: () -> String = { uuidV7(now()) },
) {
    /** What was written here replaces what the server has. */
    suspend fun keepMine(accountId: String, seq: Long) = answer(accountId, seq) { entry, server ->
        entry.fields.mapValues { (key, mine) -> mine.takeIf { !sameValue(server.valueOf(key), it) } }
    }

    /** One text after the other: the server's, and then what was written here. */
    suspend fun keepBoth(accountId: String, seq: Long) = answer(accountId, seq) { entry, server ->
        entry.fields.mapValues { (key, mine) ->
            val theirs = server.valueOf(key).text()
            val ours = mine.text()
            when {
                theirs.isNullOrBlank() || ours.isNullOrBlank() -> JsonPrimitive(ours.orEmpty().ifBlank { theirs.orEmpty() })
                else -> JsonPrimitive("$theirs\n\n$ours")
            }
        }
    }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

    /** The answer goes up on top of the version the server has now, as any other change. */
    private suspend fun answer(
        accountId: String,
        seq: Long,
        choose: (OutboxEntry, JsonObject) -> Map<String, JsonElement?>
    ) = store.write(accountId) {
        val entry = entries().firstOrNull { it.seq == seq } ?: return@write
        val row = row(entry.type, entry.entityId) ?: return@write removeEntry(seq)
        // It was deleted elsewhere while the user was thinking: now what is asked is another thing.
        if (row.visibility != RowVisibility.SHOWN) return@write
        removeEntry(seq)
        refreshRow(row.type, row.id)
        val chosen = JsonObject(choose(entry, row.serverFields ?: EMPTY).mapNotNull { (k, v) -> v?.let { k to it } }.toMap())
        // A day goes up inside the notes of all the days, with what is on its way of the others.
        val changes = EMPTY.applyingOn(row(row.type, row.id)?.fields ?: EMPTY, chosen)
        if (changes.isNotEmpty()) Changes(this, now(), newId).update(row.type, row.id, changes)
    }

    private fun JsonObject.applyingOn(shown: JsonObject, chosen: JsonObject): JsonObject {
        val whole = shown.applying(chosen)
        val keys = chosen.keys.map { if (it.startsWith(DAY_NOTE_PREFIX)) DAY_NOTES else it }.toSet()
        return with(keys.associateWith { whole[it] ?: JsonNull })
    }

    /** Sends again what the server refused or never answered. */
    suspend fun retry(accountId: String, seq: Long) = store.write(accountId) {
        entries().firstOrNull { it.seq == seq }?.let { tryAgain(it) }
        Unit
    }

    /** Gives up a change. What the server has comes back. */
    suspend fun discard(accountId: String, seq: Long) = store.write(accountId) {
        val entry = entries().firstOrNull { it.seq == seq } ?: return@write
        val row = row(entry.type, entry.entityId)
        when {
            row == null -> removeEntry(seq)
            row.visibility == RowVisibility.ORPHAN || row.version == 0L && entry.isCreate -> removeWhole(row.type, row.id)
            else -> {
                removeEntry(seq)
                if (entry.isDelete) (childrenOf(row.type, row.id) + row).forEach { bringBack(it) }
                refreshRow(row.type, row.id)
            }
        }
    }

    /** What was hidden to be deleted, unless it was deleted on its own before. */
    private suspend fun TripbookTx.bringBack(row: TripbookRow) {
        val isDeletedApart = entriesOf(row.type, row.id).any { it.isDelete }
        if (row.visibility != RowVisibility.DELETING || isDeletedApart) return
        putRow(row.copy(visibility = RowVisibility.SHOWN))
        // What was changed in it before went with the deletion, and it would seem to be on its way.
        refreshRow(row.type, row.id)
    }

    /** Gives up everything that was written about something that was deleted elsewhere. */
    suspend fun forget(accountId: String, type: TripbookType, id: String) = store.write(accountId) { removeWhole(type, id) }

    private suspend fun TripbookTx.removeWhole(type: TripbookType, id: String) {
        val children = childrenOf(type, id)
        (children + listOfNotNull(row(type, id))).forEach { letGoOf(it) }
        children.forEach { removeRowAndEntries(it.type, it.id) }
        removeRowAndEntries(type, id)
    }

    /**
     * Makes again, as something new, what was deleted elsewhere while it was being changed here: with other ids, because
     * the server never brings a deleted one back. A trip comes with its stops, and a place with its collections and the
     * photos that were still to go up. The ones that were already there are gone with it.
     */
    suspend fun createAgain(accountId: String, type: TripbookType, id: String): String? = store.write(accountId) {
        val row = row(type, id)?.takeIf { it.visibility == RowVisibility.ORPHAN } ?: return@write null
        val children = childrenOf(type, id)
        val changes = Changes(this, now(), newId)
        val created = changes.create(type, usable(row, row))
        children.filter { it.type != TripbookType.TRIP_PHOTO }.forEach { child ->
            val newChild = newId()
            if (child.type == TripbookType.PHOTO && !moveImage(accountId, child.id, newChild)) return@forEach
            val fields = usable(child, row).toMutableMap()
            child.type.referencesIn(JsonObject(fields)).forEach { (field, target) ->
                if (target == (type to id)) fields[field] = JsonPrimitive(created)
            }
            changes.create(child.type, fields, newChild)
        }
        // Before the rest looks at the new one: they point to the old one too, and they have been made again already.
        children.forEach { removeWhole(it.type, it.id) }
        pointToTheNewOne(type, id, created)
        removeWhole(type, id)
        created
    }

    /**
     * What the app may send of a row, without what points to something that is not there any more. [madeAgain] is not
     * there either, but what points to it goes to the new one.
     */
    private suspend fun TripbookTx.usable(row: TripbookRow, madeAgain: TripbookRow): JsonObject {
        val fields = row.fields.only(row.type.writableFields)
        val lost = row.type.referencesIn(fields).filter { (field, target) ->
            field != row.type.parentField && target != (madeAgain.type to madeAgain.id) &&
                row(target.first, target.second)?.visibility != RowVisibility.SHOWN
        }.keys
        return fields.without(withCoupled(lost, fields.keys))
    }
}
