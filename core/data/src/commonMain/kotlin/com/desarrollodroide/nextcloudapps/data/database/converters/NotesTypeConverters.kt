package com.desarrollodroide.nextcloudapps.data.database.converters

import androidx.room.TypeConverter
import com.desarrollodroide.nextcloudapps.model.notes.NotesSyncStatus

class NotesTypeConverters {
    @TypeConverter
    fun fromNotesSyncStatus(status: NotesSyncStatus): String = status.name

    @TypeConverter
    fun toNotesSyncStatus(status: String): NotesSyncStatus = NotesSyncStatus.valueOf(status)
}
