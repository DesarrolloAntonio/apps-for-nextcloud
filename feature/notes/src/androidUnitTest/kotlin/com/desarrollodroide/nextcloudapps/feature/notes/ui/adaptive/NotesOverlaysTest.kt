package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Turning the device builds the screen again with what was saved. */
class NotesOverlaysTest {

    private fun turned(overlays: NotesOverlays): NotesOverlays {
        val saved = with(NotesOverlays.Saver) { SaverScope { true }.save(overlays) }
        return assertNotNull(NotesOverlays.Saver.restore(assertNotNull(saved)))
    }

    @Test
    fun `turning the device does not close what is open`() {
        val overlays = NotesOverlays(deletedNoteId = 3, categorizedNoteId = -4).apply {
            isDraftCategoryOpen = true
            areConflictsOpen = true
        }

        val turned = turned(overlays)

        assertEquals(3, turned.deletedNoteId)
        assertEquals(-4, turned.categorizedNoteId, "a note that has not been uploaded has a negative id")
        assertTrue(turned.isDraftCategoryOpen)
        assertTrue(turned.areConflictsOpen)
    }

    @Test
    fun `turning the device does not open anything either`() {
        val turned = turned(NotesOverlays())

        assertNull(turned.deletedNoteId)
        assertNull(turned.categorizedNoteId)
        assertEquals(false to false, turned.isDraftCategoryOpen to turned.areConflictsOpen)
    }
}
