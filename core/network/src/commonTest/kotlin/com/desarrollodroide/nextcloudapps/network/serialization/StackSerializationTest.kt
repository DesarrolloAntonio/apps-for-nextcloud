package com.desarrollodroide.nextcloudapps.network.serialization

import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StackSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Test
    fun `deserialize stack with all fields`() {
        val jsonString = """
            {
              "id": 1,
              "title": "Por hacer",
              "boardId": 1,
              "deletedAt": 0,
              "lastModified": 1759474597,
              "order": 1,
              "ETag": "a1aa0d4ecb90664f30c16776c2822a61",
              "cards": []
            }
        """.trimIndent()

        val stack = json.decodeFromString<StackDTO>(jsonString)

        assertEquals(1, stack.id)
        assertEquals("Por hacer", stack.title)
        assertEquals(1, stack.boardId)
        assertEquals(0, stack.deletedAt)
        assertEquals(1759474597, stack.lastModified)
        assertEquals(1, stack.order)
        assertEquals("a1aa0d4ecb90664f30c16776c2822a61", stack.etag)
        assertTrue(stack.cards.isEmpty())
    }

    @Test
    fun `deserialize stack with minimal fields`() {
        val jsonString = """
            {
              "id": 2,
              "title": "En progreso",
              "boardId": 1,
              "deletedAt": 0,
              "lastModified": 1759472955,
              "order": 2
            }
        """.trimIndent()

        val stack = json.decodeFromString<StackDTO>(jsonString)

        assertEquals(2, stack.id)
        assertEquals("En progreso", stack.title)
        assertEquals(1, stack.boardId)
        assertEquals(0, stack.deletedAt)
        assertEquals(1759472955, stack.lastModified)
        assertEquals(2, stack.order)
        assertEquals(null, stack.etag)
        assertTrue(stack.cards.isEmpty())
    }

    @Test
    fun `deserialize deleted stack`() {
        val jsonString = """
            {
              "id": 3,
              "title": "Archived Stack",
              "boardId": 1,
              "deletedAt": 1759400000,
              "lastModified": 1759500000,
              "order": 999
            }
        """.trimIndent()

        val stack = json.decodeFromString<StackDTO>(jsonString)

        assertEquals(3, stack.id)
        assertEquals("Archived Stack", stack.title)
        assertEquals(1759400000, stack.deletedAt)
    }

    @Test
    fun `deserialize list of stacks`() {
        val jsonString = """
            [
              {
                "id": 1,
                "title": "Stack 1",
                "boardId": 1,
                "deletedAt": 0,
                "lastModified": 1000000,
                "order": 1
              },
              {
                "id": 2,
                "title": "Stack 2",
                "boardId": 1,
                "deletedAt": 0,
                "lastModified": 2000000,
                "order": 2
              }
            ]
        """.trimIndent()

        val stacks = json.decodeFromString<List<StackDTO>>(jsonString)

        assertEquals(2, stacks.size)
        assertEquals("Stack 1", stacks[0].title)
        assertEquals("Stack 2", stacks[1].title)
    }

    @Test
    fun `serialize and deserialize stack roundtrip`() {
        val jsonString = """
            {
              "id": 5,
              "title": "Test Stack",
              "boardId": 10,
              "deletedAt": 0,
              "lastModified": 9999999,
              "order": 5,
              "ETag": "test-etag"
            }
        """.trimIndent()

        val stack = json.decodeFromString<StackDTO>(jsonString)
        val serialized = json.encodeToString(StackDTO.serializer(), stack)
        val deserialized = json.decodeFromString<StackDTO>(serialized)

        assertEquals(stack.id, deserialized.id)
        assertEquals(stack.title, deserialized.title)
        assertEquals(stack.boardId, deserialized.boardId)
        assertEquals(stack.deletedAt, deserialized.deletedAt)
        assertEquals(stack.lastModified, deserialized.lastModified)
        assertEquals(stack.order, deserialized.order)
        assertEquals(stack.etag, deserialized.etag)
    }

    @Test
    fun `deserialize stack with large order value`() {
        val jsonString = """
            {
              "id": 6,
              "title": "High Order Stack",
              "boardId": 1,
              "deletedAt": 0,
              "lastModified": 1000000,
              "order": 999999
            }
        """.trimIndent()

        val stack = json.decodeFromString<StackDTO>(jsonString)

        assertEquals(999999, stack.order)
    }

    @Test
    fun `deserialize stack verifies all required fields exist`() {
        val jsonString = """
            {
              "id": 7,
              "title": "Complete Stack",
              "boardId": 5,
              "deletedAt": 100,
              "lastModified": 5555555,
              "order": 7,
              "ETag": "complete-etag",
              "cards": []
            }
        """.trimIndent()

        val stack = json.decodeFromString<StackDTO>(jsonString)

        assertNotNull(stack.id)
        assertNotNull(stack.title)
        assertNotNull(stack.boardId)
        assertNotNull(stack.deletedAt)
        assertNotNull(stack.lastModified)
        assertNotNull(stack.order)
        assertNotNull(stack.etag)
        assertNotNull(stack.cards)
    }
}
