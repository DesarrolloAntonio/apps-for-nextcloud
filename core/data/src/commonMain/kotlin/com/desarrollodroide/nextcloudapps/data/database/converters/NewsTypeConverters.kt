package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus

class NewsTypeConverters {
    @TypeConverter
    fun fromNewsReadSyncStatus(status: NewsReadSyncStatus): String = status.name

    @TypeConverter
    fun toNewsReadSyncStatus(status: String): NewsReadSyncStatus = NewsReadSyncStatus.valueOf(status)

    @TypeConverter
    fun fromNewsStarSyncStatus(status: NewsStarSyncStatus): String = status.name

    @TypeConverter
    fun toNewsStarSyncStatus(status: String): NewsStarSyncStatus = NewsStarSyncStatus.valueOf(status)
}
