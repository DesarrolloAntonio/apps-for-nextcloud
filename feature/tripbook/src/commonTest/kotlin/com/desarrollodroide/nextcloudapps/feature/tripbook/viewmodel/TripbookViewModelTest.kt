package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManagePlacesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.ManageTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.DownloadTripsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.SyncTripbookUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookOnlineUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.TripbookPreferencesUseCase
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PickedImage
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceAutofill
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlacePhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFigures
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripSource
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookThing
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class TripbookViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val auth = FakeAuthRepository().apply { currentSession = testAccount() }
    private val repository = FakeTripbookRepository()
    private val sync = FakeTripbookSyncManager()
    private val online = FakeTripbookOnline()
    private val downloads = FakeTripDownloads()
    private val notices = TripbookNotices()
    private val preferences = FakeTripbookPreferences()
    private val clock = TestTimeSource()
    private val session = SessionUseCase(auth, emptyList(), clearWebViewCookies = {})

    @BeforeTest
    fun setup() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = TripbookViewModel(
        ManagePlacesUseCase(repository), ManageTripsUseCase(repository), SyncTripbookUseCase(sync),
        TripbookOnlineUseCase(online), DownloadTripsUseCase(downloads), session, notices, TripbookPreferencesUseCase(preferences), clock
    )

    private fun form() = PlaceFormViewModel(ManagePlacesUseCase(repository), TripbookOnlineUseCase(online), session)

    private fun place(id: String, visited: Boolean = false, rating: Int? = null, collections: List<String> = emptyList()) = PlaceItem(
        Place(id = id, name = id, status = if (visited) PlaceStatus.VISITED else PlaceStatus.PLANNED, rating = rating),
        collectionIds = collections
    )

    private fun PlaceItem.withPhoto() = copy(photos = listOf(PlacePhoto(id = "photo-$id", placeId = id, fileId = 1)))

    private fun library(vararg places: PlaceItem, collections: List<String> = emptyList()) = PlaceLibrary(
        places = places.toList(), collections = collections.map { CollectionItem(PlaceCollection(it, it), 1) }, isLoaded = true
    )

    // ==================== Loading ====================

    @Test
    fun `without a session it says so`() = runTest(dispatcher) {
        auth.currentSession = null
        val state = viewModel().uiState.value
        assertEquals(UiMessage.NOT_SIGNED_IN.text(), state.error)
        assertFalse(state.isLoading)
    }

    @Test
    fun `without a connection what is saved is shown with a notice`() = runTest(dispatcher) {
        repository.library.value = library(place("A"))
        sync.result = Result.failure(IllegalStateException("Unable to resolve host"))
        val state = viewModel().uiState.value
        assertEquals(listOf("A"), state.places.map { it.id })
        assertNull(state.error)
        assertEquals(UiMessage.SHOWING_SAVED_TRIPBOOK.text(), state.snackbarMessage)
    }

    @Test
    fun `a server that fails is not told as a missing connection`() = runTest(dispatcher) {
        repository.library.value = library(place("A"))
        sync.result = Result.failure(HttpException(503, "Failed to fetch the changes: 503 Service Unavailable"))
        val state = viewModel().uiState.value
        assertEquals(listOf("A"), state.places.map { it.id })
        val reason = UiMessage.SERVER_ANSWERED.text("503 Service Unavailable")
        assertEquals(UiMessage.WITH_REASON.text(UiMessage.TRIPBOOK_NOT_SYNCED.text(), reason), state.snackbarMessage)
    }

    @Test
    fun `without a connection and nothing saved it says why it is empty`() = runTest(dispatcher) {
        sync.result = Result.failure(IllegalStateException("Unable to resolve host"))
        val state = viewModel().uiState.value
        assertNotNull(state.error)
        assertNull(state.snackbarMessage)
        assertFalse(state.isUnavailable, "not reaching the server is not the same as it not having Tripbook")
    }

    /** The words of the exceptions are for whoever reads the log. */
    @Test
    fun `what the user reads never has the words of an exception`() = runTest(dispatcher) {
        sync.result = Result.failure(IllegalStateException("The server did not finish the sync"))
        assertEquals(UiMessage.TRIPBOOK_NOT_SYNCED.text(), viewModel().uiState.value.error)

        sync.result = Result.success(TripbookAvailability.AVAILABLE)
        val viewModel = viewModel()
        online.failure = IllegalArgumentException("Unexpected JSON token at offset 0: Expected start of the object")
        viewModel.mergeStops("a", "b")
        assertEquals(UiMessage.TRIPBOOK_ONLINE_FAILED.text(), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `what the server answers and that it was not reached are still told`() = runTest(dispatcher) {
        sync.result = Result.failure(HttpException(502, "Failed to fetch the changes: 502 Bad Gateway"))
        val answered = UiMessage.SERVER_ANSWERED.text("502 Bad Gateway")
        assertEquals(
            UiMessage.WITH_REASON.text(UiMessage.TRIPBOOK_NOT_SYNCED.text(), answered), viewModel().uiState.value.error
        )

        sync.result = Result.failure(IllegalStateException("Unable to resolve host"))
        val notReached = UiMessage.SERVER_NOT_REACHED.text()
        assertEquals(
            UiMessage.WITH_REASON.text(UiMessage.TRIPBOOK_NOT_SYNCED.text(), notReached), viewModel().uiState.value.error
        )
    }

    @Test
    fun `what happened with Tripbook closed is told when it opens and once`() = runTest(dispatcher) {
        notices.tell(UiMessage.TRIP_PHOTOS_NOT_ADDED.text())
        val viewModel = viewModel()
        assertEquals(UiMessage.TRIP_PHOTOS_NOT_ADDED.text(), viewModel.uiState.value.snackbarMessage)
        viewModel.snackbarShown()
        assertNull(viewModel().uiState.value.snackbarMessage)
    }

    @Test
    fun `a server without Tripbook is told`() = runTest(dispatcher) {
        sync.result = Result.success(TripbookAvailability.NOT_INSTALLED)
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isUnavailable)
        sync.result = Result.success(TripbookAvailability.AVAILABLE)
        viewModel.refresh()
        assertFalse(viewModel.uiState.value.isUnavailable)
    }

    @Test
    fun `coming back to the app asks for the news and going from one screen to another does not`() = runTest(dispatcher) {
        val viewModel = viewModel()
        assertEquals(1, sync.syncs)
        viewModel.onScreenOpened()
        assertEquals(1, sync.syncs)
        clock += 11.seconds
        viewModel.onScreenOpened()
        assertEquals(2, sync.syncs)
        viewModel.onScreenOpened()
        assertEquals(2, sync.syncs)
    }

    // ==================== Next adventures ====================

    @Test
    fun `the next adventures stay the same when a place changes and when the list is filtered`() = runTest(dispatcher) {
        val places = List(20) { place("p$it").withPhoto() }
        repository.library.value = library(*places.toTypedArray())
        val viewModel = viewModel()
        val shown = viewModel.uiState.value.nextAdventures.map { it.id }
        assertEquals(5, shown.size)
        repository.library.value = library(*(places + place("new").withPhoto()).toTypedArray())
        viewModel.setQuery("new")
        assertEquals(shown, viewModel.uiState.value.nextAdventures.map { it.id })
    }

    // ==================== Order and views ====================

    @Test
    fun `the order is turned round and is still there the next time`() = runTest(dispatcher) {
        repository.library.value = library(place("A", rating = 1), place("B", rating = 5))
        viewModel().run {
            setSort(PlaceSort.RATING)
            assertEquals(listOf("B", "A"), uiState.value.places.map { it.id })
            setAscending(true)
            assertEquals(listOf("A", "B"), uiState.value.places.map { it.id })
            clearFilter()
            assertEquals(listOf("A", "B"), uiState.value.places.map { it.id })
        }
        assertEquals(listOf("A", "B"), viewModel().uiState.value.places.map { it.id })
    }

    @Test
    fun `another order starts the way it is usually wanted`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.setAscending(false)
        viewModel.setSort(PlaceSort.NAME)
        assertTrue(viewModel.uiState.value.filter.isAscending)
        viewModel.setSort(PlaceSort.UPDATED)
        assertFalse(viewModel.uiState.value.filter.isAscending)
    }

    @Test
    fun `the collections are seen the way they were left`() = runTest(dispatcher) {
        viewModel().setCollectionsInGrid(true)
        assertTrue(viewModel().uiState.value.areCollectionsInGrid)
    }

    // ==================== Filters ====================

    @Test
    fun `a collection opens with all its places and choosing a status closes it`() = runTest(dispatcher) {
        repository.library.value = library(place("A", visited = true), place("B", collections = listOf("c")), collections = listOf("c"))
        val viewModel = viewModel()
        viewModel.setStatus(PlaceStatus.VISITED)
        assertEquals(listOf("A"), viewModel.uiState.value.places.map { it.id })
        viewModel.setCollection("c")
        assertEquals(listOf("B"), viewModel.uiState.value.places.map { it.id })
        assertNull(viewModel.uiState.value.filter.status)
        viewModel.setStatus(PlaceStatus.VISITED)
        assertNull(viewModel.uiState.value.openCollection)
    }

    @Test
    fun `a collection opens whole and the filters of all the places are still there when coming back`() = runTest(dispatcher) {
        repository.library.value = library(
            place("Best", rating = 5), place("Bare"), place("In", collections = listOf("c")), collections = listOf("c")
        )
        val viewModel = viewModel()
        viewModel.setFilter(PlaceFilter(query = "b", minRating = 4))
        viewModel.setCollection("c")
        assertEquals(listOf("In"), viewModel.uiState.value.places.map { it.id })
        assertEquals(0, viewModel.uiState.value.filter.hiddenCount)
        viewModel.setCollection(null)
        assertEquals(listOf("Best"), viewModel.uiState.value.places.map { it.id })
        assertEquals("b" to 4, viewModel.uiState.value.filter.let { it.query to it.minRating })
    }

    @Test
    fun `what is filtered in a collection stays in it`() = runTest(dispatcher) {
        repository.library.value = library(
            place("A"), place("B", collections = listOf("c", "d")), place("C", rating = 5, collections = listOf("c")),
            collections = listOf("c", "d")
        )
        val viewModel = viewModel()
        viewModel.setCollection("c")
        viewModel.setFilter(viewModel.uiState.value.filter.copy(minRating = 5))
        assertEquals(listOf("C"), viewModel.uiState.value.places.map { it.id })
        // On a tablet one goes straight from one to another.
        viewModel.setCollection("d")
        assertEquals(listOf("B"), viewModel.uiState.value.places.map { it.id })
        viewModel.setCollection(null)
        assertEquals(3, viewModel.uiState.value.places.size)
    }

    @Test
    fun `the order is the same inside a collection and out of it`() = runTest(dispatcher) {
        val viewModel = viewModel()
        repository.library.value = library(place("A", collections = listOf("c")), collections = listOf("c"))
        viewModel.setSort(PlaceSort.NAME)
        viewModel.setCollection("c")
        assertEquals(PlaceSort.NAME, viewModel.uiState.value.filter.sort)
        viewModel.setAscending(false)
        viewModel.setCollection(null)
        assertEquals(PlaceSort.NAME to false, viewModel.uiState.value.filter.let { it.sort to it.isAscending })
    }

    @Test
    fun `clearing the filters does not leave the collection that is open`() = runTest(dispatcher) {
        repository.library.value = library(place("A"), place("B", collections = listOf("c")), collections = listOf("c"))
        val viewModel = viewModel()
        viewModel.setCollection("c")
        viewModel.setFilter(viewModel.uiState.value.filter.copy(minRating = 5))
        assertEquals(emptyList(), viewModel.uiState.value.places)
        viewModel.clearFilter()
        assertEquals(listOf("B"), viewModel.uiState.value.places.map { it.id })
        assertEquals("c", viewModel.uiState.value.openCollection?.id)
    }

    @Test
    fun `when the chosen collection is deleted everything is shown again`() = runTest(dispatcher) {
        repository.library.value = library(place("A"), place("B", collections = listOf("c")), collections = listOf("c"))
        val viewModel = viewModel()
        viewModel.setCollection("c")
        repository.library.value = library(place("A"), place("B"))
        assertNull(viewModel.uiState.value.filter.collectionId)
        assertEquals(2, viewModel.uiState.value.places.size)
    }

    @Test
    fun `trips are filtered by kind and by name`() = runTest(dispatcher) {
        repository.trips.value = listOf(
            TripDetails(Trip("1", "Alps"), figures = TripFigures(4, 4, 24, 1, false), isShared = true),
            TripDetails(Trip("2", "Dolomites")),
        )
        val viewModel = viewModel()
        fun shown() = viewModel.uiState.value.trips.map { it.id }
        assertEquals(listOf(2, 1, 1, 1), TripFilter.entries.map { viewModel.uiState.value.tripCount(it) })
        viewModel.setTripFilter(TripFilter.PLANNED)
        assertEquals(listOf("2"), shown())
        viewModel.setTripFilter(TripFilter.ALL)
        viewModel.setTripQuery("alp")
        assertEquals(listOf("1"), shown())
    }

    // ==================== Changes ====================

    @Test
    fun `several changes in a row go up together a moment later`() = runTest(dispatcher) {
        repository.library.value = library(place("A", rating = 3))
        val viewModel = viewModel()
        val before = sync.syncs
        viewModel.setVisited("A", true)
        advanceTimeBy(1_000)
        viewModel.rate("A", 5)
        advanceTimeBy(1_500)
        assertEquals(before, sync.syncs, "it waits for the last one")
        advanceTimeBy(1_000)
        assertEquals(before + 1, sync.syncs)
        assertEquals(listOf("status A VISITED", "rate A 5"), repository.calls)
    }

    @Test
    fun `touching the star that is set takes the rating away`() = runTest(dispatcher) {
        repository.library.value = library(place("A", rating = 3))
        viewModel().rate("A", 3)
        assertEquals("rate A null", repository.calls.single())
    }

    @Test
    fun `a change made without a connection says nothing`() = runTest(dispatcher) {
        repository.library.value = library(place("A"))
        val viewModel = viewModel()
        sync.result = Result.failure(IllegalStateException("no network"))
        viewModel.setVisited("A", true)
        advanceTimeBy(5_000)
        assertNull(viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `a trip that ends before it starts is not saved`() = runTest(dispatcher) {
        val viewModel = viewModel()
        var saved: String? = null
        viewModel.saveTrip(TripDraft(name = "Alps", startDate = "2026-07-13", endDate = "2026-07-10")) { saved = it }
        assertNull(saved)
        assertEquals(UiMessage.TRIP_DATES_NOT_VALID.text(), viewModel.uiState.value.snackbarMessage)
        viewModel.saveTrip(TripDraft(name = "Alps", startDate = "2026-07-10", endDate = "2026-07-10")) { saved = it }
        assertEquals("t", saved)
    }

    @Test
    fun `an answer that could not be saved is told where the question is`() = runTest(dispatcher) {
        val question = TripbookAttention(7, AttentionKind.CONFLICT, TripbookThing.PLACE, "A", "A")
        val viewModel = viewModel()
        sync.answerFailure = IllegalStateException("disk full")
        viewModel.answer(question, AttentionAnswer.MINE)
        assertNotNull(viewModel.uiState.value.answerError)
        assertNull(viewModel.uiState.value.answeringRef)
        sync.answerFailure = null
        viewModel.answer(question, AttentionAnswer.MINE)
        assertNull(viewModel.uiState.value.answerError)
        assertEquals(listOf(AttentionAnswer.MINE), sync.answers)
    }

    @Test
    fun `the way by road is asked for when the stops are on the server and again when they change`() = runTest(dispatcher) {
        fun stop(id: String, lat: Double) = TripStop(Stop(id), 1, position = GeoPoint(lat, 10.0))
        fun trip(vararg stops: TripStop) = listOf(TripDetails(Trip("t", "Alps"), stops = stops.toList()))
        sync.pending.value = 1
        repository.trips.value = trip(stop("a", 47.0), stop("b", 46.0))
        val viewModel = viewModel()
        viewModel.tripOpened("t")
        advanceTimeBy(5_000)
        assertTrue(repository.calls.isEmpty(), "the server does not have the stops yet")
        sync.pending.value = 0
        advanceTimeBy(1_000)
        assertEquals(listOf("route t"), repository.calls)
        repository.trips.value = trip(stop("a", 47.0), stop("b", 45.0))
        advanceTimeBy(1_000)
        assertEquals(2, repository.calls.size)
        repository.trips.value = trip(stop("a", 47.0))
        viewModel.tripClosed("t")
        repository.trips.value = trip(stop("a", 47.0), stop("b", 44.0))
        advanceTimeBy(5_000)
        assertEquals(2, repository.calls.size, "nobody is looking at it")
    }

    /** A trip that was deleted elsewhere with three of its stops changed here: four changes and one question. */
    @Test
    fun `the way by road is asked for although something waits for an answer`() = runTest(dispatcher) {
        val stops = listOf(46.0, 47.0).map { TripStop(Stop("$it"), 1, position = GeoPoint(it, 10.0)) }
        repository.trips.value = listOf(TripDetails(Trip("t", "Alps"), stops = stops))
        sync.onlyHere.value = 4
        sync.attention.value =
            listOf(TripbookAttention(7, AttentionKind.DELETED_ELSEWHERE, TripbookThing.TRIP, "other", "Dolomites"))
        viewModel().tripOpened("t")
        advanceTimeBy(5_000)
        assertEquals(listOf("route t"), repository.calls)
    }

    @Test
    fun `the route of a trip is asked for although the one before says goodbye later`() = runTest(dispatcher) {
        val stops = listOf(46.0, 47.0).map { TripStop(Stop("$it"), 1, position = GeoPoint(it, 10.0)) }
        fun trip(id: String) = TripDetails(Trip(id, id), stops = stops)
        repository.trips.value = listOf(trip("a"), trip("b"))
        val viewModel = viewModel()
        viewModel.tripOpened("a")
        viewModel.tripOpened("b")
        viewModel.tripClosed("a")
        advanceTimeBy(60_000)
        assertEquals(listOf("route b"), repository.calls)
    }

    // ==================== The form ====================

    @Test
    fun `a place does not stay in a category that has been deleted from its form`() = runTest(dispatcher) {
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "Bled", category = "k") }
        form.deleteCategory("k")
        assertEquals("general", form.uiState.value.draft.category)
        assertEquals(listOf("deleteCategory k"), repository.calls)
    }

    @Test
    fun `a space at the end is not something the user has written`() = runTest(dispatcher) {
        val opened = place("A").place.copy(description = "text\n")
        repository.library.value = library(PlaceItem(opened))
        val form = form()
        form.open("A")
        form.edit { it.copy(rating = 5) }
        form.save()
        assertEquals("text" to "text", repository.saved.last().description to repository.before.last()?.description)
    }

    @Test
    fun `a new place is ready at once and closes when it is saved`() = runTest(dispatcher) {
        val form = form()
        form.open(null)
        assertTrue(form.uiState.value.isReady && form.uiState.value.isNew)
        form.edit { it.copy(name = "  Hallstatt ", link = "hallstatt.net") }
        form.addTag(" lake,")
        form.addTag("Lake")
        form.save()
        assertEquals("new-id", form.uiState.value.savedId)
        val saved = repository.saved.single()
        assertEquals(Triple("Hallstatt", "https://hallstatt.net", listOf("lake")), Triple(saved.name, saved.link, saved.tags))
    }

    @Test
    fun `saving twice adds one place`() = runTest(dispatcher) {
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "Hallstatt") }
        form.save()
        form.save()
        assertEquals(1, repository.saved.size, "the screen takes a moment to go")
    }

    @Test
    fun `what cannot be saved is told and the form stays as it is`() = runTest(dispatcher) {
        val form = form()
        form.open(null)
        form.edit { it.copy(description = "by the lake") }
        form.save()
        assertEquals(UiMessage.PLACE_NAME_REQUIRED.text(), form.uiState.value.error)
        form.edit { it.copy(name = "Hallstatt", link = "not a link") }
        assertNull(form.uiState.value.error, "it goes away when something is changed")
        form.save()
        assertEquals(UiMessage.PLACE_LINK_NOT_VALID.text(), form.uiState.value.error)
        assertEquals("by the lake", form.uiState.value.draft.description)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `what arrives from the server while editing does not touch the form`() = runTest(dispatcher) {
        repository.library.value = library(place("A"))
        val form = form()
        form.open("A")
        form.edit { it.copy(description = "mine") }
        repository.library.value = library(place("A", rating = 5))
        assertEquals("mine" to null, form.uiState.value.draft.let { it.description to it.rating })
        form.open("A")
        assertEquals("mine", form.uiState.value.draft.description, "a rotation opens it again")
        assertTrue(form.uiState.value.hasChanges)
    }

    @Test
    fun `what is found on the web does not touch what is written`() = runTest(dispatcher) {
        online.drafts += listOf(
            PlaceAutofill(AutofillStatus.RUNNING),
            PlaceAutofill(
                AutofillStatus.DONE,
                AutofillDraft(
                    name = "Hohenschwangau Castle", latitude = 47.55, longitude = 10.73, locationText = "Schwangau",
                    category = "place", description = "From the web", tags = listOf("castle", "Alps"),
                    photoSuggestions = listOf(PhotoSuggestion(fullUrl = "a"), PhotoSuggestion(fullUrl = "b"))
                )
            )
        )
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "hohenschwangau castle", description = "Mine", tags = listOf("alps")) }
        form.fillIn()
        assertTrue(form.uiState.value.isFillingIn)
        advanceTimeBy(10_000)
        val draft = form.uiState.value.draft
        assertEquals("Hohenschwangau Castle" to "Mine", draft.name to draft.description)
        assertEquals(Triple(47.55, "Schwangau", "place"), Triple(draft.latitude, draft.locationText, draft.category))
        assertEquals(listOf("alps", "castle"), draft.tags)
        form.toggleSuggestion(form.uiState.value.suggestions[1])
        assertEquals(listOf("b"), form.uiState.value.photosToImport.map { it.fullUrl })
    }

    @Test
    fun `a server that has not looked yet is not the same as finding nothing`() = runTest(dispatcher) {
        repeat(200) { online.drafts += PlaceAutofill(AutofillStatus.RUNNING) }
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "Bled") }
        form.fillIn()
        advanceTimeBy(5 * 60_000)
        assertTrue(form.uiState.value.isFillingIn, "the background jobs run every five minutes")
        form.edit { it.copy(description = "written meanwhile") }
        advanceTimeBy(2 * 60_000)
        assertEquals(UiMessage.WEB_SEARCH_LATE.text(), form.uiState.value.error)
        assertEquals("written meanwhile", form.uiState.value.draft.description)
    }

    @Test
    fun `finding nothing is told and leaves the form as it was`() = runTest(dispatcher) {
        online.drafts += PlaceAutofill(AutofillStatus.FAILED)
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "Nowhere") }
        form.fillIn()
        advanceTimeBy(10_000)
        assertEquals(UiMessage.PLACE_NOT_FOUND_ON_THE_WEB.text(), form.uiState.value.error)
        assertEquals("Nowhere", form.uiState.value.draft.name)
    }

    @Test
    fun `saving says what the form was opened with`() = runTest(dispatcher) {
        repository.library.value = library(place("A", rating = 2))
        val form = form()
        form.open("A")
        repository.library.value = library(place("A", rating = 5))
        form.edit { it.copy(description = "mine") }
        form.save()
        assertEquals(2, repository.before.single()?.rating, "what has arrived since is not the user's change")
    }

    @Test
    fun `a tag that is written and not confirmed is saved too`() = runTest(dispatcher) {
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "Bled") }
        form.setTagText("lake,")
        assertEquals(listOf("lake") to "", form.uiState.value.let { it.draft.tags to it.tagText })
        form.setTagText("summer")
        assertTrue(form.uiState.value.hasChanges)
        form.save()
        assertEquals(listOf("lake", "summer"), repository.saved.last().tags)
    }

    @Test
    fun `what was being written when the system closed the app is still there`() = runTest(dispatcher) {
        repository.library.value = library(place("A", rating = 5))
        val original = PlaceDraft(id = "A", name = "A", rating = 2)
        val form = form()
        form.restore(original.copy(description = "half written"), original)
        form.open("A")
        assertEquals("half written" to 2, form.uiState.value.draft.let { it.description to it.rating })
        assertTrue(form.uiState.value.hasChanges)
    }

    @Test
    fun `the photos go on being added one by one and only one failure is told`() = runTest(dispatcher) {
        repository.library.value = library(place("A"))
        val viewModel = viewModel()
        viewModel.addPhotos("A", listOf({ PickedImage(ByteArray(3), "image/jpeg") }, { null }, { PickedImage(ByteArray(5), "image/png") }))
        assertEquals(listOf("photo A 3 image/jpeg", "photo A 5 image/png"), repository.calls)
        assertEquals(UiMessage.PHOTO_NOT_ADDED.text(), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `a trip goes to a file and comes from another`() = runTest(dispatcher) {
        repository.trips.value = listOf(TripDetails(Trip("t", "Alps: 2026/27")))
        val viewModel = viewModel()
        viewModel.exportGpx("t")
        assertEquals("Alps 2026 27.gpx" to "<gpx/>", viewModel.uiState.value.gpx?.let { it.name to it.text })
        viewModel.gpxKept(null)
        assertNull(viewModel.uiState.value.gpx)
        assertNull(viewModel.uiState.value.snackbarMessage, "they have changed their mind")

        viewModel.importGpx("t", "<gpx><wpt/></gpx>")
        assertEquals(UiMessage.GPX_STOPS_ADDED.count(2), viewModel.uiState.value.snackbarMessage)
        online.calls.clear()
        viewModel.importGpx("t", "a photo")
        viewModel.importGpx("t", null)
        assertEquals(emptyList(), online.calls, "the server is not asked for what is not GPX")
        assertEquals(UiMessage.GPX_NOT_READ.text(), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `the settings that the server keeps`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.setPhotoFolder(" /Photos/Trips/ ")
        viewModel.setMatchRadius(10)
        viewModel.setMatchRadius(450)
        assertEquals(listOf("folder Photos/Trips", "radius 50", "radius 450"), online.calls)
        viewModel.setPhotoFolder(" / ")
        assertEquals(UiMessage.FOLDER_REQUIRED.text(), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `immich is connected and disconnected from the settings`() = runTest(dispatcher) {
        online.immich = ImmichStatus(configured = true)
        val viewModel = viewModel()
        assertNull(viewModel.uiState.value.immich)
        viewModel.loadImmich()
        assertEquals(false, viewModel.uiState.value.immich?.connected)
        viewModel.connectImmich(" key ")
        assertEquals(true, viewModel.uiState.value.immich?.connected)
        assertTrue("connect key" in online.calls)
        viewModel.disconnectImmich()
        assertEquals(false, viewModel.uiState.value.immich?.connected)
    }

    @Test
    fun `a tag is not left without a name`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.renameTag(PlaceTag("lago", "lago", 2), "  ")
        assertEquals(emptyList(), repository.calls)
        assertNotNull(viewModel.uiState.value.snackbarMessage)
        viewModel.renameTag(PlaceTag("lago", "lago", 2), " Lake ")
        viewModel.removeTag(PlaceTag("mar", "mar", 1))
        assertEquals(listOf("tag lago Lake", "tag mar null"), repository.calls)
    }

    @Test
    fun `a photo of a place moves one step and not out of the row`() = runTest(dispatcher) {
        val photos = listOf("a", "b", "c").map { PlacePhoto(it) }
        repository.library.value = PlaceLibrary(places = listOf(place("A").copy(photos = photos)))
        val viewModel = viewModel()
        viewModel.movePlacePhoto("A", "a", -1)
        viewModel.movePlacePhoto("A", "c", 1)
        viewModel.movePlacePhoto("A", "gone", 1)
        assertEquals(emptyList(), repository.calls)
        viewModel.movePlacePhoto("A", "a", 1)
        assertEquals(listOf("photos [b, a, c]"), repository.calls)
    }

    @Test
    fun `the map goes to a place that the filter leaves out`() = runTest(dispatcher) {
        repository.library.value = library(place("A"), place("B"))
        val viewModel = viewModel()
        viewModel.setQuery("B")
        viewModel.showOnMap("B")
        assertEquals("B", viewModel.uiState.value.filter.query, "it is among the ones in view")
        viewModel.showOnMap("A")
        assertEquals("" to "A", viewModel.uiState.value.let { it.filter.query to it.placeOnMap })
        viewModel.placeOnMapShown()
        assertNull(viewModel.uiState.value.placeOnMap)
    }

    @Test
    fun `the new photos are looked for where the others came from`() = runTest(dispatcher) {
        repository.trips.value = listOf(
            TripDetails(Trip("t", "Alps", source = TripSource("folder", "12"))), TripDetails(Trip("bare", "Without photos"))
        )
        val viewModel = viewModel()
        viewModel.addNewPhotos("bare")
        assertEquals(emptyList(), online.calls)
        viewModel.addNewPhotos("t")
        assertEquals(listOf("new t folder 12"), online.calls)
        assertEquals(UiMessage.NO_NEW_TRIP_PHOTOS.text(), viewModel.uiState.value.snackbarMessage)
        online.newPhotos = 3
        viewModel.addNewPhotos("t")
        assertEquals(UiMessage.TRIP_PHOTOS_ADDED.count(3), viewModel.uiState.value.snackbarMessage)
        viewModel.rereadPhotos("t")
        assertEquals(UiMessage.TRIP_PHOTOS_UPDATED.count(3), viewModel.uiState.value.snackbarMessage)
    }

    @Test
    fun `a place made from a stop gets its first photo`() = runTest(dispatcher) {
        val stop = TripStop(Stop("s"), 1, photos = listOf(TripPhoto("first"), TripPhoto("second")))
        repository.trips.value = listOf(TripDetails(Trip("t", "Alps"), stops = listOf(stop, TripStop(Stop("bare"), 2))))
        val viewModel = viewModel()
        viewModel.placeSaved("p", fromStopId = "s")
        viewModel.placeSaved("q", fromStopId = "bare")
        assertEquals(listOf("tripPhoto p first"), online.calls)

        online.failure = IllegalStateException("Unable to resolve host")
        viewModel.placeSaved("p", fromStopId = "s")
        assertNotNull(viewModel.uiState.value.snackbarMessage, "the place is there and its photo is not")
    }

    @Test
    fun `a new place says which ones it may already be`() = runTest(dispatcher) {
        repository.library.value = library(place("Lago de Bled"), place("Hallstatt"))
        val form = form()
        form.open(null)
        form.edit { it.copy(name = "bled") }
        assertEquals(listOf("Lago de Bled"), form.uiState.value.duplicates.map { it.id })
        form.edit { it.copy(name = "Oporto") }
        assertEquals(emptyList(), form.uiState.value.duplicates)
        val edited = form()
        edited.open("Hallstatt")
        edited.edit { it.copy(name = "Lago de Bled") }
        assertEquals(emptyList(), edited.uiState.value.duplicates, "it is not a new one")
    }

    @Test
    fun `a form can start with something written`() = runTest(dispatcher) {
        val form = form()
        form.open(null, PlaceDraft(id = "ignored", name = "From a stop"))
        assertTrue(form.uiState.value.isNew)
        assertFalse(form.uiState.value.hasChanges)
        assertEquals("From a stop", form.uiState.value.draft.name)
    }
}
