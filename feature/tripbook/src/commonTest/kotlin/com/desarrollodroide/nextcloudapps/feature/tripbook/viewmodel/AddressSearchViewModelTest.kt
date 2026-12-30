package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.AddressSearchUiState
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AddressSearchViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val online = FakeTripbookOnline()
    private val viewModel by lazy { AddressSearchViewModel(TripbookOnlineUseCase(online)) }
    private val state get() = viewModel.uiState.value

    @BeforeTest
    fun setup() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `an address is looked for and choosing one leaves nothing written`() = runTest(dispatcher) {
        viewModel.setQuery("Main street 1")
        viewModel.search()
        assertEquals(listOf(FoundLocation(47.0, 10.0, "Main street 1")), state.found)
        viewModel.clear()
        assertEquals(AddressSearchUiState(), state)
    }

    @Test
    fun `closing what was found keeps the address to change it`() = runTest(dispatcher) {
        viewModel.setQuery("Main street 1")
        viewModel.search()
        viewModel.closeFound()
        assertNull(state.found)
        assertEquals("Main street 1", state.query)
    }

    @Test
    fun `without an address nobody is asked`() = runTest(dispatcher) {
        viewModel.setQuery("  ")
        viewModel.search()
        assertTrue(online.calls.isEmpty())
        assertNull(state.found)
    }

    @Test
    fun `a failure is told and goes away on writing again`() = runTest(dispatcher) {
        online.failure = HttpException(500, "down")
        viewModel.setQuery("Main street 1")
        viewModel.search()
        assertNotNull(state.error)
        assertNull(state.found)
        viewModel.setQuery("Main street 12")
        assertNull(state.error)
    }
}
