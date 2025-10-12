package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CommentMappersTest {

    @Test
    fun `test CommentEntity toDomain mapping`() {
        val entity = CommentEntity(
            id = 1,
            cardId = 100,
            message = "This is a comment",
            actorId = "user123",
            actorType = "users",
            actorDisplayName = "Test User",
            creationDateTime = "2024-01-01T10:00:00Z",
            replyTo = null,
            cachedAt = 1234567890L
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.cardId, domain.objectId)
        assertEquals(entity.message, domain.message)
        assertEquals(entity.actorId, domain.actorId)
        assertEquals(entity.actorType, domain.actorType)
        assertEquals(entity.actorDisplayName, domain.actorDisplayName)
        assertEquals(entity.creationDateTime, domain.creationDateTime)
        assertEquals(0, domain.mentions.size)
        assertNull(domain.replyTo)
    }

    @Test
    fun `test Comment toEntity mapping`() {
        val comment = Comment(
            id = 2,
            objectId = 200,
            message = "Another comment",
            actorId = "user456",
            actorType = "users",
            actorDisplayName = "Another User",
            creationDateTime = "2024-02-01T12:00:00Z",
            mentions = emptyList(),
            replyTo = null
        )

        val entity = comment.toEntity()

        assertEquals(comment.id, entity.id)
        assertEquals(comment.objectId, entity.cardId)
        assertEquals(comment.message, entity.message)
        assertEquals(comment.actorId, entity.actorId)
        assertEquals(comment.actorType, entity.actorType)
        assertEquals(comment.actorDisplayName, entity.actorDisplayName)
        assertEquals(comment.creationDateTime, entity.creationDateTime)
        assertNull(entity.replyTo)
    }

    @Test
    fun `test Comment with replyTo`() {
        val parentComment = Comment(
            id = 1,
            objectId = 100,
            message = "Parent comment",
            actorId = "user1",
            actorType = "users",
            actorDisplayName = "User 1",
            creationDateTime = "2024-01-01T10:00:00Z",
            mentions = emptyList(),
            replyTo = null
        )

        val replyComment = Comment(
            id = 2,
            objectId = 100,
            message = "Reply comment",
            actorId = "user2",
            actorType = "users",
            actorDisplayName = "User 2",
            creationDateTime = "2024-01-01T11:00:00Z",
            mentions = emptyList(),
            replyTo = parentComment
        )

        val entity = replyComment.toEntity()

        assertEquals(1, entity.replyTo)
    }

    @Test
    fun `test roundtrip Comment to Entity and back to Domain`() {
        val originalComment = Comment(
            id = 5,
            objectId = 300,
            message = "Test roundtrip comment",
            actorId = "user789",
            actorType = "users",
            actorDisplayName = "Test User",
            creationDateTime = "2024-03-01T15:30:00Z",
            mentions = emptyList(),
            replyTo = null
        )

        val entity = originalComment.toEntity()
        val roundtrippedComment = entity.toDomain()

        assertEquals(originalComment.id, roundtrippedComment.id)
        assertEquals(originalComment.objectId, roundtrippedComment.objectId)
        assertEquals(originalComment.message, roundtrippedComment.message)
        assertEquals(originalComment.actorId, roundtrippedComment.actorId)
        assertEquals(originalComment.actorType, roundtrippedComment.actorType)
        assertEquals(originalComment.actorDisplayName, roundtrippedComment.actorDisplayName)
        assertEquals(originalComment.creationDateTime, roundtrippedComment.creationDateTime)
    }

    @Test
    fun `test Comment with special characters and emojis`() {
        val comment = Comment(
            id = 10,
            objectId = 400,
            message = "Great work! 🎉 Looking forward to the next update 👍",
            actorId = "user_special",
            actorType = "users",
            actorDisplayName = "José García",
            creationDateTime = "2024-04-01T08:00:00Z",
            mentions = emptyList(),
            replyTo = null
        )

        val entity = comment.toEntity()
        val domain = entity.toDomain()

        assertEquals("Great work! 🎉 Looking forward to the next update 👍", domain.message)
        assertEquals("José García", domain.actorDisplayName)
    }
}
