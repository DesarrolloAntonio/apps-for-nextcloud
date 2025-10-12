package com.desarrollodroide.nextcloudapps.network.serialization

import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentCreatorDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AttachmentDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ExtendedDataDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.FileInfoDTO
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttachmentSerializationTest {
    
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }
    
    @Test
    fun `attachment with minimal fields deserializes correctly`() {
        val jsonString = """
            {
                "id": 1,
                "cardId": 101,
                "type": "deck_file",
                "data": "document.pdf",
                "lastModified": 1705320000,
                "createdAt": 1705310000,
                "createdBy": "user1"
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertEquals(expected = 1, actual = attachment.id)
        assertEquals(expected = 101, actual = attachment.cardId)
        assertEquals(expected = "deck_file", actual = attachment.type)
        assertEquals(expected = "document.pdf", actual = attachment.data)
        assertEquals(expected = 1705320000, actual = attachment.lastModified)
        assertEquals(expected = 1705310000, actual = attachment.createdAt)
        assertEquals(expected = "user1", actual = attachment.createdBy)
        assertEquals(expected = 0, actual = attachment.deletedAt)
        assertNull(attachment.extendedData)
    }
    
    @Test
    fun `attachment with extended data deserializes correctly`() {
        val jsonString = """
            {
                "id": 2,
                "cardId": 102,
                "type": "file",
                "data": "report.xlsx",
                "lastModified": 1705330000,
                "createdAt": 1705320000,
                "createdBy": "user2",
                "deletedAt": 0,
                "extendedData": {
                    "path": "/Documents/report.xlsx",
                    "fileid": 12345,
                    "filesize": 2048576,
                    "mimetype": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "info": {
                        "dirname": "/Documents",
                        "basename": "report.xlsx",
                        "extension": "xlsx",
                        "filename": "report"
                    },
                    "hasPreview": true,
                    "permissions": 31
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertEquals(expected = 2, actual = attachment.id)
        assertEquals(expected = "file", actual = attachment.type)
        assertNotNull(attachment.extendedData)
        assertEquals(expected = "/Documents/report.xlsx", actual = attachment.extendedData?.path)
        assertEquals(expected = 12345, actual = attachment.extendedData?.fileid)
        assertEquals(expected = 2048576L, actual = attachment.extendedData?.filesize)
        assertEquals(expected = true, actual = attachment.extendedData?.hasPreview)
        assertEquals(expected = 31, actual = attachment.extendedData?.permissions)
    }
    
    @Test
    fun `attachment with file info deserializes correctly`() {
        val jsonString = """
            {
                "id": 3,
                "cardId": 103,
                "type": "deck_file",
                "data": "image.png",
                "lastModified": 1705340000,
                "createdAt": 1705330000,
                "createdBy": "user3",
                "extendedData": {
                    "filesize": 524288,
                    "mimetype": "image/png",
                    "info": {
                        "dirname": "/Photos",
                        "basename": "image.png",
                        "extension": "png",
                        "filename": "image"
                    }
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertNotNull(attachment.extendedData)
        assertNotNull(attachment.extendedData?.info)
        assertEquals(expected = "/Photos", actual = attachment.extendedData?.info?.dirname)
        assertEquals(expected = "image.png", actual = attachment.extendedData?.info?.basename)
        assertEquals(expected = "png", actual = attachment.extendedData?.info?.extension)
        assertEquals(expected = "image", actual = attachment.extendedData?.info?.filename)
    }
    
    @Test
    fun `attachment with attachment creator deserializes correctly`() {
        val jsonString = """
            {
                "id": 4,
                "cardId": 104,
                "type": "file",
                "data": "video.mp4",
                "lastModified": 1705350000,
                "createdAt": 1705340000,
                "createdBy": "user4",
                "extendedData": {
                    "filesize": 10485760,
                    "mimetype": "video/mp4",
                    "attachmentCreator": {
                        "displayName": "John Doe",
                        "id": "user4",
                        "email": "john.doe@example.com"
                    }
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertNotNull(attachment.extendedData)
        assertNotNull(attachment.extendedData?.attachmentCreator)
        assertEquals(expected = "John Doe", actual = attachment.extendedData?.attachmentCreator?.displayName)
        assertEquals(expected = "user4", actual = attachment.extendedData?.attachmentCreator?.id)
        assertEquals(expected = "john.doe@example.com", actual = attachment.extendedData?.attachmentCreator?.email)
    }
    
    @Test
    fun `attachment with attachment creator without email deserializes correctly`() {
        val jsonString = """
            {
                "id": 5,
                "cardId": 105,
                "type": "deck_file",
                "data": "notes.txt",
                "lastModified": 1705360000,
                "createdAt": 1705350000,
                "createdBy": "user5",
                "extendedData": {
                    "filesize": 4096,
                    "mimetype": "text/plain",
                    "attachmentCreator": {
                        "displayName": "Jane Smith",
                        "id": "user5"
                    }
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertNotNull(attachment.extendedData?.attachmentCreator)
        assertEquals(expected = "Jane Smith", actual = attachment.extendedData?.attachmentCreator?.displayName)
        assertNull(attachment.extendedData?.attachmentCreator?.email)
    }
    
    @Test
    fun `attachment with large filesize deserializes correctly`() {
        val jsonString = """
            {
                "id": 6,
                "cardId": 106,
                "type": "file",
                "data": "bigfile.zip",
                "lastModified": 1705370000,
                "createdAt": 1705360000,
                "createdBy": "user6",
                "extendedData": {
                    "filesize": 5368709120,
                    "mimetype": "application/zip"
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertNotNull(attachment.extendedData)
        assertEquals(expected = 5368709120L, actual = attachment.extendedData?.filesize)
    }
    
    @Test
    fun `attachment with deletedAt timestamp deserializes correctly`() {
        val jsonString = """
            {
                "id": 7,
                "cardId": 107,
                "type": "deck_file",
                "data": "oldfile.doc",
                "lastModified": 1705380000,
                "createdAt": 1705370000,
                "createdBy": "user7",
                "deletedAt": 1705390000
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertEquals(expected = 7, actual = attachment.id)
        assertEquals(expected = 1705390000, actual = attachment.deletedAt)
    }
    
    @Test
    fun `attachment without hasPreview deserializes correctly`() {
        val jsonString = """
            {
                "id": 8,
                "cardId": 108,
                "type": "file",
                "data": "archive.tar.gz",
                "lastModified": 1705400000,
                "createdAt": 1705390000,
                "createdBy": "user8",
                "extendedData": {
                    "filesize": 1048576,
                    "mimetype": "application/gzip"
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertNotNull(attachment.extendedData)
        assertNull(attachment.extendedData?.hasPreview)
    }
    
    @Test
    fun `attachment serializes to JSON correctly`() {
        val attachment = AttachmentDTO(
            id = 9,
            cardId = 109,
            type = "deck_file",
            data = "test.pdf",
            lastModified = 1705410000,
            createdAt = 1705400000,
            createdBy = "user9",
            deletedAt = 0,
            extendedData = null
        )
        
        val jsonString = json.encodeToString(attachment)
        val decoded = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertEquals(expected = attachment.id, actual = decoded.id)
        assertEquals(expected = attachment.cardId, actual = decoded.cardId)
        assertEquals(expected = attachment.type, actual = decoded.type)
        assertEquals(expected = attachment.data, actual = decoded.data)
    }
    
    @Test
    fun `attachment with extended data roundtrip serialization works`() {
        val extendedData = ExtendedDataDTO(
            path = "/Files/document.pdf",
            fileid = 54321,
            data = null,
            filesize = 102400,
            mimetype = "application/pdf",
            info = FileInfoDTO(
                dirname = "/Files",
                basename = "document.pdf",
                extension = "pdf",
                filename = "document"
            ),
            hasPreview = true,
            permissions = 27,
            attachmentCreator = AttachmentCreatorDTO(
                displayName = "Bob Wilson",
                id = "user10",
                email = "bob@example.com"
            )
        )
        
        val attachment = AttachmentDTO(
            id = 10,
            cardId = 110,
            type = "file",
            data = "document.pdf",
            lastModified = 1705420000,
            createdAt = 1705410000,
            createdBy = "user10",
            deletedAt = 0,
            extendedData = extendedData
        )
        
        val jsonString = json.encodeToString(attachment)
        val decoded = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertEquals(expected = attachment.id, actual = decoded.id)
        assertNotNull(decoded.extendedData)
        assertEquals(expected = "/Files/document.pdf", actual = decoded.extendedData?.path)
        assertEquals(expected = 54321, actual = decoded.extendedData?.fileid)
        assertEquals(expected = "Bob Wilson", actual = decoded.extendedData?.attachmentCreator?.displayName)
    }
    
    @Test
    fun `attachment with unicode filename deserializes correctly`() {
        val jsonString = """
            {
                "id": 11,
                "cardId": 111,
                "type": "deck_file",
                "data": "文档.pdf",
                "lastModified": 1705430000,
                "createdAt": 1705420000,
                "createdBy": "user11",
                "extendedData": {
                    "filesize": 8192,
                    "mimetype": "application/pdf",
                    "info": {
                        "dirname": "/文件夹",
                        "basename": "文档.pdf",
                        "extension": "pdf",
                        "filename": "文档"
                    }
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertEquals(expected = "文档.pdf", actual = attachment.data)
        assertEquals(expected = "/文件夹", actual = attachment.extendedData?.info?.dirname)
        assertEquals(expected = "文档", actual = attachment.extendedData?.info?.filename)
    }
    
    @Test
    fun `attachment list deserializes correctly`() {
        val jsonString = """
            [
                {
                    "id": 1,
                    "cardId": 201,
                    "type": "deck_file",
                    "data": "file1.txt",
                    "lastModified": 1705440000,
                    "createdAt": 1705430000,
                    "createdBy": "user1"
                },
                {
                    "id": 2,
                    "cardId": 201,
                    "type": "file",
                    "data": "file2.txt",
                    "lastModified": 1705450000,
                    "createdAt": 1705440000,
                    "createdBy": "user2"
                }
            ]
        """.trimIndent()
        
        val attachments = json.decodeFromString<List<AttachmentDTO>>(jsonString)
        
        assertEquals(expected = 2, actual = attachments.size)
        assertEquals(expected = 1, actual = attachments[0].id)
        assertEquals(expected = 2, actual = attachments[1].id)
        assertEquals(expected = "deck_file", actual = attachments[0].type)
        assertEquals(expected = "file", actual = attachments[1].type)
    }
    
    @Test
    fun `attachment with all optional extended data fields null deserializes correctly`() {
        val jsonString = """
            {
                "id": 12,
                "cardId": 112,
                "type": "deck_file",
                "data": "minimal.txt",
                "lastModified": 1705460000,
                "createdAt": 1705450000,
                "createdBy": "user12",
                "extendedData": {
                    "filesize": 512,
                    "mimetype": "text/plain"
                }
            }
        """.trimIndent()
        
        val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
        
        assertNotNull(attachment.extendedData)
        assertNull(attachment.extendedData?.path)
        assertNull(attachment.extendedData?.fileid)
        assertNull(attachment.extendedData?.data)
        assertNull(attachment.extendedData?.info)
        assertNull(attachment.extendedData?.hasPreview)
        assertNull(attachment.extendedData?.permissions)
        assertNull(attachment.extendedData?.attachmentCreator)
        assertEquals(expected = 512L, actual = attachment.extendedData?.filesize)
        assertEquals(expected = "text/plain", actual = attachment.extendedData?.mimetype)
    }
    
    @Test
    fun `attachment with various mime types deserializes correctly`() {
        val mimeTypes = listOf(
            "image/jpeg",
            "video/mp4",
            "audio/mpeg",
            "application/pdf",
            "text/html",
            "application/json"
        )
        
        mimeTypes.forEachIndexed { index, mimeType ->
            val jsonString = """
                {
                    "id": ${index + 1},
                    "cardId": 300,
                    "type": "file",
                    "data": "file$index",
                    "lastModified": 1705470000,
                    "createdAt": 1705460000,
                    "createdBy": "user13",
                    "extendedData": {
                        "filesize": 1024,
                        "mimetype": "$mimeType"
                    }
                }
            """.trimIndent()
            
            val attachment = json.decodeFromString<AttachmentDTO>(jsonString)
            
            assertEquals(expected = mimeType, actual = attachment.extendedData?.mimetype)
        }
    }
}
