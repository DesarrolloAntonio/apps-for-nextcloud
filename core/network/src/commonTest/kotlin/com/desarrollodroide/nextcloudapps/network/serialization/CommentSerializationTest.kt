package com.desarrollodroide.nextcloudapps.network.serialization

import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.MentionDTO
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CommentSerializationTest {
    
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }
    
    @Test
    fun `comment with all fields deserializes correctly`() {
        val jsonString = """
            {
                "id": 101,
                "objectId": 55,
                "message": "This is a test comment with **markdown** formatting",
                "actorId": "user1",
                "actorType": "users",
                "actorDisplayName": "John Doe",
                "creationDateTime": "2024-01-15T10:30:00Z",
                "mentions": [
                    {
                        "mentionId": "user2",
                        "mentionType": "user",
                        "mentionDisplayName": "Jane Smith"
                    }
                ],
                "replyTo": null
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 101, actual = comment.id)
        assertEquals(expected = 55, actual = comment.objectId)
        assertEquals(expected = "This is a test comment with **markdown** formatting", actual = comment.message)
        assertEquals(expected = "user1", actual = comment.actorId)
        assertEquals(expected = "users", actual = comment.actorType)
        assertEquals(expected = "John Doe", actual = comment.actorDisplayName)
        assertEquals(expected = "2024-01-15T10:30:00Z", actual = comment.creationDateTime)
        assertEquals(expected = 1, actual = comment.mentions.size)
        assertEquals(expected = null, actual = comment.replyTo)
    }
    
    @Test
    fun `comment with reply deserializes correctly`() {
        val jsonString = """
            {
                "id": 202,
                "objectId": 66,
                "message": "Replying to previous comment",
                "actorId": "user3",
                "actorType": "users",
                "actorDisplayName": "Bob Wilson",
                "creationDateTime": "2024-01-16T11:45:00Z",
                "mentions": [],
                "replyTo": {
                    "id": 201,
                    "objectId": 66,
                    "message": "Original comment",
                    "actorId": "user2",
                    "actorType": "users",
                    "actorDisplayName": "Jane Smith",
                    "creationDateTime": "2024-01-16T10:00:00Z",
                    "mentions": []
                }
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 202, actual = comment.id)
        assertEquals(expected = "Replying to previous comment", actual = comment.message)
        assertNotNull(comment.replyTo)
        assertEquals(expected = 201, actual = comment.replyTo?.id)
        assertEquals(expected = "Original comment", actual = comment.replyTo?.message)
    }
    
    @Test
    fun `comment with multiple mentions deserializes correctly`() {
        val jsonString = """
            {
                "id": 303,
                "objectId": 77,
                "message": "Mentioning @user1 and @user2 in this comment",
                "actorId": "admin",
                "actorType": "users",
                "actorDisplayName": "Admin User",
                "creationDateTime": "2024-01-17T14:20:00Z",
                "mentions": [
                    {
                        "mentionId": "user1",
                        "mentionType": "user",
                        "mentionDisplayName": "John Doe"
                    },
                    {
                        "mentionId": "user2",
                        "mentionType": "user",
                        "mentionDisplayName": "Jane Smith"
                    }
                ]
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 303, actual = comment.id)
        assertEquals(expected = 2, actual = comment.mentions.size)
        assertEquals(expected = "user1", actual = comment.mentions[0].mentionId)
        assertEquals(expected = "user2", actual = comment.mentions[1].mentionId)
    }
    
    @Test
    fun `comment with empty mentions list deserializes correctly`() {
        val jsonString = """
            {
                "id": 404,
                "objectId": 88,
                "message": "Comment without mentions",
                "actorId": "user5",
                "actorType": "users",
                "actorDisplayName": "Alice Brown",
                "creationDateTime": "2024-01-18T09:15:00Z",
                "mentions": []
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 404, actual = comment.id)
        assertTrue(comment.mentions.isEmpty())
    }
    
    @Test
    fun `comment with omitted mentions field defaults to empty list`() {
        val jsonString = """
            {
                "id": 505,
                "objectId": 99,
                "message": "Comment with mentions field omitted",
                "actorId": "user6",
                "actorType": "users",
                "actorDisplayName": "Charlie Green",
                "creationDateTime": "2024-01-19T16:30:00Z"
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 505, actual = comment.id)
        assertTrue(comment.mentions.isEmpty())
    }
    
    @Test
    fun `comment with long message deserializes correctly`() {
        val longMessage = "A".repeat(1000)
        val jsonString = """
            {
                "id": 606,
                "objectId": 111,
                "message": "$longMessage",
                "actorId": "user7",
                "actorType": "users",
                "actorDisplayName": "David White",
                "creationDateTime": "2024-01-20T12:00:00Z",
                "mentions": []
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 606, actual = comment.id)
        assertEquals(expected = 1000, actual = comment.message.length)
        assertEquals(expected = longMessage, actual = comment.message)
    }
    
    @Test
    fun `comment with unicode characters deserializes correctly`() {
        val jsonString = """
            {
                "id": 707,
                "objectId": 122,
                "message": "Comment with unicode: 你好 🌍 Привет مرحبا",
                "actorId": "user8",
                "actorType": "users",
                "actorDisplayName": "Elena García",
                "creationDateTime": "2024-01-21T08:45:00Z",
                "mentions": []
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 707, actual = comment.id)
        assertEquals(expected = "Comment with unicode: 你好 🌍 Привет مرحبا", actual = comment.message)
        assertEquals(expected = "Elena García", actual = comment.actorDisplayName)
    }
    
    @Test
    fun `comment serializes to JSON correctly`() {
        val comment = CommentDTO(
            id = 808,
            objectId = 133,
            message = "Test serialization",
            actorId = "user9",
            actorType = "users",
            actorDisplayName = "Frank Miller",
            creationDateTime = "2024-01-22T15:00:00Z",
            mentions = emptyList(),
            replyTo = null
        )
        
        val jsonString = json.encodeToString(comment)
        val decoded = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = comment.id, actual = decoded.id)
        assertEquals(expected = comment.message, actual = decoded.message)
        assertEquals(expected = comment.actorDisplayName, actual = decoded.actorDisplayName)
    }
    
    @Test
    fun `comment with reply roundtrip serialization works`() {
        val replyComment = CommentDTO(
            id = 901,
            objectId = 144,
            message = "Original",
            actorId = "user10",
            actorType = "users",
            actorDisplayName = "Grace Lee",
            creationDateTime = "2024-01-23T10:00:00Z",
            mentions = emptyList(),
            replyTo = null
        )
        
        val mainComment = CommentDTO(
            id = 902,
            objectId = 144,
            message = "Reply to original",
            actorId = "user11",
            actorType = "users",
            actorDisplayName = "Henry Kim",
            creationDateTime = "2024-01-23T11:00:00Z",
            mentions = emptyList(),
            replyTo = replyComment
        )
        
        val jsonString = json.encodeToString(mainComment)
        val decoded = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = mainComment.id, actual = decoded.id)
        assertNotNull(decoded.replyTo)
        assertEquals(expected = 901, actual = decoded.replyTo?.id)
    }
    
    @Test
    fun `mention deserializes correctly`() {
        val jsonString = """
            {
                "mentionId": "team1",
                "mentionType": "group",
                "mentionDisplayName": "Development Team"
            }
        """.trimIndent()
        
        val mention = json.decodeFromString<MentionDTO>(jsonString)
        
        assertEquals(expected = "team1", actual = mention.mentionId)
        assertEquals(expected = "group", actual = mention.mentionType)
        assertEquals(expected = "Development Team", actual = mention.mentionDisplayName)
    }
    
    @Test
    fun `comment with special characters in message deserializes correctly`() {
        val jsonString = """
            {
                "id": 1001,
                "objectId": 155,
                "message": "Special chars: <>&\"'\\n\\t",
                "actorId": "user12",
                "actorType": "users",
                "actorDisplayName": "Isabel Martinez",
                "creationDateTime": "2024-01-24T13:30:00Z",
                "mentions": []
            }
        """.trimIndent()
        
        val comment = json.decodeFromString<CommentDTO>(jsonString)
        
        assertEquals(expected = 1001, actual = comment.id)
        assertTrue(comment.message.contains("<>&"))
    }
    
    @Test
    fun `comment list deserializes correctly`() {
        val jsonString = """
            [
                {
                    "id": 1,
                    "objectId": 10,
                    "message": "First comment",
                    "actorId": "user1",
                    "actorType": "users",
                    "actorDisplayName": "User One",
                    "creationDateTime": "2024-01-01T10:00:00Z",
                    "mentions": []
                },
                {
                    "id": 2,
                    "objectId": 10,
                    "message": "Second comment",
                    "actorId": "user2",
                    "actorType": "users",
                    "actorDisplayName": "User Two",
                    "creationDateTime": "2024-01-01T11:00:00Z",
                    "mentions": []
                }
            ]
        """.trimIndent()
        
        val comments = json.decodeFromString<List<CommentDTO>>(jsonString)
        
        assertEquals(expected = 2, actual = comments.size)
        assertEquals(expected = 1, actual = comments[0].id)
        assertEquals(expected = 2, actual = comments[1].id)
    }
}
