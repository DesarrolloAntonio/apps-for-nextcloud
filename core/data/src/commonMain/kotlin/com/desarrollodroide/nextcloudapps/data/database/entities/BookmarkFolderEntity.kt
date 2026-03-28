package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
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
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds()
)
