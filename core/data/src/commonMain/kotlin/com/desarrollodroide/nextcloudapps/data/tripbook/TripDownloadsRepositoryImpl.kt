package com.desarrollodroide.nextcloudapps.data.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookDownloadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOfflinePhotoEntity
import com.desarrollodroide.nextcloudapps.data.sync.key
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripDownloadsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapArea
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.offlineAreas
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.DownloadStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDownload
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/**
 * The trips that are kept on the device. The images are files and the maps are of the map library; what is here and what
 * is missing is in the database, so a download that is cut goes on from there.
 *
 * It has a scope of its own: a trip takes minutes, and whoever asked for it does not have to stay on the screen.
 */
internal class TripDownloadsRepositoryImpl(
    private val api: TripbookApi,
    private val trips: TripbookRepository,
    private val dao: TripbookDao,
    private val files: TripbookFiles,
    private val maps: OfflineMaps?,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : TripDownloadsRepository {

    private val logger = Logger.withTag("TripDownloads")

    /** What is being downloaded now, and how far it has got. By the account and the trip. */
    private val running = MutableStateFlow<Map<String, Run>>(emptyMap())

    /**
     * [finished] is what the database has just been told. Its own word of it comes a moment later, and in between the trip
     * would seem to have been left halfway.
     */
    private class Run(val progress: Float, val finished: TripbookDownloadEntity? = null)
    private val jobs = mutableMapOf<String, Job>()
    private val jobsMutex = Mutex()

    /** One trip at a time: a home server chokes easily. */
    private val oneAtATime = Mutex()

    override fun observeDownloads(account: NextcloudAccount): Flow<Map<String, TripDownload>> = combine(
        dao.observeDownloads(account.key), dao.observeOfflinePhotos(account.key), running
    ) { downloads, photos, progress ->
        val bytes = photos.groupBy { it.tripId }.mapValues { (_, own) -> own.sumOf { it.bytes } }
        downloads.associate { saved ->
            val run = progress[idOf(account, saved.tripId)]
            val row = run?.finished ?: saved
            val now = run?.takeIf { it.finished == null }?.progress
            row.tripId to TripDownload(
                tripId = row.tripId,
                status = when {
                    now != null -> DownloadStatus.DOWNLOADING
                    row.isComplete -> DownloadStatus.READY
                    else -> DownloadStatus.INCOMPLETE
                },
                progress = now ?: if (row.isComplete) 1f else 0f,
                bytes = (bytes[row.tripId] ?: 0) + row.mapBytes
            )
        }
    }.distinctUntilChanged()

    override suspend fun download(account: NextcloudAccount, tripId: String) {
        val id = idOf(account, tripId)
        jobsMutex.withLock {
            if (jobs[id]?.isActive == true) return
            val row = dao.download(account.key, tripId)
            dao.putDownload(row?.copy(isComplete = false) ?: TripbookDownloadEntity(account.key, tripId, false, 0, null))
            // Before the job starts: it can have to wait for another one.
            running.update { it + (id to Run(0f)) }
            jobs[id] = scope.launch {
                try {
                    oneAtATime.withLock { downloadAll(account, tripId, id) }
                } catch (e: CancellationException) {
                    running.update { it - id }
                    throw e
                } catch (e: Exception) {
                    logger.w(e) { "A trip was left halfway" }
                    running.update { it - id }
                }
            }
        }
    }

    private suspend fun downloadAll(account: NextcloudAccount, tripId: String, id: String) {
        try {
            trips.refreshRoute(account, tripId)
        } catch (e: HttpException) {
            // Without the way by road, straight lines: it is not a reason to be left without the rest.
            logger.d { "No route: ${e.statusCode}" }
        }
        val trip = trip(account, tripId) ?: return clear(account, tripId)
        val photos = trip.visiblePhotos()
        val wanted = photos.map { it.id }.toSet()
        val here = dao.offlinePhotos(account.key).filter { it.tripId == tripId }
        here.filter { it.photoId !in wanted }.forEach { forget(it) }
        val ready = here.map { it.photoId }.toSet()
        val missing = photos.filter { it.id !in ready }

        fun report(part: Float) = running.update { it + (id to Run(part)) }
        val done = MutableStateFlow(photos.size - missing.size)
        val limit = Semaphore(PARALLEL)
        coroutineScope {
            missing.map { photo ->
                async {
                    limit.withPermit { save(account, tripId, photo) }
                    done.update { it + 1 }
                    report(PHOTOS_PART * done.value / photos.size)
                }
            }.awaitAll()
        }
        val row = dao.download(account.key, tripId) ?: return running.update { it - id }
        val areas = trip.offlineAreas()
        // The same areas are already here: only the photos were new.
        val signature = areas.hashCode()
        val mapBytes = when {
            maps == null || areas.isEmpty() -> 0L
            signature == row.mapSignature -> row.mapBytes
            else -> mapsOf(maps, id, areas) { report(PHOTOS_PART + (1 - PHOTOS_PART) * it) }
        }
        if (dao.download(account.key, tripId) == null) {
            maps?.delete(id)
            return running.update { it - id }
        }
        val finished = row.copy(isComplete = true, mapBytes = mapBytes, mapSignature = signature)
        dao.putDownload(finished)
        running.update { it + (id to Run(1f, finished)) }
    }

    /**
     * The library tries again on its own for as long as it takes, and the other trips wait for this one. If nothing new
     * arrives for a while it is left halfway, to go on with it another time.
     */
    private suspend fun mapsOf(
        maps: OfflineMaps,
        id: String,
        areas: List<MapArea>,
        onProgress: (Float) -> Unit
    ): Long = coroutineScope {
        val reached = MutableStateFlow(0f)
        val watch = launch {
            reached.collectLatest {
                delay(STALLED_MS)
                throw IllegalStateException("The map does not move forward")
            }
        }
        val bytes = maps.download(id, areas) {
            reached.value = it
            onProgress(it)
        }
        watch.cancel()
        bytes
    }

    private suspend fun save(account: NextcloudAccount, tripId: String, photo: TripPhoto) {
        val bytes = try {
            api.image(photo.previewPath(SIZE_PX))
        } catch (e: HttpException) {
            // The file is not in the user's folders any more: the others do not have to pay for it. It is written down
            // without a path, or it would be asked for again after each sync.
            if (e.statusCode == 404) null else throw e
        }
        // The session has been closed, or the trip taken away, while the image was on its way: nothing of it is left here.
        if (dao.download(account.key, tripId) == null) throw CancellationException("The trip is not kept any more")
        val path = if (bytes == null) "" else "trips/$tripId/${photo.id}"
        bytes?.let { files.write(path, it) }
        dao.putOfflinePhoto(TripbookOfflinePhotoEntity(account.key, photo.id, tripId, path, bytes?.size?.toLong() ?: 0))
    }

    private suspend fun trip(account: NextcloudAccount, tripId: String): TripDetails? =
        trips.observeTrips(account).first().firstOrNull { it.trip.id == tripId }

    private fun TripDetails.visiblePhotos(): List<TripPhoto> =
        days.flatMap { day -> day.stops.flatMap { it.photos } + day.loosePhotos }.distinctBy { it.id }

    override suspend fun refresh(account: NextcloudAccount) {
        val downloads = dao.downloads(account.key)
        if (downloads.isEmpty()) return
        val all = trips.observeTrips(account).first().associateBy { it.trip.id }
        val here = dao.offlinePhotos(account.key).groupBy({ it.tripId }, { it.photoId })
        downloads.forEach { row ->
            val trip = all[row.tripId]
            when {
                trip == null -> remove(account, row.tripId)
                !row.isComplete || trip.offlineAreas().hashCode() != row.mapSignature ||
                    trip.visiblePhotos().map { it.id }.toSet() != here[row.tripId].orEmpty().toSet() ->
                    download(account, row.tripId)
            }
        }
    }

    override suspend fun remove(account: NextcloudAccount, tripId: String) {
        val id = idOf(account, tripId)
        jobsMutex.withLock { jobs.remove(id) }?.cancelAndJoin()
        clear(account, tripId)
    }

    /** Deletes all there is of the trip. Apart, because the download itself does it if the trip is gone. */
    private suspend fun clear(account: NextcloudAccount, tripId: String) {
        val id = idOf(account, tripId)
        running.update { it - id }
        dao.removeDownload(account.key, tripId)
        dao.offlinePhotos(account.key).filter { it.tripId == tripId }.forEach { forget(it) }
        files.delete("trips/$tripId")
        maps?.delete(id)
    }

    override suspend fun stopAll() {
        jobsMutex.withLock { jobs.values.toList().also { jobs.clear() } }.forEach { it.cancelAndJoin() }
        running.value = emptyMap()
    }

    private suspend fun forget(photo: TripbookOfflinePhotoEntity) {
        dao.removeOfflinePhoto(photo.accountId, photo.photoId)
        if (photo.path.isNotEmpty()) files.delete(photo.path)
    }

    private fun idOf(account: NextcloudAccount, tripId: String) = "${account.key}/$tripId"

    private companion object {
        const val PARALLEL = 3
        const val SIZE_PX = 1600
        const val STALLED_MS = 3 * 60_000L

        /** What the photos are of the whole, for the progress. */
        const val PHOTOS_PART = 0.7f
    }
}
