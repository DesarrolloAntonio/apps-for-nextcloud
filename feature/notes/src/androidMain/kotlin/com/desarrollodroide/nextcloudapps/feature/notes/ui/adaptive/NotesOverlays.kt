package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/** What is open over Notes. Ids and not notes: a note can change underneath, and its id survives turning the device. */
@Stable
internal class NotesOverlays(
    deletedNoteId: Int? = null,
    categorizedNoteId: Int? = null,
    isDraftCategoryOpen: Boolean = false,
    areConflictsOpen: Boolean = false
) {
    /** The one that is asked about before deleting it. */
    var deletedNoteId by mutableStateOf(deletedNoteId)

    /** The one whose category is changed from the list, without opening it. */
    var categorizedNoteId by mutableStateOf(categorizedNoteId)

    /** The category of the note in the editor: it changes the draft, and not the note. */
    var isDraftCategoryOpen by mutableStateOf(isDraftCategoryOpen)
    var areConflictsOpen by mutableStateOf(areConflictsOpen)

    companion object {
        val Saver = listSaver<NotesOverlays, Any?>(
            save = {
                listOf(it.deletedNoteId, it.categorizedNoteId, it.isDraftCategoryOpen, it.areConflictsOpen)
            },
            restore = { saved ->
                NotesOverlays(
                    deletedNoteId = saved[0] as Int?,
                    categorizedNoteId = saved[1] as Int?,
                    isDraftCategoryOpen = saved[2] as Boolean,
                    areConflictsOpen = saved[3] as Boolean
                )
            }
        )
    }
}
