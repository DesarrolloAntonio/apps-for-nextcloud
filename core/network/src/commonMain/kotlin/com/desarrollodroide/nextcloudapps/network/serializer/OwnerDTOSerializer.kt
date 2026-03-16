package com.desarrollodroide.nextcloudapps.network.serializer

import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * Custom serializer for OwnerDTO that handles both object and string formats.
 *
 * The regular /stacks endpoint returns owner as an object:
 *   "owner": { "primaryKey": "user1", "uid": "user1", "displayname": "User 1", "type": 0 }
 *
 * The /stacks/archived endpoint returns owner as a plain string:
 *   "owner": "user1"
 *
 * This serializer handles both formats transparently.
 */
object OwnerDTOSerializer : KSerializer<OwnerDTO> {

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("OwnerDTO")

    override fun deserialize(decoder: Decoder): OwnerDTO {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw IllegalStateException("This serializer can only be used with JSON")

        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonObject -> {
                OwnerDTO(
                    primaryKey = element["primaryKey"]?.jsonPrimitive?.content
                        ?: element["uid"]?.jsonPrimitive?.content
                        ?: "",
                    uid = element["uid"]?.jsonPrimitive?.content ?: "",
                    displayname = element["displayname"]?.jsonPrimitive?.content,
                    type = element["type"]?.jsonPrimitive?.content?.toIntOrNull()
                )
            }
            is JsonPrimitive -> {
                val username = element.content
                OwnerDTO(
                    primaryKey = username,
                    uid = username,
                    displayname = username,
                    type = 0
                )
            }
            else -> {
                OwnerDTO(
                    primaryKey = "",
                    uid = "",
                    displayname = null,
                    type = 0
                )
            }
        }
    }

    override fun serialize(encoder: Encoder, value: OwnerDTO) {
        encoder.encodeSerializableValue(OwnerDTO.serializer(), value)
    }
}
