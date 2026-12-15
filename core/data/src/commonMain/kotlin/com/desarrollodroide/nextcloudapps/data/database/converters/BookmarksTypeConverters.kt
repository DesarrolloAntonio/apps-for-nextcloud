package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus

class BookmarksTypeConverters {

    @TypeConverter
    fun fromBookmarksSyncStatus(status: BookmarksSyncStatus): String = status.name

    @TypeConverter
    fun toBookmarksSyncStatus(status: String): BookmarksSyncStatus = BookmarksSyncStatus.valueOf(status)
}
