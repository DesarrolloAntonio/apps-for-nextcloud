package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models

import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.testFolder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FolderPermissionsTest {

    private val none = emptySet<Int>()

    @Test
    fun `the own folders can be changed and the ones of others only with write access`() {
        val own = testFolder(id = 1, userId = "alice")
        val foreign = testFolder(id = 2, userId = "bob")

        assertTrue(own.canBeChangedBy("alice", none))
        assertFalse(foreign.canBeChangedBy("alice", none))
        assertTrue(foreign.canBeChangedBy("alice", setOf(2)))
        // The server does not say whose the own ones are in every answer.
        assertTrue(testFolder(id = 3, userId = null).canBeChangedBy("alice", none))
    }

    @Test
    fun `while the user is not known a folder with an owner cannot be changed`() {
        assertFalse(testFolder(userId = "bob").canBeChangedBy(null, none))
        assertTrue(testFolder(userId = null).canBeChangedBy(null, none))
        assertTrue(testFolder(id = 2, userId = "bob").canBeChangedBy(null, setOf(2)))
    }

    @Test
    fun `subfolders can also be chosen as destination`() {
        val invoices = testFolder(id = 2, parentFolder = 1)
        val customers = testFolder(id = 3, parentFolder = 1, children = listOf(testFolder(id = 4, parentFolder = 3)))
        val tree = listOf(testFolder(id = 1, children = listOf(invoices, customers)), testFolder(id = 5))

        assertEquals(
            listOf(1 to 0, 2 to 1, 3 to 1, 4 to 2, 5 to 0),
            tree.destinationsFor("alice", none).map { it.folder.id to it.depth },
            "all of them, in the order of the tree and with their depth"
        )
    }

    @Test
    fun `a foreign folder without write access is not a destination nor is anything inside it`() {
        val inside = testFolder(id = 11, parentFolder = 10, userId = "alice")
        val foreign = listOf(testFolder(id = 10, userId = "bob", children = listOf(inside)))

        assertTrue(foreign.destinationsFor("alice", none).isEmpty())
        assertEquals(listOf(10, 11), foreign.destinationsFor("alice", setOf(10)).map { it.folder.id })
    }

    @Test
    fun `a folder cannot be moved into itself nor into anything inside it`() {
        val inside = testFolder(id = 2, parentFolder = 1, children = listOf(testFolder(id = 3, parentFolder = 2)))
        val tree = listOf(testFolder(id = 1, children = listOf(inside, testFolder(id = 4, parentFolder = 1))))

        assertEquals(
            listOf(1 to 0, 4 to 1),
            tree.destinationsFor("alice", none, excluded = setOf(2)).map { it.folder.id to it.depth }
        )
    }
}
