package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft

/** What can be done with a trip and with what is in it. */
data class TripActions(
    // What is written goes with what it started from, so that it does not undo what has changed meanwhile.
    val onSaveTrip: (draft: TripDraft, before: TripDraft) -> Unit,
    val onNotesChange: (text: String, before: String) -> Unit,
    val onDayNoteChange: (date: String, note: String, before: String) -> Unit,
    val onDelete: () -> Unit,
    val onSaveStop: (draft: StopDraft, before: StopDraft) -> Unit,
    val onDeleteStop: (stopId: String) -> Unit,
    val onOrderStops: (stopIds: List<String>) -> Unit,
    val onAnswerSuggestion: (stopId: String, placeId: String, wasThere: Boolean) -> Unit,
    val onSaveAsPlace: (stopId: String) -> Unit,
    val onForgetPlace: (stopId: String) -> Unit,
    val onOpenPlace: (placeId: String) -> Unit,
    val onHidePhoto: (photoId: String, hidden: Boolean) -> Unit,
    val onMovePhoto: (photoId: String, stopId: String?) -> Unit,
    /** Null for the one that is chosen on its own. */
    val onSetCover: (photoId: String?) -> Unit,
    /** From where the ones of the trip came. */
    val onAddNewPhotos: () -> Unit,
    val onRereadPhotos: () -> Unit,
    val onExportGpx: () -> Unit,
    val onImportGpx: () -> Unit,
    val onMergeStops: (stopId: String, intoId: String) -> Unit,
    val onSplitStop: (stopId: String, fromPhotoId: String) -> Unit,
    val onDownload: () -> Unit,
    val onRemoveDownload: () -> Unit,
)
