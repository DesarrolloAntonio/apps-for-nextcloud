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
    // 2: `NoteEntity.postAttempted` — si el POST llegó a salir (QA17-07-03), para no adoptar la nota
    // de otro con el mismo título. Migración: `NOTES_MIGRATION_1_2`.
    // 3: `NoteEntity.pendingFields` — qué campos cambió el usuario (QA17-07b-01), para que un 412 por
    // un cambio ajeno en OTRO campo no se tome como «el servidor ya tiene lo nuestro». `NOTES_MIGRATION_2_3`.
    version = 3,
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
