package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes WHERE accountId = :accountId ORDER BY modified DESC")
    fun observeAllNotes(accountId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE accountId = :accountId ORDER BY modified DESC")
    suspend fun getAllNotes(accountId: String): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :noteId AND accountId = :accountId")
    suspend fun getNoteById(noteId: Int, accountId: String): NoteEntity?

    @Upsert
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Upsert
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :noteId AND accountId = :accountId")
    suspend fun deleteNote(noteId: Int, accountId: String)

    @Query("DELETE FROM notes WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}
