//package com.desarrollodroide.nextcloudapps.data.repository
//
//import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
//import com.desarrollodroide.nextcloudapps.model.notes.*
//import kotlinx.coroutines.flow.Flow
//
//interface NotesRepository {
//    suspend fun getNotes(
//        account: NextcloudAccount,
//        category: String? = null,
//        favorite: Boolean? = null
//    ): Result<List<Note>>
//
//    suspend fun getNote(
//        account: NextcloudAccount,
//        noteId: Long
//    ): Result<Note>
//
//    suspend fun createNote(
//        account: NextcloudAccount,
//        content: String,
//        category: String? = null,
//        favorite: Boolean = false
//    ): Result<Note>
//
//    suspend fun updateNote(
//        account: NextcloudAccount,
//        noteId: Long,
//        content: String? = null,
//        category: String? = null,
//        favorite: Boolean? = null
//    ): Result<Note>
//
//    suspend fun deleteNote(
//        account: NextcloudAccount,
//        noteId: Long
//    ): Result<Unit>
//
//    suspend fun favoriteNote(
//        account: NextcloudAccount,
//        noteId: Long,
//        favorite: Boolean
//    ): Result<Note>
//
//    suspend fun getNoteVersions(
//        account: NextcloudAccount,
//        noteId: Long
//    ): Result<List<NoteVersion>>
//
//    suspend fun getSettings(
//        account: NextcloudAccount
//    ): Result<NoteSettings>
//
//    // Observable flows
//    fun observeNotes(
//        account: NextcloudAccount,
//        category: String? = null,
//        favorite: Boolean? = null
//    ): Flow<List<Note>>
//
//    fun observeCategories(account: NextcloudAccount): Flow<List<NoteCategory>>
//}
