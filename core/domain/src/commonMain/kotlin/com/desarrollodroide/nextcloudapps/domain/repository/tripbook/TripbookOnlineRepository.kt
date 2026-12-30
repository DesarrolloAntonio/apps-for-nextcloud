package com.desarrollodroide.nextcloudapps.domain.repository.tripbook

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSource
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceAutofill
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.model.tripbook.TripSource

/**
 * What Tripbook only does on the server, and so only with a connection. What it changes there comes back with a sync,
 * which each call that changes something waits for: when it returns, the screens already have it.
 */
interface TripbookOnlineRepository {

    suspend fun findLocations(query: String): List<FoundLocation>

    /** Returns the id to ask [autofill] with. */
    suspend fun startAutofill(query: String): String
    suspend fun autofill(id: String): PlaceAutofill
    suspend fun importSuggestions(account: NextcloudAccount, placeId: String, photos: List<PhotoSuggestion>)

    /** Gives the place a copy of a photo of a trip. */
    suspend fun addTripPhoto(account: NextcloudAccount, placeId: String, tripPhotoId: String)

    suspend fun albums(account: NextcloudAccount): List<PhotoAlbum>

    /** The folders inside [path]. */
    suspend fun folders(account: NextcloudAccount, path: String): List<PhotoFolder>
    suspend fun immichStatus(): ImmichStatus
    suspend fun immichAlbums(): List<ImmichAlbum>
    suspend fun importPhotos(account: NextcloudAccount, tripId: String, source: PhotoSource): PhotoImport

    /** The ones that are where the photos of the trip came from and are not in it. The hidden ones stay hidden. */
    suspend fun addNewPhotos(account: NextcloudAccount, tripId: String, source: TripSource): PhotoImport

    /** Reads again when and where the photos were taken. Returns how many have changed. */
    suspend fun rereadPhotos(account: NextcloudAccount, tripId: String): Int

    /** The trip as a GPX file: its stops and its way. */
    suspend fun exportGpx(account: NextcloudAccount, tripId: String): String

    /** The points of a GPX file become stops of the trip. Returns how many. */
    suspend fun importGpx(account: NextcloudAccount, tripId: String, xml: String): Int

    /** The photos of the stop go to the other one, and the stop goes away. */
    suspend fun mergeStops(account: NextcloudAccount, stopId: String, intoId: String)

    /** The photo and the ones after it start a new stop. */
    suspend fun splitStop(account: NextcloudAccount, stopId: String, fromPhotoId: String)

    /** Null if the trip has no link. */
    suspend fun share(tripId: String): TripShare?

    /** Makes the link, or changes what can be seen with it. */
    suspend fun saveShare(account: NextcloudAccount, tripId: String, share: TripShare): TripShare
    /** Another address with the same options. The one before stops working. */
    suspend fun renewShare(account: NextcloudAccount, tripId: String): TripShare
    suspend fun stopSharing(account: NextcloudAccount, tripId: String)

    suspend fun setHome(account: NextcloudAccount, home: HomePoint?)

    /** Where the photos of the places are kept, in the files of the user. The ones there are stay where they are. */
    suspend fun setPhotoFolder(account: NextcloudAccount, folder: String)

    /** How near a place has to be to be suggested as the place of a stop. */
    suspend fun setMatchRadius(account: NextcloudAccount, metres: Int)

    suspend fun connectImmich(apiKey: String)
    suspend fun disconnectImmich()
}
