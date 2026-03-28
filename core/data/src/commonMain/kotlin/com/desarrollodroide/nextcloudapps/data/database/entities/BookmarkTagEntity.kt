package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "bookmark_tags",
    primaryKeys = ["name", "accountId"]
)
data class BookmarkTagEntity @OptIn(ExperimentalTime::class) constructor(
    val name: String,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds()
)
