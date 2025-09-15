package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter
import com.desarrollodroide.nextcloudapps.data.database.entities.SyncStatus

class DeckTypeConverters {
    @TypeConverter
    fun fromSyncStatus(status: SyncStatus): String {
        return status.name
    }

    @TypeConverter
    fun toSyncStatus(status: String): SyncStatus {
        return SyncStatus.valueOf(status)
    }
}
