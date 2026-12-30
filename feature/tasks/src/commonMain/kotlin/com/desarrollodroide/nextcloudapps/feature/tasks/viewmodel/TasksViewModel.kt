package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.GetTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTaskListsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.SyncTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.TasksPreferencesUseCase
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDraft
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskRow
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksFile
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSortBy
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksUiState
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.UndoOffer
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.ViewVisibility
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

class TasksViewModel(
    private val getTasksUseCase: GetTasksUseCase,
    private val syncTasksUseCase: SyncTasksUseCase,
    private val manageTaskListsUseCase: ManageTaskListsUseCase,
    private val manageTasksUseCase: ManageTasksUseCase,
    private val getAccount: suspend () -> NextcloudAccount?,
    private val preferences: TasksPreferencesUseCase,
    private val now: () -> TaskDate = ::deviceNow
) : ViewModel() {

    private val logger = Logger.withTag("TasksViewModel")

    private val _uiState = MutableStateFlow(
        TasksUiState(
            isLoading = true,
            now = now(),
            // One that was saved by a later version is not known here.
            sortBy = TasksSortBy.entries.firstOrNull { it.name == preferences.sortBy } ?: TasksSortBy.SMART,
            isSortReversed = preferences.isSortReversed,
            defaultListId = preferences.defaultListId,
            viewVisibility = preferences.views.mapNotNull { (name, visibility) ->
                val view = TasksView.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                ViewVisibility.entries.firstOrNull { it.name == visibility }?.let { view to it }
            }.toMap()
        )
    )
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    private var tasks: List<Task> = emptyList()
    private var openTaskId: Long? = null
    private var expanded: Map<Long, Boolean> = emptyMap()

    private var currentAccount: NextcloudAccount? = null

    /** Opening the screen and an early pull to refresh may ask for the session at once. */
    private val accountMutex = Mutex()
    private var syncJob: Job? = null
    private var uploadJob: Job? = null
    private var undoJob: Job? = null

    /** The list the last task was written in, if it was chosen: the next one probably goes there too. */
    private var chosenListId: Long? = null

    /** The one that has just been written, and is to be opened. */
    private var addedTaskId: Long? = null

    /** What the device already has is on the screen. Until then it is not known whether there is something to show. */
    private val isShown = CompletableDeferred<Unit>()

    init {
        sync(isRefresh = false)
        viewModelScope.launch {
            // They may come from an upload with no screen in front.
            syncTasksUseCase.notices.filter { it.isNotEmpty() }.collect { notices ->
                _uiState.update { it.copy(snackbarMessage = notices.singleOrNull() ?: UiText.Lines(notices)) }
                syncTasksUseCase.noticesShown(notices)
            }
        }
    }

    /** The active account. The first time, what the device already has starts to be shown. */
    private suspend fun ensureAccount(): NextcloudAccount? = accountMutex.withLock {
        currentAccount ?: getAccount()?.also { account ->
            currentAccount = account
            viewModelScope.launch {
                combine(getTasksUseCase.observeLists(account), getTasksUseCase.observeTasks(account), ::Pair)
                    .collect { (lists, all) ->
                        tasks = all
                        val open = _uiState.value.list.takeIf { _uiState.value.view == TasksView.LIST }
                        val tags = knownTags()
                        arrange {
                            it.copy(
                                lists = lists,
                                needsFirstList = it.needsFirstList && lists.isEmpty(),
                                tags = tags,
                                // With the last task of a tag, the way to stop filtering by it would go too.
                                tagFilter = it.tagFilter.intersect(tags.toSet())
                            )
                        }
                        if (open != null && lists.none { it.id == open.id }) {
                            _uiState.update { it.copy(snackbarMessage = UiMessage.TASK_LIST_GONE.text(open.name)) }
                        }
                        openAdded()
                        isShown.complete(Unit)
                    }
            }
            viewModelScope.launch {
                getTasksUseCase.observeProblems(account).collect { problems ->
                    _uiState.update { it.copy(problems = problems) }
                }
            }
            isShown.await()
        }
    }

    // ==================== What is shown ====================

    /** Applies [change] and works out again what is shown. */
    private fun arrange(change: (TasksUiState) -> TasksUiState = { it }) {
        _uiState.update { before ->
            val state = change(before).copy(now = now())
            val arrangement = arrangementOf(state)
            state.copy(
                sections = if (state.searchQuery.isBlank()) {
                    arrangement.sections(state.view, state.listId)
                } else {
                    arrangement.search(state.searchQuery.trim())
                },
                counts = arrangement.counts(),
                listCounts = arrangement.listCounts(),
                openTask = openTaskId?.let(arrangement::detail)
            )
        }
    }

    private fun arrangementOf(state: TasksUiState) = TasksArrangement(
        state.lists, tasks, state.now, state.sortBy, expanded, state.isSortReversed, state.tagFilter
    )

    /** @param listId for [TasksView.LIST]. */
    fun show(view: TasksView, listId: Long? = null) =
        arrange { it.copy(view = view, listId = listId, searchQuery = "") }

    fun search(query: String) = arrange { it.copy(searchQuery = query) }

    /** Another order begins as it is usual for it. */
    fun sortBy(sortBy: TasksSortBy) =
        arrange { it.sorted(sortBy, isReversed = it.sortBy == sortBy && it.isSortReversed) }

    fun setSortAscending(isAscending: Boolean) =
        arrange { it.sorted(it.sortBy, isReversed = isAscending != it.sortBy.startsAscending) }

    private fun TasksUiState.sorted(sortBy: TasksSortBy, isReversed: Boolean): TasksUiState {
        preferences.saveOrder(sortBy.name, isReversed)
        return copy(sortBy = sortBy, isSortReversed = isReversed)
    }

    /** @param tags none for not filtering. */
    fun filterBy(tags: Set<String>) = arrange { it.copy(tagFilter = tags) }

    fun setViewVisibility(view: TasksView, visibility: ViewVisibility) = arrange { state ->
        val views = state.viewVisibility + (view to visibility)
        preferences.views = views.entries.associate { it.key.name to it.value.name }
        state.copy(viewVisibility = views)
    }

    /** @param listId null for the last one that was written in. */
    fun setDefaultList(listId: Long?) {
        preferences.defaultListId = listId
        _uiState.update { it.copy(defaultListId = listId) }
    }

    /** It is of the task, so it is so wherever it is seen, unless it is of somebody who does not let it be changed. */
    fun setExpanded(taskId: Long, isExpanded: Boolean) {
        expanded = expanded + (taskId to isExpanded)
        arrange()
        val task = tasks.firstOrNull { it.id == taskId } ?: return
        if (task.hidesSubtasks == isExpanded && canChange(task)) {
            change { manageTasksUseCase.change(taskId, TaskChange.SubtasksHidden(!isExpanded)) }
        }
    }

    private fun canChange(task: Task) =
        _uiState.value.lists.firstOrNull { it.id == task.listId }?.allowsChanging(task) == true

    fun openTask(taskId: Long) {
        openTaskId = taskId
        arrange()
    }

    fun closeTask() {
        openTaskId = null
        arrange()
    }

    // ==================== Changing ====================

    /** What a new task has just because of where it is written: in "Today" it is for today, as on the web. */
    fun newDraft(parentId: Long? = null): TaskDraft {
        val state = _uiState.value
        val parent = parentId?.let { id -> tasks.firstOrNull { it.id == id } }
        val lists = state.writableLists
        val list = lists.firstOrNull { it.id == parent?.listId }
            ?: lists.firstOrNull { state.view == TasksView.LIST && it.id == state.listId }
            ?: lists.firstOrNull { it.id == state.defaultListId }
            ?: lists.firstOrNull { it.id == chosenListId }
            // One of somebody else is never taken for granted.
            ?: lists.firstOrNull { !it.isShared }
            ?: lists.firstOrNull()
        val isForToday = parent == null && (state.view == TasksView.TODAY || state.view == TasksView.WEEK)
        return TaskDraft(
            listId = list?.id,
            dates = TaskDates(due = TaskDate(now().epochDay).takeIf { isForToday }),
            priority = if (parent == null && state.view == TasksView.IMPORTANT) HIGHEST_PRIORITY else 0,
            parentId = parent?.id
        )
    }

    /** @param opens to go on writing in it: see [TasksUiState.taskToOpen]. */
    fun add(draft: TaskDraft, opens: Boolean = false) {
        val task = draft.toNewTask() ?: return
        if (draft.parentId == null) chosenListId = draft.listId
        change { account ->
            manageTasksUseCase.add(account, task).onSuccess { id ->
                draft.parentId?.let { unfold(it) }
                if (opens) {
                    addedTaskId = id
                    openAdded()
                }
            }
        }
    }

    /** One for each line of [draft], each inside of the one it goes under. */
    fun addEach(draft: TaskDraft) {
        val lines = draft.lines
        if (draft.parentId == null) chosenListId = draft.listId
        change { account ->
            val ids = mutableListOf<Long>()
            for (line in lines) {
                val parentId = line.parent?.let(ids::get) ?: draft.parentId
                val task = line.draft.copy(parentId = parentId).toNewTask() ?: continue
                ids += manageTasksUseCase.add(account, task).getOrElse { return@change Result.failure<Unit>(it) }
            }
            draft.parentId?.let { unfold(it) }
            Result.success(Unit)
        }
    }

    /** Inside one that is folded, what is new would not be seen. */
    private fun unfold(taskId: Long) {
        if (tasks.firstOrNull { it.id == taskId }?.hidesSubtasks == true) setExpanded(taskId, true)
        else expanded = expanded + (taskId to true)
    }

    /** Not before it is among the rest: until then there is nothing to show of it. */
    private fun openAdded() {
        val id = addedTaskId?.takeIf { id -> tasks.any { it.id == id } } ?: return
        addedTaskId = null
        _uiState.update { it.copy(taskToOpen = id) }
    }

    fun taskOpened() = _uiState.update { it.copy(taskToOpen = null) }

    /** @param from what it said when the user started to write: there may be a newer version by now. */
    fun rename(taskId: Long, title: String, from: String) =
        change { manageTasksUseCase.change(taskId, TaskChange.Title(title, from)) }

    /** @param from as in [rename]. */
    fun setNotes(taskId: Long, notes: String, from: String) =
        change { manageTasksUseCase.change(taskId, TaskChange.Notes(notes, from)) }

    /** @param from as in [rename]. */
    fun setDates(taskId: Long, dates: TaskDates, from: TaskDates) =
        change { manageTasksUseCase.change(taskId, TaskChange.Dates(dates, from)) }

    fun setPriority(taskId: Long, priority: Int) =
        change { manageTasksUseCase.change(taskId, TaskChange.Priority(priority)) }

    /** @param from as in [rename]. */
    fun setTags(taskId: Long, tags: List<String>, from: List<String>) =
        change { manageTasksUseCase.change(taskId, TaskChange.Tags(tags, from)) }

    /** With a star it is as important as it can be, and without it, not at all. */
    fun setImportant(taskId: Long, isImportant: Boolean) = setPriority(taskId, if (isImportant) HIGHEST_PRIORITY else 0)

    fun setLocation(taskId: Long, location: String) =
        change { manageTasksUseCase.change(taskId, TaskChange.Location(location)) }

    fun setUrl(taskId: Long, url: String) = change { manageTasksUseCase.change(taskId, TaskChange.Url(url)) }

    fun setPinned(taskId: Long, isPinned: Boolean) =
        change { manageTasksUseCase.change(taskId, TaskChange.Pinned(isPinned)) }

    fun setAccess(taskId: Long, access: TaskAccess) =
        change { manageTasksUseCase.change(taskId, TaskChange.Access(access)) }

    fun setCompletedAt(taskId: Long, date: TaskDate) =
        change { manageTasksUseCase.change(taskId, TaskChange.CompletedAt(date)) }

    /** @param repeat null for it not to repeat any more. */
    fun setRepeat(taskId: Long, repeat: TaskRepeat?) =
        change { manageTasksUseCase.change(taskId, TaskChange.Repeat(repeat)) }

    /** @param from as in [rename]. */
    fun setReminders(taskId: Long, reminders: List<TaskReminder>, from: List<TaskReminder>) =
        change { manageTasksUseCase.change(taskId, TaskChange.Reminders(reminders, from)) }

    fun setClosedSubtasksHidden(taskId: Long, isHidden: Boolean) =
        change { manageTasksUseCase.change(taskId, TaskChange.ClosedSubtasksHidden(isHidden)) }

    fun moveTo(taskId: Long, listId: Long) = change { manageTasksUseCase.move(taskId, listId) }

    /** @param parentId null to take it out of the one it is in. */
    fun nest(taskId: Long, parentId: Long?) = change {
        manageTasksUseCase.nest(taskId, parentId).onSuccess { parentId?.let(::unfold) }
    }

    fun titleOf(taskId: Long): String? = tasks.firstOrNull { it.id == taskId }?.title

    fun listOf(taskId: Long): Long? = tasks.firstOrNull { it.id == taskId }?.listId

    /** The tasks that [taskId] may go inside of, each one with how far in it is. */
    fun parentsFor(taskId: Long): List<TaskRow> = arrangementOf(_uiState.value).parentsFor(taskId)

    /** @param taskIds the ones that are together in the list, as they are seen after moving [taskId] among them. */
    fun putInPlace(taskId: Long, taskIds: List<Long>) {
        val ascending = if (_uiState.value.isSortReversed) taskIds.asReversed() else taskIds
        change { manageTasksUseCase.arrange(taskId, ascending) }
    }

    fun duplicate(taskId: Long) = change {
        manageTasksUseCase.duplicate(taskId).onSuccess {
            _uiState.update { it.copy(snackbarMessage = UiMessage.TASK_DUPLICATED.text()) }
        }
    }

    fun setStatus(taskId: Long, status: TaskStatus) = change {
        manageTasksUseCase.setStatus(taskId, status).onSuccess {
            val what = if (status == TaskStatus.COMPLETED) UiMessage.TASK_DONE else UiMessage.TASK_STATUS_CHANGED
            offerUndo(what.text(), it)
        }
    }

    fun setPercent(taskId: Long, percent: Int) = change {
        manageTasksUseCase.setPercent(taskId, percent).onSuccess {
            if (percent >= WHOLE) offerUndo(UiMessage.TASK_DONE.text(), it)
        }
    }

    fun setDone(taskId: Long, isDone: Boolean) = change {
        manageTasksUseCase.setDone(taskId, isDone).onSuccess {
            offerUndo((if (isDone) UiMessage.TASK_DONE else UiMessage.TASK_OPENED_AGAIN).text(), it)
        }
    }

    fun delete(taskId: Long) = change {
        manageTasksUseCase.delete(taskId).onSuccess { offerUndo(UiMessage.TASK_DELETED.text(), it) }
    }

    /** Every closed task of the list. */
    fun deleteClosed(listId: Long) = change {
        manageTasksUseCase.deleteClosed(listId).onSuccess { undo ->
            val count = (undo as? TaskUndo.Deletion)?.taskIds.orEmpty().size
            if (count > 0) offerUndo(UiMessage.TASKS_DELETED.count(count), undo)
        }
    }

    /** Makes a file with the task: see [TasksUiState.file]. */
    fun export(taskId: Long) {
        viewModelScope.launch {
            val title = tasks.firstOrNull { it.id == taskId }?.title.orEmpty()
            val result = manageTasksUseCase.export(taskId)
            result.exceptionOrNull()?.let { logger.e(it) { "Could not make the file of the task" } }
            _uiState.update {
                it.copy(
                    file = result.getOrNull()?.let { text -> TasksFile.of(title, text) },
                    snackbarMessage = result.exceptionOrNull()?.uiText(UiMessage.TASK_NOT_EXPORTED) ?: it.snackbarMessage
                )
            }
        }
    }

    fun fileKept() = _uiState.update { it.copy(file = null) }

    /** The time is counted here: a screen that is made again, as when it is turned, would start to count again. */
    private fun offerUndo(message: UiText, undo: TaskUndo) {
        val offer = UndoOffer(message, undo, next = (undo as? TaskUndo.Progress)?.next)
        _uiState.update { it.copy(undoOffer = offer) }
        undoJob?.cancel()
        undoJob = viewModelScope.launch {
            delay(UNDO_TIME)
            undoOver(offer)
        }
    }

    fun undo(offer: UndoOffer) {
        undoOver(offer)
        change { manageTasksUseCase.undo(offer.undo) }
    }

    /** There is no time to take it back any more. */
    fun undoOver(offer: UndoOffer) = _uiState.update { if (it.undoOffer == offer) it.copy(undoOffer = null) else it }

    fun answer(taskId: Long, answer: TaskAnswer) = change { manageTasksUseCase.answer(taskId, answer) }

    private fun knownTags(): List<String> =
        tasks.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    /** Makes a change on this device, which goes up a moment later: there may be another one right after. */
    private fun change(action: suspend (NextcloudAccount) -> Result<*>) {
        viewModelScope.launch {
            val account = ensureAccount()
            // What is written in a field is saved when its screen closes, and this scope may end right after.
            val failure = account?.let { withContext(NonCancellable) { action(it) } }?.exceptionOrNull()
            if (account == null || failure != null) {
                failure?.let { logger.e(it) { "Could not change the task" } }
                val why = failure?.uiText(UiMessage.TASK_NOT_CHANGED) ?: UiMessage.NOT_SIGNED_IN.text()
                _uiState.update { it.copy(snackbarMessage = why) }
                return@launch
            }
            uploadJob?.cancel()
            uploadJob = viewModelScope.launch {
                delay(UPLOAD_AFTER)
                // Without a connection it stays marked as not uploaded, and goes up when there is one.
                syncTasksUseCase.pushPending(account)
            }
        }
    }

    // ==================== Server ====================

    /**
     * The screen is in front again. What was for tomorrow may be for today now, and where this ViewModel outlives the
     * screen there may be news on the server too.
     */
    fun onScreenOpened() {
        arrange()
        if (syncJob?.isActive != true) sync(isRefresh = false)
    }

    fun refresh() = sync(isRefresh = true)

    private fun sync(isRefresh: Boolean) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = !isRefresh, isRefreshing = isRefresh, error = null) }
            val account = ensureAccount()
            if (account == null) {
                _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, error = UiMessage.NOT_SIGNED_IN.text())
                }
                return@launch
            }
            val result = syncTasksUseCase(account)
            result.exceptionOrNull()?.let { logger.e(it) { "Could not sync the tasks" } }
            _uiState.update { state ->
                val hasSomething = state.lists.isNotEmpty()
                val failure = result.exceptionOrNull()
                state.copy(
                    isLoading = false,
                    isRefreshing = false,
                    needsFirstList = failure == null && !hasSomething,
                    error = failure?.takeIf { !hasSomething }?.uiText(UiMessage.TASKS_NOT_LOADED),
                    snackbarMessage = if (failure != null && hasSomething) {
                        UiMessage.SHOWING_SAVED_TASKS.text()
                    } else {
                        state.snackbarMessage
                    }
                )
            }
        }
    }

    /**
     * It needs a connection. When it works, the list shows up in [TasksUiState.lists].
     *
     * @param list with the same id when it is tried again, so that it is not created twice.
     */
    fun createList(list: NewTaskList) {
        if (_uiState.value.isCreatingList) return
        _uiState.update { it.copy(isCreatingList = true, needsFirstList = false, createListError = null) }
        viewModelScope.launch {
            val account = ensureAccount()
            val result = if (account == null) null else manageTaskListsUseCase.createList(account, list)
            val failure = result?.exceptionOrNull()
            failure?.let { logger.e(it) { "Could not create the list" } }
            _uiState.update { state ->
                val why = if (result == null) {
                    UiMessage.NOT_SIGNED_IN.text()
                } else {
                    failure?.uiText(UiMessage.TASK_LIST_NOT_CREATED)
                }
                state.copy(
                    isCreatingList = false,
                    createListError = why,
                    // With no list there is nothing else on the screen: it is where the failure has to be told.
                    error = if (state.lists.isEmpty()) why else state.error
                )
            }
            if (result?.isSuccess == true) sync(isRefresh = false)
        }
    }

    fun clearCreateListError() = _uiState.update { it.copy(createListError = null) }

    fun clearSnackbar() = _uiState.update { it.copy(snackbarMessage = null) }

    private companion object {
        val UPLOAD_AFTER = 2.seconds

        /** The same as on the web. */
        val UNDO_TIME = 7.seconds
        const val HIGHEST_PRIORITY = 1
        const val WHOLE = 100
    }
}

@OptIn(ExperimentalTime::class)
private fun deviceNow(): TaskDate {
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    return TaskDate(now.date.toEpochDays(), now.hour * 60 + now.minute)
}
