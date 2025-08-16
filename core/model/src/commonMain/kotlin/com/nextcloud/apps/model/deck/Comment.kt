package com.nextcloud.apps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class Comment(
    val id: Long,
    val objectId: Long,
    val message: String,
    val actorId: String,
    val actorType: String,
    val actorDisplayName: String,
    val creationDateTime: String,
    val mentions: List<Mention> = emptyList(),
    val replyTo: Comment? = null
)

@Serializable
data class Mention(
    val mentionId: String,
    val mentionType: String,
    val mentionDisplayName: String
)

@Serializable
data class CreateCommentRequest(
    val message: String,
    val parentId: Long? = null
)

@Serializable
data class UpdateCommentRequest(
    val message: String
)

@Serializable
data class OcsResponse<T>(
    val ocs: OcsWrapper<T>
)

@Serializable
data class OcsWrapper<T>(
    val meta: OcsMeta,
    val data: T
)

@Serializable
data class OcsMeta(
    val status: String,
    val statuscode: Int,
    val message: String
)
