package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Any row of Tripbook, with its fields as the JSON of the sync protocol.
 *
 * One table and not one per type: the sync treats them all the same, and a field the server adds later is kept
 * without a migration. There is no foreign key on purpose: a child can arrive before its parent.
 */
@Entity(
    tableName = "tripbook_rows",
    primaryKeys = ["accountId", "type", "id"],
    indices = [Index("accountId", "type", "parentId")]
)
data class TripbookRowEntity(
    val accountId: String,
    val type: String,
    val id: String,
    val parentId: String?,
    val version: Long,
    val fields: String,
    val serverFields: String?,
    val visibility: String,
)

/** Which row it is, inside its account. */
data class TripbookRowKey(val type: String, val id: String)

/** A change of the user that the server has not confirmed. */
@Entity(tableName = "tripbook_outbox", indices = [Index("accountId", "type", "entityId")])
data class TripbookOutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long,
    val accountId: String,
    val type: String,
    val entityId: String,
    val isCreate: Boolean,
    val isDelete: Boolean,
    val baseVersion: Long?,
    val fields: String,
    val baseFields: String,
    val mutationId: Long?,
    val state: String,
    val reason: String?,
    val sendCount: Int,
    val failures: Int,
    val touchedAt: Long,
)

@Entity(tableName = "tripbook_sync_state")
data class TripbookSyncStateEntity(
    @PrimaryKey val accountId: String,
    val clientId: String,
    val nextMutationId: Long,
    val cursor: Long,
    val lastSyncAt: Long,
    val purgedVersion: Long? = null,
)

/** The last route by road of each trip. Working it out needs the server. */
@Entity(tableName = "tripbook_routes", primaryKeys = ["accountId", "tripId"])
data class TripbookRouteEntity(
    val accountId: String,
    val tripId: String,
    val route: String,
)

/**
 * A photo of a place whose image has not reached the server, or has and has not come back yet.
 *
 * [failures] also says when it waits for the user and when the server has it: see `PlacePhotoUploader`.
 */
@Entity(tableName = "tripbook_photo_uploads", primaryKeys = ["accountId", "photoId"])
data class TripbookPhotoUploadEntity(
    val accountId: String,
    val photoId: String,
    val path: String,
    val mime: String,
    val failures: Int,
)

/** A trip that is kept on the device. [mapSignature] tells the maps it has from the ones it would need now. */
@Entity(tableName = "tripbook_downloads", primaryKeys = ["accountId", "tripId"])
data class TripbookDownloadEntity(
    val accountId: String,
    val tripId: String,
    val isComplete: Boolean,
    val mapBytes: Long,
    val mapSignature: Int?,
)

/** An image of a trip that is kept on the device. [path] is inside the folder of the app. */
@Entity(tableName = "tripbook_offline_photos", primaryKeys = ["accountId", "photoId"])
data class TripbookOfflinePhotoEntity(
    val accountId: String,
    val photoId: String,
    val tripId: String,
    val path: String,
    val bytes: Long,
)
