package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.testNote
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesRulesTest {

    /** What is on the device can still be used, whatever happens to the server. */
    @Test
    fun `the app is missing only when there is no note to show nor to write`() {
        val state = NotesUiState(error = UiMessage.APP_NOT_ON_SERVER.text())

        assertTrue(state.isAppMissing)
        assertFalse(state.copy(allNotes = listOf(testNote(id = 1))).isAppMissing)
        assertFalse(state.copy(isEditing = true).isAppMissing)
        assertFalse(state.copy(error = UiMessage.NOTES_NOT_LOADED.text()).isAppMissing)
    }

    @Test
    fun `each filter counts its own notes`() {
        val counts = countNotes(
            listOf(
                testNote(id = 1, category = "Work", favorite = true),
                testNote(id = 2, category = "Work"),
                testNote(id = 3, category = "Home"),
                testNote(id = 4, category = "", favorite = true),
                testNote(id = 5, category = "  ")
            )
        )

        assertEquals(
            NoteCounts(all = 5, favorites = 2, uncategorized = 2, byCategory = mapOf("Work" to 2, "Home" to 1)),
            counts
        )
    }

    @Test
    fun `without notes there is nothing to count`() {
        assertEquals(NoteCounts(), countNotes(emptyList()))
    }

    @Test
    fun `an empty list says why it is empty`() {
        assertEquals(EmptyNotesReason.NO_NOTES, NotesUiState().emptyReason)
        assertEquals(EmptyNotesReason.NO_CATEGORY_NOTES, NotesUiState(selectedCategory = "Work").emptyReason)
        assertEquals(EmptyNotesReason.NO_FAVORITES, NotesUiState(showFavoritesOnly = true).emptyReason)
    }

    @Test
    fun `a search without results says so inside a filter too`() {
        val searching = NotesUiState(searchQuery = "bread")

        assertEquals(EmptyNotesReason.NO_SEARCH_RESULTS, searching.emptyReason)
        assertEquals(EmptyNotesReason.NO_SEARCH_RESULTS, searching.copy(selectedCategory = "Work").emptyReason)
        assertEquals(EmptyNotesReason.NO_SEARCH_RESULTS, searching.copy(showFavoritesOnly = true).emptyReason)
        assertEquals(EmptyNotesReason.NO_NOTES, searching.copy(searchQuery = "  ").emptyReason)
    }

    @Test
    fun `all the notes and the ones without a category are not the same filter`() {
        val all = NotesUiState(selectedCategory = null)
        val uncategorized = NotesUiState(selectedCategory = "")

        assertTrue(all.isShowing(null))
        assertFalse(all.isShowing(""))
        assertTrue(uncategorized.isShowing(""))
        assertFalse(uncategorized.isShowing(null))
    }

    @Test
    fun `with the favorites no category is being shown`() {
        val favorites = NotesUiState(showFavoritesOnly = true)

        assertFalse(favorites.isShowing(null))
        assertFalse(favorites.isShowing("Work"))
    }

    @Test
    fun `the note in the editor does not depend on the row that is highlighted`() {
        val note = testNote(id = 7)
        val state = NotesUiState(allNotes = listOf(testNote(id = 1), note), isEditing = true, editingNoteId = 7)

        assertEquals(note, state.copy(selectedNote = null).editedNote)
        assertNull(state.copy(editingNoteId = null, selectedNote = note).editedNote, "a new note is not in the list")
    }

    @Test
    fun `a title or a body is enough to save`() {
        assertTrue(NotesUiState(editTitle = " ", editContent = "\n").isDraftBlank)
        assertFalse(NotesUiState(editTitle = "Title").isDraftBlank)
        assertFalse(NotesUiState(editContent = "Body").isDraftBlank)
    }
}
