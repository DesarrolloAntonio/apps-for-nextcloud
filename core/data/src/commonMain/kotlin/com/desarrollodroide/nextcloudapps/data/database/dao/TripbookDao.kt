package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookDownloadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOfflinePhotoEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRouteEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRowEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRowKey
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookSyncStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TripbookDao {

    @Query("SELECT * FROM tripbook_rows WHERE accountId = :accountId AND type = :type")
    fun observeRows(accountId: String, type: String): Flow<List<TripbookRowEntity>>

    @Query("SELECT * FROM tripbook_rows WHERE accountId = :accountId AND type = :type AND parentId = :parentId")
    fun observeChildren(accountId: String, type: String, parentId: String): Flow<List<TripbookRowEntity>>

    @Query("SELECT * FROM tripbook_rows WHERE accountId = :accountId AND type = :type")
    suspend fun rows(accountId: String, type: String): List<TripbookRowEntity>

    @Query("SELECT * FROM tripbook_rows WHERE accountId = :accountId AND type = :type AND parentId = :parentId")
    suspend fun children(accountId: String, type: String, parentId: String): List<TripbookRowEntity>

    @Query("SELECT * FROM tripbook_rows WHERE accountId = :accountId AND type = :type AND id = :id")
    suspend fun row(accountId: String, type: String, id: String): TripbookRowEntity?

    @Query("SELECT type, id FROM tripbook_rows WHERE accountId = :accountId AND version = 0")
    fun observeUnconfirmed(accountId: String): Flow<List<TripbookRowKey>>

    @Upsert
    suspend fun putRow(row: TripbookRowEntity)

    @Query("DELETE FROM tripbook_rows WHERE accountId = :accountId AND type = :type AND id = :id")
    suspend fun removeRow(accountId: String, type: String, id: String)

    @Query("SELECT * FROM tripbook_outbox WHERE accountId = :accountId ORDER BY seq")
    fun observeOutbox(accountId: String): Flow<List<TripbookOutboxEntity>>

    @Query("SELECT * FROM tripbook_outbox WHERE accountId = :accountId ORDER BY seq")
    suspend fun outbox(accountId: String): List<TripbookOutboxEntity>

    @Query("SELECT * FROM tripbook_outbox WHERE accountId = :accountId AND type = :type AND entityId = :id ORDER BY seq")
    suspend fun outboxOf(accountId: String, type: String, id: String): List<TripbookOutboxEntity>

    @Upsert
    suspend fun putEntry(entry: TripbookOutboxEntity)

    @Query("DELETE FROM tripbook_outbox WHERE seq = :seq")
    suspend fun removeEntry(seq: Long)

    @Query("SELECT * FROM tripbook_sync_state WHERE accountId = :accountId")
    suspend fun state(accountId: String): TripbookSyncStateEntity?

    @Query("SELECT * FROM tripbook_sync_state WHERE accountId = :accountId")
    fun observeState(accountId: String): Flow<TripbookSyncStateEntity?>

    @Upsert
    suspend fun putState(state: TripbookSyncStateEntity)

    @Query("SELECT * FROM tripbook_routes WHERE accountId = :accountId")
    fun observeRoutes(accountId: String): Flow<List<TripbookRouteEntity>>

    @Upsert
    suspend fun putRoute(route: TripbookRouteEntity)

    @Query("SELECT * FROM tripbook_photo_uploads WHERE accountId = :accountId")
    fun observeUploads(accountId: String): Flow<List<TripbookPhotoUploadEntity>>

    @Query("SELECT * FROM tripbook_photo_uploads WHERE accountId = :accountId")
    suspend fun uploads(accountId: String): List<TripbookPhotoUploadEntity>

    @Upsert
    suspend fun putUpload(upload: TripbookPhotoUploadEntity)

    @Query("DELETE FROM tripbook_photo_uploads WHERE accountId = :accountId AND photoId = :photoId")
    suspend fun removeUpload(accountId: String, photoId: String)

    @Query("SELECT * FROM tripbook_downloads WHERE accountId = :accountId")
    fun observeDownloads(accountId: String): Flow<List<TripbookDownloadEntity>>

    @Query("SELECT * FROM tripbook_downloads WHERE accountId = :accountId")
    suspend fun downloads(accountId: String): List<TripbookDownloadEntity>

    @Query("SELECT * FROM tripbook_downloads WHERE accountId = :accountId AND tripId = :tripId")
    suspend fun download(accountId: String, tripId: String): TripbookDownloadEntity?

    @Upsert
    suspend fun putDownload(download: TripbookDownloadEntity)

    @Query("DELETE FROM tripbook_downloads WHERE accountId = :accountId AND tripId = :tripId")
    suspend fun removeDownload(accountId: String, tripId: String)

    @Query("SELECT * FROM tripbook_offline_photos WHERE accountId = :accountId")
    fun observeOfflinePhotos(accountId: String): Flow<List<TripbookOfflinePhotoEntity>>

    @Query("SELECT * FROM tripbook_offline_photos WHERE accountId = :accountId")
    suspend fun offlinePhotos(accountId: String): List<TripbookOfflinePhotoEntity>

    @Upsert
    suspend fun putOfflinePhoto(photo: TripbookOfflinePhotoEntity)

    @Query("DELETE FROM tripbook_offline_photos WHERE accountId = :accountId AND photoId = :photoId")
    suspend fun removeOfflinePhoto(accountId: String, photoId: String)

    @Query("DELETE FROM tripbook_downloads")
    suspend fun deleteDownloads()

    @Query("DELETE FROM tripbook_offline_photos")
    suspend fun deleteOfflinePhotos()

    @Query("DELETE FROM tripbook_rows")
    suspend fun deleteRows()

    @Query("DELETE FROM tripbook_outbox")
    suspend fun deleteOutbox()

    @Query("DELETE FROM tripbook_sync_state")
    suspend fun deleteState()

    @Query("DELETE FROM tripbook_routes")
    suspend fun deleteRoutes()

    @Query("DELETE FROM tripbook_photo_uploads")
    suspend fun deleteUploads()
}
