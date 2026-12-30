package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookDownloadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOfflinePhotoEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRouteEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRowEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookSyncStateEntity

@Database(
    entities = [
        TripbookRowEntity::class,
        TripbookOutboxEntity::class,
        TripbookSyncStateEntity::class,
        TripbookRouteEntity::class,
        TripbookPhotoUploadEntity::class,
        TripbookDownloadEntity::class,
        TripbookOfflinePhotoEntity::class,
    ],
    version = 3,
    exportSchema = true
)
@ConstructedBy(TripbookDatabaseConstructor::class)
abstract class TripbookDatabase : RoomDatabase() {
    abstract fun tripbookDao(): TripbookDao
}

@Suppress("KotlinNoActualForExpect")
expect object TripbookDatabaseConstructor : RoomDatabaseConstructor<TripbookDatabase> {
    override fun initialize(): TripbookDatabase
}

/**
 * Out of the backups: with an old copy of its counter, the server would answer the new changes with old results and
 * they would be lost.
 */
fun openTripbookDatabase(): TripbookDatabase =
    databaseBuilder<TripbookDatabase>("tripbook_database.db", inBackups = false)
        .open(TRIPBOOK_MIGRATION_1_2, TRIPBOOK_MIGRATION_2_3)

/** The trips that are kept on the device: which ones, and their images. */
val TRIPBOOK_MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `tripbook_downloads` (`accountId` TEXT NOT NULL, `tripId` TEXT NOT NULL, " +
                "`isComplete` INTEGER NOT NULL, `mapBytes` INTEGER NOT NULL, `mapSignature` INTEGER, " +
                "PRIMARY KEY(`accountId`, `tripId`))"
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `tripbook_offline_photos` (`accountId` TEXT NOT NULL, `photoId` TEXT NOT NULL, " +
                "`tripId` TEXT NOT NULL, `path` TEXT NOT NULL, `bytes` INTEGER NOT NULL, " +
                "PRIMARY KEY(`accountId`, `photoId`))"
        )
    }
}

/** What goes with the cursor of the downloads. */
val TRIPBOOK_MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `tripbook_sync_state` ADD COLUMN `purgedVersion` INTEGER")
    }
}
