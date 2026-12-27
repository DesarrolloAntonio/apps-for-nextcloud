package com.desarrollodroide.nextcloudapps.network.api.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceAutofill
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import kotlinx.serialization.Serializable

/** What Tripbook does on the server and the sync does not carry. */
interface TripbookOnlineApi {

    suspend fun geocode(query: String): List<FoundLocation>

    /** Returns the id of the draft, which [autofill] asks for. */
    suspend fun startAutofill(query: String): String
    suspend fun autofill(id: String): PlaceAutofill

    /** The server downloads the photo into the ones of the place. */
    suspend fun importSuggestion(placeId: String, photo: PhotoSuggestion)

    suspend fun albums(): List<PhotoAlbum>
    suspend fun albumFileIds(album: String): List<Long>

    /** The folders inside [path], which is empty for the root. */
    suspend fun folders(path: String): List<PhotoFolder>
    suspend fun immichStatus(): ImmichStatus
    suspend fun immichAlbums(): List<ImmichAlbum>
    suspend fun importPhotos(tripId: String, request: PhotoImportRequest): PhotoImport

    suspend fun mergeStop(stopId: String, intoId: String)
    suspend fun splitStop(stopId: String, fromPhotoId: String)

    suspend fun share(tripId: String): TripShare?
    suspend fun saveShare(tripId: String, share: TripShare): TripShare
    suspend fun deleteShare(tripId: String)

    suspend fun setHome(home: HomePoint?)
}

/** One source of the four. What is null is not sent. */
@Serializable
data class PhotoImportRequest(
    val fileIds: List<Long>? = null,
    val album: String? = null,
    val folderId: Long? = null,
    val immichAlbumId: String? = null,
    val immichFrom: String? = null,
    val immichTo: String? = null,
)
