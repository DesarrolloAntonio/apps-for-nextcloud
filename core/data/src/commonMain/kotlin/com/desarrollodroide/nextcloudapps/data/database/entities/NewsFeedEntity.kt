package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "news_feeds",
    foreignKeys = [
        ForeignKey(
            entity = NewsFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("folderId"), Index("accountId")]
)
data class NewsFeedEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Long,
    val url: String,
    val title: String,
    val faviconLink: String?,
    val added: Long,
    val folderId: Long?,
    val unreadCount: Int,
    val ordering: Int,
    val link: String?,
    val pinned: Boolean,
    val updateErrorCount: Int,
    val lastUpdateError: String?,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds()
)
