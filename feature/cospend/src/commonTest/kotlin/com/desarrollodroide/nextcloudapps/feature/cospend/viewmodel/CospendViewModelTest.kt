package com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.ManageBillsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.SyncCospendUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAttention
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProblem
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class CospendViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val auth = FakeAuthRepository().apply { currentSession = testAccount() }
    private val repository = FakeCospendRepository()
    private val sync = FakeCospendSyncManager()
    private val session = SessionUseCase(auth, emptyList(), clearWebViewCookies = {})

    @BeforeTest
    fun setup() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val clock = TestTimeSource()

    private fun viewModel() = CospendViewModel(ManageBillsUseCase(repository), SyncCospendUseCase(sync), session, clock)

    private fun bill(id: Long, projectId: String = "trip", isInBin: Boolean = false) =
        CospendBill(id, projectId, "b$id", 10.0, 1, listOf(1), 1_000, isInBin = isInBin)

    private val CospendViewModel.state get() = uiState.value

    // ==================== Projects ====================

    @Test
    fun `what is saved is shown while the server answers`() = runTest(dispatcher) {
        repository.projects.value = listOf(CospendProject("trip", "Trip"))
        sync.whileSyncing = { awaitCancellation() }
        val state = viewModel().state
        assertEquals(listOf("trip"), state.active.map { it.id })
        assertFalse(state.isLoading)
        assertTrue(state.isRead)
    }

    @Test
    fun `with nothing saved it says that it is loading`() = runTest(dispatcher) {
        sync.whileSyncing = { awaitCancellation() }
        assertTrue(viewModel().state.isLoading)
    }

    @Test
    fun `the archived ones go apart`() = runTest(dispatcher) {
        repository.projects.value = listOf(CospendProject("a", "A", isArchived = true), CospendProject("b", "B"))
        val state = viewModel().state
        assertEquals(listOf("b") to listOf("a"), state.active.map { it.id } to state.archived.map { it.id })
    }

    @Test
    fun `a failure with something saved does not take it away`() = runTest(dispatcher) {
        repository.projects.value = listOf(CospendProject("trip", "Trip"))
        sync.result = Result.failure(Exception("Unable to resolve host \"cloud.example.com\""))
        val viewModel = viewModel()
        assertNull(viewModel.state.error)
        assertEquals(UiMessage.SHOWING_SAVED_EXPENSES.text(), viewModel.state.snackbarMessage)
        viewModel.snackbarShown()
        assertNull(viewModel.state.snackbarMessage)
    }

    @Test
    fun `a server that fails is not a missing connection`() = runTest(dispatcher) {
        repository.projects.value = listOf(CospendProject("trip", "Trip"))
        listOf("500 Internal Server Error", "503 Service Unavailable", "404 Not Found").forEach { status ->
            sync.result = Result.failure(HttpException(status.take(3).toInt(), "Failed to fetch the projects: $status"))
            val reason = UiMessage.SERVER_ANSWERED.text(status)
            assertEquals(
                UiMessage.WITH_REASON.text(UiMessage.COSPEND_NOT_SYNCED.text(), reason),
                viewModel().state.snackbarMessage
            )
        }
        sync.result = Result.failure(Exception())
        assertEquals(UiMessage.COSPEND_NOT_SYNCED.text(), viewModel().state.snackbarMessage, "it does not say why")
    }

    @Test
    fun `a failure with nothing saved says so and can be tried again`() = runTest(dispatcher) {
        sync.result = Result.failure(Exception())
        val viewModel = viewModel()
        assertEquals(UiMessage.COSPEND_NOT_SYNCED.text(), viewModel.state.error)
        assertFalse(viewModel.state.isLoading)

        sync.result = Result.success(CospendAvailability.NOT_INSTALLED)
        viewModel.refresh()
        assertNull(viewModel.state.error)
        assertTrue(viewModel.state.isUnavailable)
        assertFalse(viewModel.state.isRefreshing)
    }

    @Test
    fun `what the server answers is told in the words of the user`() = runTest(dispatcher) {
        val failure = HttpException(500, "Failed to fetch the projects: 500 Internal Server Error")
        sync.result = Result.failure(failure)
        sync.binResult = Result.failure(failure)
        val viewModel = viewModel()
        val answered = UiMessage.SERVER_ANSWERED.text("500 Internal Server Error")
        assertEquals(UiMessage.WITH_REASON.text(UiMessage.COSPEND_NOT_SYNCED.text(), answered), viewModel.state.error)
        viewModel.openProject("trip")
        viewModel.binOpened()
        assertEquals(UiMessage.WITH_REASON.text(UiMessage.BIN_NOT_LOADED.text(), answered), viewModel.state.binError)
    }

    @Test
    fun `without a session it says so`() = runTest(dispatcher) {
        auth.currentSession = null
        assertEquals(UiMessage.NOT_SIGNED_IN.text(), viewModel().state.error)
    }

    @Test
    fun `coming back after a while looks at the server again`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.onScreenOpened()
        clock += 4.minutes
        viewModel.onScreenOpened()
        assertEquals(1, sync.syncs, "going from one screen to another is not coming back")
        clock += 2.minutes
        viewModel.onScreenOpened()
        assertEquals(2, sync.syncs)
        viewModel.onScreenOpened()
        assertEquals(2, sync.syncs)
    }

    @Test
    fun `coming back does not start again the one that is going on`() = runTest(dispatcher) {
        sync.whileSyncing = { awaitCancellation() }
        val viewModel = viewModel()
        clock += 10.minutes
        viewModel.onScreenOpened()
        assertEquals(1, sync.syncs)
    }

    // ==================== The open project ====================

    @Test
    fun `the expenses are the ones of the open project`() = runTest(dispatcher) {
        repository.bills.value = listOf(bill(1), bill(2, "flat"), bill(3, isInBin = true))
        val viewModel = viewModel()
        assertNull(viewModel.state.bills)
        viewModel.openProject("trip")
        assertEquals(listOf(1L) to listOf(3L), viewModel.state.bills?.map { it.id } to viewModel.state.bin.map { it.id })
        viewModel.openProject("flat")
        assertEquals(listOf(2L), viewModel.state.bills?.map { it.id })
        assertTrue(viewModel.state.bin.isEmpty())
        repository.bills.value += bill(4)
        assertEquals(listOf(2L), viewModel.state.bills?.map { it.id }, "the one before is not listened to any more")
    }

    @Test
    fun `several changes in a row go up together a moment later`() = runTest(dispatcher) {
        repository.bills.value = listOf(bill(1), bill(2))
        val viewModel = viewModel()
        viewModel.openProject("trip")
        viewModel.moveToBin(1)
        assertEquals(UiMessage.EXPENSE_IN_BIN.text(), viewModel.state.snackbarMessage)
        advanceTimeBy(1_500)
        viewModel.moveToBin(2)
        assertEquals(0, sync.pushes)
        advanceTimeBy(2_001)
        assertEquals(1, sync.pushes)
        assertEquals(1, sync.syncs, "not everything is asked for because of a change")
        viewModel.putBack(1)
        assertEquals(listOf(1L), viewModel.state.bills?.map { it.id })
    }

    @Test
    fun `a change that is not saved is told and sends nothing`() = runTest(dispatcher) {
        repository.failure = NotPossibleException(UiMessage.EXPENSE_IS_GONE)
        val viewModel = viewModel()
        viewModel.moveToBin(1)
        advanceTimeBy(3_000)
        assertEquals(UiMessage.EXPENSE_IS_GONE.text(), viewModel.state.snackbarMessage)
        assertEquals(0, sync.pushes)
    }

    // ==================== The bin ====================

    @Test
    fun `the bin is asked for each time it opens`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.binOpened()
        assertTrue(sync.binCalls.isEmpty(), "there is no project open")
        viewModel.openProject("trip")
        viewModel.binOpened()
        viewModel.binOpened()
        assertEquals(listOf("refresh trip", "refresh trip"), sync.binCalls)
        assertFalse(viewModel.state.isBinLoading)

        sync.binResult = Result.failure(Exception())
        viewModel.binOpened()
        assertEquals(UiMessage.BIN_NOT_LOADED.text(), viewModel.state.binError)
        viewModel.openProject("flat")
        assertNull(viewModel.state.binError, "it is about the other one")
    }

    @Test
    fun `what cannot be deleted for good is told`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.openProject("trip")
        viewModel.deleteForGood(3)
        viewModel.emptyBin()
        assertEquals(listOf("delete trip 3", "empty trip"), sync.binCalls)
        assertNull(viewModel.state.snackbarMessage)
        sync.binResult = Result.failure(NotPossibleException(UiMessage.EXPENSE_NOT_IN_BIN))
        viewModel.deleteForGood(3)
        assertEquals(UiMessage.EXPENSE_NOT_IN_BIN.text(), viewModel.state.snackbarMessage)
        assertFalse(viewModel.state.isWorking)
    }

    // ==================== What needs the user ====================

    @Test
    fun `an answer goes up on its own`() = runTest(dispatcher) {
        val clash = CospendAttention("5", CospendProblem.CLASH, "trip", "Trip")
        val gone = CospendAttention("gone:flat", CospendProblem.PROJECT_GONE, "flat", "Flat")
        sync.attention.value = listOf(clash, gone)
        val viewModel = viewModel()
        assertEquals(2 to 1, viewModel.state.attentionIn(null).size to viewModel.state.attentionIn("trip").size)
        viewModel.answer(clash, CospendAnswer.MINE)
        assertEquals(listOf("5" to CospendAnswer.MINE), sync.answers)
        assertEquals(listOf(gone), viewModel.state.attention)
        assertNull(viewModel.state.answeringRef)
        advanceTimeBy(2_001)
        assertEquals(1, sync.pushes)
    }

    // ==================== The form ====================

    @Test
    fun `what the form saves goes up`() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertNotNull(viewModel.state.availability)
        viewModel.billSaved()
        advanceTimeBy(2_001)
        assertEquals(1, sync.pushes)
    }
}
