package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripDownloadsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookOnlineRepository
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
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDownload
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.model.tripbook.TripSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class FakeTripbookOnline : TripbookOnlineRepository {
    val calls = mutableListOf<String>()
    var failure: Exception? = null

    /** The server does not answer to a change of the link until this one ends. */
    var saving: CompletableDeferred<Unit>? = null

    /** The same with the photos of a trip. */
    var importing: CompletableDeferred<Unit>? = null

    /** The answers to each time the draft is asked for. */
    val drafts = mutableListOf<PlaceAutofill>()
    var folders: Map<String, List<PhotoFolder>> = emptyMap()
    var immich = ImmichStatus()
    var share: TripShare? = null

    private fun call(what: String) {
        failure?.let { throw it }
        calls += what
    }

    override suspend fun findLocations(query: String) = listOf(FoundLocation(47.0, 10.0, query)).also { call("find $query") }
    override suspend fun startAutofill(query: String) = "draft".also { call("autofill $query") }
    override suspend fun autofill(id: String) = drafts.removeAt(0)
    override suspend fun importSuggestions(account: NextcloudAccount, placeId: String, photos: List<PhotoSuggestion>) =
        call("suggestions $placeId ${photos.map { it.fullUrl }}")

    override suspend fun addTripPhoto(account: NextcloudAccount, placeId: String, tripPhotoId: String) =
        call("tripPhoto $placeId $tripPhotoId")

    override suspend fun albums(account: NextcloudAccount) = listOf(PhotoAlbum("Summer", 4)).also { call("albums") }
    override suspend fun folders(account: NextcloudAccount, path: String) = folders[path].orEmpty().also { call("folders $path") }
    override suspend fun immichStatus() = immich.also { call("immich") }
    override suspend fun immichAlbums() = listOf(ImmichAlbum("i", "Alps", 3))
    override suspend fun importPhotos(account: NextcloudAccount, tripId: String, source: PhotoSource): PhotoImport {
        importing?.await()
        call("import $tripId")
        return PhotoImport(added = 4)
    }

    /** How many photos there are to bring, or that have changed. */
    var newPhotos = 0

    override suspend fun addNewPhotos(account: NextcloudAccount, tripId: String, source: TripSource): PhotoImport {
        call("new $tripId ${source.kind} ${source.ref}")
        return PhotoImport(added = newPhotos)
    }

    override suspend fun rereadPhotos(account: NextcloudAccount, tripId: String) = newPhotos.also { call("reread $tripId") }
    override suspend fun exportGpx(account: NextcloudAccount, tripId: String) = "<gpx/>".also { call("export $tripId") }
    override suspend fun importGpx(account: NextcloudAccount, tripId: String, xml: String) = 2.also { call("import gpx $tripId") }
    override suspend fun mergeStops(account: NextcloudAccount, stopId: String, intoId: String) = call("merge $stopId $intoId")
    override suspend fun splitStop(account: NextcloudAccount, stopId: String, fromPhotoId: String) = call("split $stopId $fromPhotoId")
    override suspend fun share(tripId: String) = share.also { call("share $tripId") }
    override suspend fun saveShare(account: NextcloudAccount, tripId: String, share: TripShare): TripShare {
        call("saveShare $tripId")
        saving?.await()
        return share.copy(url = "https://cloud.example.com/s/x").also { this.share = it }
    }

    override suspend fun renewShare(account: NextcloudAccount, tripId: String): TripShare {
        call("renew $tripId")
        return checkNotNull(share).copy(url = "https://cloud.example.com/s/new").also { share = it }
    }

    override suspend fun stopSharing(account: NextcloudAccount, tripId: String) = call("stopSharing $tripId")
    override suspend fun setHome(account: NextcloudAccount, home: HomePoint?) = call("home ${home?.label}")
    override suspend fun setPhotoFolder(account: NextcloudAccount, folder: String) = call("folder $folder")
    override suspend fun setMatchRadius(account: NextcloudAccount, metres: Int) = call("radius $metres")
    override suspend fun connectImmich(apiKey: String) {
        call("connect $apiKey")
        immich = immich.copy(connected = true)
    }

    override suspend fun disconnectImmich() {
        call("disconnect")
        immich = immich.copy(connected = false)
    }
}

class FakeTripDownloads : TripDownloadsRepository {
    val downloads = MutableStateFlow<Map<String, TripDownload>>(emptyMap())
    val calls = mutableListOf<String>()

    override fun observeDownloads(account: NextcloudAccount) = downloads
    override suspend fun download(account: NextcloudAccount, tripId: String) {
        calls += "download $tripId"
    }

    override suspend fun refresh(account: NextcloudAccount) {
        calls += "refresh"
    }

    override suspend fun remove(account: NextcloudAccount, tripId: String) {
        calls += "remove $tripId"
    }

    override suspend fun stopAll() {
        calls += "stopAll"
    }
}
