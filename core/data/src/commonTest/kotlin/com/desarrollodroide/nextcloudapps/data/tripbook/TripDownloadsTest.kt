package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapArea
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.DownloadStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A trip on the device: its photos and its maps. */
@OptIn(ExperimentalCoroutinesApi::class)
class TripDownloadsTest {

    private val account = NextcloudAccount(
        id = "alice@https://cloud.test.com", serverUrl = "https://cloud.test.com", username = "alice", appPassword = "pw"
    )
    private val server = FakeTripbookServer()
    private val dao = FakeTripbookDao()
    private val store = FakeTripbookStore(dao)
    private val files = testFiles()
    private val repository = TripbookRepositoryImpl(store, dao, server, files)
    private val sync = TripbookSyncManager(server, store, dao, PlacePhotoUploader(server, store, dao, files))

    private val maps = object : OfflineMaps {
        val kept = mutableMapOf<String, List<MapArea>>()

        /** A map that never arrives: what it waits for has been deleted. */
        var neverEnds = false

        override suspend fun download(id: String, areas: List<MapArea>, onProgress: (Float) -> Unit): Long {
            if (neverEnds) awaitCancellation()
            kept[id] = areas
            onProgress(1f)
            return 1_000
        }

        override suspend fun delete(id: String) {
            kept -= id
        }

        override suspend fun deleteAll() = kept.clear()
    }

    private fun TestScope.downloads() = TripDownloadsRepositoryImpl(
        server, repository, dao, files, maps, CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
    )

    private fun photo(trip: String, takenAt: String): String = uuidV7().also { id ->
        server.add(
            TripbookType.TRIP_PHOTO, id, "tripId" to JsonPrimitive(trip), "fileId" to JsonPrimitive(1),
            "takenAt" to JsonPrimitive(takenAt)
        )
    }

    private suspend fun trip(): String {
        val id = repository.saveTrip(account, TripDraft(name = "Alps"))
        repository.saveStop(account, StopDraft(tripId = id, name = "Bled", latitude = 46.36, longitude = 14.09))
        sync.sync(account).getOrThrow()
        return id
    }

    /** What is left when the job, which goes on its own, has ended. */
    private suspend fun TripDownloadsRepositoryImpl.settled(trip: String) =
        observeDownloads(account).first { it[trip]?.status != DownloadStatus.DOWNLOADING }[trip]

    private suspend fun shown() = repository.observeTrips(account).first().single().days.flatMap { it.loosePhotos }

