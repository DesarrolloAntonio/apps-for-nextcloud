package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.desarrollodroide.nextcloudapps.data.database.dao.CospendDao
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendBillEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendProjectEntity

@Database(
    entities = [
        CospendAccountEntity::class,
        CospendProjectEntity::class,
        CospendBillEntity::class,
        CospendOutboxEntity::class,
    ],
    version = 1,
    exportSchema = true
)
@ConstructedBy(CospendDatabaseConstructor::class)
abstract class CospendDatabase : RoomDatabase() {
    abstract fun cospendDao(): CospendDao
}

@Suppress("KotlinNoActualForExpect")
expect object CospendDatabaseConstructor : RoomDatabaseConstructor<CospendDatabase> {
    override fun initialize(): CospendDatabase
}

/**
 * Out of the backups: an old copy has as new the expenses that went up since, and the server cannot tell that they are
 * the same ones.
 */
fun openCospendDatabase(): CospendDatabase =
    databaseBuilder<CospendDatabase>("cospend_database.db", inBackups = false).open()
