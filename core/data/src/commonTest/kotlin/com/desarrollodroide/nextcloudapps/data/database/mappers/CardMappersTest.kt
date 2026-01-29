package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardMappersTest {

    @Test
    fun `test CardEntity toDomain mapping`() {
        val entity = CardEntity(
            id = 1,
            stackId = 10,
            title = "Test Card",
            description = "Description",
            type = "plain",
            order = 0,
            archived = false,
            done = null,
            duedate = null,
            owner = "user123",
            lastModified = 1234567890L,
            createdAt = 1234567800L,
            deletedAt = 0,
            commentsUnread = 0,
            commentsCount = 0,
            attachmentCount = 2,
            overdue = 0,
            etag = "etag123",
            syncStatus = SyncStatus.SYNCED,
            cachedAt = 1234567890L
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.stackId, domain.stackId)
        assertEquals(entity.title, domain.title)
        assertEquals(entity.description, domain.description)
        assertEquals(entity.type, domain.type)
        assertEquals(entity.order, domain.order)
        assertEquals(entity.archived, domain.archived)
        assertEquals(entity.done, domain.done)
        assertEquals(entity.duedate, domain.duedate)
        assertEquals(entity.owner, domain.owner)
        assertEquals(entity.lastModified, domain.lastModified)
        assertEquals(entity.createdAt, domain.createdAt)
        assertEquals(entity.deletedAt, domain.deletedAt)
        assertEquals(entity.commentsUnread, domain.commentsUnread)
        assertEquals(entity.attachmentCount, domain.attachmentCount)
        assertEquals(entity.overdue, domain.overdue)
        assertEquals(entity.etag, domain.etag)
        assertNull(domain.labels)
        assertNull(domain.assignedUsers)
        assertNull(domain.attachments)
    }

    @Test
    fun `test Card toEntity mapping`() {
        val card = Card(
            id = 1,
            stackId = 10,
            title = "New Card",
            description = "Card description",
            type = "plain",
            order = 1,
            archived = false,
            done = null,
            duedate = "2024-12-31",
            owner = "user456",
            lastModified = 9876543210L,
            createdAt = 9876543200L,
            deletedAt = 0,
            commentsUnread = 5,
            attachmentCount = 3,
            overdue = 1,
            etag = "etag456",
            labels = null,
            assignedUsers = null,
            attachments = null
        )

        val entity = card.toEntity()

        assertEquals(card.id, entity.id)
        assertEquals(card.stackId, entity.stackId)
        assertEquals(card.title, entity.title)
        assertEquals(card.description, entity.description)
        assertEquals(card.type, entity.type)
        assertEquals(card.order, entity.order)
        assertEquals(card.archived, entity.archived)
        assertEquals(card.done, entity.done)
        assertEquals(card.duedate, entity.duedate)
        assertEquals(card.owner, entity.owner)
        assertEquals(card.lastModified, entity.lastModified)
        assertEquals(card.createdAt, entity.createdAt)
        assertEquals(card.deletedAt, entity.deletedAt)
        assertEquals(card.commentsUnread, entity.commentsUnread)
        assertEquals(3, entity.attachmentCount)
        assertEquals(card.overdue, entity.overdue)
        assertEquals(card.etag, entity.etag)
        assertEquals(SyncStatus.SYNCED, entity.syncStatus)
    }

    @Test
    fun `test Card with null attachmentCount defaults to 0`() {
        val card = Card(
            id = 1,
            stackId = 10,
            title = "Card",
            description = null,
            type = "plain",
            order = 0,
            archived = false,
            done = null,
            duedate = null,
            owner = "user",
            lastModified = 0L,
            createdAt = 0L,
            deletedAt = 0,
            commentsUnread = 0,
            attachmentCount = null,
            overdue = 0,
            etag = "etag",
            labels = null,
            assignedUsers = null,
            attachments = null
        )

        val entity = card.toEntity()

        assertEquals(0, entity.attachmentCount)
    }

    @Test
    fun `test roundtrip Card to Entity and back to Domain`() {
        val originalCard = Card(
            id = 42,
            stackId = 20,
            title = "Roundtrip Card",
            description = "Test description",
            type = "plain",
            order = 5,
            archived = true,
            done = "2024-01-01",
            duedate = "2024-12-31",
            owner = "testuser",
            lastModified = 1111111111L,
            createdAt = 1111111100L,
            deletedAt = 0,
            commentsUnread = 10,
            attachmentCount = 7,
            overdue = 1,
            etag = "etag999",
            labels = null,
            assignedUsers = null,
            attachments = null
        )

        val entity = originalCard.toEntity()
        val roundtrippedCard = entity.toDomain()

        assertEquals(originalCard.id, roundtrippedCard.id)
        assertEquals(originalCard.stackId, roundtrippedCard.stackId)
        assertEquals(originalCard.title, roundtrippedCard.title)
        assertEquals(originalCard.description, roundtrippedCard.description)
        assertEquals(originalCard.type, roundtrippedCard.type)
        assertEquals(originalCard.order, roundtrippedCard.order)
        assertEquals(originalCard.archived, roundtrippedCard.archived)
        assertEquals(originalCard.done, roundtrippedCard.done)
        assertEquals(originalCard.duedate, roundtrippedCard.duedate)
        assertEquals(originalCard.owner, roundtrippedCard.owner)
        assertEquals(originalCard.lastModified, roundtrippedCard.lastModified)
        assertEquals(originalCard.createdAt, roundtrippedCard.createdAt)
        assertEquals(originalCard.commentsUnread, roundtrippedCard.commentsUnread)
        assertEquals(originalCard.attachmentCount, roundtrippedCard.attachmentCount)
        assertEquals(originalCard.overdue, roundtrippedCard.overdue)
    }
}
