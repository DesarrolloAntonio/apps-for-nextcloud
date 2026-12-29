package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripShareUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The public link of a trip. [open] starts it. */
class TripShareViewModel(
    private val online: TripbookOnlineUseCase,
    private val sessionUseCase: SessionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TripShareUiState())
    val uiState: StateFlow<TripShareUiState> = _uiState.asStateFlow()

    private var tripId = ""
    private var loadJob: Job? = null

    fun open(tripId: String) {
        this.tripId = tripId
        loadJob?.cancel()
        _uiState.value = TripShareUiState()
        loadJob = viewModelScope.launch {
            val result = online.share(tripId)
            _uiState.value = TripShareUiState(
                isLoading = false,
                isKnown = result.isSuccess,
                share = result.getOrNull(),
                error = result.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_ONLINE_FAILED)
            )
        }
    }

    /** Without the notes, which can be private: they are shown if the user says so. */
    fun createLink() = change(TripShare()) { account, trip -> online.saveShare(account, trip, TripShare()) }

    /** What the link shows. It is seen changed at once, and as it was if the server does not take it. */
    fun setOptions(share: TripShare) = change(share) { account, trip -> online.saveShare(account, trip, share) }

    /** Another address: whoever has the one of now can no longer see the trip. */
    fun renewLink() {
        val now = _uiState.value.share ?: return
        change(now) { account, trip -> online.renewShare(account, trip) }
    }

    fun stopSharing() = change(null) { account, trip -> online.stopSharing(account, trip).map { null } }

    private fun change(shown: TripShare?, block: suspend (NextcloudAccount, tripId: String) -> Result<TripShare?>) {
        if (_uiState.value.isSaving || !_uiState.value.isKnown) return
        val trip = tripId
        val before = _uiState.value.share
        _uiState.update { state ->
            // A link that is being made has no address yet.
            state.copy(isSaving = true, error = null, share = if (before != null && shown != null) shown else before)
        }
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession()
            // Closing the sheet is not changing one's mind: what was to be hidden would go on being public.
            val result = if (account == null) null else withContext(NonCancellable) { block(account, trip) }
            // The sheet can be open again meanwhile, about another trip.
            if (trip != tripId) return@launch
            _uiState.update {
                it.copy(
                    isSaving = false,
                    share = if (result?.isSuccess == true) result.getOrNull() else before,
                    error = if (result == null) UiMessage.NOT_SIGNED_IN.text()
                        else result.exceptionOrNull()?.failureText(UiMessage.TRIPBOOK_ONLINE_FAILED)
                )
            }
        }
    }
}
