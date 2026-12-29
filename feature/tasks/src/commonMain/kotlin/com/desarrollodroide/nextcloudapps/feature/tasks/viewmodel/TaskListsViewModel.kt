package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTaskListsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.SyncTasksUseCase
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskListsUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksFile
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TrashedItem
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** What is done with the lists themselves and with the trash bin. Their tasks are of [TasksViewModel]. */
class TaskListsViewModel(
    private val manageTaskListsUseCase: ManageTaskListsUseCase,
    private val syncTasksUseCase: SyncTasksUseCase,
    private val getAccount: suspend () -> NextcloudAccount?
) : ViewModel() {

    private val logger = Logger.withTag("TaskListsViewModel")

    private val _uiState = MutableStateFlow(TaskListsUiState())
    val uiState: StateFlow<TaskListsUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    /**
     * Asks the server for something, one thing at a time.
     *
     * @param then what to do with the answer. If it does something else, it is a part of the same.
     */
    private fun <T> ask(
        failure: UiMessage,
        action: suspend (NextcloudAccount) -> Result<T>,
        then: suspend (NextcloudAccount, T) -> Unit
    ) {
        if (_uiState.value.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val account = getAccount()
            val result = account?.let { action(it) }
            result?.onSuccess { then(account, it) }
            result?.exceptionOrNull()?.let { logger.e(it) { "Could not do it: $failure" } }
            val why = if (result == null) UiMessage.NOT_SIGNED_IN.text() else result.exceptionOrNull()?.uiText(failure)
            _uiState.update { it.copy(isBusy = false, error = why, done = if (why == null) it.done + 1 else it.done) }
        }
    }

    /** What is seen of the lists is here already; whatever came with it is on the server. */
    private fun bringNews(account: NextcloudAccount) {
        viewModelScope.launch { syncTasksUseCase(account) }
    }

    // ==================== A list ====================

    fun edit(listId: Long, name: String, color: String) = ask(
        UiMessage.TASK_LIST_NOT_CHANGED,
        action = { manageTaskListsUseCase.edit(listId, name, color) },
        then = { _, _ -> }
    )

    fun delete(listId: Long) = ask(
        UiMessage.TASK_LIST_NOT_DELETED,
        action = { manageTaskListsUseCase.delete(listId) },
        then = { account, _ -> bringNews(account) }
    )

    /** @param listIds every one of them, in their new order. */
    fun order(listIds: List<Long>) = ask(
        UiMessage.TASK_LISTS_NOT_ORDERED,
        action = { manageTaskListsUseCase.order(listIds) },
        then = { _, _ -> }
    )

    fun export(list: TaskList) = ask(
        UiMessage.TASK_NOT_EXPORTED,
        action = { manageTaskListsUseCase.export(list.id) },
        then = { _, text -> _uiState.update { it.copy(file = TasksFile.of(list.name, text)) } }
    )

    fun fileKept() = _uiState.update { it.copy(file = null) }

    fun copyAddress(listId: Long) = ask(
        UiMessage.TASK_LIST_NOT_CHANGED,
        action = { manageTaskListsUseCase.address(listId) },
        then = { _, address -> _uiState.update { it.copy(addressToCopy = address) } }
    )

    fun addressCopied() = _uiState.update { it.copy(addressToCopy = null) }

    /** Goes to that day of the calendar of the web. */
    fun openInCalendar(epochDay: Long) = ask(
        UiMessage.TASK_NO_CALENDAR,
        action = { manageTaskListsUseCase.calendarAddress(epochDay) },
        then = { _, address -> _uiState.update { it.copy(addressToOpen = address) } }
    )

    fun addressOpened() = _uiState.update { it.copy(addressToOpen = null) }

    // ==================== Sharing ====================

    fun openSharing(listId: Long) {
        _uiState.update { it.copy(sharees = null, people = emptyList(), isSearching = false) }
        ask(
            UiMessage.TASK_LIST_SHAREES_NOT_LOADED,
            action = { manageTaskListsUseCase.sharees(listId) },
            then = { _, sharees -> _uiState.update { it.copy(sharees = sharees) } }
        )
    }

    /** Not with each letter: the server is asked when the user stops writing. */
    fun findPeople(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(people = emptyList(), isSearching = false) }
            return
        }
        _uiState.update { it.copy(isSearching = true) }
        searchJob = viewModelScope.launch {
            delay(SEARCH_AFTER)
            val known = _uiState.value.sharees.orEmpty()
            val found = getAccount()?.let { manageTaskListsUseCase.findPeople(it, query, without = known) }
            found?.exceptionOrNull()?.let { logger.e(it) { "Could not look for people" } }
            _uiState.update { it.copy(people = found?.getOrNull().orEmpty(), isSearching = false) }
        }
    }

    fun share(listId: Long, sharee: ListSharee) = ask(
        UiMessage.TASK_LIST_NOT_SHARED,
        action = { manageTaskListsUseCase.share(listId, sharee) },
        then = { _, _ ->
            _uiState.update { state ->
                val others = state.sharees.orEmpty().filter { it.id != sharee.id }
                state.copy(
                    sharees = (others + sharee).sortedBy { it.name.lowercase() },
                    people = state.people.filter { it.id != sharee.id }
                )
            }
        }
    )

    fun stopSharing(listId: Long, sharee: ListSharee) = ask(
        UiMessage.TASK_LIST_NOT_SHARED,
        action = { manageTaskListsUseCase.stopSharing(listId, sharee) },
        then = { _, _ ->
            _uiState.update { state -> state.copy(sharees = state.sharees?.filter { it.id != sharee.id }) }
        }
    )

    // ==================== Trash bin ====================

    fun openTrash() {
        _uiState.update { it.copy(trash = null) }
        ask(UiMessage.TASKS_TRASH_NOT_LOADED, action = manageTaskListsUseCase::trash, then = { _, trash ->
            _uiState.update { it.copy(trash = trash) }
        })
    }

    /** What goes with it comes back too, so what is left is asked again. */
    fun restore(item: TrashedItem) = ask(
        UiMessage.TASKS_TRASH_NOT_CHANGED,
        action = { manageTaskListsUseCase.restore(it, item.id) },
        then = { account, _ ->
            val trash = manageTaskListsUseCase.trash(account).getOrNull()
            _uiState.update { state ->
                state.copy(
                    trash = trash ?: state.trash?.let { it.copy(items = it.items - item) },
                    snackbarMessage = UiMessage.TASK_RESTORED.text()
                )
            }
            bringNews(account)
        }
    )

    /** @param items all of them to empty it. */
    fun deleteForGood(items: List<TrashedItem>) = ask(
        UiMessage.TASKS_TRASH_NOT_CHANGED,
        action = { account ->
            manageTaskListsUseCase.deleteForGood(items.map { it.id }).onFailure {
                // Some of them may have gone before it failed.
                manageTaskListsUseCase.trash(account).onSuccess { left -> _uiState.update { it.copy(trash = left) } }
            }
        },
        then = { _, _ ->
            _uiState.update { state ->
                state.copy(trash = state.trash?.let { it.copy(items = it.items - items.toSet()) })
            }
        }
    )

    fun clearError() = _uiState.update { it.copy(error = null) }

    fun clearSnackbar() = _uiState.update { it.copy(snackbarMessage = null) }

    private companion object {
        val SEARCH_AFTER = 400.milliseconds
    }
}
