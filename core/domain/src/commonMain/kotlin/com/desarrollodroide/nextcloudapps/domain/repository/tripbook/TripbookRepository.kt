package com.desarrollodroide.nextcloudapps.domain.repository.tripbook

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import kotlinx.coroutines.flow.Flow

/**
 * The places and trips of an account. It reads and writes on the device only: what changes here goes up with
 * [com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract].
 */
interface TripbookRepository {

    fun observeLibrary(account: NextcloudAccount): Flow<PlaceLibrary>

    /** Every trip, whole, the next or latest one first. */
    fun observeTrips(account: NextcloudAccount): Flow<List<TripDetails>>

    /*
     * What saves something the user has written says what they had in front when they started (`before`). Without it,
     * saving would put back everything that has changed on the server meanwhile. If the same text has changed on both
     * sides, the user is asked.
     */

    /** Creates it, or changes the one with the id of [draft]. Returns its id. */
    suspend fun savePlace(account: NextcloudAccount, draft: PlaceDraft, before: PlaceDraft? = null): String
    suspend fun setPlaceDescription(account: NextcloudAccount, placeId: String, description: String, before: String)
    suspend fun setPlaceStatus(account: NextcloudAccount, placeId: String, status: PlaceStatus)
    suspend fun ratePlace(account: NextcloudAccount, placeId: String, rating: Int?)
    suspend fun deletePlace(account: NextcloudAccount, placeId: String)

    /** The image is shown at once from this device, and goes up when there is a connection. Returns the id of the photo. */
    suspend fun addPlacePhoto(account: NextcloudAccount, placeId: String, bytes: ByteArray, mime: String): String

    /** Null for the first photo to be the cover again. */
    suspend fun setPlaceCover(account: NextcloudAccount, placeId: String, photoId: String?)
    suspend fun setPhotoCaption(account: NextcloudAccount, photoId: String, caption: String, before: String)
    /** Gives the photos of a place this order. */
    suspend fun orderPlacePhotos(account: NextcloudAccount, photoIds: List<String>)

    suspend fun setInCollection(account: NextcloudAccount, placeId: String, collectionId: String, isIn: Boolean)

    /** Gives the tag of this [key] the name [to] in all its places, however it is written there. Null takes it away. */
    suspend fun changeTag(account: NextcloudAccount, key: String, to: String?)

    suspend fun deletePlacePhoto(account: NextcloudAccount, photoId: String)

    /** Creates it if [collection] has no id. Returns its id. */
    suspend fun saveCollection(account: NextcloudAccount, collection: PlaceCollection, before: PlaceCollection? = null): String

    /** Its places stay. */
    suspend fun deleteCollection(account: NextcloudAccount, collectionId: String)
    suspend fun saveCategory(account: NextcloudAccount, category: PlaceCategory, before: PlaceCategory? = null): String

    /** Its places become general ones. */
    suspend fun deleteCategory(account: NextcloudAccount, categoryId: String)

    suspend fun saveTrip(account: NextcloudAccount, draft: TripDraft, before: TripDraft? = null): String
    suspend fun setTripNotes(account: NextcloudAccount, tripId: String, notes: String, before: String)
    suspend fun setDayNote(account: NextcloudAccount, tripId: String, date: String, note: String, before: String)
    suspend fun setTripCover(account: NextcloudAccount, tripId: String, photoId: String?)

    /** The photos stay in the user's files. */
    suspend fun deleteTrip(account: NextcloudAccount, tripId: String)

    /** With a place, the stop was there: the place becomes a visited one. */
    suspend fun saveStop(account: NextcloudAccount, draft: StopDraft, before: StopDraft? = null): String

    /** Whether the stop was at the place that is suggested. */
    suspend fun answerSuggestion(account: NextcloudAccount, stopId: String, placeId: String, wasThere: Boolean)

    /** Takes back what was said of the place of the stop. One that is near may be suggested again. */
    suspend fun forgetStopPlace(account: NextcloudAccount, stopId: String)

    /** Gives the stops of a day this order. */
    suspend fun orderStops(account: NextcloudAccount, stopIds: List<String>)

    /** Its photos stay in the trip. */
    suspend fun deleteStop(account: NextcloudAccount, stopId: String)
    suspend fun setPhotoHidden(account: NextcloudAccount, photoId: String, hidden: Boolean)

    /** Asks the server for the way by road between the stops of a trip, and keeps it for when there is no connection. */
    suspend fun refreshRoute(account: NextcloudAccount, tripId: String)

    /** Null for no stop. */
    suspend fun movePhoto(account: NextcloudAccount, photoId: String, stopId: String?)

    suspend fun clearLocalCache()
}
