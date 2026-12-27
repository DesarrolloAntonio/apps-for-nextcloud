package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookDownloadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOfflinePhotoEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRouteEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRowEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRowKey
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookSyncStateEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory

/** A folder that no other test has. */
internal fun testFiles(): TripbookFiles {
    val folder = Path(SystemTemporaryDirectory, "tripbook-${uuidV7()}").toString()
    return TripbookFiles { folder }
}

/** The tables that are not of the store. The others are in [FakeTripbookStore], which empties these with its own. */
internal class FakeTripbookDao : TripbookDao {
    fun clear() {
        uploads.value = emptyList()
        routes.value = emptyList()
        downloads.value = emptyList()
        offlinePhotos.value = emptyList()
    }

    val uploads = MutableStateFlow<List<TripbookPhotoUploadEntity>>(emptyList())
    val routes = MutableStateFlow<List<TripbookRouteEntity>>(emptyList())

    override fun observeUploads(accountId: String): Flow<List<TripbookPhotoUploadEntity>> = uploads
    override suspend fun uploads(accountId: String) = uploads.value
    override suspend fun putUpload(upload: TripbookPhotoUploadEntity) {
        uploads.value = uploads.value.filter { it.photoId != upload.photoId } + upload
    }

    override suspend fun removeUpload(accountId: String, photoId: String) {
        uploads.value = uploads.value.filter { it.photoId != photoId }
    }

    override fun observeRoutes(accountId: String): Flow<List<TripbookRouteEntity>> = routes
    override suspend fun putRoute(route: TripbookRouteEntity) {
        routes.value = routes.value.filter { it.tripId != route.tripId } + route
    }

    val downloads = MutableStateFlow<List<TripbookDownloadEntity>>(emptyList())
    val offlinePhotos = MutableStateFlow<List<TripbookOfflinePhotoEntity>>(emptyList())

    override fun observeDownloads(accountId: String): Flow<List<TripbookDownloadEntity>> = downloads
    override suspend fun downloads(accountId: String) = downloads.value
    override suspend fun download(accountId: String, tripId: String) = downloads.value.firstOrNull { it.tripId == tripId }
    override suspend fun putDownload(download: TripbookDownloadEntity) =
        downloads.update { all -> all.filter { it.tripId != download.tripId } + download }

    override suspend fun removeDownload(accountId: String, tripId: String) =
        downloads.update { all -> all.filter { it.tripId != tripId } }

    override fun observeOfflinePhotos(accountId: String): Flow<List<TripbookOfflinePhotoEntity>> = offlinePhotos
    override suspend fun offlinePhotos(accountId: String) = offlinePhotos.value
    override suspend fun putOfflinePhoto(photo: TripbookOfflinePhotoEntity) =
        offlinePhotos.update { all -> all.filter { it.photoId != photo.photoId } + photo }

    override suspend fun removeOfflinePhoto(accountId: String, photoId: String) =
        offlinePhotos.update { all -> all.filter { it.photoId != photoId } }

    override suspend fun deleteDownloads() = Unit
    override suspend fun deleteOfflinePhotos() = Unit

    override fun observeRows(accountId: String, type: String): Flow<List<TripbookRowEntity>> = emptyFlow()
    override fun observeUnconfirmed(accountId: String): Flow<List<TripbookRowKey>> = emptyFlow()
    override fun observeChildren(accountId: String, type: String, parentId: String): Flow<List<TripbookRowEntity>> = emptyFlow()
    override suspend fun rows(accountId: String, type: String): List<TripbookRowEntity> = emptyList()
    override suspend fun children(accountId: String, type: String, parentId: String): List<TripbookRowEntity> = emptyList()
    override suspend fun row(accountId: String, type: String, id: String): TripbookRowEntity? = null
    override suspend fun putRow(row: TripbookRowEntity) = Unit
    override suspend fun removeRow(accountId: String, type: String, id: String) = Unit
    override fun observeOutbox(accountId: String): Flow<List<TripbookOutboxEntity>> = emptyFlow()
    override suspend fun outbox(accountId: String): List<TripbookOutboxEntity> = emptyList()
    override suspend fun outboxOf(accountId: String, type: String, id: String): List<TripbookOutboxEntity> = emptyList()
    override suspend fun putEntry(entry: TripbookOutboxEntity) = Unit
    override suspend fun removeEntry(seq: Long) = Unit
    override suspend fun state(accountId: String): TripbookSyncStateEntity? = null
    override fun observeState(accountId: String): Flow<TripbookSyncStateEntity?> = emptyFlow()
    override suspend fun putState(state: TripbookSyncStateEntity) = Unit
    override suspend fun deleteRows() = Unit
    override suspend fun deleteOutbox() = Unit
    override suspend fun deleteState() = Unit
    override suspend fun deleteRoutes() = Unit
    override suspend fun deleteUploads() = Unit
}
