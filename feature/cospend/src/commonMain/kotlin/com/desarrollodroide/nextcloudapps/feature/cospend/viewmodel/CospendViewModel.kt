package com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.ManageBillsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.SyncCospendUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.CospendUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/**
 * The projects of the account and the expenses of the one that is open. Everything on screen comes from the database:
 * the network only writes there, and so do the changes of the user, which go up a moment later.
 */
class CospendViewModel(
    private val manageBills: ManageBillsUseCase,
    private val syncCospend: SyncCospendUseCase,
    private val sessionUseCase: SessionUseCase,
    private val clock: TimeSource = TimeSource.Monotonic,
) : ViewModel() {

    private val logger = Logger.withTag("CospendViewModel")

    private val _uiState = MutableStateFlow(CospendUiState())
    val uiState: StateFlow<CospendUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private val accountMutex = Mutex()
    private var syncJob: Job? = null
    private var syncedAt = clock.markNow()
    private var uploadJob: Job? = null
    private var billsJob: Job? = null
    private var binJob: Job? = null

    /** Done once what is saved has been read: until then nobody knows whether there is something to show. */
    private val projectsRead = CompletableDeferred<Unit>()

    init {
        sync(isRefresh = false)
    }

    // ==================== Session and sync ====================

    /** The account, watching its data from the first time. */
    private suspend fun ensureAccount(): NextcloudAccount? = accountMutex.withLock {
        currentAccount?.let { return@withLock it }
        val account = sessionUseCase.getCurrentSession() ?: return@withLock null
        currentAccount = account
        observe(account)
        account
    }

    private fun observe(account: NextcloudAccount) {
        viewModelScope.launch {
            manageBills.observeProjects(account).collect { projects ->
                _uiState.update {
                    it.copy(projects = projects, isRead = true, isLoading = it.isLoading && projects.isEmpty())
                }
                projectsRead.complete(Unit)
            }
        }
        viewModelScope.launch {
            syncCospend.observePendingCount(account).collect { count ->
                _uiState.update { it.copy(pendingCount = count) }
            }
        }
        viewModelScope.launch {
            syncCospend.observeAttention(account).collect { list -> _uiState.update { it.copy(attention = list) } }
        }
    }

    /**
     * A screen comes to the front. The app can have been away for hours, but it can also be the user going from one
     * screen to another: the server adds up every expense of every project each time, so it is not asked for that.
     */
    fun onScreenOpened() {
        if (syncJob?.isActive != true && syncedAt.elapsedNow() > STALE_AFTER) sync(isRefresh = false)
    }

    fun refresh() = sync(isRefresh = true)

    private fun sync(isRefresh: Boolean) {
        syncedAt = clock.markNow()
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isRefreshing = isRefresh, isLoading = !isRefresh && it.projects.isEmpty(), error = null)
            }
            val account = ensureAccount() ?: run {
                val error = UiMessage.NOT_SIGNED_IN.text()
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, error = error) }
                return@launch
            }
            syncCospend(account).onSuccess { availability ->
                projectsRead.await()
                _uiState.update { it.copy(availability = availability, isLoading = false, isRefreshing = false) }
            }.onFailure { error ->
                logger.w(error) { "Cospend was not synced" }
                projectsRead.await()
                _uiState.update {
                    val hasSaved = it.projects.isNotEmpty()
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (hasSaved) null else error.uiText(UiMessage.COSPEND_NOT_SYNCED),
                        snackbarMessage = if (hasSaved) error.withSavedText() else it.snackbarMessage
                    )
                }
            }
        }
    }

    /** Only what did not get to the server is about the connection. */
    private fun Throwable.withSavedText(): UiText =
        if (uiText() == UiMessage.SERVER_NOT_REACHED.text()) UiMessage.SHOWING_SAVED_EXPENSES.text()
        else uiText(UiMessage.COSPEND_NOT_SYNCED)

    /**
     * What has just been changed goes up a moment later, so that several changes in a row go together. Without a
     * connection it says nothing: the change is saved, and it goes up when there is one.
     */
    private fun uploadSoon(account: NextcloudAccount) {
        uploadJob?.cancel()
        uploadJob = viewModelScope.launch {
            delay(UPLOAD_DELAY_MS)
            // The request that has gone out is not cut by the next change.
            withContext(NonCancellable) {
                syncCospend.push(account).onFailure { logger.d { "Left for later: ${it.message}" } }
            }
        }
    }

    // ==================== The open project ====================

    /** The project whose expenses are shown. Opening the one that is open does nothing. */
    fun openProject(projectId: String) {
        if (_uiState.value.openProjectId == projectId) return
        _uiState.update {
            it.copy(openProjectId = projectId, bills = null, bin = emptyList(), isBinLoading = false, binError = null)
        }
        billsJob?.cancel()
        binJob?.cancel()
        billsJob = viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            manageBills.observeBills(account, projectId).collect { all ->
                val (bin, bills) = all.partition { it.isInBin }
                _uiState.update { it.copy(bills = bills, bin = bin) }
            }
        }
    }

    /** The form saves on its own: this takes what it saved up to the server. */
    fun billSaved() {
        currentAccount?.let(::uploadSoon)
    }

    fun moveToBin(billId: Long) = change(UiMessage.EXPENSE_IN_BIN) { manageBills.moveToBin(it, billId) }

    fun putBack(billId: Long) = change { manageBills.putBack(it, billId) }

    /** Leaving the screen does not cancel a change halfway: it only writes on the device. */
    private fun change(done: UiMessage? = null, block: suspend (NextcloudAccount) -> Result<Unit>) {
        viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            withContext(NonCancellable) { block(account) }.onSuccess {
                if (done != null) _uiState.update { it.copy(snackbarMessage = done.text()) }
                uploadSoon(account)
            }.onFailure { error ->
                _uiState.update { it.copy(snackbarMessage = error.uiText(UiMessage.EXPENSE_NOT_SAVED)) }
            }
        }
    }

    // ==================== The bin ====================

    /** The bin is on screen. The server does not tell when it changes, so it is asked for each time. */
    fun binOpened() {
        val projectId = _uiState.value.openProjectId ?: return
        binJob?.cancel()
        _uiState.update { it.copy(isBinLoading = true, binError = null) }
        binJob = viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            val result = syncCospend.refreshBin(account, projectId)
            _uiState.update {
                it.copy(isBinLoading = false, binError = result.exceptionOrNull()?.uiText(UiMessage.BIN_NOT_LOADED))
            }
        }
    }

    fun deleteForGood(billId: Long) = onServer(UiMessage.EXPENSE_NOT_DELETED) { account, projectId ->
        syncCospend.deleteForGood(account, projectId, billId)
    }

    fun emptyBin() = onServer(UiMessage.BIN_NOT_EMPTIED) { account, projectId ->
        syncCospend.emptyBin(account, projectId)
    }

    /** What only the server does, with the user waiting. One at a time. */
    private fun onServer(failure: UiMessage, block: suspend (NextcloudAccount, String) -> Result<Unit>) {
        val projectId = _uiState.value.openProjectId ?: return
        if (_uiState.value.isWorking) return
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val result = ensureAccount()?.let { account -> withContext(NonCancellable) { block(account, projectId) } }
            _uiState.update {
                val error = result?.exceptionOrNull()?.uiText(failure)
                it.copy(isWorking = false, snackbarMessage = error ?: it.snackbarMessage)
            }
        }
    }

    // ==================== What needs the user ====================

    fun answer(attention: CospendAttention, answer: CospendAnswer) {
        viewModelScope.launch {
            val account = ensureAccount() ?: return@launch
            _uiState.update { it.copy(answeringRef = attention.ref, answerError = null) }
            val result = withContext(NonCancellable) { syncCospend.answer(account, attention, answer) }
            _uiState.update {
                val error = result.exceptionOrNull()?.uiText(UiMessage.EXPENSE_NOT_SAVED)
                it.copy(answeringRef = null, answerError = error)
            }
            if (result.isSuccess) uploadSoon(account)
        }
    }

    fun snackbarShown() = _uiState.update { it.copy(snackbarMessage = null) }

    private companion object {
        const val UPLOAD_DELAY_MS = 2_000L
        val STALE_AFTER = 5.minutes
    }
}
