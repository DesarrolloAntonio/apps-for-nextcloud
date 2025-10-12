package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class StackMappersTest {

    @Test
    fun `test StackEntity toDomain mapping`() {
        val entity = StackEntity(
            id = 1,
            boardId = 10,
            title = "To Do",
            order = 0,
            etag = "etag123",
            lastModified = 1234567890L,
            deletedAt = 0,
            syncStatus = SyncStatus.SYNCED,
            cachedAt = 1234567890L
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.boardId, domain.boardId)
        assertEquals(entity.title, domain.title)
        assertEquals(entity.order, domain.order)
        assertEquals(entity.etag, domain.etag)
        assertEquals(entity.lastModified, domain.lastModified)
        assertEquals(entity.deletedAt, domain.deletedAt)
        assertEquals(0, domain.cards.size)
    }

    @Test
    fun `test Stack toEntity mapping`() {
        val stack = Stack(
            id = 1,
            boardId = 10,
            title = "In Progress",
            order = 1,
            etag = "etag456",
            lastModified = 9876543210L,
            deletedAt = 0,
            cards = emptyList()
        )

        val entity = stack.toEntity(boardId = 10)

        assertEquals(stack.id, entity.id)
        assertEquals(10, entity.boardId)
        assertEquals(stack.title, entity.title)
        assertEquals(stack.order, entity.order)
        assertEquals(stack.etag, entity.etag)
        assertEquals(stack.lastModified, entity.lastModified)
        assertEquals(stack.deletedAt, entity.deletedAt)
        assertEquals(SyncStatus.SYNCED, entity.syncStatus)
    }

    @Test
    fun `test roundtrip Stack to Entity and back to Domain`() {
        val originalStack = Stack(
            id = 5,
            boardId = 20,
            title = "Done",
            order = 2,
            etag = "etag789",
            lastModified = 1111111111L,
            deletedAt = 0,
            cards = emptyList()
        )

        val entity = originalStack.toEntity(boardId = 20)
        val roundtrippedStack = entity.toDomain()

        assertEquals(originalStack.id, roundtrippedStack.id)
        assertEquals(originalStack.boardId, roundtrippedStack.boardId)
        assertEquals(originalStack.title, roundtrippedStack.title)
        assertEquals(originalStack.order, roundtrippedStack.order)
        assertEquals(originalStack.etag, roundtrippedStack.etag)
        assertEquals(originalStack.lastModified, roundtrippedStack.lastModified)
        assertEquals(originalStack.deletedAt, roundtrippedStack.deletedAt)
    }

    @Test
    fun `test Stack with deletedAt set`() {
        val stack = Stack(
            id = 3,
            boardId = 15,
            title = "Archived",
            order = 99,
            etag = "etag999",
            lastModified = 2222222222L,
            deletedAt = 333333,
            cards = emptyList()
        )

        val entity = stack.toEntity(boardId = 15)
        val domain = entity.toDomain()

        assertEquals(333333, domain.deletedAt)
    }
}
