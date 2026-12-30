package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.model.notes.Note

/** A tablet, for the previews of what is drawn differently on it. */
internal const val TABLET = "spec:width=1280dp,height=800dp,dpi=240"

/** What the previews of the panes show. */
internal val previewNotes = listOf(
    Note(1, "Monday meeting", "Review the backlog and close the release.", "Work", true, 1_756_000_000L),
    Note(2, "Shopping list", "Bread, coffee, and that fruit I can never remember.", "", false, 1_755_900_000L),
    Note(
        3, "",
        "Sometimes the first line IS the title, so the card has to cope with an empty one without leaving a weird gap.",
        "Personal", false, 1_755_800_000L
    ),
    Note(4, "Vacations", "Book the hotel", "Personal", true, 1_755_700_000L, readonly = true)
)

internal val previewState = NotesUiState(
    notes = previewNotes,
    allNotes = previewNotes,
    categories = listOf("Personal", "Recipes", "Work"),
    pendingNoteIds = setOf(2),
    pendingSyncCount = 1
)
