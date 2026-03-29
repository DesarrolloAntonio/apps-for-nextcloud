package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "notes",
    indices = [
        Index("accountId"),
        Index("modified")
    ]
)
data class NoteEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Int,
    val title: String,
    val content: String = "",
    val category: String = "",
    val favorite: Boolean = false,
    val modified: Long = 0,
    val readonly: Boolean = false,
    val etag: String = "",
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds()
)
