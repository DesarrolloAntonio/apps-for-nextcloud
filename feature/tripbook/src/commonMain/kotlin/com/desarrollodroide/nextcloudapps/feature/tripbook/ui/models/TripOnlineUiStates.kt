package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models

import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare

enum class ImportStep { ALBUMS, FOLDERS, IMMICH }

/** Choosing the photos of a trip among what the server has. */
data class TripImportUiState(
    /** Null while the user has not said where from. */
    val step: ImportStep? = null,
    val isLoading: Boolean = false,
    val error: UiText? = null,
    val albums: List<PhotoAlbum> = emptyList(),
    /** The folder that is open, by its path. Empty is the root. */
    val path: String = "",
    /** The one that is open, to be able to choose it. Null in the root, which is too much. */
    val folder: PhotoFolder? = null,
    val folders: List<PhotoFolder> = emptyList(),
    val immichAlbums: List<ImmichAlbum> = emptyList(),
    /** False when the user has not connected it, which is done in the web. */
    val isImmichConnected: Boolean = true,
    val isImporting: Boolean = false,
    /** The trip and what has gone into it, once it ends. */
    val result: Pair<String, PhotoImport>? = null,
)

data class TripShareUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    /** Whether the server has said if there is a link: making one without knowing it would change the one there is. */
    val isKnown: Boolean = false,
    /** Null while the trip has no link. */
    val share: TripShare? = null,
    val error: UiText? = null,
)
