package com.desarrollodroide.nextcloudapps.feature.deck.ui.models

import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.says

/**
 * UI State for the board list screen
 */
data class DeckUiState(
    val boards: List<Board> = emptyList(),
    val selectedBoard: Board? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: UiText? = null,
    val searchQuery: String = "",
    val showArchived: Boolean = false,
    val searchedUsers: List<User> = emptyList(),
    val isSearchingUsers: Boolean = false
) {
    /** There is nothing to show because the server does not have the app. */
    val isAppMissing: Boolean
        get() = boards.isEmpty() && error.says(UiMessage.APP_NOT_ON_SERVER)
}
