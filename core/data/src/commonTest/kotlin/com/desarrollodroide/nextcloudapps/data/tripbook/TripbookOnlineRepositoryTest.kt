package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.model.tripbook.TripSource
import com.desarrollodroide.nextcloudapps.network.api.tripbook.PhotoImportRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** What only the server does, with changes and photos of the phone still waiting. */
class TripbookOnlineRepositoryTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val api = FakeTripbookOnlineApi(server)
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = TripbookSyncManager(server, store, dao, PlacePhotoUploader(server, store, dao, files))

    private fun TestScope.online() = TripbookOnlineRepositoryImpl(api, sync, store, backgroundScope)

    private suspend fun trip() = repository.observeTrips(account).first().single()

    /** A trip with two stops, on the phone and on the server. */
    private suspend fun syncedTrip(): String {
        val id = repository.saveTrip(account, TripDraft(name = "Alps"))
        listOf("Bled", "Vintgar").forEach { repository.saveStop(account, StopDraft(tripId = id, name = it)) }
        sync.sync(account).getOrThrow()
        return id
    }

    private suspend fun addPhoto() {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        repository.addPlacePhoto(account, place, byteArrayOf(1, 2, 3), "image/jpeg")
    }

    // ==================== The link ====================

    @Test
    fun `a trip stops being shared although a photo does not go up`() = runTest(timeout = 20.seconds) {
        val trip = syncedTrip()
        val online = online()
        online.saveShare(account, trip, TripShare())
        assertTrue(trip().isShared)
        addPhoto()
        server.uploadFailure = IllegalStateException("timeout")

        online.stopSharing(account, trip)

        assertNull(api.links[trip], "anybody could go on seeing it")
        assertFalse(trip().isShared)
    }

    @Test
    fun `what a link shows is changed although the changes of the phone do not go up`() = runTest(timeout = 20.seconds) {
        val trip = syncedTrip()
        val online = online()
        val link = online.saveShare(account, trip, TripShare(showNotes = true))
        repository.savePlace(account, PlaceDraft(name = "Bled"))
        server.onPush = { throw IllegalStateException("timeout") }

        online.saveShare(account, trip, link.copy(showNotes = false))

        assertEquals(false, api.links[trip]?.showNotes, "the notes were to be hidden")
    }

    /** The server cannot make a link of a trip that it does not have. */
    @Test
    fun `a trip that has just been made goes up before its link`() = runTest(timeout = 20.seconds) {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))

        val link = online().saveShare(account, trip, TripShare())

        assertTrue(link.url.isNotEmpty())
        assertNotNull(server.row(TripbookType.TRIP, trip))
    }

    // ==================== Stops and photos ====================

    @Test
    fun `joining two stops does not wait for the photos`() = runTest(timeout = 20.seconds) {
        syncedTrip()
        val (first, second) = trip().stops.map { it.id }
        addPhoto()
        val photo = CompletableDeferred<Unit>()
        server.onUpload = { photo.await() }

        val joining = launch { online().mergeStops(account, second, first) }
        // By the clock of the wall: the sync has its own threads.
        val isDone = withContext(Dispatchers.Default) { withTimeoutOrNull(5.seconds) { joining.join() } } != null
        val stops = trip().stops.map { it.id }
        photo.complete(Unit)

        assertTrue(isDone, "the user has a notice in front that cannot be closed")
        assertEquals(listOf(first), stops, "and what has changed is already here")
    }

    @Test
    fun `the photos that were waiting go up after what the user asked for`() = runTest(timeout = 20.seconds) {
        syncedTrip()
        val (first, second) = trip().stops.map { it.id }
        addPhoto()

        online().mergeStops(account, second, first)

        dao.uploads.first { it.isEmpty() }
        assertEquals(1, server.images.size)
    }

    @Test
    fun `new photos come from where the others did and leave the hidden ones hidden`() = runTest(timeout = 20.seconds) {
        val trip = syncedTrip()
        online().addNewPhotos(account, trip, TripSource("folder", "12"))
        online().addNewPhotos(account, trip, TripSource("immich", "abc"))
        online().addNewPhotos(account, trip, TripSource("album", "Summer"))
        assertEquals(
            listOf(
                PhotoImportRequest(folderId = 12, onlyNew = true),
                PhotoImportRequest(immichAlbumId = "abc", onlyNew = true),
                PhotoImportRequest(fileIds = listOf(1, 2, 3), album = "Summer", onlyNew = true)
            ),
            api.imports
        )
    }

    @Test
    fun `half an album that did arrive is seen`() = runTest(timeout = 20.seconds) {
        val trip = syncedTrip()
        api.albumSize = 4_000
        api.before = { request -> if (request == 2) throw IllegalStateException("connection lost") }

        val result = runCatching { online().importPhotos(account, trip, PhotoSource.Album("Summer")) }

        assertTrue(result.isFailure, "the other half is missing")
        repository.observeTrips(account).first { trips -> trips.single().days.sumOf { it.loosePhotos.size } == 1 }
    }

    @Test
    fun `what the server did without its answer arriving is seen`() = runTest(timeout = 20.seconds) {
        syncedTrip()
        val (first, second) = trip().stops.map { it.id }
        api.losesAnswers = true

        val result = runCatching { online().mergeStops(account, second, first) }

        assertTrue(result.isFailure)
        repository.observeTrips(account).first { trips -> trips.single().stops.map { it.id } == listOf(first) }
    }
}
