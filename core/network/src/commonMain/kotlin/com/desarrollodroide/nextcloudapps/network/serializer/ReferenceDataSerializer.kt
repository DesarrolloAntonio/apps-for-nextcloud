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
 * Lenient serializer for `CardDTO.referenceData` and `ReorderCardResponseDTO.referenceData`.
 *
 * Nextcloud Deck returns this field in three different shapes depending on the card:
 *  - `null` when the card has no reference
 *  - a plain string (legacy / fixture format)
 *  - a JSON object like `{"richObjectType":"open-graph","richObject":{...}}` for cards
 *    that wrap an open-graph link, file reference, etc.
 *
 * Declaring `referenceData: String?` with the default `StringSerializer` blows up with
 * `Expected beginning of the string, but got {` whenever the server sends the object
 * form — which in turn fails `getStacks` / `createCard` for any card containing a link.
 *
 * This serializer preserves the existing `String?` typing (so callers and copy-mappers
 * keep working) and stores the rich-object form as its raw JSON string. If we later
 * want to extract `richObjectType` etc., re-parse the string with `Json.parseToJsonElement`.
 *
 * `null` is handled by kotlinx-serialization before this serializer is called, since
 * the field is declared nullable.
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
