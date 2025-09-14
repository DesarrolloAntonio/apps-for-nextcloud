//package com.desarrollodroide.nextcloudapps.domain.usecase
//
//class GetNotesUseCase(
//    private val repository: NotesRepository
//) {
//    suspend operator fun invoke(
//        account: NextcloudAccount,
//        category: String? = null,
//        favorite: Boolean? = null
//    ): Result<List<Note>> {
//        return repository.getNotes(
//            account = account,
//            category = category,
//            favorite = favorite
//        )
//    }
//
//    fun observeNotes(
//        account: NextcloudAccount,
//        category: String? = null,
//        favorite: Boolean? = null
//    ): Flow<List<Note>> {
//        return repository.observeNotes(
//            account = account,
//            category = category,
//            favorite = favorite
//        )
//    }
//}