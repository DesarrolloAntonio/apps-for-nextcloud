package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.because
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the parts of [NewsViewModel] share: the state they change, the account and how a failure is told. */
internal class NewsScreen(
    val scope: CoroutineScope,
    private val _state: MutableStateFlow<NewsUiState>
) {
    val state: NewsUiState get() = _state.value

    var account: NextcloudAccount? = null

    fun update(change: (NewsUiState) -> NewsUiState) = _state.update(change)

    /** Runs [action] with the account, or nothing if there is no session. */
    fun launch(action: suspend (NextcloudAccount) -> Unit) {
        val account = account ?: return
        scope.launch { action(account) }
    }

    fun tell(whatFailed: UiMessage, error: Throwable) = update { it.copy(error = whatFailed.because(error)) }
}
