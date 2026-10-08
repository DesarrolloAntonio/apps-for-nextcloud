package com.desarrollodroide.nextcloudapps.network.serialization

import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import kotlinx.serialization.json.Json
import com.desarrollodroide.nextcloudapps.network.model.response.deck.toRequestJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CardSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Test
    fun `deserialize card with all fields`() {
        val jsonString = """
            {
              "id": 1,
              "title": "Test Card",
              "description": "This is a test card description",
              "stackId": 10,
              "type": "plain",
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "labels": [],
              "assignedUsers": [],
              "attachments": [],
              "attachmentCount": 0,
              "owner": {
                "primaryKey": "testuser",
                "uid": "testuser",
                "displayname": "Test User",
                "type": 0
              },
              "order": 5,
              "archived": false,
              "done": null,
              "duedate": "2024-12-31T23:59:59Z",
              "deletedAt": 0,
              "commentsUnread": 2,
              "commentsCount": 5,
              "overdue": 0,
              "ETag": "test-etag",
              "lastEditor": "editor1",
              "referenceData": null
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals(1, card.id)
        assertEquals("Test Card", card.title)
        assertEquals("This is a test card description", card.description)
        assertEquals(10, card.stackId)
        assertEquals("plain", card.type)
        assertEquals(1234567890, card.lastModified)
        assertEquals(1234567800, card.createdAt)
        assertNotNull(card.labels)
        assertTrue(card.labels!!.isEmpty())
        assertNotNull(card.assignedUsers)
        assertTrue(card.assignedUsers!!.isEmpty())
        assertEquals(0, card.attachmentCount)
        assertEquals("testuser", card.owner.uid)
        assertEquals("Test User", card.owner.displayname)
        assertEquals(5, card.order)
        assertEquals(false, card.archived)
        assertEquals(null, card.done)
        assertEquals("2024-12-31T23:59:59Z", card.duedate)
        assertEquals(0, card.deletedAt)
        assertEquals(2, card.commentsUnread)
        assertEquals(5, card.commentsCount)
        assertEquals(0, card.overdue)
        assertEquals("test-etag", card.etag)
        assertEquals("editor1", card.lastEditor)
    }

    @Test
    fun `deserialize card with minimal fields`() {
        val jsonString = """
            {
              "id": 2,
              "title": "Minimal Card",
              "stackId": 20,
              "lastModified": 1000000,
              "createdAt": 999999,
              "owner": {
                "primaryKey": "user2",
                "uid": "user2",
                "displayname": "User 2"
              }
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals(2, card.id)
        assertEquals("Minimal Card", card.title)
        assertEquals(null, card.description)
        assertEquals(20, card.stackId)
        assertEquals("plain", card.type)
        assertEquals(999, card.order)
        assertEquals(false, card.archived)
        assertEquals(null, card.labels)
        assertEquals(null, card.assignedUsers)
        assertEquals(null, card.etag)
    }

    @Test
    fun `deserialize archived card`() {
        val jsonString = """
            {
              "id": 3,
              "title": "Archived Card",
              "stackId": 30,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "user3",
                "uid": "user3",
                "displayname": "User 3"
              },
              "archived": true,
              "deletedAt": 1234567900
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals(true, card.archived)
        assertEquals(1234567900, card.deletedAt)
    }

    @Test
    fun `deserialize done card`() {
        val jsonString = """
            {
              "id": 4,
              "title": "Done Card",
              "stackId": 40,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "user4",
                "uid": "user4",
                "displayname": "User 4"
              },
              "done": "2024-01-15T10:30:00Z"
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals("2024-01-15T10:30:00Z", card.done)
    }

    @Test
    fun `deserialize overdue card`() {
        val jsonString = """
            {
              "id": 5,
              "title": "Overdue Card",
              "stackId": 50,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "user5",
                "uid": "user5",
                "displayname": "User 5"
              },
              "duedate": "2023-01-01T00:00:00Z",
              "overdue": 1
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals("2023-01-01T00:00:00Z", card.duedate)
        assertEquals(1, card.overdue)
    }

    @Test
    fun `deserialize card with assigned users`() {
        val jsonString = """
            {
              "id": 6,
              "title": "Card with Users",
              "stackId": 60,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "owner",
                "uid": "owner",
                "displayname": "Owner"
              },
              "assignedUsers": [
                {
                  "id": 1,
                  "participant": {
                    "primaryKey": "user1",
                    "uid": "user1",
                    "displayname": "User 1",
                    "type": 0
                  },
                  "cardId": 6
                },
                {
                  "id": 2,
                  "participant": {
                    "primaryKey": "user2",
                    "uid": "user2",
                    "displayname": "User 2",
                    "type": 0
                  },
                  "cardId": 6
                }
              ]
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertNotNull(card.assignedUsers)
        assertEquals(2, card.assignedUsers!!.size)
        assertEquals("user1", card.assignedUsers!![0].participant.uid)
        assertEquals("user2", card.assignedUsers!![1].participant.uid)
        assertEquals(6, card.assignedUsers!![0].cardId)
    }

    @Test
    fun `deserialize card with labels`() {
        val jsonString = """
            {
              "id": 7,
              "title": "Card with Labels",
              "stackId": 70,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "owner",
                "uid": "owner",
                "displayname": "Owner"
              },
              "labels": [
                {
                  "id": 1,
                  "title": "Bug",
                  "color": "FF0000",
                  "boardId": 1,
                  "cardId": 7
                },
                {
                  "id": 2,
                  "title": "Feature",
                  "color": "00FF00",
                  "boardId": 1,
                  "cardId": 7
                }
              ]
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertNotNull(card.labels)
        assertEquals(2, card.labels!!.size)
        assertEquals("Bug", card.labels!![0].title)
        assertEquals("Feature", card.labels!![1].title)
    }

    @Test
    fun `deserialize list of cards`() {
        val jsonString = """
            [
              {
                "id": 1,
                "title": "Card 1",
                "stackId": 10,
                "lastModified": 1000000,
                "createdAt": 999999,
                "owner": {
                  "primaryKey": "user",
                  "uid": "user",
                  "displayname": "User"
                }
              },
              {
                "id": 2,
                "title": "Card 2",
                "stackId": 10,
                "lastModified": 2000000,
                "createdAt": 1999999,
                "owner": {
                  "primaryKey": "user",
                  "uid": "user",
                  "displayname": "User"
                }
              }
            ]
        """.trimIndent()

        val cards = json.decodeFromString<List<CardDTO>>(jsonString)

        assertEquals(2, cards.size)
        assertEquals("Card 1", cards[0].title)
        assertEquals("Card 2", cards[1].title)
    }

    @Test
    fun `serialize and deserialize card roundtrip`() {
        val jsonString = """
            {
              "id": 8,
              "title": "Roundtrip Card",
              "description": "Test description",
              "stackId": 80,
              "type": "plain",
              "lastModified": 5555555,
              "createdAt": 5555554,
              "owner": {
                "primaryKey": "test",
                "uid": "test",
                "displayname": "Test"
              },
              "order": 10,
              "archived": false,
              "duedate": "2024-12-31T23:59:59Z",
              "ETag": "roundtrip-etag"
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)
        val serialized = json.encodeToString(CardDTO.serializer(), card)
        val deserialized = json.decodeFromString<CardDTO>(serialized)

        assertEquals(card.id, deserialized.id)
        assertEquals(card.title, deserialized.title)
        assertEquals(card.description, deserialized.description)
        assertEquals(card.stackId, deserialized.stackId)
        assertEquals(card.type, deserialized.type)
        assertEquals(card.lastModified, deserialized.lastModified)
        assertEquals(card.createdAt, deserialized.createdAt)
        assertEquals(card.owner.uid, deserialized.owner.uid)
        assertEquals(card.order, deserialized.order)
        assertEquals(card.archived, deserialized.archived)
        assertEquals(card.duedate, deserialized.duedate)
        assertEquals(card.etag, deserialized.etag)
    }

    @Test
    fun `deserialize card with attachments count`() {
        val jsonString = """
            {
              "id": 9,
              "title": "Card with Attachments",
              "stackId": 90,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "owner",
                "uid": "owner",
                "displayname": "Owner"
              },
              "attachmentCount": 5
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals(5, card.attachmentCount)
    }

    @Test
    fun `deserialize card with comments`() {
        val jsonString = """
            {
              "id": 10,
              "title": "Card with Comments",
              "stackId": 100,
              "lastModified": 1234567890,
              "createdAt": 1234567800,
              "owner": {
                "primaryKey": "owner",
                "uid": "owner",
                "displayname": "Owner"
              },
              "commentsUnread": 3,
              "commentsCount": 10
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertEquals(3, card.commentsUnread)
        assertEquals(10, card.commentsCount)
    }

    @Test
    fun `deserialize card verifies all required fields exist`() {
        val jsonString = """
            {
              "id": 11,
              "title": "Complete Card",
              "description": "Full description",
              "stackId": 110,
              "type": "plain",
              "lastModified": 9999999,
              "createdAt": 9999998,
              "labels": [],
              "assignedUsers": [],
              "attachments": [],
              "attachmentCount": 0,
              "owner": {
                "primaryKey": "complete",
                "uid": "complete",
                "displayname": "Complete User"
              },
              "order": 15,
              "archived": false,
              "done": null,
              "duedate": "2025-12-31T23:59:59Z",
              "deletedAt": 0,
              "commentsUnread": 0,
              "commentsCount": 0,
              "overdue": 0,
              "ETag": "complete-etag",
              "lastEditor": "editor",
              "referenceData": "ref-data"
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertNotNull(card.id)
        assertNotNull(card.title)
        assertNotNull(card.description)
        assertNotNull(card.stackId)
        assertNotNull(card.type)
        assertNotNull(card.lastModified)
        assertNotNull(card.createdAt)
        assertNotNull(card.owner)
        assertNotNull(card.order)
        assertNotNull(card.archived)
        assertNotNull(card.duedate)
        assertNotNull(card.deletedAt)
        assertNotNull(card.commentsUnread)
        assertNotNull(card.commentsCount)
        assertNotNull(card.overdue)
        assertNotNull(card.etag)
        assertNotNull(card.lastEditor)
        assertNotNull(card.referenceData)
    }

    /**
     * Regression for the production crash where Nextcloud Deck started returning
     * `referenceData` as a JSON object (rich-object wrapper for open-graph links)
     * instead of a string. The default StringSerializer crashed with:
     *   "Expected beginning of the string, but got { at path: $.referenceData"
     * which broke `getStacks` and `createCard` for any board containing a link card.
     * See [ReferenceDataSerializer] for the fix.
     */
    @Test
    fun `deserialize card with rich-object referenceData does not crash`() {
        val jsonString = """
            {
              "id": 1,
              "title": "Link card",
              "stackId": 1,
              "type": "plain",
              "lastModified": 9999999,
              "createdAt": 9999998,
              "owner": { "primaryKey": "u", "uid": "u", "displayname": "U", "type": 0 },
              "overdue": 0,
              "referenceData": {
                "richObjectType": "open-graph",
                "richObject": { "id": "https://example.com", "name": "Example" }
              }
            }
        """.trimIndent()

        val card = json.decodeFromString<CardDTO>(jsonString)

        assertNotNull(card.referenceData)
        // Object form is stored as its raw JSON string so callers can re-parse if needed.
        assertTrue(card.referenceData!!.contains("\"richObjectType\""))
        assertTrue(card.referenceData!!.contains("\"open-graph\""))
    }

    @Test
    fun `deserialize AssignedUserDTO`() {
        val jsonString = """
            {
              "id": 1,
              "participant": {
                "primaryKey": "testuser",
                "uid": "testuser",
                "displayname": "Test User",
                "type": 0
              },
              "cardId": 100
            }
        """.trimIndent()

        val assignedUser = json.decodeFromString<AssignedUserDTO>(jsonString)

        assertEquals(1, assignedUser.id)
        assertEquals("testuser", assignedUser.participant.uid)
        assertEquals("Test User", assignedUser.participant.displayname)
        assertEquals(100, assignedUser.cardId)
    }

    /**
     * Regression for the deleted `ReorderCardResponseDTO`.
     *
     * That DTO was a hand-maintained duplicate of [CardDTO], created only because the reorder
     * endpoint returns `owner` as a bare string. It never declared `color`, and with
     * `ignoreUnknownKeys = true` kotlinx silently dropped the field — so `reorderCard` wrote
     * `color = null` for every card in the response, wiping the whole stack's colours in Room.
     *
     * `OwnerDTOSerializer` already handles the string form, so the reorder response decodes
     * straight into [CardDTO]. Any field added to [CardDTO] is now preserved by construction.
     */
    @Test
    fun `reorder response decodes as CardDTO preserving color startdate and string owner`() {
        val jsonString = """
            [
              {
                "id": 602,
                "title": "Librerias github iOS",
                "stackId": 93,
                "type": "plain",
                "lastModified": 1,
                "createdAt": 1,
                "owner": "antonio",
                "order": 2,
                "archived": false,
                "duedate": null,
                "color": "CC317C",
                "startdate": "2025-12-25T00:00:00+00:00",
                "deletedAt": 0,
                "commentsUnread": 0,
                "commentsCount": 0,
                "overdue": 0
              }
            ]
        """.trimIndent()

        val cards = json.decodeFromString<List<CardDTO>>(jsonString)

        assertEquals(1, cards.size)
        val card = cards[0]
        assertEquals("CC317C", card.color)                          // the field the duplicate dropped
        assertEquals("2025-12-25T00:00:00+00:00", card.startdate)
        assertEquals(2, card.order)
        assertEquals("antonio", card.owner.uid)                     // bare-string owner
        assertEquals("antonio", card.owner.primaryKey)
    }

    @Test
    fun `el PUT de una tarjeta sin color manda color null explicito`() {
        // Autopass 2026-10-07, medido contra Deck en Nextcloud 35: en el PUT de una tarjeta, omitir
        // `startdate`/`duedate`/`done` los BORRA, pero omitir `color` lo DEJA COMO ESTABA. Con
        // `explicitNulls = false` (el Json de la app) un color null no viajaba, y quitar el color
        // de una tarjeta no llegaba nunca al servidor. Sólo un `"color": null` explícito lo quita.
        val appJson = Json { explicitNulls = false; encodeDefaults = true }
        val body = com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCardRequestDTO(
            title = "t", type = "plain", color = null
        ).toRequestJson(appJson)

        assertTrue("color" in body, "sin la clave, el servidor conserva el color viejo")
        assertEquals(kotlinx.serialization.json.JsonNull, body["color"])
    }

    @Test
    fun `el PUT de una tarjeta con color lo manda tal cual`() {
        val appJson = Json { explicitNulls = false; encodeDefaults = true }
        val body = com.desarrollodroide.nextcloudapps.network.model.response.deck.UpdateCardRequestDTO(
            title = "t", type = "plain", color = "31CC7C"
        ).toRequestJson(appJson)

        assertEquals("\"31CC7C\"", body["color"].toString())
        assertTrue("startdate" !in body, "lo demás sigue igual que con el Json de la app")
    }
}
