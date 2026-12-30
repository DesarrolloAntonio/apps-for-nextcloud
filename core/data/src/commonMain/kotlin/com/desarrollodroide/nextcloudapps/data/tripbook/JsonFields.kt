package com.desarrollodroide.nextcloudapps.data.tripbook

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.round

internal val EMPTY = JsonObject(emptyMap())

internal fun JsonObject.with(other: Map<String, JsonElement>) = JsonObject(this + other)
internal fun JsonObject.without(keys: Set<String>) = JsonObject(filterKeys { it !in keys })
internal fun JsonObject.only(keys: Set<String>) = JsonObject(filterKeys { it in keys })
internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

/** The server keeps 7 decimals (about 1 cm): the last digits that were sent may come back different. */
private const val COORDINATE_FACTOR = 1e7
private const val COORDINATE_STEP = 1e-7

internal fun roundCoordinate(value: Double): Double = round(value * COORDINATE_FACTOR) / COORDINATE_FACTOR

/** A missing field is the same as null, `5` as `5.0`, and no notes as an empty object. */
internal fun sameValue(a: JsonElement?, b: JsonElement?): Boolean {
    if (a.isNothing() || b.isNothing()) return a.isNothing() && b.isNothing()
    if (a is JsonPrimitive && b is JsonPrimitive) {
        if (a.isString != b.isString) return false
        val x = a.doubleOrNull
        val y = b.doubleOrNull
        if (!a.isString && x != null && y != null) return abs(x - y) < COORDINATE_STEP / 2
        return a.content == b.content
    }
    if (a is JsonArray && b is JsonArray) return a.size == b.size && a.indices.all { sameValue(a[it], b[it]) }
    if (a is JsonObject && b is JsonObject) return (a.keys + b.keys).all { sameValue(a[it], b[it]) }
    return false
}

private fun JsonElement?.isNothing() = this == null || this is JsonNull || (this is JsonObject && isEmpty())

/** [keys] and the ones they cannot be separated from. */
internal fun withCoupled(keys: Set<String>, available: Set<String>): Set<String> =
    keys + COUPLED_FIELDS.filter { group -> group.any { it in keys } }.flatten().filter { it in available }

/** Puts [changes] on top, understanding the notes of a single day (`dayNotes/2026-07-10`). */
internal fun JsonObject.applying(changes: JsonObject): JsonObject {
    val result = toMutableMap()
    changes.forEach { (key, value) ->
        if (key.startsWith(DAY_NOTE_PREFIX)) {
            val days = (result[DAY_NOTES] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
            val day = key.removePrefix(DAY_NOTE_PREFIX)
            if (value is JsonNull) days.remove(day) else days[day] = value
            result[DAY_NOTES] = if (days.isEmpty()) JsonNull else JsonObject(days)
        } else {
            result[key] = value
        }
    }
    return JsonObject(result)
}

/**
 * What to do with changes the server's row does not have yet.
 *
 * @property send go up on top of the version the server has now.
 * @property ask only the user can choose.
 */
internal class Rebased(val send: JsonObject, val ask: JsonObject)

/**
 * Puts [mine], which was written when each field had what [base] says, on top of [server].
 *
 * What nobody else touched just goes up. What changed on both sides is merged when it can be (the tags, the notes of
 * different days), asked if it is a text, and otherwise what was done on the phone wins.
 */
internal fun rebase(mine: JsonObject, base: JsonObject, server: JsonObject): Rebased {
    val send = mutableMapOf<String, JsonElement>()
    val ask = mutableMapOf<String, JsonElement>()
    mine.forEach { (key, value) ->
        val current = server[key]
        when {
            sameValue(current, value) -> Unit
            sameValue(current, base[key]) -> send[key] = value
            key == TAGS -> mergeTags(value, base[key], current).let { if (!sameValue(it, current)) send[key] = it }
            key == DAY_NOTES -> {
                val days = mergeDayNotes(value, base[key], current)
                if (!sameValue(days.merged, current)) send[key] = days.merged
                days.clashing.forEach { (day, note) -> ask[DAY_NOTE_PREFIX + day] = note }
            }
            key in ASK_FIELDS -> ask[key] = value
            else -> send[key] = value
        }
    }
    // Half a position or half a pair of dates is refused.
    (withCoupled(send.keys, mine.keys) - send.keys).forEach { send[it] = mine.getValue(it) }
    return Rebased(JsonObject(send), JsonObject(ask))
}

/** The value of [key], which may be the note of a single day. */
internal fun JsonObject.valueOf(key: String): JsonElement? =
    if (key.startsWith(DAY_NOTE_PREFIX)) (this[DAY_NOTES] as? JsonObject)?.get(key.removePrefix(DAY_NOTE_PREFIX))
    else this[key]

/** What each side added and removed. Tags that differ only in case are the same one. */
private fun mergeTags(mine: JsonElement, base: JsonElement?, server: JsonElement?): JsonElement {
    fun JsonElement?.tags() = (this as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
    val before = base.tags().map { it.lowercase() }.toSet()
    val kept = mine.tags().map { it.lowercase() }.toSet()
    val removed = before - kept
    val result = server.tags().filter { it.lowercase() !in removed }.toMutableList()
    val present = result.map { it.lowercase() }.toMutableSet()
    mine.tags().filter { it.lowercase() !in before && present.add(it.lowercase()) }.forEach { result += it }
    return JsonArray(result.map { JsonPrimitive(it) })
}

private class MergedDays(val merged: JsonElement, val clashing: Map<String, JsonElement>)

private fun mergeDayNotes(mine: JsonElement, base: JsonElement?, server: JsonElement?): MergedDays {
    val here = mine as? JsonObject ?: EMPTY
    val before = base as? JsonObject ?: EMPTY
    val there = server as? JsonObject ?: EMPTY
    val merged = there.toMutableMap()
    val clashing = mutableMapOf<String, JsonElement>()
    (here.keys + before.keys).filter { !sameValue(here[it], before[it]) }.forEach { day ->
        val note = here[day] ?: JsonNull
        when {
            sameValue(there[day], note) -> Unit
            !sameValue(there[day], before[day]) -> clashing[day] = note
            note is JsonNull -> merged.remove(day)
            else -> merged[day] = note
        }
    }
    return MergedDays(if (merged.isEmpty()) JsonNull else JsonObject(merged), clashing)
}
