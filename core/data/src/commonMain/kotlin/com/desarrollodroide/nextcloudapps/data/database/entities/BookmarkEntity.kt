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
    val htmlContent: String? = null,
    val textContent: String? = null,
    val accountId: String,
    val cachedAt: Long = Clock.System.now().toEpochMilliseconds(),
    // Offline-first (F3). Defaults SYNCED so rows pulled from the server are clean.
    @ColumnInfo(defaultValue = "SYNCED")
    val syncStatus: BookmarksSyncStatus = BookmarksSyncStatus.SYNCED,
    /**
     * QA17-07-02: qué campos tocó el usuario sin red, separados por comas.
     *
     * El PUT de Bookmarks es parcial —lo que no se manda, el servidor lo conserva—, así que al drenar
     * se manda sólo esto. `null` = fila de antes de esta versión: se manda entera, como siempre.
     */
    val pendingFields: String? = null
)
