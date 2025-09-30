package com.desarrollodroide.nextcloudapps.network.serializer

import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardSettingsDTO
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Custom serializer for BoardSettingsDTO that handles both object and empty array responses
 * The Nextcloud API sometimes returns [] for settings instead of an object
 */
object BoardSettingsSerializer : KSerializer<BoardSettingsDTO> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BoardSettingsDTO")

    override fun deserialize(decoder: Decoder): BoardSettingsDTO {
        val jsonDecoder = decoder as? JsonDecoder 
            ?: throw IllegalStateException("This serializer can only be used with JSON")
        
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonArray -> {
                // Server returned empty array [], use defaults
                BoardSettingsDTO()
            }
            is JsonObject -> {
                // Normal object response
                val notifyDue = element["notify-due"]?.jsonPrimitive?.content ?: "off"
                val calendar = element["calendar"]?.jsonPrimitive?.boolean ?: false
                BoardSettingsDTO(notifyDue = notifyDue, calendar = calendar)
            }
            else -> BoardSettingsDTO()
        }
    }

    override fun serialize(encoder: Encoder, value: BoardSettingsDTO) {
        // For sending to server, always serialize as object
        val jsonObject = JsonObject(mapOf(
            "notify-due" to JsonPrimitive(value.notifyDue),
            "calendar" to JsonPrimitive(value.calendar)
        ))
        encoder.encodeSerializableValue(JsonElement.serializer(), jsonObject)
    }
}
