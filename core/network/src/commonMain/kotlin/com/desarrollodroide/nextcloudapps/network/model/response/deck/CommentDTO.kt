package com.desarrollodroide.nextcloudapps.network.model.response.deck

import kotlinx.serialization.Serializable

@Serializable
data class CommentDTO(
    val id: Int,
    val objectId: Int, // Card ID
    val message: String, // Maximum 1000 characters
    val actorId: String,
    val actorType: String, // e.g., "users"
    val actorDisplayName: String,
    val creationDateTime: String, // ISO-8601 format
    val mentions: List<MentionDTO> = emptyList(),
    val replyTo: CommentDTO? = null
)

@Serializable
data class MentionDTO(
    val mentionId: String,
    val mentionType: String,
    val mentionDisplayName: String
)

@Serializable
data class CreateCommentRequestDTO(
    val message: String,
    val parentId: Int? = null
)

@Serializable
data class UpdateCommentRequestDTO(
    val message: String
)

@Serializable
data class OcsResponseDTO<T>(
    val ocs: OcsWrapperDTO<T>
)

@Serializable
data class OcsWrapperDTO<T>(
    val meta: OcsMetaDTO,
    val data: T
)

@Serializable
data class OcsMetaDTO(
    val status: String,
    val statuscode: Int,
    val message: String
)
