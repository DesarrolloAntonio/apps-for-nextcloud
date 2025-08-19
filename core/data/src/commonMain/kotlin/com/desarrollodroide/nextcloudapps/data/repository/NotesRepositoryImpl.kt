package com.desarrollodroide.nextcloudapps.data.repository

//import com.desarrollodroide.nextcloudapps.model.core.NextcloudAccount
//import com.desarrollodroide.nextcloudapps.model.notes.*
//import com.desarrollodroide.nextcloudapps.network.ktor.api.NextcloudNotesApi
//import kotlinx.coroutines.delay
//import kotlinx.coroutines.flow.Flow
//import kotlinx.coroutines.flow.flow
//
//class NotesRepositoryImpl(
//    private val notesApi: NextcloudNotesApi
//) : NotesRepository {
//
//    override suspend fun getNotes(
//        account: NextcloudAccount,
//        category: String?,
//        favorite: Boolean?
//    ): Result<List<Note>> {
//        return notesApi.getNotes(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            category = category,
//            favorite = favorite
//        )
//    }
//
//    override suspend fun getNote(
//        account: NextcloudAccount,
//        noteId: Long
//    ): Result<Note> {
//        return notesApi.getNote(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            noteId = noteId
//        )
//    }
//
//    override suspend fun createNote(
//        account: NextcloudAccount,
//        content: String,
//        category: String?,
//        favorite: Boolean
//    ): Result<Note> {
//        return notesApi.createNote(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            request = CreateNoteRequest(
//                content = content,
//                category = category,
//                favorite = favorite
//            )
//        )
//    }
//
//    override suspend fun updateNote(
//        account: NextcloudAccount,
//        noteId: Long,
//        content: String?,
//        category: String?,
//        favorite: Boolean?
//    ): Result<Note> {
//        return notesApi.updateNote(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            noteId = noteId,
//            request = UpdateNoteRequest(
//                content = content,
//                category = category,
//                favorite = favorite
//            )
//        )
//    }
//
//    override suspend fun deleteNote(
//        account: NextcloudAccount,
//        noteId: Long
//    ): Result<Unit> {
//        return notesApi.deleteNote(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            noteId = noteId
//        )
//    }
//
//    override suspend fun favoriteNote(
//        account: NextcloudAccount,
//        noteId: Long,
//        favorite: Boolean
//    ): Result<Note> {
//        return notesApi.favoriteNote(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            noteId = noteId,
//            favorite = favorite
//        )
//    }
//
//    override suspend fun getNoteVersions(
//        account: NextcloudAccount,
//        noteId: Long
//    ): Result<List<NoteVersion>> {
//        return notesApi.getNoteVersions(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword,
//            noteId = noteId
//        )
//    }
//
//    override suspend fun getSettings(
//        account: NextcloudAccount
//    ): Result<NoteSettings> {
//        return notesApi.getSettings(
//            baseUrl = account.serverUrl,
//            username = account.username,
//            password = account.appPassword
//        )
//    }
//
//    override fun observeNotes(
//        account: NextcloudAccount,
//        category: String?,
//        favorite: Boolean?
//    ): Flow<List<Note>> = flow {
//        while (true) {
//            getNotes(account, category, favorite).onSuccess { notes ->
//                emit(notes)
//            }
//            delay(30000) // Poll every 30 seconds
//        }
//    }
//
//    override fun observeCategories(account: NextcloudAccount): Flow<List<NoteCategory>> = flow {
//        while (true) {
//            getNotes(account).onSuccess { notes ->
//                val categories = notes
//                    .mapNotNull { it.category }
//                    .groupBy { it }
//                    .map { (name, list) ->
//                        NoteCategory(
//                            name = name,
//                            count = list.size
//                        )
//                    }
//                    .sortedBy { it.name }
//                emit(categories)
//            }
//            delay(60000) // Poll every minute
//        }
//    }
//}
