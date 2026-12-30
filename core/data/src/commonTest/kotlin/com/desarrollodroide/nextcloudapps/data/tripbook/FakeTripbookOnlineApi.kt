package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.HttpException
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
import com.desarrollodroide.nextcloudapps.network.api.tripbook.PhotoImportRequest
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookOnlineApi
import kotlinx.serialization.json.JsonPrimitive

/** What only [server] does. It works with the rows it has: with one that has not gone up yet it answers a 404. */
internal class FakeTripbookOnlineApi(private val server: FakeTripbookServer) : TripbookOnlineApi {

    val links = mutableMapOf<String, TripShare>()
    var albumSize = 3

    /** Runs when each request arrives, with its number: throwing here is one that does nothing. */
    var before: suspend (request: Int) -> Unit = {}

    /** What was asked is done and the answer does not arrive. */
    var losesAnswers = false

    private var requests = 0

    private suspend fun <T> answer(type: TripbookType, id: String, block: () -> T): T {
        before(++requests)
        if (server.row(type, id) == null) throw HttpException(404, "Failed to find it: 404 Not Found")
        val done = block()
        if (losesAnswers) throw IllegalStateException("connection lost")
        return done
    }

    override suspend fun mergeStop(stopId: String, intoId: String) =
        answer(TripbookType.STOP, stopId) { server.delete(TripbookType.STOP, stopId) }

    override suspend fun splitStop(stopId: String, fromPhotoId: String) = answer(TripbookType.STOP, stopId) {
        val trip = server.row(TripbookType.STOP, stopId)!!.getValue("tripId")
        server.add(TripbookType.STOP, uuidV7(), "tripId" to trip)
    }

    override suspend fun albumFileIds(album: String): List<Long> = List(albumSize) { it + 1L }

    val imports = mutableListOf<PhotoImportRequest>()

    override suspend fun gpx(tripId: String) = "<gpx/>"
    override suspend fun importGpx(tripId: String, xml: String): Int = 0
    override suspend fun refreshPhotos(tripId: String): Int = answer(TripbookType.TRIP, tripId) { 1 }

    override suspend fun importPhotos(tripId: String, request: PhotoImportRequest): PhotoImport =
        answer(TripbookType.TRIP, tripId) {
            imports += request
            // One is enough to see that they have arrived.
            server.add(TripbookType.TRIP_PHOTO, uuidV7(), "tripId" to JsonPrimitive(tripId))
            PhotoImport(added = request.fileIds.orEmpty().size)
        }

    override suspend fun share(tripId: String): TripShare? = links[tripId]

    override suspend fun saveShare(tripId: String, share: TripShare): TripShare = answer(TripbookType.TRIP, tripId) {
        share.copy(url = "https://cloud.test.com/s/$tripId").also { links[tripId] = it }
    }

    override suspend fun renewShare(tripId: String): TripShare = links.getValue(tripId)
    override suspend fun deleteShare(tripId: String) = answer(TripbookType.TRIP, tripId) {
        links -= tripId
    }

    override suspend fun geocode(query: String): List<FoundLocation> = emptyList()
    override suspend fun startAutofill(query: String) = "draft"
    override suspend fun autofill(id: String) = PlaceAutofill()
    override suspend fun importSuggestion(placeId: String, photo: PhotoSuggestion) = Unit

    override suspend fun addTripPhoto(placeId: String, tripPhotoId: String) = answer(TripbookType.PLACE, placeId) {
        server.add(TripbookType.PHOTO, uuidV7(), "placeId" to JsonPrimitive(placeId))
    }
    override suspend fun albums(): List<PhotoAlbum> = emptyList()
    override suspend fun folders(path: String): List<PhotoFolder> = emptyList()
    override suspend fun immichStatus() = ImmichStatus()
    override suspend fun immichAlbums(): List<ImmichAlbum> = emptyList()
    override suspend fun setHome(home: HomePoint?) = Unit
    override suspend fun setPhotoFolder(folder: String) = Unit
    override suspend fun setMatchRadius(metres: Int) = Unit
    override suspend fun setImmichKey(apiKey: String) = Unit
    override suspend fun deleteImmichKey() = Unit
}
