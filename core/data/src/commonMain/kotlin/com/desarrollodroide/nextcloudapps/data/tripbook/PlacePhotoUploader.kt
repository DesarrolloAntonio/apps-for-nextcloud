package com.desarrollodroide.nextcloudapps.data.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import kotlinx.coroutines.CancellationException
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

    /** The ones that got no answer the last time. They go after the others, or these would never have their turn. */
    private val cut = mutableSetOf<String>()

    /**
     * What came of taking them up.
     *
     * @property hasNews the server knows something of them that this device does not: it has to be downloaded.
     * @property failure why some of them got no answer. They wait for the next time.
     */
    class Round(val uploaded: Int, val hasNews: Boolean, val failure: Exception?)

    private enum class Answer {
        TAKEN,

        /** It waits, and the next one can go. */
        NOT_NOW,

        /** The server does not know this photo any more. */
        UNKNOWN,

        /** It got no answer. */
        CUT,

        /** The next one would be answered the same. */
        STOP
    }

    suspend fun upload(accountId: String): Round = mutex.withLock {
        clean(accountId)
        var uploaded = 0
        var isOutdated = false
        var failure: Exception? = null
        var cutInARow = 0
        for (upload in dao.uploads(accountId).filter { it.canGo }.sortedBy { it.photoId in cut }) {
            val row = store.write(accountId) { row(TripbookType.PHOTO, upload.photoId) } ?: continue
            if (!row.canTakeImage) continue
            val bytes = withContext(Dispatchers.IO) { files.read(upload.path) }
            if (bytes == null) {
                forget(upload)
                continue
            }
            // One that has gone out is finished even if whoever asked for it is gone.
            val answer = withContext(NonCancellable) { send(upload, bytes) { failure = it } }
            when (answer) {
                Answer.TAKEN -> uploaded++
                Answer.UNKNOWN -> isOutdated = true
                Answer.STOP -> break
                else -> Unit
            }
            // Two in a row is that there is no connection. One can be too large for the one there is.
            cutInARow = if (answer == Answer.CUT) cutInARow + 1 else 0
            if (cutInARow == ENOUGH_CUTS) break
        }
        Round(uploaded, hasNews = uploaded > 0 || isOutdated, failure)
    }

    private suspend fun send(
        upload: TripbookPhotoUploadEntity,
        bytes: ByteArray,
        onCut: (Exception) -> Unit
    ): Answer = try {
        api.uploadPhoto(upload.photoId, bytes, upload.mime)
        cut -= upload.photoId
        note(upload) { TAKEN }
        Answer.TAKEN
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        logger.w { "The server did not take a photo: ${e.statusCode}" }
        when (e.statusCode) {
            // Sending the same image again would be answered the same.
            400, 413, 415 -> Answer.NOT_NOW.also { note(upload) { REFUSED } }
            404 -> Answer.UNKNOWN
            // Another program has the file open.
            423 -> Answer.NOT_NOW
            // It is not about the image: it is the session, or a server that is busy or being updated.
            401, 403, 408, 429, 502, 503, 504 -> Answer.STOP
            else -> Answer.NOT_NOW.also { note(upload) { it + 1 } }
        }
    } catch (e: Exception) {
        logger.d { "A photo got no answer: ${e.message}" }
        cut += upload.photoId
        onCut(e)
        Answer.CUT
    }

    /** Only if it is still there: the session can have been closed while it was on its way, or the photo discarded. */
    private suspend fun note(upload: TripbookPhotoUploadEntity, failures: (Int) -> Int) =
        store.write(upload.accountId) {
            dao.uploads(upload.accountId).firstOrNull { it.photoId == upload.photoId }
                ?.let { dao.putUpload(it.copy(failures = failures(it.failures))) }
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

    companion object {
        /** From here on it waits for the user. */
        const val MAX_FAILURES = 5
        const val REFUSED = 100

        /** The server has it. The copy stays until the download that brings it: without it nothing would be seen. */
        const val TAKEN = -1

        private const val ENOUGH_CUTS = 2

        fun pathOf(photoId: String, mime: String): String =
            "uploads/$photoId.${mime.substringAfter('/').replace("jpeg", "jpg")}"
    }
}

/** It has not gone up, and nobody has to say anything about it. */
internal val TripbookPhotoUploadEntity.canGo: Boolean get() = failures in 0 until PlacePhotoUploader.MAX_FAILURES

/** The server knows the photo, and does not have its image. */
internal val TripbookRow.canTakeImage: Boolean get() = version > 0 && visibility == RowVisibility.SHOWN && !hasImage

private val TripbookRow.hasImage: Boolean get() = (serverFields ?: EMPTY).string("fileId") != null
