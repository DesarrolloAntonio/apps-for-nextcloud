package com.desarrollodroide.nextcloudapps.data.database.mappers

import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.model.deck.Label
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LabelMappersTest {

    @Test
    fun `test LabelEntity toDomain mapping`() {
        val entity = LabelEntity(
            id = 1,
            boardId = 10,
            title = "Bug",
            color = "FF0000",
            etag = "etag123",
            lastModified = 1234567890L
        )

        val domain = entity.toDomain()

        assertEquals(entity.id, domain.id)
        assertEquals(entity.title, domain.title)
        assertEquals(entity.color, domain.color)
        assertEquals(entity.boardId, domain.boardId)
        assertNull(domain.cardId)
    }

    @Test
    fun `test Label toEntity mapping`() {
        val label = Label(
            id = 2,
            title = "Feature",
            color = "00FF00",
            boardId = 20,
            cardId = null
        )

        val entity = label.toEntity(boardId = 20)

        assertEquals(label.id, entity.id)
        assertEquals(20, entity.boardId)
        assertEquals(label.title, entity.title)
        assertEquals(label.color, entity.color)
        assertNull(entity.etag)
    }

    @Test
    fun `test roundtrip Label to Entity and back to Domain`() {
        val originalLabel = Label(
            id = 5,
            title = "Enhancement",
            color = "0000FF",
            boardId = 15,
            cardId = null
        )

        val entity = originalLabel.toEntity(boardId = 15)
        val roundtrippedLabel = entity.toDomain()

        assertEquals(originalLabel.id, roundtrippedLabel.id)
        assertEquals(originalLabel.title, roundtrippedLabel.title)
        assertEquals(originalLabel.color, roundtrippedLabel.color)
        assertEquals(originalLabel.boardId, roundtrippedLabel.boardId)
    }

    @Test
    fun `test Label with special characters in title`() {
        val label = Label(
            id = 10,
            title = "Priority: High 🔥",
            color = "FF6600",
            boardId = 30,
            cardId = null
        )

        val entity = label.toEntity(boardId = 30)
        val domain = entity.toDomain()

        assertEquals("Priority: High 🔥", domain.title)
    }
}
