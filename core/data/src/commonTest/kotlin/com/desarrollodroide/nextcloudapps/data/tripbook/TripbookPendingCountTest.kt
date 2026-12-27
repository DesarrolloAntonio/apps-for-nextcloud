package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.domain.sync.TripbookOfflineModule
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What can go up without anybody saying anything. If it counted something that waits for the user, the upload of the
 * background would try for ever, and what is written in the other modules would not start one.
 */
class TripbookPendingCountTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = TripbookSyncManager(server, store, dao, PlacePhotoUploader(server, store, dao, files))
    private val module = TripbookOfflineModule(sync, repository)

    private suspend fun toUpload() = module.observePendingCount(account).first()
    private suspend fun onlyHere() = module.observeOnlyHereCount(account).first()

    private suspend fun addPhoto(place: String) = repository.addPlacePhoto(account, place, byteArrayOf(1), "image/jpeg")

    /** The server is well and nobody has answered anything: whatever could go has gone. */
    private suspend fun assertOnlyTheUserCanGoOn(waiting: Int) {
        module.pushPending(account).getOrThrow()
        assertEquals(0 to waiting, toUpload() to onlyHere())

        server.received.clear()
        module.pushPending(account).getOrThrow()
        assertTrue(server.received.isEmpty(), "there is nothing to ask the server for")
    }

    @Test
    fun `a new place with its photo is two things that wait`() = runTest {
        addPhoto(repository.savePlace(account, PlaceDraft(name = "Bled")))
        assertEquals(2 to 2, toUpload() to onlyHere())

        assertOnlyTheUserCanGoOn(waiting = 0)

        assertEquals(1, server.images.size)
    }

    @Test
    fun `a text that has changed on both sides waits for the user`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled", description = "A lake"))
        module.pushPending(account).getOrThrow()
        server.edit(TripbookType.PLACE, place, "description" to JsonPrimitive("Theirs"))
        repository.setPlaceDescription(account, place, "Mine", before = "A lake")
        assertEquals(1, toUpload())

        assertOnlyTheUserCanGoOn(waiting = 1)
    }

    @Test
    fun `what hangs from a place that the server does not take waits with it`() = runTest {
        val trip = repository.saveTrip(account, TripDraft(name = "Alps"))
        val lakes = repository.saveCollection(account, PlaceCollection(name = "Lakes"))
        val place = repository.savePlace(account, PlaceDraft(name = "", collectionIds = listOf(lakes)))
        repository.saveStop(account, StopDraft(tripId = trip, placeId = place))
        addPhoto(place)

        // The place, that it is in the collection, its stop and its photo.
        assertOnlyTheUserCanGoOn(waiting = 4)

        // Once it is corrected all of it can go, and it goes.
        repository.savePlace(account, PlaceDraft(id = place, name = "Bled", collectionIds = listOf(lakes)), PlaceDraft(id = place, collectionIds = listOf(lakes)))
        assertEquals(4, toUpload())
        assertOnlyTheUserCanGoOn(waiting = 0)
        assertEquals(1, server.images.size)
    }

    @Test
    fun `the photo of a place that was deleted elsewhere waits for what is said of the place`() = runTest {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled", description = "A lake"))
        server.uploadFailure = IllegalStateException("no network")
        addPhoto(place)
        module.pushPending(account)
        assertEquals(1, toUpload(), "the image")
        repository.setPlaceDescription(account, place, "Mine", before = "A lake")
        server.uploadFailure = null
        server.delete(TripbookType.PLACE, place)
        sync.sync(account).getOrThrow()

        assertOnlyTheUserCanGoOn(waiting = 2)

        sync.answer(account, sync.observeAttention(account).first().single(), AttentionAnswer.CREATE_AGAIN)
        assertEquals(2, toUpload(), "the place and its photo are new ones")
        assertOnlyTheUserCanGoOn(waiting = 0)
        assertEquals(1, server.images.size)
    }

    @Test
    fun `an image that the server does not take waits for the user`() = runTest {
        addPhoto(repository.savePlace(account, PlaceDraft(name = "Bled")))
        server.uploadFailure = HttpException(413, "Failed to upload a photo: 413 Payload Too Large")

        assertOnlyTheUserCanGoOn(waiting = 1)

        server.uploadFailure = null
        sync.answer(account, sync.observeAttention(account).first().single(), AttentionAnswer.RETRY)
        assertEquals(1, toUpload())
    }
}
