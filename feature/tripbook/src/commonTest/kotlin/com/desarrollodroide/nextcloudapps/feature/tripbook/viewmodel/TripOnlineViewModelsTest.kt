package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManageTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImportStep
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TripOnlineViewModelsTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val auth = FakeAuthRepository().apply { currentSession = testAccount() }
    private val repository = FakeTripbookRepository()
    private val online = FakeTripbookOnline()
    private val session = SessionUseCase(auth, emptyList(), clearWebViewCookies = {})

    @BeforeTest
    fun setup() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val notices = TripbookNotices()

    private fun import() =
        TripImportViewModel(TripbookOnlineUseCase(online), ManageTripsUseCase(repository), session, notices)
    private fun share() = TripShareViewModel(TripbookOnlineUseCase(online), session)

    @Test
    fun `folders are walked in and out`() = runTest(dispatcher) {
        val photos = PhotoFolder(1, "Photos", "Photos")
        val summer = PhotoFolder(2, "Summer", "Photos/Summer")
        online.folders = mapOf("" to listOf(photos), "Photos" to listOf(summer))
        val viewModel = import()
        viewModel.choose(ImportStep.FOLDERS)
        assertNull(viewModel.uiState.value.folder, "the root cannot be chosen")
        viewModel.openFolder(photos)
        viewModel.openFolder(summer)
        assertEquals(summer, viewModel.uiState.value.folder)
        assertTrue(viewModel.back())
        assertEquals(listOf(summer), viewModel.uiState.value.folders)
        assertTrue(viewModel.back() && viewModel.back())
        assertNull(viewModel.uiState.value.step)
        assertFalse(viewModel.back(), "the sheet closes")
    }

    @Test
    fun `a new trip takes the name of its album`() = runTest(dispatcher) {
        val viewModel = import()
        viewModel.import(PhotoSource.Album("Summer"), tripId = null)
        assertEquals(listOf("trip Summer"), repository.calls)
        assertEquals("t" to 4, viewModel.takeResult()?.let { it.first to it.second.added })
        assertNull(viewModel.takeResult(), "the next time the sheet opens it is not about this one")
    }

    @Test
    fun `trying again after a failure does not make another trip`() = runTest(dispatcher) {
        val viewModel = import()
        online.failure = IllegalStateException("no network")
        viewModel.import(PhotoSource.Album("Summer"), tripId = null)
        assertNotNull(viewModel.uiState.value.error)
        online.failure = null
        viewModel.import(PhotoSource.Album("Summer"), tripId = null)
        assertEquals(1, repository.calls.size)
        assertNotNull(viewModel.uiState.value.result)
    }

    @Test
    fun `a connection that is too slow is not told with the words of an exception`() = runTest(dispatcher) {
        val viewModel = import()
        online.failure = IllegalStateException("timeout")
        viewModel.choose(ImportStep.ALBUMS)
        assertEquals(UiMessage.TRIPBOOK_ONLINE_FAILED.text(), viewModel.uiState.value.error)
    }

    /** What an import that ends without its sheet has to say. */
    private suspend fun told(sheet: TripImportViewModel.() -> Unit): UiText? {
        val viewModel = import()
        viewModel.sheetShown()
        viewModel.open()
        val answer = CompletableDeferred<Unit>().also { online.importing = it }
        viewModel.import(PhotoSource.Album("Summer"), tripId = null)
        viewModel.sheet()
        online.failure = IllegalStateException("timeout")
        answer.complete(Unit)
        return withTimeoutOrNull(1_000) { notices.all.first() }
    }

    @Test
    fun `an import that fails once its sheet is closed is told all the same`() = runTest(dispatcher) {
        assertEquals(UiMessage.TRIP_PHOTOS_NOT_ADDED.text(), told { sheetGone() })
    }

    @Test
    fun `an import that fails with its sheet in view is only told in it`() = runTest(dispatcher) {
        assertNull(told { })
    }

    @Test
    fun `what an import ends with is not of the next one`() = runTest(dispatcher) {
        lateinit var next: TripImportViewModel
        val text = told {
            next = this
            sheetGone()
            sheetShown()
            open()
        }
        assertEquals(UiMessage.TRIP_PHOTOS_NOT_ADDED.text(), text)
        assertNull(next.uiState.value.error, "nothing has been brought from this sheet yet")
    }

    @Test
    fun `Immich without connecting is told and is not an error`() = runTest(dispatcher) {
        val viewModel = import()
        viewModel.choose(ImportStep.IMMICH)
        assertFalse(viewModel.uiState.value.isImmichConnected)
        assertNull(viewModel.uiState.value.error)
        online.immich = ImmichStatus(configured = true, connected = true)
        viewModel.retry()
        assertEquals(1, viewModel.uiState.value.immichAlbums.size)
    }

    @Test
    fun `what is changed in a link goes on although the sheet is open again about another trip`() = runTest(dispatcher) {
        online.share = TripShare(url = "https://cloud.example.com/s/x", showNotes = true)
        val viewModel = share()
        viewModel.open("t")
        val answer = CompletableDeferred<Unit>().also { online.saving = it }
        viewModel.setOptions(TripShare(url = "https://cloud.example.com/s/x", showNotes = false))
        online.share = null
        viewModel.open("other")
        answer.complete(Unit)
        assertEquals(false, online.share?.showNotes, "the notes were to be hidden")
        assertNull(viewModel.uiState.value.share, "it is not the link of this one")
    }

    @Test
    fun `without knowing whether there is a link none is made`() = runTest(dispatcher) {
        online.failure = IllegalStateException("no network")
        val viewModel = share()
        viewModel.open("t")
        assertFalse(viewModel.uiState.value.isKnown)
        online.failure = null
        viewModel.createLink()
        assertTrue(online.calls.isEmpty(), "it would change what the link there is shows")
        viewModel.open("t")
        viewModel.createLink()
        assertEquals(false, viewModel.uiState.value.share?.showNotes, "the notes can be private")
    }

    @Test
    fun `an option of the link that the server does not take goes back`() = runTest(dispatcher) {
        val viewModel = share()
        viewModel.open("t")
        assertNull(viewModel.uiState.value.share)
        viewModel.createLink()
        val made = assertNotNull(viewModel.uiState.value.share)
        assertTrue(made.url.isNotEmpty())
        online.failure = IllegalStateException("no network")
        viewModel.setOptions(made.copy(showNotes = false))
        assertEquals<TripShare?>(made, viewModel.uiState.value.share)
        assertNotNull(viewModel.uiState.value.error)
        online.failure = null
        viewModel.stopSharing()
        assertNull(viewModel.uiState.value.share)
    }
}
