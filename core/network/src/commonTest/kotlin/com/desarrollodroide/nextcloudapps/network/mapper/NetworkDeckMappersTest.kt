package com.desarrollodroide.nextcloudapps.network.mapper

import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.serialization.TestData
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for the Deck DTO→Domain network mappers. Until now only DTO *serialization* and
 * entity↔domain mappers were covered; the DTO→Domain network mappers (the whole board→stack→
 * label→acl→owner tree, plus edge coalescing) had no tests.
 *
 * The board-tree test reuses the rich [TestData.BOARD_COMPLETE] JSON to exercise the full nested
 * mapper graph in one pass; the LabelDTO tests pin the documented `boardId ?: 0` coalescing
 * (LabelDTO comes back without boardId from the /stacks/archived endpoint).
 */
class NetworkDeckMappersTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Test
    fun boardDto_toDomain_mapsTheWholeNestedTree() {
        val board = json.decodeFromString<BoardDTO>(TestData.BOARD_COMPLETE).toDomain()

        assertEquals(1, board.id)
        assertEquals("Personal", board.title)
        assertEquals("0087C5", board.color)
        assertEquals(false, board.archived)
        assertEquals(1759491529L, board.lastModified)

        // owner + permissions
        assertEquals("Marta", board.owner.uid)
        assertTrue(board.permissions.read)
        assertTrue(board.permissions.edit)
        assertTrue(board.permissions.manage)
        assertTrue(board.permissions.share)

        // labels
        assertEquals(2, board.labels.size)
        assertEquals("Finalizado", board.labels[0].title)
        assertEquals(1, board.labels[0].boardId)

        // acl
        assertEquals(2, board.acl.size)
        assertEquals(4, board.acl[0].id)
        assertEquals("User1", board.acl[0].participant.uid)
        assertEquals(false, board.acl[0].permissionEdit)
        assertEquals(true, board.acl[1].permissionEdit)

        // stacks + users + settings
        assertEquals(2, board.stacks.size)
        assertEquals("Por hacer", board.stacks[0].title)
        assertEquals(2, board.users.size)
        assertTrue(board.settings.calendar)
    }

    @Test
    fun labelDto_toDomain_nullBoardId_coalescesToZero() {
        // LabelDTO from /stacks/archived comes back without boardId.
        val label = LabelDTO(id = 1, title = "Done", color = "31CC7C", boardId = null).toDomain()

        assertEquals(0, label.boardId)
    }

    @Test
    fun labelDto_toDomain_presentBoardId_preserved() {
        val label = LabelDTO(id = 1, title = "Done", color = "31CC7C", boardId = 7).toDomain()

        assertEquals(7, label.boardId)
        assertEquals("Done", label.title)
        assertEquals("31CC7C", label.color)
        // The DTO carries no etag/lastModified — the mapper fills defaults.
        assertNull(label.etag)
    }
}
