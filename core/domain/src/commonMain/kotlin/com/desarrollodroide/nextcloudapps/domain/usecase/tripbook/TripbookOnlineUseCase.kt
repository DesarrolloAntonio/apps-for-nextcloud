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
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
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

    suspend fun mergeStops(account: NextcloudAccount, stopId: String, intoId: String): Result<Unit> =
        suspendRunCatching { repository.mergeStops(account, stopId, intoId) }

    suspend fun splitStop(account: NextcloudAccount, stopId: String, fromPhotoId: String): Result<Unit> =
        suspendRunCatching { repository.splitStop(account, stopId, fromPhotoId) }

    suspend fun share(tripId: String): Result<TripShare?> = suspendRunCatching { repository.share(tripId) }

    suspend fun saveShare(account: NextcloudAccount, tripId: String, share: TripShare): Result<TripShare> =
        suspendRunCatching { repository.saveShare(account, tripId, share) }

    suspend fun stopSharing(account: NextcloudAccount, tripId: String): Result<Unit> =
        suspendRunCatching { repository.stopSharing(account, tripId) }

    suspend fun setHome(account: NextcloudAccount, home: HomePoint?): Result<Unit> =
        suspendRunCatching { repository.setHome(account, home) }

    private companion object {
        const val MAX_QUERY = 200
        const val ASK_EVERY_MS = 2_000L
        const val FAST_ASKS = 30
        const val ASK_LATER_EVERY_MS = 5_000L

        /** One minute fast and five more after it. */
        const val MAX_ASKS = 90
    }
}
