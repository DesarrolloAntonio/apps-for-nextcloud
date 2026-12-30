package com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.ManageBillsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.BillFormUiState
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.toDraft
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The form of an expense, new or not. [open] starts it. */
class BillFormViewModel(
    private val manageBills: ManageBillsUseCase,
    private val sessionUseCase: SessionUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BillFormUiState())
    val uiState: StateFlow<BillFormUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var restored: Pair<CospendBillDraft, CospendBillDraft>? = null

    /**
     * Opens the expense with [billId], or a new one. What is being written is not lost when the screen is made again:
     * opening the same one does nothing.
     *
     * @param copyOf the expense that a new one starts as. It is from now, and not from when that one was.
     */
    fun open(projectId: String, billId: Long?, copyOf: Long? = null) {
        val state = _uiState.value
        if (loadJob != null && state.original.id == billId && state.savedId == null) return
        loadJob?.cancel()
        val writing = restored?.takeIf { it.second.id == billId }
        restored = null
        _uiState.value = BillFormUiState(
            draft = writing?.first ?: CospendBillDraft(),
            original = writing?.second ?: CospendBillDraft(id = billId)
        )
        var isStarted = writing != null
        loadJob = viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            combine(
                manageBills.observeProjects(account),
                manageBills.observeBills(account, projectId)
            ) { projects, bills ->
                projects.firstOrNull { it.id == projectId } to bills.firstOrNull { it.id == (billId ?: copyOf) }
            }.collect { (project, bill) ->
                // Only once: what arrives later from the server does not touch what is being written.
                val start = if (isStarted || project == null) null else startOf(project, billId, bill)
                if (start != null) isStarted = true
                _uiState.update { form ->
                    form.copy(
                        isReady = form.isReady || (isStarted && project != null),
                        project = project ?: form.project,
                        draft = start ?: form.draft,
                        original = start ?: form.original,
                        isGone = billId != null && isStarted && form.savedId == null && (bill == null || bill.isInBin)
                    )
                }
            }
        }
    }

    /** Null for one that has not been read. A new one is paid by the user, for everybody. */
    private fun startOf(project: CospendProject, billId: Long?, bill: CospendBill?): CospendBillDraft? {
        if (billId != null) return bill?.toDraft()
        if (bill != null) return bill.toDraft().copy(id = null, timestamp = null)
        val members = project.activeMembers
        val payer = members.firstOrNull { it.id == project.myMemberId } ?: members.firstOrNull()
        return CospendBillDraft(payerId = payer?.id, owerIds = members.map { it.id })
    }

    /** What was being written when the system closed the app, and what it started from. It goes before [open]. */
    fun restore(draft: CospendBillDraft, original: CospendBillDraft) {
        if (loadJob == null) restored = draft to original
    }

    fun edit(change: (CospendBillDraft) -> CospendBillDraft) =
        _uiState.update { it.copy(draft = change(it.draft), error = null) }

    /** For Swift, where the draft is edited whole. */
    fun setDraft(draft: CospendBillDraft) = edit { draft }

    fun toggleOwer(memberId: Long) = edit { draft ->
        draft.copy(owerIds = if (memberId in draft.owerIds) draft.owerIds - memberId else draft.owerIds + memberId)
    }

    fun save() {
        val state = _uiState.value
        val project = state.project ?: return
        // The screen takes a moment to go, and until then its button is there: a second tap would add another one.
        if (!state.canSave) return
        _uiState.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession()
            val result = if (account == null) null else withContext(NonCancellable) {
                // The one that was open does not exist any more: with what is written, it is another one.
                if (state.isGone) {
                    manageBills.save(account, project, state.draft.copy(id = null), insteadOf = state.original.id)
                } else {
                    manageBills.save(account, project, state.draft, state.original.takeIf { it.id != null })
                }
            }
            _uiState.update {
                it.copy(
                    isSaving = false,
                    savedId = result?.getOrNull(),
                    error = if (result == null) UiMessage.NOT_SIGNED_IN.text()
                        else result.exceptionOrNull()?.uiText(UiMessage.EXPENSE_NOT_SAVED)
                )
            }
        }
    }
}
