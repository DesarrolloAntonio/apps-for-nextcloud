package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The "Save to" dropdown of [CreateBookmarkDialog].
 */
class CreateBookmarkDialogFoldersTest {

    private val tree = listOf(
        Folder(
            id = 1, title = "Work", parentFolder = -1, userId = "alice",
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
    fun `subfolders can also be chosen as destination`() {
        // `folders` is a tree and the dropdown used to list only the first level, so inside a
        // subfolder the field said "No folder (root)" while the bookmark was created INSIDE it.
        val list = flattenFolders(tree, currentUserId = "alice", writableSharedFolders = emptySet())

        assertEquals(
            listOf(1, 2, 3, 4, 5),
            list.map { it.folder.id },
            "all of them must appear, in tree order"
        )
        assertEquals(2, list.single { it.folder.id == 4 }.depth, "and indented by depth")
    }

    @Test
    fun `a foreign folder without write permission is not valid nor is anything inside it`() {
        // The negative counterpart: without it, "all of them appear" would pass with code that offered
        // folders where the server is going to reject the creation.
        val foreign = listOf(
            Folder(
                id = 10, title = "Bob's", parentFolder = -1, userId = "bob",
                children = listOf(Folder(id = 11, title = "Inside Bob's", parentFolder = 10, userId = "bob"))
            )
        )

        val list = flattenFolders(foreign, currentUserId = "alice", writableSharedFolders = emptySet())

        assertTrue(list.isEmpty())
    }

    @Test
    fun `a shared folder WITH write permission is valid`() {
        val foreign = listOf(Folder(id = 10, title = "Bob's", parentFolder = -1, userId = "bob"))

        val list = flattenFolders(foreign, currentUserId = "alice", writableSharedFolders = setOf(10))

        assertEquals(listOf(10), list.map { it.folder.id })
    }
}
