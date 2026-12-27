package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.adaptive

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class BookmarksDialogTest {

    private fun BookmarksDialog.savedAndRestored(): Any {
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(this) }.toByteArray()
        return ObjectInputStream(ByteArrayInputStream(bytes)).readObject()
    }

    @Test
    fun `the open dialog is still the same one when the Activity is recreated`() {
        val dialogs = listOf(
            BookmarksDialog.New,
            BookmarksDialog.Edit(bookmarkId = -5),
            BookmarksDialog.DeleteTag("a,b"),
            BookmarksDialog.DeleteSelection
        )

        assertEquals<List<Any>>(dialogs, dialogs.map { it.savedAndRestored() })
    }
}
