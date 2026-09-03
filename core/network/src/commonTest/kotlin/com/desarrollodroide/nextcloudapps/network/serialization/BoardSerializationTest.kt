package com.desarrollodroide.nextcloudapps.network.serialization

import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BoardSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Test
    fun `deserialize complete board with all fields`() {
        val jsonString = TestData.BOARD_COMPLETE
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertEquals(1, board.id)
        assertEquals("Personal", board.title)
        assertEquals("0087C5", board.color)
        assertEquals(false, board.archived)
        assertEquals(0, board.deletedAt)
        assertEquals(1759491529, board.lastModified)
        assertEquals("f8cb613ff52a23c9fa800845e9af9a8a", board.etag)
        
        assertNotNull(board.owner)
        assertEquals("Marta", board.owner.primaryKey)
        assertEquals("Marta", board.owner.uid)
        assertEquals("Marta", board.owner.displayname)
        assertEquals(0, board.owner.type)
        
        assertNotNull(board.permissions)
        assertEquals(true, board.permissions.read)
        assertEquals(true, board.permissions.edit)
        assertEquals(true, board.permissions.manage)
        assertEquals(true, board.permissions.share)
        
        assertEquals(2, board.labels.size)
        assertEquals("Finalizado", board.labels[0].title)
        assertEquals("31CC7C", board.labels[0].color)
        assertEquals("Para revisar", board.labels[1].title)
        
        assertEquals(2, board.acl.size)
        assertEquals(4, board.acl[0].id)
        assertEquals("User1", board.acl[0].participant.uid)
        assertEquals(false, board.acl[0].permissionEdit)
        assertEquals(2, board.acl[1].id)
        assertEquals("admin", board.acl[1].participant.uid)
        assertEquals(true, board.acl[1].permissionEdit)
        
        assertEquals(2, board.users.size)
        assertEquals("Marta", board.users[0].uid)
        assertEquals("User1", board.users[1].uid)
        
        assertEquals(0, board.shared)
        
        assertEquals(2, board.stacks.size)
        assertEquals("Por hacer", board.stacks[0].title)
        assertEquals(1759474597, board.stacks[0].lastModified)
        assertEquals("Haciendo", board.stacks[1].title)
        
        assertTrue(board.activeSessions.isEmpty())
        
        assertNotNull(board.settings)
        assertEquals("all", board.settings.notifyDue)
        assertEquals(true, board.settings.calendar)
    }

    @Test
    fun `deserialize board with empty settings array`() {
        val jsonString = TestData.BOARD_WITH_EMPTY_SETTINGS
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertEquals(4, board.id)
        assertEquals("fffffff", board.title)
        
        assertNotNull(board.settings)
        assertEquals("off", board.settings.notifyDue)
        assertEquals(false, board.settings.calendar)
    }

    @Test
    fun `deserialize minimal board`() {
        val jsonString = TestData.BOARD_MINIMAL
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertEquals(25, board.id)
        assertEquals("Test10BB", board.title)
        assertTrue(board.labels.isEmpty())
        assertTrue(board.acl.isEmpty())
        assertTrue(board.stacks.isEmpty())
    }

    @Test
    fun `deserialize list of boards`() {
        val jsonString = TestData.BOARDS_LIST
        val boards = json.decodeFromString<List<BoardDTO>>(jsonString)

        assertEquals(3, boards.size)
        assertEquals("Personal", boards[0].title)
        assertEquals("fffffff", boards[1].title)
        assertEquals("Otro1234567", boards[2].title)
        
        assertEquals("all", boards[0].settings.notifyDue)
        assertEquals("off", boards[1].settings.notifyDue)
        assertEquals("assigned", boards[2].settings.notifyDue)
    }

    @Test
    fun `serialize and deserialize board roundtrip`() {
        val jsonString = TestData.BOARD_MINIMAL
        val board = json.decodeFromString<BoardDTO>(jsonString)
        
        val serialized = json.encodeToString(BoardDTO.serializer(), board)
        val deserialized = json.decodeFromString<BoardDTO>(serialized)

        assertEquals(board.id, deserialized.id)
        assertEquals(board.title, deserialized.title)
        assertEquals(board.color, deserialized.color)
        assertEquals(board.owner.uid, deserialized.owner.uid)
        assertEquals(board.settings.notifyDue, deserialized.settings.notifyDue)
        assertEquals(board.settings.calendar, deserialized.settings.calendar)
        assertEquals(board.etag, deserialized.etag)
    }

    @Test
    fun `deserialize board verifies all owner fields`() {
        val jsonString = TestData.BOARD_COMPLETE
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertEquals("Marta", board.owner.primaryKey)
        assertEquals("Marta", board.owner.uid)
        assertEquals("Marta", board.owner.displayname)
        assertEquals(0, board.owner.type)
    }

    @Test
    fun `deserialize board verifies all permission fields`() {
        val jsonString = TestData.BOARD_COMPLETE
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertEquals(true, board.permissions.read)
        assertEquals(true, board.permissions.edit)
        assertEquals(true, board.permissions.manage)
        assertEquals(true, board.permissions.share)
    }

    @Test
    fun `deserialize board verifies all ACL rule fields`() {
        val jsonString = TestData.BOARD_COMPLETE
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertTrue(board.acl.size >= 2)
        
        val userAcl = board.acl[0]
        assertEquals(4, userAcl.id)
        assertEquals("User1", userAcl.participant.primaryKey)
        assertEquals("User1", userAcl.participant.uid)
        assertEquals("user1", userAcl.participant.displayname)
        assertEquals(0, userAcl.participant.type)
        assertEquals(0, userAcl.type)
        assertEquals(1, userAcl.boardId)
        assertEquals(false, userAcl.permissionEdit)
        assertEquals(false, userAcl.permissionShare)
        assertEquals(false, userAcl.permissionManage)
        assertEquals(false, userAcl.owner)
        
        val adminAcl = board.acl[1]
        assertEquals(2, adminAcl.id)
        assertEquals("admin", adminAcl.participant.uid)
        assertEquals(true, adminAcl.permissionEdit)
    }

    @Test
    fun `deserialize board verifies all stack fields`() {
        val jsonString = TestData.BOARD_COMPLETE
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertTrue(board.stacks.size >= 2)
        
        val stack = board.stacks[0]
        assertEquals(1, stack.id)
        assertEquals("Por hacer", stack.title)
        assertEquals(1, stack.boardId)
        assertEquals(0, stack.deletedAt)
        assertEquals(1759474597, stack.lastModified)
        assertEquals(1, stack.order)
        assertEquals("a1aa0d4ecb90664f30c16776c2822a61", stack.etag)
    }

    @Test
    fun `deserialize board verifies all label fields`() {
        val jsonString = TestData.BOARD_COMPLETE
        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertTrue(board.labels.size >= 2)
        
        val label = board.labels[0]
        assertEquals(1, label.id)
        assertEquals("Finalizado", label.title)
        assertEquals("31CC7C", label.color)
        assertEquals(1, label.boardId)
        assertEquals(null, label.cardId)
    }

    // ── Propietario que ya no existe ────────────────────────────────────────────────────────────

    /**
     * Un tablero cuyo `owner` no resuelve a un usuario de verdad —se dio de baja, o alguien lo
     * traspasó a un uid inventado, que el endpoint de traspaso **no comprueba**— llega con `owner`
     * como **cadena** en vez de objeto.
     *
     * Sin el `OwnerDTOSerializer` en `BoardDTO`, ese único tablero reventaba la lista **entera**:
     * `getBoards` lanzaba `JsonDecodingException`, la app se quedaba con la caché vieja y no volvía
     * a ver ningún tablero nuevo (medido contra el NAS el 2026-09-03).
     */
    @Test
    fun `un tablero con el propietario dado de baja no revienta la lista`() {
        val jsonString = """
            [
              {
                "id": 16,
                "title": "Welcome to Nextcloud Deck!",
                "owner": "usuario_que_ya_no_existe",
                "color": "bf678b",
                "archived": false,
                "permissions": {"PERMISSION_READ": true, "PERMISSION_EDIT": true},
                "lastModified": 1788412916
              },
              {
                "id": 17,
                "title": "El de al lado",
                "owner": {"primaryKey": "ana", "uid": "ana", "displayname": "Ana", "type": 0},
                "color": "0082c9",
                "permissions": {"PERMISSION_READ": true},
                "lastModified": 1788412917
              }
            ]
        """.trimIndent()

        val boards = json.decodeFromString<List<BoardDTO>>(jsonString)

        assertEquals(2, boards.size, "el tablero roto no puede llevarse por delante a los demás")
        assertEquals("usuario_que_ya_no_existe", boards[0].owner.uid)
        assertEquals("ana", boards[1].owner.uid)
        assertTrue(boards[1].permissions.read)
    }

    @Test
    fun `el propietario en forma de objeto se sigue leyendo entero`() {
        // La pareja del anterior: aceptar la cadena no puede haber roto el camino normal, que es el
        // que trae el nombre para pintar.
        val jsonString = """
            {
              "id": 1,
              "title": "Normal",
              "owner": {"primaryKey": "ana", "uid": "ana", "displayname": "Ana Pérez", "type": 0},
              "color": "0082c9",
              "permissions": {"PERMISSION_READ": true},
              "lastModified": 1
            }
        """.trimIndent()

        val board = json.decodeFromString<BoardDTO>(jsonString)

        assertEquals("ana", board.owner.uid)
        assertEquals("Ana Pérez", board.owner.displayname)
        assertEquals(0, board.owner.type)
    }
}
