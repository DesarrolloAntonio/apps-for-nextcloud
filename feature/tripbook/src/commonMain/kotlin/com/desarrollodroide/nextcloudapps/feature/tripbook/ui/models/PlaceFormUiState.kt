package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models

import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem

data class PlaceFormUiState(
    /** False until the place that is edited arrives from the database. */
    val isReady: Boolean = false,
    val draft: PlaceDraft = PlaceDraft(),
    /** What it opened with, to know whether there is something to lose. */
    val original: PlaceDraft = PlaceDraft(),
    val categories: List<PlaceCategory> = emptyList(),
    val collections: List<CollectionItem> = emptyList(),
    /** A tag that is being written. Saving takes it too: the user sees it there and does not know it is not one yet. */
    val tagText: String = "",
    /** The ones of the other places, to choose from. */
    val knownTags: List<String> = emptyList(),
    /** The places that may already be this one. Only of a new one, and only a warning. */
    val duplicates: List<PlaceItem> = emptyList(),
    /** Looking on the web for what there is of the place. */
    val isFillingIn: Boolean = false,
    /** Free photos of the place, which the server can bring. */
    val suggestions: List<PhotoSuggestion> = emptyList(),
    /** The ones that will be brought, by their address. */
    val chosenSuggestions: Set<String> = emptySet(),
    val isFindingLocations: Boolean = false,
    /** What was found for the address. Null while nobody has looked. */
    val locations: List<FoundLocation>? = null,
    val isSaving: Boolean = false,
    val error: UiText? = null,
    /** The place, once it is saved: the form closes. */
    val savedId: String? = null,
) {
    val isNew: Boolean get() = original.id == null
    val hasChanges: Boolean get() = draft != original || chosenSuggestions.isNotEmpty() || tagText.isNotBlank()

    /** Once it is saved there is nothing else to save. */
    val canSave: Boolean get() = isReady && !isSaving && savedId == null
    val photosToImport: List<PhotoSuggestion> get() = suggestions.filter { it.fullUrl in chosenSuggestions }
}
