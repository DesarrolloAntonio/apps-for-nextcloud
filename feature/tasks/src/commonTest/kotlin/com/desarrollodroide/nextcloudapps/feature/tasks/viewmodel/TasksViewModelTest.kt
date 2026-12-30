package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TaskListsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tasks.TasksRepository
import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.GetTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTaskListsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.SyncTasksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.TasksPreferencesUseCase
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TaskDraft
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksFile
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksSortBy
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksView
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.ViewVisibility
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.NewTask
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import com.desarrollodroide.nextcloudapps.model.tasks.Task
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskAnswer
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import com.desarrollodroide.nextcloudapps.model.tasks.TaskUndo
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private var account: NextcloudAccount? =
        NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private var today = 100L

    private class FakeRepository : TasksRepository, TaskListsRepository by NoLists {
        val lists = MutableStateFlow<List<TaskList>>(emptyList())
        val tasks = MutableStateFlow<List<Task>>(emptyList())
        val created = mutableListOf<String>()
        var createResult: Result<Unit> = Result.success(Unit)

        override fun observeLists(account: NextcloudAccount) = lists
        override fun observeTasks(account: NextcloudAccount) = tasks
        override suspend fun createList(account: NextcloudAccount, list: NewTaskList): Result<Unit> {
            created += list.name
            return createResult
        }

        val problems = MutableStateFlow<List<TaskProblem>>(emptyList())
        /** What was asked for, in order. */
        val changes = mutableListOf<Any>()
        var failure: Exception? = null
        var next: TaskDate? = null

        override fun observeProblems(account: NextcloudAccount) = problems

        var before: suspend () -> Unit = {}

        private suspend fun <T> did(change: Any, result: T): Result<T> {
            before()
            failure?.let { return Result.failure(it) }
            changes += change
            return Result.success(result)
        }

        private var lastId = 76L
        override suspend fun addTask(account: NextcloudAccount, task: NewTask) = did(task, ++lastId)
        override suspend fun changeTask(taskId: Long, change: TaskChange) = did(taskId to change, Unit)
        override suspend fun setDone(taskId: Long, isDone: Boolean) =
            did("done $taskId $isDone", TaskUndo.Progress(emptyList(), next))
        override suspend fun setStatus(taskId: Long, status: TaskStatus) =
            did("status $taskId $status", TaskUndo.Progress(emptyList()))
        override suspend fun setPercent(taskId: Long, percent: Int) =
            did("percent $taskId $percent", TaskUndo.Progress(emptyList()))
        override suspend fun duplicateTask(taskId: Long) = did("duplicate $taskId", 78L)
        override suspend fun nestTask(taskId: Long, parentId: Long?) = did("nest $taskId $parentId", Unit)
        override suspend fun arrangeTasks(taskId: Long, taskIds: List<Long>) = did("place $taskId $taskIds", Unit)
        override suspend fun deleteClosed(listId: Long) =
            did("delete closed $listId", TaskUndo.Deletion(listOf(1, 2)))
        override suspend fun exportTask(taskId: Long) = did("export $taskId", "BEGIN:VCALENDAR")
        override suspend fun moveTask(taskId: Long, listId: Long) = did("move $taskId $listId", Unit)
        override suspend fun deleteTask(taskId: Long) = did("delete $taskId", TaskUndo.Deletion(listOf(taskId)))
        override suspend fun undo(undo: TaskUndo) = did(undo, Unit)
        override suspend fun answer(taskId: Long, answer: TaskAnswer) = did(taskId to answer, Unit)
    }

    private val repository = FakeRepository()
    private val preferences = FakePreferences()
    private var syncs = 0
    private var onSync: suspend () -> Result<Unit> = { Result.success(Unit) }
    private var uploads = 0
    private val notices = MutableStateFlow<List<UiText>>(emptyList())

    private fun viewModel() = TasksViewModel(
        getTasksUseCase = GetTasksUseCase(repository),
        syncTasksUseCase = SyncTasksUseCase(object : TasksSyncManagerContract {
            override suspend fun sync(account: NextcloudAccount): Result<Unit> { syncs++; return onSync() }
            override suspend fun pushPending(account: NextcloudAccount) = Result.success(1).also { uploads++ }
            override suspend fun forget() = Unit
            override val notices = this@TasksViewModelTest.notices
            override fun noticesShown(shown: List<UiText>) { notices.value -= shown }
            override fun observePendingSyncCount(account: NextcloudAccount) = MutableStateFlow(0)
            override fun observeUploadCount(account: NextcloudAccount) = MutableStateFlow(0)
        }),
        manageTaskListsUseCase = ManageTaskListsUseCase(repository),
        manageTasksUseCase = ManageTasksUseCase(repository),
        getAccount = { account },
        preferences = TasksPreferencesUseCase(preferences),
        now = { TaskDate(today, 0) }
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    private fun fill() {
        repository.lists.value = listOf(TaskList(1, "Home"), TaskList(2, "Lab"))
        repository.tasks.value = listOf(
            Task(1, 1, "a", "for today", due = TaskDate(100)),
            Task(2, 1, "b", "for tomorrow", due = TaskDate(101)),
            Task(3, 2, "c", "in the lab"),
            Task(4, 2, "d", "inside", parentUid = "c")
        )
    }

    private fun TasksViewModel.titles() = uiState.value.sections.flatMap { it.rows }.map { it.task.title }

    @Test
    fun `it opens on today with what the device has while the server answers`() = test {
        fill()
        val answer = CompletableDeferred<Result<Unit>>()
        onSync = { answer.await() }
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoading)

        advanceUntilIdle()

        assertEquals(TasksView.TODAY, viewModel.uiState.value.view)
        assertEquals(listOf("for today"), viewModel.titles())
        assertTrue(viewModel.uiState.value.isLoading)

        answer.complete(Result.success(Unit))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `it goes from one view to another`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.show(TasksView.LIST, listId = 2)

        assertEquals(listOf("in the lab", "inside"), viewModel.titles())
        assertEquals("Lab", viewModel.uiState.value.list?.name)

        viewModel.setExpanded(3, false)
        assertEquals(listOf("in the lab"), viewModel.titles())
    }

    @Test
    fun `searching looks everywhere and changing view stops it`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.search("LAB")
        assertEquals(listOf("in the lab", "inside"), viewModel.titles())

        viewModel.search("  ")
        assertEquals(listOf("for today"), viewModel.titles())

        viewModel.search("lab")
        viewModel.show(TasksView.ALL)
        assertEquals("", viewModel.uiState.value.searchQuery)
        assertEquals(4, viewModel.titles().size)
    }

    @Test
    fun `the open task follows what changes and goes when it is deleted`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.openTask(3)
        assertEquals(listOf("inside"), viewModel.uiState.value.openTask?.subtasks?.map { it.task.title })

        repository.tasks.value = repository.tasks.value.map { if (it.id == 3L) it.copy(title = "renamed") else it }
        advanceUntilIdle()
        assertEquals("renamed", viewModel.uiState.value.openTask?.task?.title)

        repository.tasks.value = emptyList()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.openTask)
    }

    @Test
    fun `without a connection it shows what there is and says so`() = test {
        fill()
        onSync = { Result.failure(RuntimeException("Unable to resolve host")) }

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(listOf("for today"), viewModel.titles())
        assertNull(viewModel.uiState.value.error)
        assertEquals(UiMessage.SHOWING_SAVED_TASKS.text(), viewModel.uiState.value.snackbarMessage)
        viewModel.clearSnackbar()
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `the first time without a connection it is an error and no list is asked for`() = test {
        onSync = { Result.failure(HttpException(503, "Failed to read the tasks: 503 Service Unavailable")) }

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(UiMessage.WITH_REASON, assertNotNull(viewModel.uiState.value.error as? UiText.Of).message)
        assertFalse(viewModel.uiState.value.needsFirstList)
    }

    @Test
    fun `a server without lists needs the first one and gets it once`() = test {
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.needsFirstList)

        viewModel.createList(NewTaskList("1", "Tasks", "#1D4E4A"))
        viewModel.createList(NewTaskList("1", "Tasks", "#1D4E4A"))
        onSync = { repository.lists.value = listOf(TaskList(1, "Tasks")); Result.success(Unit) }
        advanceUntilIdle()

        assertEquals(listOf("Tasks"), repository.created)
        assertEquals(2, syncs)
        assertFalse(viewModel.uiState.value.needsFirstList)
        assertEquals(listOf("Tasks"), viewModel.uiState.value.lists.map { it.name })
    }

    @Test
    fun `a first list that cannot be created is not tried again by itself`() = test {
        repository.createResult = Result.failure(HttpException(403, "Failed to create the list: 403 Forbidden"))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.createList(NewTaskList("1", "Tasks", "#1D4E4A"))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.needsFirstList)
        assertNotNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isCreatingList)
    }

    @Test
    fun `a list without a name is not created`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.createList(NewTaskList("1", "   ", "#1D4E4A"))
        advanceUntilIdle()

        assertEquals(emptyList(), repository.created)
        assertEquals(UiMessage.TASK_LIST_NAME_EMPTY.text(), viewModel.uiState.value.createListError)
        // The tasks are still there: the failure is told where the name is written.
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `coming back another day what was for tomorrow is for today`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        today = 101
        viewModel.onScreenOpened()
        advanceUntilIdle()

        assertEquals(listOf("for today", "for tomorrow"), viewModel.titles())
        assertEquals(2, syncs)
    }

    @Test
    fun `coming back while it is syncing does not start again`() = test {
        fill()
        onSync = { CompletableDeferred<Result<Unit>>().await() }
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onScreenOpened()
        advanceUntilIdle()

        assertEquals(1, syncs)
    }

    @Test
    fun `without a session it says so`() = test {
        account = null

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel.uiState.value.error)
        assertEquals(0, syncs)
    }

    // ==================== Changing ====================

    @Test
    fun `a new task takes what it has from where it is written`() = test {
        repository.lists.value = listOf(
            TaskList(1, "Theirs", ownerName = "Luis"), TaskList(2, "Locked", canWrite = false), TaskList(3, "Mine"),
            TaskList(4, "Mine too")
        )
        repository.tasks.value = listOf(Task(9, 4, "p", "parent"))
        val viewModel = viewModel()
        advanceUntilIdle()
        val today = TaskDates(due = TaskDate(100))

        assertEquals(TaskDraft(listId = 3, dates = today), viewModel.newDraft())
        viewModel.show(TasksView.WEEK)
        assertEquals(TaskDraft(listId = 3, dates = today), viewModel.newDraft())
        viewModel.show(TasksView.IMPORTANT)
        assertEquals(TaskDraft(listId = 3, priority = 1), viewModel.newDraft())
        viewModel.show(TasksView.LIST, 1)
        assertEquals(TaskDraft(listId = 1), viewModel.newDraft())
        viewModel.show(TasksView.LIST, 2)
        assertEquals(TaskDraft(listId = 3), viewModel.newDraft())
        viewModel.show(TasksView.TODAY)
        assertEquals(TaskDraft(listId = 4, parentId = 9), viewModel.newDraft(parentId = 9))
    }

    @Test
    fun `the next task goes to the list that was chosen`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.add(viewModel.newDraft().copy(text = "x", listId = 2))
        advanceUntilIdle()

        assertEquals(2, viewModel.newDraft().listId)
    }

    @Test
    fun `the words that start with a sign are tags`() {
        fun read(text: String) = TaskDraft(text).let { it.title to it.tags }

        assertEquals("Buy olive oil" to listOf("dinner"), read("Buy olive oil #dinner"))
        assertEquals("Buy oil" to listOf("a", "b"), read("#a Buy #b oil #a"))
        assertEquals("Learn C# and a#b" to emptyList(), read(" Learn C# and a#b "))
        assertEquals("milk eggs" to listOf("milk", "eggs"), read("#milk #eggs"))
        assertFalse(TaskDraft(" ", listId = 1).isReady)
        assertFalse(TaskDraft("a").isReady)
        assertTrue(TaskDraft("#a", listId = 1).isReady)
    }

    @Test
    fun `a new task can be opened to go on writing`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.add(TaskDraft("Milk #shop", listId = 1, priority = 5, parentId = 1), opens = true)
        advanceUntilIdle()

        assertEquals(
            listOf<Any>(NewTask(1, "Milk", priority = 5, tags = listOf("shop"), parentId = 1)), repository.changes
        )
        // Until it is in the list there is nothing to open: the screen would take it for one that has gone.
        assertNull(viewModel.uiState.value.taskToOpen)
        repository.tasks.value += Task(77, 1, "new", "Milk")
        advanceUntilIdle()
        assertEquals(77, viewModel.uiState.value.taskToOpen)
        viewModel.taskOpened()
        assertNull(viewModel.uiState.value.taskToOpen)
    }

    @Test
    fun `several changes in a row go up together`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.rename(1, "a", from = "for today")
        advanceTimeBy(1_500)
        viewModel.setPriority(1, 5)
        advanceTimeBy(1_500)
        assertEquals(0, uploads)
        advanceUntilIdle()

        assertEquals(1, uploads)
        assertEquals(
            listOf<Any>(1L to TaskChange.Title("a", "for today"), 1L to TaskChange.Priority(5)), repository.changes
        )
        assertEquals(1, syncs)
    }

    @Test
    fun `what is done or deleted can be taken back`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.setDone(1, true)
        runCurrent()
        assertEquals(UiMessage.TASK_DONE.text(), viewModel.uiState.value.undoOffer?.message)
        viewModel.delete(2)
        runCurrent()
        val offer = assertNotNull(viewModel.uiState.value.undoOffer)
        assertEquals(UiMessage.TASK_DELETED.text(), offer.message)

        viewModel.undo(offer)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.undoOffer)
        assertEquals(listOf<Any>("done 1 true", "delete 2", TaskUndo.Deletion(listOf(2))), repository.changes)
    }

    @Test
    fun `one that repeats says when it is for now`() = test {
        fill()
        repository.next = TaskDate(107)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.setDone(1, true)
        runCurrent()

        assertEquals(TaskDate(107), viewModel.uiState.value.undoOffer?.next)
    }

    @Test
    fun `the time of one offer does not end the next one`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.setDone(1, true)
        advanceTimeBy(5_000)
        val first = assertNotNull(viewModel.uiState.value.undoOffer)
        viewModel.delete(2)
        advanceTimeBy(5_000)

        viewModel.undoOver(first)

        assertEquals(UiMessage.TASK_DELETED.text(), viewModel.uiState.value.undoOffer?.message)
    }

    /** Whatever happens to the screen meanwhile: the deletion goes out a second later. */
    @Test
    fun `what is deleted can be taken back for seven seconds and no more`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.delete(2)
        advanceTimeBy(6_900)
        assertNotNull(viewModel.uiState.value.undoOffer)
        advanceTimeBy(200)

        assertNull(viewModel.uiState.value.undoOffer)
    }

    @Test
    fun `what could not be taken back is told`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.delete(2)
        runCurrent()
        repository.failure = NotPossibleException(UiMessage.TASK_ALREADY_DELETED)

        viewModel.undo(assertNotNull(viewModel.uiState.value.undoOffer))
        runCurrent()

        assertEquals(UiMessage.TASK_ALREADY_DELETED.text(), viewModel.uiState.value.snackbarMessage)
    }

    /** A field is saved when its screen closes, and closing it may take the ViewModel along. */
    @Test
    fun `what is written when leaving is saved although nobody is there any more`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        val isWritten = CompletableDeferred<Unit>()
        repository.before = { isWritten.await() }

        viewModel.rename(1, "a", from = "for today")
        runCurrent()
        viewModel.viewModelScope.cancel()
        isWritten.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf<Any>(1L to TaskChange.Title("a", "for today")), repository.changes)
    }

    @Test
    fun `the dates say on which ones they were chosen`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        val from = TaskDates(due = TaskDate(100))
        val dates = TaskDates(due = TaskDate(105))

        viewModel.setDates(1, dates, from)
        advanceUntilIdle()

        assertEquals(listOf<Any>(1L to TaskChange.Dates(dates, from)), repository.changes)
    }

    @Test
    fun `what cannot be done says why and nothing goes up`() = test {
        fill()
        repository.failure = NotPossibleException(UiMessage.TASK_REPEATS)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.setDone(1, true)
        advanceUntilIdle()

        assertEquals(UiMessage.TASK_REPEATS.text(), viewModel.uiState.value.snackbarMessage)
        assertNull(viewModel.uiState.value.undoOffer)
        assertEquals(0, uploads)
    }

    @Test
    fun `what the server did not take is asked about and answered`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        val problem = TaskProblem(repository.tasks.value.first(), TaskProblem.Kind.DELETED_ELSEWHERE)
        repository.problems.value = listOf(problem)
        advanceUntilIdle()
        assertEquals(listOf(problem), viewModel.uiState.value.problems)

        viewModel.answer(1, TaskAnswer.CreateAgain)
        advanceUntilIdle()

        assertEquals(listOf<Any>(1L to TaskAnswer.CreateAgain), repository.changes)
        assertEquals(1, uploads)
    }

    @Test
    fun `what a list does not take is not offered to be saved in it`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        val problem = TaskProblem(repository.tasks.value.first(), TaskProblem.Kind.NOT_ALLOWED, "Home")

        assertEquals(listOf("Lab"), viewModel.uiState.value.listsToSave(problem).map { it.name })
    }

    @Test
    fun `a list that goes away while it is open is told by its name`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.show(TasksView.LIST, listId = 2)
        assertFalse(viewModel.uiState.value.isListGone)

        repository.lists.value = listOf(TaskList(1, "Home"))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isListGone)
        assertEquals(UiMessage.TASK_LIST_GONE.text("Lab"), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `a list that goes away while another one is open is not told`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.show(TasksView.LIST, listId = 1)

        repository.lists.value = listOf(TaskList(1, "Home"))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isListGone)
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `what happened while uploading is told once`() = test {
        fill()
        notices.value = listOf(UiMessage.TASK_DELETE_REFUSED.text("a"))
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(UiMessage.TASK_DELETE_REFUSED.text("a"), viewModel.uiState.value.snackbarMessage)
        assertEquals(emptyList(), notices.value)
    }

    @Test
    fun `the tags to choose from are the most used first`() = test {
        repository.lists.value = listOf(TaskList(1, "Home"))
        repository.tasks.value = listOf(
            Task(1, 1, "a", "a", tags = listOf("rare", "often")), Task(2, 1, "b", "b", tags = listOf("often"))
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(listOf("often", "rare"), viewModel.uiState.value.tags)
    }

    @Test
    fun `the tasks are filtered by tags until there are none of them`() = test {
        repository.lists.value = listOf(TaskList(1, "Home"))
        repository.tasks.value = listOf(Task(1, 1, "a", "a", tags = listOf("x")), Task(2, 1, "b", "b"))
        val viewModel = viewModel()
        viewModel.show(TasksView.ALL)
        advanceUntilIdle()

        viewModel.filterBy(setOf("x"))
        assertEquals(listOf("a"), viewModel.titles())

        repository.tasks.value = listOf(Task(2, 1, "b", "b"))
        advanceUntilIdle()
        assertEquals(emptySet(), viewModel.uiState.value.tagFilter)
        assertEquals(listOf("b"), viewModel.titles())
    }

    @Test
    fun `how the tasks are seen is there the next time`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.sortBy(TasksSortBy.TITLE)
        assertTrue(viewModel.uiState.value.isSortAscending)
        viewModel.setSortAscending(false)
        viewModel.setDefaultList(2)
        viewModel.setViewVisibility(TasksView.WEEK, ViewVisibility.NEVER)
        viewModel.setViewVisibility(TasksView.COMPLETED, ViewVisibility.WITH_TASKS)

        val next = viewModel()
        advanceUntilIdle()
        val state = next.uiState.value
        assertEquals(TasksSortBy.TITLE to false, state.sortBy to state.isSortAscending)
        assertEquals(2, next.newDraft().listId)
        assertEquals(listOf(TasksView.TODAY, TasksView.IMPORTANT, TasksView.ALL, TasksView.CURRENT), state.views)
    }

    @Test
    fun `the way of the order is kept until another order is chosen`() = test {
        repository.lists.value = listOf(TaskList(1, "Home"))
        repository.tasks.value = listOf(Task(1, 1, "a", "a", priority = 1), Task(2, 1, "b", "b", priority = 9))
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.show(TasksView.ALL)

        // The highest priority goes first, which is from more to less.
        viewModel.sortBy(TasksSortBy.PRIORITY)
        assertEquals(false to listOf("a", "b"), viewModel.uiState.value.isSortAscending to viewModel.titles())
        viewModel.setSortAscending(true)
        assertEquals(true to listOf("b", "a"), viewModel.uiState.value.isSortAscending to viewModel.titles())
        viewModel.sortBy(TasksSortBy.PRIORITY)
        assertEquals(listOf("b", "a"), viewModel.titles())

        viewModel.sortBy(TasksSortBy.TITLE)
        assertEquals(true to listOf("a", "b"), viewModel.uiState.value.isSortAscending to viewModel.titles())
        viewModel.setSortAscending(false)
        assertEquals(false to listOf("b", "a"), viewModel.uiState.value.isSortAscending to viewModel.titles())
    }

    @Test
    fun `a preference of another version does not count`() = test {
        preferences.sortBy = "MOOD"
        preferences.views = mapOf("SOMEDAY" to "NEVER", "WEEK" to "SOMETIMES")

        val state = viewModel().uiState.value

        assertEquals(TasksSortBy.SMART, state.sortBy)
        assertEquals(TasksView.gathering, state.views)
    }

    @Test
    fun `folding a task is of the task unless it cannot be changed`() = test {
        repository.lists.value = listOf(TaskList(1, "Home"), TaskList(2, "Locked", canWrite = false))
        repository.tasks.value = listOf(
            Task(1, 1, "a", "a"), Task(2, 1, "b", "b", parentUid = "a"), Task(3, 2, "c", "c"),
            Task(4, 2, "d", "d", parentUid = "c")
        )
        val viewModel = viewModel()
        viewModel.show(TasksView.ALL)
        advanceUntilIdle()

        viewModel.setExpanded(1, false)
        viewModel.setExpanded(3, false)
        advanceUntilIdle()

        assertEquals(listOf("a", "c"), viewModel.titles())
        assertEquals(listOf<Any>(1L to TaskChange.SubtasksHidden(true)), repository.changes)
    }

    @Test
    fun `each line that is pasted is a task inside of the one it goes under`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()
        val text = "- Trip #summer\n    * [ ] Tickets\n\n\t\t- [x] Seats\n    Hotel\nGarden"

        val draft = TaskDraft(text, listId = 1, priority = 1)
        assertEquals(listOf(null, 0, 1, 0, null), draft.lines.map { it.parent })
        viewModel.addEach(draft)
        advanceUntilIdle()

        assertEquals(
            listOf<Any>(
                NewTask(1, "Trip", priority = 1, tags = listOf("summer")),
                NewTask(1, "Tickets", priority = 1, parentId = 77),
                NewTask(1, "Seats", priority = 1, parentId = 78), NewTask(1, "Hotel", priority = 1, parentId = 77),
                NewTask(1, "Garden", priority = 1)
            ),
            repository.changes
        )
    }

    @Test
    fun `the closed ones of a list are deleted and can be taken back`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.deleteClosed(1)
        runCurrent()

        assertEquals(UiMessage.TASKS_DELETED.count(2), viewModel.uiState.value.undoOffer?.message)
    }

    @Test
    fun `the order by hand is told as it is kept`() = test {
        fill()
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.sortBy(TasksSortBy.MANUAL)
        viewModel.putInPlace(3, listOf(1, 3, 2))
        viewModel.setSortAscending(false)
        viewModel.putInPlace(3, listOf(1, 3, 2))
        advanceUntilIdle()

        assertEquals(listOf<Any>("place 3 [1, 3, 2]", "place 3 [2, 3, 1]"), repository.changes)
        viewModel.show(TasksView.ALL)
        assertTrue(viewModel.uiState.value.canArrange)
        viewModel.search("x")
        assertFalse(viewModel.uiState.value.canArrange)
    }

    @Test
    fun `the file of a task has a name that can be written`() = test {
        repository.lists.value = listOf(TaskList(1, "Home"))
        repository.tasks.value = listOf(Task(1, 1, "a", "Pan/leche: ¿hoy?"), Task(2, 1, "b", "???"))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.export(1)
        advanceUntilIdle()
        assertEquals(TasksFile("Panleche hoy.ics", "BEGIN:VCALENDAR"), viewModel.uiState.value.file)
        viewModel.fileKept()
        assertNull(viewModel.uiState.value.file)
        viewModel.export(2)
        advanceUntilIdle()
        assertEquals("tasks.ics", viewModel.uiState.value.file?.name)
    }

    @Test
    fun `only what can be changed says so`() = test {
        repository.lists.value = listOf(
            TaskList(1, "Home"), TaskList(2, "Locked", canWrite = false), TaskList(3, "S", ownerName = "L")
        )
        repository.tasks.value = listOf(
            Task(1, 1, "a", "a", access = TaskAccess.PRIVATE), Task(2, 2, "b", "b"),
            Task(3, 3, "c", "c", access = TaskAccess.PRIVATE),
            Task(4, 3, "d", "d")
        )
        val viewModel = viewModel()
        viewModel.show(TasksView.ALL)
        advanceUntilIdle()

        val changeable = viewModel.uiState.value.sections.flatMap { it.rows }.filter { it.canChange }
        assertEquals(listOf("a", "d"), changeable.map { it.task.title })
        viewModel.openTask(2)
        assertEquals(false, viewModel.uiState.value.openTask?.canChange)
    }
}
