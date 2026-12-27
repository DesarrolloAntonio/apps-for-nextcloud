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

    override suspend fun albums(account: NextcloudAccount) = listOf(PhotoAlbum("Summer", 4)).also { call("albums") }
    override suspend fun folders(account: NextcloudAccount, path: String) = folders[path].orEmpty().also { call("folders $path") }
    override suspend fun immichStatus() = immich.also { call("immich") }
    override suspend fun immichAlbums() = listOf(ImmichAlbum("i", "Alps", 3))
    override suspend fun importPhotos(account: NextcloudAccount, tripId: String, source: PhotoSource): PhotoImport {
        importing?.await()
        call("import $tripId")
        return PhotoImport(added = 4)
    }

    override suspend fun mergeStops(account: NextcloudAccount, stopId: String, intoId: String) = call("merge $stopId $intoId")
    override suspend fun splitStop(account: NextcloudAccount, stopId: String, fromPhotoId: String) = call("split $stopId $fromPhotoId")
    override suspend fun share(tripId: String) = share.also { call("share $tripId") }
    override suspend fun saveShare(account: NextcloudAccount, tripId: String, share: TripShare): TripShare {
        call("saveShare $tripId")
        saving?.await()
        return share.copy(url = "https://cloud.example.com/s/x").also { this.share = it }
    }

    override suspend fun stopSharing(account: NextcloudAccount, tripId: String) = call("stopSharing $tripId")
    override suspend fun setHome(account: NextcloudAccount, home: HomePoint?) = call("home ${home?.label}")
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
