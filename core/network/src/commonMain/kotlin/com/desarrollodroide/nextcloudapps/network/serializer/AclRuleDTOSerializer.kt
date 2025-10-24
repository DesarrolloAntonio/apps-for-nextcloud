package com.desarrollodroide.nextcloudapps.network.serializer

import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object AclRuleDTOSerializer : KSerializer<List<AclRuleDTO>> {
    private val listSerializer = ListSerializer(AclRuleDTO.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("AclRuleDTOList")

    override fun deserialize(decoder: Decoder): List<AclRuleDTO> {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw IllegalStateException("This serializer can only be used with JSON")

        val jsonArray = jsonDecoder.decodeJsonElement() as? JsonArray
            ?: return emptyList()

        return jsonArray.mapNotNull { element ->
            try {
                val obj = element.jsonObject
                val id = obj["id"]?.jsonPrimitive?.int ?: return@mapNotNull null
                val type = obj["type"]?.jsonPrimitive?.int ?: return@mapNotNull null
                val boardId = obj["boardId"]?.jsonPrimitive?.int ?: return@mapNotNull null
                val permissionEdit = obj["permissionEdit"]?.jsonPrimitive?.boolean ?: false
                val permissionShare = obj["permissionShare"]?.jsonPrimitive?.boolean ?: false
                val permissionManage = obj["permissionManage"]?.jsonPrimitive?.boolean ?: false
                val owner = obj["owner"]?.jsonPrimitive?.boolean ?: false

                val participant = when (val participantElement = obj["participant"]) {
                    is JsonObject -> {
                        OwnerDTO(
                            primaryKey = participantElement["primaryKey"]?.jsonPrimitive?.content
                                ?: participantElement["uid"]?.jsonPrimitive?.content
                                ?: "",
                            uid = participantElement["uid"]?.jsonPrimitive?.content ?: "",
                            displayname = participantElement["displayname"]?.jsonPrimitive?.content,
                            type = participantElement["type"]?.jsonPrimitive?.int
                        )
                    }

                    else -> {
                        val username = participantElement?.jsonPrimitive?.content ?: ""
                        OwnerDTO(
                            primaryKey = username,
                            uid = username,
                            displayname = username,
                            type = type
                        )
                    }
                }

                AclRuleDTO(
                    id = id,
                    participant = participant,
                    type = type,
                    boardId = boardId,
                    permissionEdit = permissionEdit,
                    permissionShare = permissionShare,
                    permissionManage = permissionManage,
                    owner = owner
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    override fun serialize(encoder: Encoder, value: List<AclRuleDTO>) {
        encoder.encodeSerializableValue(listSerializer, value)
    }
}
