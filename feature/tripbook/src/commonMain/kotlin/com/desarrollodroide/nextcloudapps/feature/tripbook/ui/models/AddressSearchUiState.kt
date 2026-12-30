package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models

import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation

data class AddressSearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    /** What there is to choose from. Empty when nothing was found, and null while nothing has been looked for. */
    val found: List<FoundLocation>? = null,
    val error: UiText? = null,
)
