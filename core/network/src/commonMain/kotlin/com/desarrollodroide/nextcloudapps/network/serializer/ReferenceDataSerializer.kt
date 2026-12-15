package com.desarrollodroide.nextcloudapps.network.serializer

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * Lenient serializer for `CardDTO.referenceData`.
 *
 * Nextcloud Deck returns this field in three different shapes depending on the card:
 *  - `null` when the card has no reference
 *  - a plain string
 *  - a JSON object like `{"richObjectType":"open-graph","richObject":{...}}` for cards that wrap an open-graph
 *    link, file reference, etc.
 *
 * With the default `StringSerializer`, the object form blows up with `Expected beginning of the string, but got
 * {`, which in turn fails `getStacks` / `createCard` for any card containing a link.
 *
 * The object form is stored as its raw JSON string, so the field stays a `String?`. To extract `richObjectType`
 * etc., parse it again with `Json.parseToJsonElement`.
 *
 * `null` never gets here: the field is nullable and kotlinx-serialization handles it first.
 */
object ReferenceDataSerializer : KSerializer<String> {

    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ReferenceData", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("ReferenceDataSerializer requires a JSON decoder")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> element.content
            else -> element.toString()
        }
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}
