package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El desplegable «Save to» de [CreateBookmarkDialog].
 */
class CreateBookmarkDialogFoldersTest {

    private val arbol = listOf(
        Folder(
            id = 1, title = "Trabajo", parentFolder = -1, userId = "alice",
            children = listOf(
                Folder(id = 2, title = "Facturas", parentFolder = 1, userId = "alice"),
                Folder(
                    id = 3, title = "Clientes", parentFolder = 1, userId = "alice",
                    children = listOf(Folder(id = 4, title = "Acme", parentFolder = 3, userId = "alice"))
                )
            )
        ),
        Folder(id = 5, title = "Personal", parentFolder = -1, userId = "alice")
    )

    @Test
    fun `las subcarpetas también se pueden elegir como destino`() {
        // QA-A3-05: `folders` es un árbol y el desplegable listaba sólo el primer nivel, así que
        // dentro de una subcarpeta el campo decía «No folder (root)» mientras el marcador se creaba
        // DENTRO de ella (medido leyendo el código el 2026-09-12).
        val lista = aplanarCarpetas(arbol, currentUserId = "alice", writableSharedFolders = emptySet())

        assertEquals(
            listOf(1, 2, 3, 4, 5),
            lista.map { it.carpeta.id },
            "tienen que salir todas, en orden de árbol"
        )
        assertEquals(2, lista.single { it.carpeta.id == 4 }.profundidad, "y sangradas por profundidad")
    }

    @Test
    fun `una carpeta ajena sin permiso de escritura no vale, ni lo que tiene dentro`() {
        // La pareja negativa: sin esto, «salen todas» pasaría igual con un código que ofreciera
        // carpetas donde el servidor va a rechazar la creación.
        val ajena = listOf(
            Folder(
                id = 10, title = "De Bob", parentFolder = -1, userId = "bob",
                children = listOf(Folder(id = 11, title = "Dentro de Bob", parentFolder = 10, userId = "bob"))
            )
        )

        val lista = aplanarCarpetas(ajena, currentUserId = "alice", writableSharedFolders = emptySet())

        assertTrue(lista.isEmpty())
    }

    @Test
    fun `una compartida CON escritura sí vale`() {
        val ajena = listOf(Folder(id = 10, title = "De Bob", parentFolder = -1, userId = "bob"))

        val lista = aplanarCarpetas(ajena, currentUserId = "alice", writableSharedFolders = setOf(10))

        assertEquals(listOf(10), lista.map { it.carpeta.id })
    }
}
