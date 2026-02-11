package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "news_folders",
    indices = [Index("accountId")]
)
data class NewsFolderEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Long,
    val name: String,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds()
)
