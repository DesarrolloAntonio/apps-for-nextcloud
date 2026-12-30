package com.desarrollodroide.nextcloudapps.feature.tasks.viewmodel

import com.desarrollodroide.nextcloudapps.domain.sync.TasksSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.ManageTaskListsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tasks.SyncTasksUseCase
import com.desarrollodroide.nextcloudapps.feature.tasks.ui.models.TasksFile
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tasks.ListSharee
import com.desarrollodroide.nextcloudapps.model.tasks.TaskList
import com.desarrollodroide.nextcloudapps.model.tasks.TasksTrash
import com.desarrollodroide.nextcloudapps.model.tasks.TrashedItem
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TaskListsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val lists = FakeTaskLists()
    private var syncs = 0
    private var account: NextcloudAccount? =
        NextcloudAccount(id = "1", serverUrl = "https://c", username = "ana", appPassword = "p")
    private val luis = ListSharee("luis", "Luis", ListSharee.Kind.PERSON)

    private val viewModel by lazy {
        TaskListsViewModel(
            manageTaskListsUseCase = ManageTaskListsUseCase(lists),
            syncTasksUseCase = SyncTasksUseCase(object : TasksSyncManagerContract {
                override suspend fun sync(account: NextcloudAccount) = Result.success(Unit).also { syncs++ }
                override suspend fun pushPending(account: NextcloudAccount) = Result.success(0)
                override suspend fun forget() = Unit
                override val notices = MutableStateFlow(emptyList<UiText>())
                override fun noticesShown(shown: List<UiText>) = Unit
                override fun observePendingSyncCount(account: NextcloudAccount) = MutableStateFlow(0)
                override fun observeUploadCount(account: NextcloudAccount) = MutableStateFlow(0)
            }),
            getAccount = { account }
        )
    }
    private val state get() = viewModel.uiState.value

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    @Test
    fun `one thing at a time and it says when it is done`() = test {
        val answer = CompletableDeferred<Unit>()
        lists.before = { answer.await() }

        viewModel.edit(1, " House ", "#112233")
        viewModel.edit(1, "Twice", "#112233")
        runCurrent()
        assertTrue(state.isBusy)
        answer.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("edit 1 House #112233"), lists.asked)
        assertFalse(state.isBusy)
        assertEquals(1, state.done)
    }

    @Test
    fun `a failure is told and nothing closes`() = test {
        lists.failure = RuntimeException()

        viewModel.delete(1)
        advanceUntilIdle()

        assertEquals(UiMessage.TASK_LIST_NOT_DELETED.text(), state.error)
        assertEquals(0 to 0, state.done to syncs)
        viewModel.edit(1, " ", "#112233")
        advanceUntilIdle()
        assertEquals(UiMessage.TASK_LIST_NAME_EMPTY.text(), state.error)
        account = null
        viewModel.openTrash()
        advanceUntilIdle()
        assertEquals(UiMessage.NOT_SIGNED_IN.text(), state.error)
    }

    @Test
    fun `a list is shared with who is found`() = test {
        val eva = ListSharee("eva", "Eva", ListSharee.Kind.PERSON)
        lists.sharees = listOf(luis)
        lists.people = listOf(luis, eva)
        viewModel.openSharing(1)
        assertNull(state.sharees)
        advanceUntilIdle()

        viewModel.findPeople("e")
        advanceTimeBy(100)
        viewModel.findPeople("ev")
        assertTrue(state.isSearching)
        advanceUntilIdle()
        assertEquals(listOf(eva), state.people)

        viewModel.share(1, eva)
        advanceUntilIdle()
        viewModel.share(1, eva.copy(canWrite = true))
        advanceUntilIdle()
        assertEquals(listOf(eva.copy(canWrite = true), luis), state.sharees)
        assertEquals(emptyList(), state.people)
        viewModel.stopSharing(1, luis)
        advanceUntilIdle()

        assertEquals(listOf(eva.copy(canWrite = true)), state.sharees)
        assertEquals(
            listOf("sharees 1", "people ev", "share 1 Eva false", "share 1 Eva true", "stop 1 Luis"), lists.asked
        )
        viewModel.findPeople(" ")
        assertFalse(state.isSearching)
    }

    @Test
    fun `what comes back from the trash bin is brought`() = test {
        val (milk, bread) = listOf("milk", "bread").map { TrashedItem(it, it) }
        lists.trash = TasksTrash(listOf(milk, bread), keptDays = 30)
        viewModel.openTrash()
        advanceUntilIdle()
        assertEquals(2, state.trash?.items?.size)

        viewModel.restore(milk)
        advanceUntilIdle()

        assertEquals(listOf(bread), state.trash?.items)
        assertEquals(UiMessage.TASK_RESTORED.text(), state.snackbarMessage)
        assertEquals(1, syncs)
        viewModel.deleteForGood(listOf(bread))
        advanceUntilIdle()
        assertEquals(emptyList(), state.trash?.items)
        assertEquals(1, syncs)
    }

    @Test
    fun `what is for other apps waits to be taken`() = test {
        viewModel.export(TaskList(1, "Home"))
        advanceUntilIdle()
        viewModel.copyAddress(1)
        advanceUntilIdle()
        viewModel.openInCalendar(7)
        advanceUntilIdle()

        assertEquals(TasksFile("Home.ics", "BEGIN:VCALENDAR"), state.file)
        assertEquals("https://c/1" to "https://c/day/7", state.addressToCopy to state.addressToOpen)
        viewModel.fileKept()
        viewModel.addressCopied()
        viewModel.addressOpened()
        assertNull(state.file ?: state.addressToCopy ?: state.addressToOpen)
    }
}
