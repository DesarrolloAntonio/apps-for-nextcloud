package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CardDto(
    val id: Long,
    val title: String,
    val description: String? = null,
    val stackId: Long,
    val type: String = "plain",
    val lastModified: Long,
    val createdAt: Long,
    val labels: List<LabelDto>? = null,
    val assignedUsers: List<AssignedUserDto>? = null,
    val attachments: List<AttachmentDto>? = null,
    val attachmentCount: Int? = null,
    val owner: String,
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null,
    val deletedAt: Long = 0,
    val commentsUnread: Int = 0,
    val overdue: Int = 0,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class AssignedUserDto(
    val id: Long,
    val participant: OwnerDto,
    val cardId: Long
)

@Serializable
data class CreateCardRequestDto(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null
)

@Serializable
data class UpdateCardRequestDto(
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
data class ReorderCardRequestDto(
    val order: Int,
    val stackId: Long
)

@Serializable
data class AssignLabelRequestDto(
    val labelId: Long
)

@Serializable
data class AssignUserRequestDto(
    val userId: String
)
