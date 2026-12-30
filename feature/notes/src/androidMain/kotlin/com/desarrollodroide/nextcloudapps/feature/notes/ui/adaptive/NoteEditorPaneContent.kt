package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditor
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditorActions
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState

/** The pane of the editor. Another note is another editor, also when it takes the place of the one that was open. */
@Composable
fun NoteEditorPaneContent(state: NotesUiState, actions: NoteEditorActions) {
    if (state.isEditing) {
        // Without this the scaffold takes the system back and leaves without telling the ViewModel, which is the one
        // that saves.
        BackHandler(onBack = actions.onClose)
        key(state.editorSession) { NoteEditor(state, actions) }
    } else {
        // Safety net for getting here without an editor (the state arrives a frame late, the note was deleted from
        // another device): a blank pane is indistinguishable from a broken app.
        EmptyNotesDetailPane()
    }
}
