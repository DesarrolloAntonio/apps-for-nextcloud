package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookOnlineRepository
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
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
import com.desarrollodroide.nextcloudapps.network.api.tripbook.PhotoImportRequest
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookOnlineApi

internal class TripbookOnlineRepositoryImpl(
    private val api: TripbookOnlineApi,
    private val sync: TripbookSyncManagerContract,
    private val store: TripbookStore,
) : TripbookOnlineRepository {

    /**
     * The changes of this device go up before [change], or the server would work with rows it does not have, and what it
     * changes comes down after it.
     */
    private suspend fun <T> onServer(account: NextcloudAccount, change: suspend () -> T): T {
        sync.pushPending(account).getOrThrow()
        val result = change()
        // The change is made: if what it did does not arrive now, it will with the next sync.
        sync.sync(account)
        return result
    }

    override suspend fun findLocations(query: String): List<FoundLocation> = api.geocode(query)
    override suspend fun startAutofill(query: String): String = api.startAutofill(query)
    override suspend fun autofill(id: String): PlaceAutofill = api.autofill(id)

    override suspend fun importSuggestions(account: NextcloudAccount, placeId: String, photos: List<PhotoSuggestion>) =
        onServer(account) { photos.forEach { api.importSuggestion(placeId, it) } }

    override suspend fun albums(account: NextcloudAccount): List<PhotoAlbum> = api.albums()
    override suspend fun folders(account: NextcloudAccount, path: String): List<PhotoFolder> = api.folders(path)
    override suspend fun immichStatus(): ImmichStatus = api.immichStatus()
    override suspend fun immichAlbums(): List<ImmichAlbum> = api.immichAlbums()

    override suspend fun importPhotos(account: NextcloudAccount, tripId: String, source: PhotoSource): PhotoImport =
        onServer(account) {
            when (source) {
                is PhotoSource.Album -> importAlbum(tripId, source.name)
                is PhotoSource.Folder -> api.importPhotos(tripId, PhotoImportRequest(folderId = source.folder.fileId))
                is PhotoSource.Immich -> api.importPhotos(tripId, PhotoImportRequest(immichAlbumId = source.album.id))
                is PhotoSource.ImmichDates ->
                    api.importPhotos(tripId, PhotoImportRequest(immichFrom = source.from, immichTo = source.to))
            }
        }

    /** The server takes so many files at a time. */
    private suspend fun importAlbum(tripId: String, album: String): PhotoImport =
        api.albumFileIds(album).chunked(MAX_FILES).map { ids ->
            api.importPhotos(tripId, PhotoImportRequest(fileIds = ids, album = album))
        }.fold(PhotoImport()) { all, part ->
            PhotoImport(all.added + part.added, all.restored + part.restored, all.skipped + part.skipped)
        }

    override suspend fun mergeStops(account: NextcloudAccount, stopId: String, intoId: String) =
        onServer(account) { api.mergeStop(stopId, intoId) }

    override suspend fun splitStop(account: NextcloudAccount, stopId: String, fromPhotoId: String) =
        onServer(account) { api.splitStop(stopId, fromPhotoId) }

    override suspend fun share(tripId: String): TripShare? = api.share(tripId)

    override suspend fun saveShare(account: NextcloudAccount, tripId: String, share: TripShare): TripShare =
        onServer(account) { api.saveShare(tripId, share) }.also { markShared(account, tripId, true) }

    override suspend fun stopSharing(account: NextcloudAccount, tripId: String) {
        onServer(account) { api.deleteShare(tripId) }
        markShared(account, tripId, false)
    }

    /** The sync does not say which trips are shared, and the list of them is only asked for now and then. */
    private suspend fun markShared(account: NextcloudAccount, tripId: String, isShared: Boolean) = store.write(account.key) {
        if (isShared) putRow(TripbookRow(TripbookType.SHARE, tripId, null, version = 1, EMPTY, EMPTY))
        else removeRow(TripbookType.SHARE, tripId)
    }

    override suspend fun setHome(account: NextcloudAccount, home: HomePoint?) = onServer(account) { api.setHome(home) }

    private companion object {
        const val MAX_FILES = 2_000
    }
}
