package com.desarrollodroide.nextcloudapps.network.model.response.deck

import com.desarrollodroide.nextcloudapps.network.serializer.OwnerDTOSerializer
import com.desarrollodroide.nextcloudapps.network.serializer.ReferenceDataSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CardDTO(
    val id: Int,
    val title: String, // Maximum 255 characters in API v1.1
    val description: String? = null,
    val stackId: Int,
    val type: String = "plain",
    val lastModified: Int,
    val createdAt: Int,
    val labels: List<LabelDTO>? = null,
    val assignedUsers: List<AssignedUserDTO>? = null,
    val attachments: List<AttachmentDTO>? = null,
    val attachmentCount: Int? = null,
    @Serializable(with = OwnerDTOSerializer::class)
    val owner: OwnerDTO,
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null, // ISO-8601 format or null
    val color: String? = null, // hex without '#'; server 1.18.0+ (null on older servers)
    val startdate: String? = null, // ISO-8601 format or null (server 1.18.0+)
    val deletedAt: Int = 0,
    val commentsUnread: Int = 0,
    val commentsCount: Int = 0,
    val overdue: Int = 0,
    @SerialName("ETag")
    val etag: String? = null,
    val lastEditor: String? = null,
    @Serializable(with = ReferenceDataSerializer::class)
    val referenceData: String? = null
)

@Serializable
data class AssignedUserDTO(
    val id: Int,
    val participant: OwnerDTO,
    val cardId: Int
)

@Serializable
data class CreateCardRequestDTO(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null // ISO-8601 format
)

@Serializable
data class UpdateCardRequestDTO(
    val title: String? = null,
    val description: String? = null,
    val type: String? = null,
    val owner: String? = null,
    val order: Int? = null,
    val duedate: String? = null, // ISO-8601 format
    val archived: Boolean? = null,
    val done: String? = null,
    val color: String? = null, // hex without '#'
    val startdate: String? = null // ISO-8601 format
)

/**
 * The JSON body of a card PUT, with `color` **always** present.
 *
 * Measured against Deck on Nextcloud 35: the PUT is a full replacement for `startdate`, `duedate`
 * and `done` (omitting them clears them), but **not for `color`**: if omitted, the server keeps
 * the previous one. Since the app's `Json` uses `explicitNulls = false`, a null color was never
 * sent and removing the color never reached the server.
 */
fun UpdateCardRequestDTO.toRequestJson(json: kotlinx.serialization.json.Json): kotlinx.serialization.json.JsonObject {
    val base = json.encodeToJsonElement(UpdateCardRequestDTO.serializer(), this) as kotlinx.serialization.json.JsonObject
    return kotlinx.serialization.json.JsonObject(
        base + ("color" to (color?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull))
    )
}

@Serializable
data class ReorderCardRequestDTO(
    val order: Int,
    val stackId: Int
)

@Serializable
data class CloneCardRequestDTO(
    val targetStackId: Int
)

@Serializable
data class AssignLabelRequestDTO(
    val labelId: Int
)

@Serializable
data class AssignUserRequestDTO(
    val userId: String
)
