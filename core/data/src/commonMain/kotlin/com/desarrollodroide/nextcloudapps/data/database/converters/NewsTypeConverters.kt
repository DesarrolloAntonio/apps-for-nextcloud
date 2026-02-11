package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter
import com.desarrollodroide.nextcloudapps.model.news.NewsSyncStatus

class NewsTypeConverters {
    @TypeConverter
    fun fromNewsSyncStatus(status: NewsSyncStatus): String {
        return status.name
    }

    @TypeConverter
    fun toNewsSyncStatus(status: String): NewsSyncStatus {
        return NewsSyncStatus.valueOf(status)
    }
}
