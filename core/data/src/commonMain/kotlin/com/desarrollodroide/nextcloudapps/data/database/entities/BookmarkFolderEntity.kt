package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "bookmark_folders",
    indices = [
        Index("accountId"),
        Index("parentFolder")
    ]
)
data class BookmarkFolderEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Int,
    val title: String,
    val parentFolder: Int,
    val userId: String? = null,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    // Offline-first. Defaults SYNCED so rows pulled from the server are clean.
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED,
    /** What has been changed offline, `title`, `parent` or both. As in [BookmarkEntity.pendingFields]. */
    val pendingFields: String? = null,
    /**
     * The highest id of the folders the server had just before this one went out to be created, while the answer is not
     * known. One with the same name and a higher id is this one; one that was already there is not.
     */
    val sentAfter: Int? = null
)
