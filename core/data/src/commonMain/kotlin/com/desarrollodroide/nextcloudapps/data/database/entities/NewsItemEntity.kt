package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.news.NewsReadSyncStatus
import com.desarrollodroide.nextcloudapps.model.news.NewsStarSyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "news_items",
    foreignKeys = [
        ForeignKey(
            entity = NewsFeedEntity::class,
            parentColumns = ["id"],
            childColumns = ["feedId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("feedId"),
        Index("unread"),
        Index("starred"),
        Index("lastModified"),
        Index("accountId"),
        Index("readSyncStatus"),
        Index("starSyncStatus")
    ]
)
data class NewsItemEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Long,
    val guid: String,
    val guidHash: String,
    val url: String?,
    val title: String?,
    val author: String?,
    val pubDate: Long?,
    val body: String?,
    val enclosureMime: String?,
    val enclosureLink: String?,
    val mediaThumbnail: String?,
    val mediaDescription: String?,
    val feedId: Long,
    val unread: Boolean,
    val starred: Boolean,
    val lastModified: Long?,
    val fingerprint: String?,
    val rtl: Boolean,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    /** DATA-31: dos ejes independientes; ver `NewsSyncStatus.kt`. */
    val readSyncStatus: NewsReadSyncStatus = NewsReadSyncStatus.SYNCED,
    val starSyncStatus: NewsStarSyncStatus = NewsStarSyncStatus.SYNCED
)
