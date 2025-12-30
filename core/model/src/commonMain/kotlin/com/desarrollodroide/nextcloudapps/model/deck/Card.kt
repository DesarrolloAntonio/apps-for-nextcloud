package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Card(
    val id: Int,
    val title: String, // Maximum 255 characters in API v1.1
    val description: String? = null,
    val stackId: Int,
    val type: String = "plain",
    val lastModified: Long, // Changed from Int to Long
    val createdAt: Long, // Changed from Int to Long
    val labels: List<Label>? = null,
    val assignedUsers: List<AssignedUser>? = null,
    val attachments: List<Attachment>? = null,
    val attachmentCount: Int? = null,
    val owner: String,
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null, // ISO-8601 format or null
    val deletedAt: Int = 0,
    val commentsUnread: Int = 0,
    val commentsCount: Int = 0,
    val overdue: Int = 0,
    @SerialName("ETag")
    val etag: String? = null
)

@Serializable
data class AssignedUser(
    val id: Int,
    val participant: Owner,
    val cardId: Int
)

@Serializable
data class CreateCardRequest(
    val title: String,
    val type: String = "plain",
    val order: Int = 999,
    val description: String? = null,
    val duedate: String? = null // ISO-8601 format
)

@Serializable
data class UpdateCardRequest(
    val title: String? = null,
    val description: String? = null,
    val type: String? = null,
    val owner: String? = null,
    val order: Int? = null,
    val duedate: String? = null, // ISO-8601 format
    val archived: Boolean? = null,
    val done: String? = null
)

@Serializable
data class ReorderCardRequest(
    val order: Int,
    val stackId: Int
)

@Serializable
data class AssignLabelRequest(
    val labelId: Int
)

@Serializable
data class AssignUserRequest(
    val userId: String
)
