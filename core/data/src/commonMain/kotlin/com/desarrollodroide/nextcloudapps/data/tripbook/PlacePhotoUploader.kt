package com.desarrollodroide.nextcloudapps.data.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Takes up the images of the photos of places. The row of the photo goes with the other changes, and its image after it:
 * the server has to know the photo first. The copy on this device stays until the server gives it back.
 */
internal class PlacePhotoUploader(
    private val api: TripbookApi,
    private val store: TripbookStore,
    private val dao: TripbookDao,
    private val files: TripbookFiles,
) {
    private val logger = Logger.withTag("PlacePhotoUploader")
    private val mutex = Mutex()

    /** Returns how many went up. Without a connection it throws, and they wait for the next time. */
    suspend fun upload(accountId: String): Int = mutex.withLock {
        clean(accountId)
        var uploaded = 0
        dao.uploads(accountId).filter { it.failures < MAX_FAILURES }.forEach { upload ->
            val row = store.write(accountId) { row(TripbookType.PHOTO, upload.photoId) } ?: return@forEach
            if (row.version == 0L || row.visibility != RowVisibility.SHOWN || row.hasImage) return@forEach
            val bytes = withContext(Dispatchers.IO) { files.read(upload.path) } ?: return@forEach forget(upload)
            withContext(NonCancellable) {
                try {
                    api.uploadPhoto(upload.photoId, bytes, upload.mime)
                    uploaded++
                } catch (e: HttpException) {
                    logger.w { "The server did not take a photo: ${e.statusCode}" }
                    when (e.statusCode) {
                        // Sending the same image again would be answered the same.
                        400, 413, 415 -> dao.putUpload(upload.copy(failures = REFUSED))
                        else -> dao.putUpload(upload.copy(failures = upload.failures + 1))
                    }
                }
            }
        }
        uploaded
    }

    /**
     * Lets go of the copies that are not needed: the server has the image, or the photo has been deleted. The ones of a
     * place that was deleted elsewhere stay until the user says whether to make it again.
     */
    suspend fun clean(accountId: String) {
        dao.uploads(accountId).forEach { upload ->
            val row = store.write(accountId) { row(TripbookType.PHOTO, upload.photoId) }
            val isWanted = row?.visibility == RowVisibility.SHOWN || row?.visibility == RowVisibility.ORPHAN
            if (row == null || !isWanted || row.hasImage) forget(upload)
        }
    }

    suspend fun retry(accountId: String, photoId: String) {
        dao.uploads(accountId).firstOrNull { it.photoId == photoId }?.let { dao.putUpload(it.copy(failures = 0)) }
    }

    /** The image of a photo goes up as the one of another: the first one was in a place that is gone. */
    suspend fun move(accountId: String, from: String, to: String): Boolean {
        val upload = dao.uploads(accountId).firstOrNull { it.photoId == from } ?: return false
        dao.putUpload(upload.copy(photoId = to, failures = 0))
        dao.removeUpload(accountId, from)
        return true
    }

    private suspend fun forget(upload: TripbookPhotoUploadEntity) {
        dao.removeUpload(upload.accountId, upload.photoId)
        files.delete(upload.path)
    }

    private val TripbookRow.hasImage: Boolean get() = (serverFields ?: EMPTY).string("fileId") != null

    companion object {
        /** From here on it waits for the user. */
        const val MAX_FAILURES = 5
        const val REFUSED = 100

        fun pathOf(photoId: String, mime: String): String =
            "uploads/$photoId.${mime.substringAfter('/').replace("jpeg", "jpg")}"
    }
}
