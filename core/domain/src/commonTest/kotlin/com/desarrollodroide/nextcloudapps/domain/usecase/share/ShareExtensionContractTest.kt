package com.desarrollodroide.nextcloudapps.domain.usecase.share

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El contrato JSON con la extensión de compartir de iOS. Los JSON de aquí son los que escribe
 * `ShareStore.swift`: si un test cambia, el Swift tiene que cambiar igual.
 */
class ShareExtensionContractTest {

    @Test
    fun given_queueFromExtension_allTargetsAreParsed() {
        val json = """
            {"items":[
              {"id":"a","account":"ana@https://nc.example","target":"deck","append":false,
               "title":"Read","text":"https://x.com","boardId":3,"stackId":9},
              {"id":"b","account":"ana@https://nc.example","target":"notes","append":true,
               "text":"more","noteId":42},
              {"id":"c","account":"ana@https://nc.example","target":"bookmarks",
               "url":"https://x.com","title":"X","folderId":-1}
            ]}
        """.trimIndent()

        val items = parseShareQueue(json)

        assertEquals(listOf("a", "b", "c"), items.map { it.id })
        assertEquals(ShareQueueTarget.DECK, items[0].target)
        assertEquals(3 to 9, items[0].boardId to items[0].stackId)
        assertEquals(false, items[0].append)
        assertEquals(true, items[1].append)
        assertEquals(42, items[1].noteId)
        assertEquals("https://x.com", items[2].url)
        assertEquals(-1, items[2].folderId)
    }

    @Test
    fun given_brokenItem_theOthersStillImport() {
        val json = """{"items":[
            {"id":"ok","account":"a","target":"notes","title":"T"},
            {"id":"no-target","account":"a"},
            {"account":"a","target":"deck"},
            {"id":"weird","account":"a","target":"news"},
            "not an object"
        ]}"""

        assertEquals(listOf("ok"), parseShareQueue(json).map { it.id })
    }

    @Test
    fun given_garbage_queueIsEmpty() {
        assertTrue(parseShareQueue("").isEmpty())
        assertTrue(parseShareQueue("{").isEmpty())
        assertTrue(parseShareQueue("{\"items\":3}").isEmpty())
    }

    @Test
    fun given_destinations_jsonHasWhatTheExtensionReads() {
        val destinations = ShareDestinations(
            account = "ana@https://nc.example",
            boards = listOf(
                ShareBoard(1, "Home", "0082c9", listOf(ShareStack(10, "To do", listOf(ShareRef(100, "Fix tap")))))
            ),
            categories = listOf("Recipes"),
            notes = listOf(ShareNoteRef(5, "Pasta", "Recipes")),
            folders = listOf(ShareFolder(7, "Read later", 0), ShareFolder(8, "Tech", 1))
        )

        val root = Json.parseToJsonElement(destinations.toJson()).jsonObject

        assertEquals("ana@https://nc.example", root["account"]!!.jsonPrimitive.content)
        val board = root["boards"]!!.jsonArray[0].jsonObject
        assertEquals("0082c9", board["color"]!!.jsonPrimitive.content)
        val stack = board["stacks"]!!.jsonArray[0].jsonObject
        assertEquals(10, stack["id"]!!.jsonPrimitive.int)
        assertEquals("Fix tap", stack["cards"]!!.jsonArray[0].jsonObject["title"]!!.jsonPrimitive.content)
        assertEquals("Recipes", root["categories"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals("Recipes", root["notes"]!!.jsonArray[0].jsonObject["category"]!!.jsonPrimitive.content)
        assertEquals(1, root["folders"]!!.jsonArray[1].jsonObject["depth"]!!.jsonPrimitive.int)
    }

    @Test
    fun given_existingText_appendAddsBlankLineBetween() {
        assertEquals("Old text\n\nhttps://x.com", appendShared("Old text\n\n", "  https://x.com "))
    }

    @Test
    fun given_emptyExisting_appendIsJustTheAddition() {
        assertEquals("https://x.com", appendShared(null, "https://x.com"))
        assertEquals("https://x.com", appendShared("   ", "https://x.com"))
    }

    @Test
    fun given_emptyAddition_existingIsUnchanged() {
        assertEquals("Old", appendShared("Old", "  "))
    }
}
