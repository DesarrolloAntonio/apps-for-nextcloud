package com.desarrollodroide.nextcloudapps.feature.cospend.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.cospend.ManageBillsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAccess
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.toDraft
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
class BillFormViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val auth = FakeAuthRepository().apply { currentSession = testAccount() }
    private val repository = FakeCospendRepository()
    private val session = SessionUseCase(auth, emptyList(), clearWebViewCookies = {})
    private val project = CospendProject(
        "trip", "Trip", access = CospendAccess.PARTICIPANT, myMemberId = 2,
        members = listOf(
            CospendMember(1, "Ana"), CospendMember(2, "Beto", weight = 2.0), CospendMember(3, "Carla", isActive = false)
        )
    )
    private val dinner = CospendBill(7, "trip", "Dinner", 30.0, 1, listOf(1, 3), 1_000, comment = "late")

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(dispatcher)
        repository.projects.value = listOf(project)
        repository.bills.value = listOf(dinner)
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun form() = BillFormViewModel(ManageBillsUseCase(repository), session)
    private val BillFormViewModel.state get() = uiState.value

    @Test
    fun `a new one is paid by the user for everyone who is still there`() = runTest(dispatcher) {
        val form = form().apply { open("trip", null) }
        assertTrue(form.state.isReady && form.state.isNew)
        assertEquals(2L to listOf(1L, 2L), form.state.draft.payerId to form.state.draft.owerIds)
        assertNull(form.state.draft.amount)
        assertFalse(form.state.hasChanges, "nothing has been written")
        assertEquals(listOf(1L, 2L), form.state.members.map { it.id })
    }

    @Test
    fun `a new one of someone who is not a member is paid by the first one`() = runTest(dispatcher) {
        repository.projects.value = listOf(project.copy(myMemberId = null))
        assertEquals(1, form().apply { open("trip", null) }.state.draft.payerId)
    }

    @Test
    fun `each one sees what is for them`() = runTest(dispatcher) {
        val form = form().apply { open("trip", null) }
        form.edit { it.copy(amount = 30.0) }
        assertEquals(mapOf(1L to 10.0, 2L to 20.0), form.state.shares)
        assertFalse(form.state.isEqual)
        form.toggleOwer(2)
        assertEquals(mapOf(1L to 30.0), form.state.shares)
        assertTrue(form.state.isEqual)
        form.toggleOwer(2)
        assertEquals(listOf(1L, 2L), form.state.draft.owerIds)
    }

    @Test
    fun `a copy is a new one of now`() = runTest(dispatcher) {
        val form = form().apply { open("trip", null, copyOf = 7) }
        assertEquals(dinner.toDraft().copy(id = null, timestamp = null), form.state.draft)
        assertTrue(form.state.isNew && !form.state.isGone)
        repository.bills.value = emptyList()
        assertFalse(form.state.isGone, "what happens to the other one is not about this one")
        form.save()
        assertNull(repository.saved.single().second)
    }

    @Test
    fun `one that exists opens as it is with who left`() = runTest(dispatcher) {
        val form = form().apply { open("trip", 7) }
        assertEquals(dinner.toDraft(), form.state.draft)
        assertEquals(listOf(1L, 2L, 3L), form.state.members.map { it.id })
    }

    @Test
    fun `what arrives while writing does not touch it`() = runTest(dispatcher) {
        val form = form().apply { open("trip", 7) }
        form.edit { it.copy(what = "Dinner by the lake") }
        repository.bills.value = listOf(dinner.copy(amount = 99.0))
        form.open("trip", 7)
        assertEquals(dinner.toDraft().copy(what = "Dinner by the lake"), form.state.draft)
        form.save()
        assertEquals(form.state.draft to dinner.toDraft(), repository.saved.single(), "compared with what they had in front")
        assertEquals(7, form.state.savedId)
        assertFalse(form.state.isGone)
    }

    @Test
    fun `one that is deleted while writing is saved as another one`() = runTest(dispatcher) {
        val form = form().apply { open("trip", 7) }
        form.edit { it.copy(amount = 40.0) }
        repository.bills.value = listOf(dinner.copy(isInBin = true))
        assertTrue(form.state.isGone)
        repository.bills.value = emptyList()
        assertTrue(form.state.isGone)
        form.save()
        assertEquals(dinner.toDraft().copy(id = null, amount = 40.0) to null, repository.saved.single())
        assertEquals(listOf(7L), repository.replaced, "or it would be asked about, and added again")
        assertEquals(100, form.state.savedId)
    }

    @Test
    fun `one that is not there is never ready`() = runTest(dispatcher) {
        val form = form().apply { open("trip", 8) }
        assertFalse(form.state.isReady)
        form.edit { CospendBillDraft(amount = 1.0, payerId = 1, owerIds = listOf(1)) }
        form.save()
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `what was being written comes back after the system closes the app`() = runTest(dispatcher) {
        val writing = dinner.toDraft().copy(amount = 41.0)
        val form = form()
        form.restore(writing, dinner.toDraft())
        form.open("trip", 7)
        assertEquals(writing to dinner.toDraft(), form.state.draft to form.state.original)
        assertTrue(form.state.isReady && form.state.hasChanges)
    }

    @Test
    fun `what is missing is told and what is written stays`() = runTest(dispatcher) {
        val form = form().apply { open("trip", null) }
        form.edit { it.copy(what = "Taxi") }
        form.save()
        assertEquals(UiMessage.EXPENSE_AMOUNT_REQUIRED.text(), form.state.error)
        assertEquals("Taxi", form.state.draft.what)
        assertNull(form.state.savedId)
        form.edit { it.copy(amount = 3.0) }
        assertNull(form.state.error, "it goes away as soon as they go on")
        form.save()
        assertEquals(CospendBillDraft(what = "Taxi", amount = 3.0, payerId = 2, owerIds = listOf(1, 2)), repository.saved.single().first)
    }

    @Test
    fun `saving twice adds one`() = runTest(dispatcher) {
        val form = form().apply { open("trip", null) }
        form.edit { it.copy(amount = 3.0) }
        assertTrue(form.state.canSave && form.state.hasChanges)
        form.save()
        form.save()
        assertEquals(1, repository.saved.size, "the screen takes a moment to go")
        assertFalse(form.state.canSave)
        assertFalse(form.state.hasChanges, "there is nothing to lose by closing it")
    }

    @Test
    fun `what could not be saved can be saved again`() = runTest(dispatcher) {
        repository.failure = Exception()
        val form = form().apply { open("trip", null) }
        form.edit { it.copy(amount = 3.0) }
        form.save()
        assertEquals(UiMessage.EXPENSE_NOT_SAVED.text(), form.state.error)
        repository.failure = null
        form.save()
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun `someone who is there twice is there once in the form and can be taken out`() = runTest(dispatcher) {
        repository.bills.value = listOf(dinner.copy(owerIds = listOf(1, 2, 2)))
        val form = form().apply { open("trip", 7) }
        assertFalse(form.state.hasChanges, "the user has not touched it")
        form.toggleOwer(2)
        assertEquals(listOf(1L), form.state.draft.owerIds)
        assertEquals(setOf(1L), form.state.shares.keys)
    }

    @Test
    fun `who weighs nothing pays as the server of the project says`() = runTest(dispatcher) {
        val bank = project.copy(members = project.members + CospendMember(4, "Bank", weight = 0.0))
        fun shares(project: CospendProject): Map<Long, Double> {
            repository.projects.value = listOf(project)
            val form = form().apply { open("trip", null) }
            form.edit { it.copy(amount = 30.0, owerIds = listOf(1, 4)) }
            return form.state.shares
        }
        assertEquals(mapOf(1L to 30.0, 4L to 0.0), shares(bank))
        assertEquals(mapOf(1L to 15.0, 4L to 15.0), shares(bank.copy(zeroCountsAsOne = true)))
    }

    @Test
    fun `opening another one after saving starts again`() = runTest(dispatcher) {
        val form = form().apply { open("trip", null) }
        form.edit { it.copy(amount = 3.0) }
        form.save()
        form.open("trip", null)
        assertNull(form.state.savedId)
        assertNull(form.state.draft.amount)
    }
}
