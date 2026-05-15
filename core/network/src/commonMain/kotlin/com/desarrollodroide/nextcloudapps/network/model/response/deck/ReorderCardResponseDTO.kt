package com.desarrollodroide.nextcloudapps.network.model.response.deck

import com.desarrollodroide.nextcloudapps.network.serializer.ReferenceDataSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ReorderCardResponseDTO(
    val id: Int,
    val title: String,
    val description: String? = null,
    val stackId: Int,
    val type: String = "plain",
    val lastModified: Int,
    val createdAt: Int,
    val labels: List<LabelDTO>? = null,
    val assignedUsers: List<AssignedUserDTO>? = null,
    val attachments: List<AttachmentDTO>? = null,
    val attachmentCount: Int? = null,
    val owner: String, // This is returned as a string in reorder response
    val order: Int = 999,
    val archived: Boolean = false,
    val done: String? = null,
    val duedate: String? = null,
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

// Extension function to convert to regular CardDTO
fun ReorderCardResponseDTO.toCardDTO(): CardDTO {
    return CardDTO(
        id = id,
        title = title,
        description = description,
        stackId = stackId,
        type = type,
        lastModified = lastModified,
        createdAt = createdAt,
        labels = labels,
        assignedUsers = assignedUsers,
        attachments = attachments,
        attachmentCount = attachmentCount,
        owner = OwnerDTO(
            primaryKey = owner,
            uid = owner,
            displayname = owner,
            type = 0
        ),
        order = order,
        archived = archived,
        done = done,
        duedate = duedate,
        deletedAt = deletedAt,
        commentsUnread = commentsUnread,
        commentsCount = commentsCount,
        overdue = overdue,
        etag = etag,
        lastEditor = lastEditor,
        referenceData = referenceData
    )
}
