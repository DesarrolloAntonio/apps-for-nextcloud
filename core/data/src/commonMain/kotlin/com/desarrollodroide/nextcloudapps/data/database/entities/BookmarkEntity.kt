package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.desarrollodroide.nextcloudapps.model.bookmarks.BookmarksSyncStatus
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@Entity(
    tableName = "bookmarks",
    indices = [
        Index("accountId"),
        Index("lastmodified")
    ]
)
data class BookmarkEntity @OptIn(ExperimentalTime::class) constructor(
    @PrimaryKey val id: Int,
    val url: String,
    val target: String? = null,
    val title: String,
    val description: String = "",
    val added: Long,
    val lastmodified: Long? = null,
    val clickcount: Int = 0,
    val available: Boolean = true,
    val archivedFile: Int? = null,
    val userId: String? = null,
    val tags: String = "",
    val folders: String = "",
    // The text of the saved page. Nothing shows it, so it is no longer stored: the two columns only stay because taking
    // them away needs a migration.
    val htmlContent: String? = null,
    val textContent: String? = null,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    // Offline-first. Defaults SYNCED so rows pulled from the server are clean.
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED,
    /**
     * Which fields the user touched offline, separated by commas.
     *
     * The Bookmarks PUT is partial —what is not sent, the server keeps—, so the drain sends only this. `null` =
     * a queued row that does not record its fields: it is sent in full.
     */
    val pendingFields: String? = null
)
