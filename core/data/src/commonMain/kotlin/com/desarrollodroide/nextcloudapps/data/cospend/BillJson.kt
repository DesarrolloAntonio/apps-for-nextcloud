package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlin.math.abs

/*
 * The changes of an expense are JSON because they are only some of its fields, and because that is how they are sent
 * and saved. Their names are the ones of CospendBillFields.
 */

internal val NOTHING = JsonObject(emptyMap())

internal const val WHAT = "what"
internal const val COMMENT = "comment"
internal const val AMOUNT = "amount"
internal const val PAYER = "payer"
internal const val PAYED_FOR = "payedFor"
internal const val DELETED = "deleted"

/** What is not overwritten without asking when it also changed on the server: the money, and what someone wrote. */
internal val ASK_FIELDS = setOf(AMOUNT, PAYER, PAYED_FOR, WHAT, COMMENT)

private val json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

internal fun CospendBillFields.toJson(): JsonObject = json.encodeToJsonElement(this).jsonObject

internal fun JsonObject.toBillFields(): CospendBillFields = json.decodeFromJsonElement(this)

internal fun CospendBillFields.with(changes: JsonObject): CospendBillFields =
    if (changes.isEmpty()) this else JsonObject(toJson() + changes).toBillFields()

/** What [after] has different. */
internal fun changesBetween(before: CospendBillFields, after: CospendBillFields): JsonObject {
    val old = before.toJson()
    return JsonObject(after.toJson().filter { (field, value) -> !sameValue(value, old[field]) })
}

internal fun JsonObject.only(keys: Set<String>) = JsonObject(filterKeys { it in keys })

internal fun deletedAs(isInBin: Boolean) = JsonObject(mapOf(DELETED to JsonPrimitive(if (isInBin) 1 else 0)))

/** An amount can come back from the database of the server with another last digit. */
internal fun sameValue(a: JsonElement?, b: JsonElement?): Boolean {
    if (a !is JsonPrimitive || b !is JsonPrimitive || a.isString || b.isString) return a == b
    val x = a.doubleOrNull
    val y = b.doubleOrNull
    return if (x != null && y != null) abs(x - y) < 0.000001 else a == b
}
