package com.desarrollodroide.nextcloudapps.network.model.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CardDTO(
    val id: Long,
    val title: String,
    val description: String? = null,
    val stackId: Long,
    val type: String = "plain",
    val lastModified: Long,
    val createdAt: Long,
    val labels: List<LabelDTO>? = null,
    val assignedUsers: List<AssignedUserDTO>? = null,
    val attachments: List<AttachmentDTO>? = null,
    val attachmentCount: Int? = null,
    val owner: OwnerDTO,
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null,
    val deletedAt: Long = 0,
    val commentsUnread: Int = 0,
    val commentsCount: Int = 0,
    val overdue: Int = 0,
    @SerialName("ETag")
    val etag: String? = null,
    val lastEditor: String? = null,
    val referenceData: String? = null
)

@Serializable
data class AssignedUserDTO(
    val id: Long,
    val participant: OwnerDTO,
    val cardId: Long
)

@Serializable
data class CreateCardRequestDTO(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null
)

@Serializable
data class UpdateCardRequestDTO(
    val title: String? = null,
    val description: String? = null,
    val type: String? = null,
    val owner: String? = null,
    val order: Int? = null,
    val duedate: String? = null,
    val archived: Boolean? = null,
    val done: String? = null
)

@Serializable
data class ReorderCardRequestDTO(
    val order: Int,
    val stackId: Long
)

@Serializable
data class AssignLabelRequestDTO(
    val labelId: Long
)

@Serializable
data class AssignUserRequestDTO(
    val userId: String
)
