package com.desarrollodroide.nextcloudapps.data.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import com.desarrollodroide.nextcloudapps.data.database.converters.NotesTypeConverters
import com.desarrollodroide.nextcloudapps.data.database.dao.NoteDao
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity

@Database(
    entities = [NoteEntity::class],
    // 2: `NoteEntity.postAttempted` — whether the POST was actually sent, so a note is not adopted from
    // someone else with the same title. Migration: `NOTES_MIGRATION_1_2`.
    // 3: `NoteEntity.pendingFields` — which fields the user changed, so a 412 caused by someone else's
    // change to ANOTHER field is not taken as "the server already has ours". `NOTES_MIGRATION_2_3`.
    // 4: `NoteEntity.sentContent` — the text that went out with the POST, to recognise the note on the server.
    // `NOTES_MIGRATION_3_4`.
    version = 4,
    exportSchema = true
)
@ConstructedBy(NotesDatabaseConstructor::class)
@TypeConverters(NotesTypeConverters::class)
abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}

@Suppress("KotlinNoActualForExpect")
expect object NotesDatabaseConstructor : RoomDatabaseConstructor<NotesDatabase> {
    override fun initialize(): NotesDatabase
}
