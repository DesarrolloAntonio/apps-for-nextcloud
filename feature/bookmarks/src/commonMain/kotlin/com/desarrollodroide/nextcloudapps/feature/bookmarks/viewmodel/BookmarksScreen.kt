package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the parts of [BookmarksViewModel] share: the state they change, the account and the notices. */
internal class BookmarksScreen(
    val scope: CoroutineScope,
    private val _state: MutableStateFlow<BookmarksUiState>
) {
    val state: BookmarksUiState get() = _state.value

    var account: NextcloudAccount? = null

    fun update(change: (BookmarksUiState) -> BookmarksUiState) = _state.update(change)

    /** Runs [action] with the account, or nothing if there is no session. */
    fun launch(action: suspend (NextcloudAccount) -> Unit) {
        val account = account ?: return
        scope.launch { action(account) }
    }

    fun tell(message: UiMessage) = tell(message.text())

    fun tell(text: UiText) = update { it.copy(snackbarMessage = text) }
}
