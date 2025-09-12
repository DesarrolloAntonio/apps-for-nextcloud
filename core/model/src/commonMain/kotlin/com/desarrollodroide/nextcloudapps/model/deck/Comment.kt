package com.desarrollodroide.nextcloudapps.model.deck

import kotlinx.serialization.Serializable

@Serializable
data class Comment(
    val id: Int,
    val objectId: Int, // Card ID
    val message: String, // Maximum 1000 characters
    val actorId: String,
    val actorType: String, // e.g., "users"
    val actorDisplayName: String,
    val creationDateTime: String, // ISO-8601 format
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
    val parentId: Int? = null
)

@Serializable
data class UpdateCommentRequest(
    val message: String
)
