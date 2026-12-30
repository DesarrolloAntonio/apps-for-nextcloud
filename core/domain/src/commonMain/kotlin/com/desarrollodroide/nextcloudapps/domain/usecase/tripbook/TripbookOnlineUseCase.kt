package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookOnlineRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.AutofillStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.model.tripbook.TripSource
import kotlinx.coroutines.delay

/** What Tripbook only does with a connection. */
class TripbookOnlineUseCase(private val repository: TripbookOnlineRepository) {

    suspend fun findLocations(query: String): Result<List<FoundLocation>> = suspendRunCatching {
        val text = query.trim()
        if (text.isEmpty()) emptyList() else repository.findLocations(text.take(MAX_QUERY))
    }

    /**
     * What there is on the web of a place with that name. The server looks for it in its background jobs, which usually
     * run every five minutes, so it is asked for a while. Asking again for the same goes on with the same search.
     */
    suspend fun fillIn(query: String): Result<AutofillDraft> = suspendRunCatching {
        val text = query.trim().take(MAX_QUERY)
        if (text.isEmpty()) throw InvalidInputException(UiMessage.PLACE_NAME_REQUIRED)
        val id = repository.startAutofill(text)
        repeat(MAX_ASKS) { asked ->
            delay(if (asked < FAST_ASKS) ASK_EVERY_MS else ASK_LATER_EVERY_MS)
            val answer = repository.autofill(id)
            when (answer.status) {
                AutofillStatus.RUNNING -> Unit
                AutofillStatus.DONE -> return@suspendRunCatching answer.draft ?: throw notFound()
                AutofillStatus.FAILED -> throw notFound()
            }
        }
        throw NotPossibleException(UiMessage.WEB_SEARCH_LATE)
    }

    private fun notFound() = InvalidInputException(UiMessage.PLACE_NOT_FOUND_ON_THE_WEB)

    suspend fun importSuggestions(
        account: NextcloudAccount,
        placeId: String,
        photos: List<PhotoSuggestion>
    ): Result<Unit> = suspendRunCatching { repository.importSuggestions(account, placeId, photos) }

    suspend fun addTripPhoto(account: NextcloudAccount, placeId: String, tripPhotoId: String): Result<Unit> =
        suspendRunCatching { repository.addTripPhoto(account, placeId, tripPhotoId) }

    suspend fun albums(account: NextcloudAccount): Result<List<PhotoAlbum>> =
        suspendRunCatching { repository.albums(account) }

    suspend fun folders(account: NextcloudAccount, path: String): Result<List<PhotoFolder>> =
        suspendRunCatching { repository.folders(account, path) }

    /** Null when the user has not connected Immich, which is done in the web. */
    suspend fun immichAlbums(): Result<List<ImmichAlbum>?> = suspendRunCatching {
        if (repository.immichStatus().connected) repository.immichAlbums() else null
    }

    suspend fun importPhotos(account: NextcloudAccount, tripId: String, source: PhotoSource): Result<PhotoImport> =
        suspendRunCatching { repository.importPhotos(account, tripId, source) }

    /** Returns how many there were. */
    suspend fun addNewPhotos(account: NextcloudAccount, tripId: String, source: TripSource): Result<Int> =
        suspendRunCatching { repository.addNewPhotos(account, tripId, source).added }

    /** Returns how many have changed. */
    suspend fun rereadPhotos(account: NextcloudAccount, tripId: String): Result<Int> =
        suspendRunCatching { repository.rereadPhotos(account, tripId) }

    suspend fun exportGpx(account: NextcloudAccount, tripId: String): Result<String> =
        suspendRunCatching { repository.exportGpx(account, tripId) }

    /** Returns how many stops it has added. */
    suspend fun importGpx(account: NextcloudAccount, tripId: String, xml: String): Result<Int> = suspendRunCatching {
        if ("<gpx" !in xml) throw InvalidInputException(UiMessage.GPX_NOT_READ)
        if (xml.length > MAX_GPX) throw InvalidInputException(UiMessage.GPX_TOO_LARGE)
        repository.importGpx(account, tripId, xml)
    }

    suspend fun mergeStops(account: NextcloudAccount, stopId: String, intoId: String): Result<Unit> =
        suspendRunCatching { repository.mergeStops(account, stopId, intoId) }

    suspend fun splitStop(account: NextcloudAccount, stopId: String, fromPhotoId: String): Result<Unit> =
        suspendRunCatching { repository.splitStop(account, stopId, fromPhotoId) }

    suspend fun share(tripId: String): Result<TripShare?> = suspendRunCatching { repository.share(tripId) }

    suspend fun saveShare(account: NextcloudAccount, tripId: String, share: TripShare): Result<TripShare> =
        suspendRunCatching { repository.saveShare(account, tripId, share) }

    suspend fun renewShare(account: NextcloudAccount, tripId: String): Result<TripShare> =
        suspendRunCatching { repository.renewShare(account, tripId) }

    suspend fun stopSharing(account: NextcloudAccount, tripId: String): Result<Unit> =
        suspendRunCatching { repository.stopSharing(account, tripId) }

    suspend fun setHome(account: NextcloudAccount, home: HomePoint?): Result<Unit> =
        suspendRunCatching { repository.setHome(account, home) }

    suspend fun setPhotoFolder(account: NextcloudAccount, folder: String): Result<Unit> = suspendRunCatching {
        val path = folder.trim().trim('/')
        if (path.isEmpty()) throw InvalidInputException(UiMessage.FOLDER_REQUIRED)
        repository.setPhotoFolder(account, path)
    }

    suspend fun setMatchRadius(account: NextcloudAccount, metres: Int): Result<Unit> =
        suspendRunCatching { repository.setMatchRadius(account, metres.coerceIn(MIN_RADIUS_M, MAX_RADIUS_M)) }

    suspend fun immichStatus(): Result<ImmichStatus> = suspendRunCatching { repository.immichStatus() }

    /** Returns how it is left: the server tries the key before keeping it. */
    suspend fun connectImmich(apiKey: String): Result<ImmichStatus> = suspendRunCatching {
        repository.connectImmich(apiKey.trim())
        repository.immichStatus()
    }

    suspend fun disconnectImmich(): Result<ImmichStatus> = suspendRunCatching {
        repository.disconnectImmich()
        repository.immichStatus()
    }

    private companion object {
        const val MAX_QUERY = 200

        /** The limits of the server. */
        const val MAX_GPX = 2_000_000
        const val MIN_RADIUS_M = 50
        const val MAX_RADIUS_M = 5_000
        const val ASK_EVERY_MS = 2_000L
        const val FAST_ASKS = 30
        const val ASK_LATER_EVERY_MS = 5_000L

        /** One minute fast and five more after it. */
        const val MAX_ASKS = 90
    }
}
