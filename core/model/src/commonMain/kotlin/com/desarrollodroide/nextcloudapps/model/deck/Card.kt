package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Card(
    val id: Long,
    val title: String,
    val description: String? = null,
    val stackId: Long,
    val type: String = "plain",
    val lastModified: Long,
    val createdAt: Long,
    val labels: List<Label>? = null,
    val assignedUsers: List<AssignedUser>? = null,
    val attachments: List<Attachment>? = null,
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
data class AssignedUser(
    val id: Long,
    val participant: Owner,
    val cardId: Long
)

@Serializable
data class CreateCardRequest(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null
)

@Serializable
data class UpdateCardRequest(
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
data class ReorderCardRequest(
    val order: Int,
    val stackId: Long
)

@Serializable
data class AssignLabelRequest(
    val labelId: Long
)

@Serializable
data class AssignUserRequest(
    val userId: String
)