    @Test
    fun `a trip is kept with its photos and its maps`() = runTest {
        val trip = trip()
        photo(trip, "2026-07-10T09:00:00")
        photo(trip, "2026-07-11T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()

        downloads.download(account, trip)

        assertEquals(DownloadStatus.READY, downloads.settled(trip)!!.status)
        assertEquals(1_200L, downloads.observeDownloads(account).first { it.getValue(trip).bytes > 1_000 }.getValue(trip).bytes)
        assertEquals(2, shown().count { files.exists("trips/$trip/${it.id}") && it.localPath != null })
        assertEquals(1, maps.kept.size)
    }

    @Test
    fun `it never seems to be left halfway when it ends`() = runTest {
        val trip = trip()
        photo(trip, "2026-07-10T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()
        repeat(30) {
            downloads.download(account, trip)
            assertEquals(DownloadStatus.READY, downloads.settled(trip)!!.status)
            downloads.remove(account, trip)
        }
    }

    @Test
    fun `closing the session halfway leaves nothing of the account`() = runTest {
        val trip = trip()
        photo(trip, "2026-07-10T09:00:00")
        photo(trip, "2026-07-11T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()
        // The session is closed while the first image is on its way.
        server.previewFailure = {
            dao.downloads.value = emptyList()
            null
        }
        downloads.download(account, trip)
        downloads.settled(trip)
        assertTrue(dao.offlinePhotos.value.isEmpty() && dao.downloads.value.isEmpty() && maps.kept.isEmpty())
    }

    @Test
    fun `a session that is closed while a map is on its way does not block the next downloads`() = runTest {
        val trip = trip()
        val downloads = downloads()
        maps.neverEnds = true
        downloads.download(account, trip)
        val closing = TripbookRepositoryImpl(store, dao, server, files, maps, downloads::stopAll)
        closing.clearLocalCache()
        val left = downloads.observeDownloads(account).first().values
        assertTrue(left.none { it.status == DownloadStatus.DOWNLOADING }, "nothing is on its way any more")

        maps.neverEnds = false
        sync.sync(account).getOrThrow()
        downloads.download(account, trip)
        assertEquals(DownloadStatus.READY, downloads.settled(trip)!!.status)
    }

    @Test
    fun `a map that does not move forward is left halfway and lets the others go on`() = runTest {
        val trip = trip()
        val downloads = downloads()
        maps.neverEnds = true
        downloads.download(account, trip)
        advanceTimeBy(4 * 60_000L)
        assertEquals(DownloadStatus.INCOMPLETE, downloads.settled(trip)!!.status)
        maps.neverEnds = false
        downloads.download(account, trip)
        assertEquals(DownloadStatus.READY, downloads.settled(trip)!!.status)
    }

    @Test
    fun `a trip that is not there any more leaves no download behind`() = runTest {
        val trip = trip()
        val downloads = downloads()
        repository.deleteTrip(account, trip)
        downloads.download(account, trip)
        downloads.settled(trip)
        assertTrue(dao.downloads.value.isEmpty() && maps.kept.isEmpty())
    }

    @Test
    fun `one that is cut goes on from where it was`() = runTest {
        val trip = trip()
        val first = photo(trip, "2026-07-10T09:00:00")
        val second = photo(trip, "2026-07-11T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()
        server.previewFailure = { path -> if (second in path) IllegalStateException("no network") else null }
        downloads.download(account, trip)
        assertEquals(DownloadStatus.INCOMPLETE, downloads.settled(trip)!!.status)
        assertTrue(files.exists("trips/$trip/$first"), "what has arrived is good")

        server.previewFailure = { null }
        server.previews.clear()
        downloads.refresh(account)
        assertEquals(DownloadStatus.READY, downloads.settled(trip)!!.status)
        assertTrue(server.previews.single().contains(second), "only what is missing: ${server.previews}")
    }

    @Test
    fun `what is new in the trip comes by itself and what is gone goes`() = runTest {
        val trip = trip()
        val old = photo(trip, "2026-07-10T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()
        downloads.download(account, trip)
        downloads.settled(trip)
        server.previews.clear()
        downloads.refresh(account)
        downloads.settled(trip)
        assertTrue(server.previews.isEmpty(), "nothing has changed")

        server.edit(TripbookType.TRIP_PHOTO, old, "hidden" to JsonPrimitive(true))
        val new = photo(trip, "2026-07-12T09:00:00")
        sync.sync(account).getOrThrow()
        downloads.refresh(account)
        downloads.settled(trip)
        assertFalse(files.exists("trips/$trip/$old"))
        assertTrue(files.exists("trips/$trip/$new"))
    }

    @Test
    fun `a photo whose file is gone does not stop the others nor is asked for again`() = runTest {
        val trip = trip()
        val gone = photo(trip, "2026-07-10T09:00:00")
        photo(trip, "2026-07-11T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()
        server.previewFailure = { path -> if (gone in path) HttpException(404, "gone") else null }
        downloads.download(account, trip)
        assertEquals(DownloadStatus.READY, downloads.settled(trip)!!.status)
        assertEquals(null, shown().first { it.id == gone }.localPath)
        server.previews.clear()
        downloads.refresh(account)
        downloads.settled(trip)
        assertTrue(server.previews.isEmpty())
    }

    @Test
    fun `taking it away leaves nothing on the device`() = runTest {
        val trip = trip()
        val id = photo(trip, "2026-07-10T09:00:00")
        sync.sync(account).getOrThrow()
        val downloads = downloads()
        downloads.download(account, trip)
        downloads.settled(trip)
        assertNotNull(shown().single().localPath)
        downloads.remove(account, trip)
        assertFalse(files.exists("trips/$trip/$id"))
        assertTrue(maps.kept.isEmpty() && dao.offlinePhotos.value.isEmpty() && dao.downloads.value.isEmpty())
        assertEquals(null, shown().single().localPath)

        downloads.download(account, trip)
        downloads.settled(trip)
        repository.deleteTrip(account, trip)
        downloads.refresh(account)
        assertTrue(dao.downloads.value.isEmpty(), "the trip is gone, and what was kept of it too")
    }
}
