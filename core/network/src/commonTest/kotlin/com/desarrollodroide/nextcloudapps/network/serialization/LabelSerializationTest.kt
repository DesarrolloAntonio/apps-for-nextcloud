package com.desarrollodroide.nextcloudapps.network.serialization

import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class LabelSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Test
    fun `deserialize label with all fields`() {
        val jsonString = """
            {
              "id": 1,
              "title": "Finalizado",
              "color": "31CC7C",
              "boardId": 1,
              "cardId": 10
            }
        """.trimIndent()

        val label = json.decodeFromString<LabelDTO>(jsonString)

        assertEquals(1, label.id)
        assertEquals("Finalizado", label.title)
        assertEquals("31CC7C", label.color)
        assertEquals(1, label.boardId)
        assertEquals(10, label.cardId)
    }

    @Test
    fun `deserialize label with null cardId`() {
        val jsonString = """
            {
              "id": 2,
              "title": "Para revisar",
              "color": "317CCC",
              "boardId": 1,
              "cardId": null
            }
        """.trimIndent()

        val label = json.decodeFromString<LabelDTO>(jsonString)

        assertEquals(2, label.id)
        assertEquals("Para revisar", label.title)
        assertEquals("317CCC", label.color)
        assertEquals(1, label.boardId)
        assertEquals(null, label.cardId)
    }

    @Test
    fun `deserialize label without cardId field`() {
        val jsonString = """
            {
              "id": 3,
              "title": "Acción necesaria",
              "color": "FF7A66",
              "boardId": 1
            }
        """.trimIndent()

        val label = json.decodeFromString<LabelDTO>(jsonString)

        assertEquals(3, label.id)
        assertEquals("Acción necesaria", label.title)
        assertEquals("FF7A66", label.color)
        assertEquals(1, label.boardId)
        assertEquals(null, label.cardId)
    }

    @Test
    fun `deserialize list of labels`() {
        val jsonString = """
            [
              {
                "id": 1,
                "title": "Label 1",
                "color": "FF0000",
                "boardId": 1,
                "cardId": null
              },
              {
                "id": 2,
                "title": "Label 2",
                "color": "00FF00",
                "boardId": 1,
                "cardId": 5
              }
            ]
        """.trimIndent()

        val labels = json.decodeFromString<List<LabelDTO>>(jsonString)

        assertEquals(2, labels.size)
        assertEquals("Label 1", labels[0].title)
        assertEquals("Label 2", labels[1].title)
        assertEquals(null, labels[0].cardId)
        assertEquals(5, labels[1].cardId)
    }

    @Test
    fun `serialize and deserialize label roundtrip`() {
        val jsonString = """
            {
              "id": 4,
              "title": "Test Label",
              "color": "ABCDEF",
              "boardId": 10,
              "cardId": 20
            }
        """.trimIndent()

        val label = json.decodeFromString<LabelDTO>(jsonString)
        val serialized = json.encodeToString(LabelDTO.serializer(), label)
        val deserialized = json.decodeFromString<LabelDTO>(serialized)

        assertEquals(label.id, deserialized.id)
        assertEquals(label.title, deserialized.title)
        assertEquals(label.color, deserialized.color)
        assertEquals(label.boardId, deserialized.boardId)
        assertEquals(label.cardId, deserialized.cardId)
    }

    @Test
    fun `deserialize label with various color formats`() {
        val colors = listOf("FF0000", "00ff00", "ABCDEF", "123456")
        
        colors.forEach { color ->
            val jsonString = """
                {
                  "id": 1,
                  "title": "Test",
                  "color": "$color",
                  "boardId": 1
                }
            """.trimIndent()

            val label = json.decodeFromString<LabelDTO>(jsonString)
            assertEquals(color, label.color)
        }
    }

    @Test
    fun `deserialize label verifies all required fields`() {
        val jsonString = """
            {
              "id": 5,
              "title": "Complete Label",
              "color": "FFFFFF",
              "boardId": 99,
              "cardId": 88
            }
        """.trimIndent()

        val label = json.decodeFromString<LabelDTO>(jsonString)

        assertNotNull(label.id)
        assertNotNull(label.title)
        assertNotNull(label.color)
        assertNotNull(label.boardId)
    }

    @Test
    fun `deserialize label with special characters in title`() {
        val jsonString = """
            {
              "id": 6,
              "title": "Etiqueta con ñ y acentos: áéíóú",
              "color": "000000",
              "boardId": 1
            }
        """.trimIndent()

        val label = json.decodeFromString<LabelDTO>(jsonString)

        assertEquals("Etiqueta con ñ y acentos: áéíóú", label.title)
    }
}
