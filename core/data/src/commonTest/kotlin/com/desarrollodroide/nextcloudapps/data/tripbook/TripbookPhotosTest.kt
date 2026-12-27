package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionKind
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The photos of a place, from the phone to the server. */
class TripbookPhotosTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = TripbookSyncManager(server, store, dao, PlacePhotoUploader(server, store, dao, files))
    private val image = byteArrayOf(1, 2, 3)

    private suspend fun photos() = repository.observeLibrary(account).first().places.single().photos
    private suspend fun attention() = sync.observeAttention(account).first()
    private suspend fun pending() = sync.observePendingSyncCount(account).first()

    private suspend fun addPhoto(): String {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        return repository.addPlacePhoto(account, place, image, "image/jpeg")
    }

    @Test
    fun `a photo is seen from this device until the server has its image`() = runTest {
        val id = addPhoto()
        val local = assertNotNull(photos().single().localPath)
        assertTrue(local.endsWith("uploads/$id.jpg"))
        assertEquals(2, pending(), "the place and its photo")

        sync.sync(account).getOrThrow()

        assertContentEquals(image, server.images[id])
        assertNull(photos().single().localPath)
        assertNotNull(photos().single().fileId)
        assertEquals(0, pending())
        assertFalse(files.exists("uploads/$id.jpg"), "the copy is not needed any more")
    }

    @Test
    fun `without a connection for the image it waits with its copy`() = runTest {
        val id = addPhoto()
        server.uploadFailure = IllegalStateException("no network")
        assertTrue(sync.sync(account).isFailure)
        assertEquals(1, pending(), "the place and the row are up")
        assertNotNull(photos().single().localPath)
        assertTrue(attention().isEmpty())

        server.uploadFailure = null
        assertEquals(1, sync.pushPending(account).getOrThrow())
        assertContentEquals(image, server.images[id])
    }

    @Test
    fun `an image the server does not take is asked about and is not lost`() = runTest {
        val id = addPhoto()
        server.uploadFailure = HttpException(415, "not an image")
        sync.sync(account).getOrThrow()
        val question = attention().single()
        assertEquals(AttentionKind.REFUSED to "Bled", question.kind to question.name)
        assertTrue(files.exists("uploads/$id.jpg"))

        server.uploadFailure = null
        sync.sync(account).getOrThrow()
        assertTrue(server.images.isEmpty(), "the same image is not sent over and over")
        sync.answer(account, question, AttentionAnswer.RETRY)
        sync.sync(account).getOrThrow()
        assertContentEquals(image, server.images[id])
        assertTrue(attention().isEmpty())
    }

    @Test
    fun `discarding it takes the photo away`() = runTest {
        val id = addPhoto()
        server.uploadFailure = HttpException(413, "too large")
        sync.sync(account).getOrThrow()
        sync.answer(account, attention().single(), AttentionAnswer.DISCARD)
        sync.sync(account).getOrThrow()
        assertTrue(photos().isEmpty() && attention().isEmpty())
        assertNull(server.row(TripbookType.PHOTO, id))
        assertFalse(files.exists("uploads/$id.jpg"))
    }

    @Test
    fun `a server that fails with it does not stop the other changes`() = runTest {
        addPhoto()
        server.uploadFailure = HttpException(500, "boom")
        repeat(PlacePhotoUploader.MAX_FAILURES) { sync.sync(account).getOrThrow() }
        assertEquals(AttentionKind.STUCK, attention().single().kind)
    }

    /** In a new place, each one with its own image. */
    private suspend fun addPhotos(count: Int): List<String> {
        val place = repository.savePlace(account, PlaceDraft(name = "Bled"))
        return List(count) { repository.addPlacePhoto(account, place, byteArrayOf(it.toByte()), "image/jpeg") }
    }

    @Test
    fun `a photo that is cut does not stop the ones behind it`() = runTest {
        val (first, second, third) = addPhotos(3)
        server.onUpload = { if (it == first) throw IllegalStateException("timeout") }

        sync.sync(account)

        assertEquals(setOf(second, third), server.images.keys)
        assertEquals(1, pending(), "it waits for the next time")
        assertTrue(attention().isEmpty())
    }

    /** Each one can take minutes to fail. */
    @Test
    fun `without a connection two photos are enough to know it`() = runTest {
        addPhotos(5)
        var asked = 0
        server.onUpload = {
            asked++
            throw IllegalStateException("no network")
        }

        assertTrue(sync.sync(account).isFailure)

        assertEquals(2, asked)
    }

    @Test
    fun `the photos that are always cut do not leave the others without their turn`() = runTest {
        val photos = addPhotos(4)
        server.onUpload = { if (it in photos.take(2)) throw IllegalStateException("timeout") }

        repeat(2) { sync.sync(account) }

        assertEquals(photos.drop(2).toSet(), server.images.keys)
    }

    @Test
    fun `a server that is not well does not use up the tries of a photo`() = runTest {
        addPhoto()
        listOf(401, 403, 404, 408, 423, 429, 502, 503, 504).forEach { status ->
            server.uploadFailure = HttpException(status, "Failed to upload a photo: $status")
            repeat(PlacePhotoUploader.MAX_FAILURES) { sync.sync(account) }
            assertTrue(attention().isEmpty(), "after some $status it is taken for one that the server does not want")
        }

        server.uploadFailure = null
        sync.sync(account).getOrThrow()

        assertEquals(1, server.images.size)
    }

    @Test
    fun `a server that is not well is not asked for each photo`() = runTest {
        addPhotos(5)
        var asked = 0
        server.onUpload = {
            asked++
            throw HttpException(503, "Failed to upload a photo: 503 Service Unavailable")
        }

        sync.sync(account)

        assertEquals(1, asked)
    }

    @Test
    fun `a photo that is locked on the server lets the others go`() = runTest {
        val (first, second) = addPhotos(2)
        server.onUpload = { if (it == first) throw HttpException(423, "Failed to upload a photo: 423 Locked") }

        sync.sync(account).getOrThrow()

        assertEquals(setOf(second), server.images.keys)
    }

    @Test
    fun `a photo that was deleted elsewhere stops waiting`() = runTest {
        val id = addPhoto()
        server.uploadFailure = IllegalStateException("no network")
        sync.sync(account)
        server.uploadFailure = null
        server.delete(TripbookType.PHOTO, id)

        // In the background nothing is downloaded on its own.
        sync.pushPending(account).getOrThrow()

        assertEquals(0, pending())
        assertFalse(files.exists("uploads/$id.jpg"))
    }

    @Test
    fun `an image that went up is not sent again because the download after it failed`() = runTest {
        addPhoto()
        var sent = 0
        server.onUpload = {
            sent++
            server.onPull = { throw IllegalStateException("no network") }
        }
        sync.sync(account)
        assertNotNull(photos().single().localPath, "it goes on being seen")
        assertEquals(0, pending(), "there is nothing left to send")

        server.onPull = {}
        sync.sync(account).getOrThrow()

        assertEquals(1, sent)
        assertNull(photos().single().localPath)
    }

    @Test
    fun `a photo that is deleted before going up leaves no file`() = runTest {
        val id = addPhoto()
        repository.deletePlacePhoto(account, id)
        assertFalse(files.exists("uploads/$id.jpg"))
        sync.sync(account).getOrThrow()
        assertTrue(server.images.isEmpty() && photos().isEmpty())
    }
}
