package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

/** What had been started when the session was closed does not write any more: whoever signs in next would find it. */
class TripbookSignOutTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = TripbookSyncManager(server, store, dao, PlacePhotoUploader(server, store, dao, files))

    private suspend fun addPhoto(place: String) = repository.addPlacePhoto(account, place, byteArrayOf(1), "image/jpeg")

    private fun assertNothingIsLeft() {
        assertEquals(FakeTripbookStore.Data(), store.data.value)
        assertEquals(emptyList(), dao.uploads.value)
        assertEquals(emptyList(), dao.routes.value)
        val images = Path(files.absolute("uploads"))
        assertEquals(emptyList(), if (SystemFileSystem.exists(images)) SystemFileSystem.list(images).toList() else emptyList())
    }

    @Test
    fun `the photos that were still to be added are not`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        addPhoto(place)

        repository.clearLocalCache()
        repeat(3) { runCatching { addPhoto(place) } }

        assertNothingIsLeft()
    }

    @Test
    fun `the photo that was going up is not written down again`() = runTest {
        addPhoto(repository.savePlace(account, PlaceDraft(name = "Bled")))
        server.onUpload = {
            repository.clearLocalCache()
            throw HttpException(500, "Failed to upload a photo: 500 Internal Server Error")
        }

        sync.sync(account)

        assertNothingIsLeft()
    }

    @Test
    fun `a route that arrives late is not kept`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        server.routes[trip] = TripRoute()
        repository.refreshRoute(account, trip)
        assertEquals(1, dao.routes.value.size)
        server.onRoute = { repository.clearLocalCache() }

        repository.refreshRoute(account, trip)

        assertNothingIsLeft()
    }

    @Test
    fun `a link that is made late is not written down`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        sync.sync(account).getOrThrow()
        val api = FakeTripbookOnlineApi(server)
        api.before = { repository.clearLocalCache() }

        TripbookOnlineRepositoryImpl(api, sync, store, backgroundScope).saveShare(account, trip, TripShare())

        assertNothingIsLeft()
    }

    /** Both wait for a sync that has the database, and the change comes last. */
    @Test
    fun `a change that was waiting for its turn is not made`() = runTest {
        val hasTheDatabase = CompletableDeferred<Unit>()
        launch { store.write(account.id) { hasTheDatabase.await() } }
        runCurrent()
        launch { repository.clearLocalCache() }
        runCurrent()
        launch { repository.savePlace(account, PlaceDraft(name = "Bled")) }
        runCurrent()

        hasTheDatabase.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertNothingIsLeft()
    }
}
