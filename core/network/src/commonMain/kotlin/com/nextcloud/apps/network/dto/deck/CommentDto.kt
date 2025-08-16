package com.nextcloud.apps.network.dto.deck

import kotlinx.serialization.Serializable

@Serializable
data class CommentDto(
    val id: Long,
    val objectId: Long,
    val message: String,
    val actorId: String,
    val actorType: String,
    val actorDisplayName: String,
    val creationDateTime: String,
    val mentions: List<MentionDto> = emptyList(),
    val replyTo: CommentDto? = null
)

@Serializable
data class MentionDto(
    val mentionId: String,
    val mentionType: String,
    val mentionDisplayName: String
)

@Serializable
data class CreateCommentRequestDto(
    val message: String,
    val parentId: Long? = null
)

@Serializable
data class UpdateCommentRequestDto(
    val message: String
)

@Serializable
data class OcsResponseDto<T>(
    val ocs: OcsWrapperDto<T>
)

@Serializable
data class OcsWrapperDto<T>(
    val meta: OcsMetaDto,
    val data: T
)

@Serializable
data class OcsMetaDto(
    val status: String,
    val statuscode: Int,
    val message: String
)
