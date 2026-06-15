package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import kotlinx.coroutines.flow.StateFlow

class SessionUseCase(
    private val authRepository: AuthRepository,
    private val boardRepository: BoardRepository,
    private val newsRepository: NewsRepository,
    // Nullable with defaults so test fixtures don't have to fake the whole
    // Bookmarks interface just to build this use case; production DI
    // (DomainModule) always provides both.
    private val notesRepository: NotesRepository? = null,
    private val bookmarksRepository: BookmarksRepository? = null
) {
    private val logger = Logger.withTag("SessionUseCase")

    /**
     * Observable session state. ViewModels can react to login/logout
     * (e.g. to clear in-memory caches that survive across sessions because
     * the ViewModel is a singleton).
     */
    val sessionState: StateFlow<NextcloudAccount?> = authRepository.sessionState

    suspend fun getCurrentSession(): NextcloudAccount? {
        return authRepository.getCurrentSession()
    }

    suspend fun validateSession(): Boolean {
        val isValid = authRepository.validateSession()
        logger.d { "Session validation result: $isValid" }
        return isValid
    }

    suspend fun logout() {
        logger.d { "Logging out user" }
        authRepository.clearSession()
        boardRepository.clearLocalCache()
        boardRepository.clearBoardsCache()
        newsRepository.clearLocalCache()
        // A22: Notes and Bookmarks caches must not survive a logout either —
        // they hold the previous account's data on the device.
        notesRepository?.clearLocalCache()
        bookmarksRepository?.clearLocalCache()
        logger.d { "All local caches cleared" }
    }
    
    suspend fun clearPersistedSession() {
        logger.d { "Clearing persisted session only" }
        authRepository.clearPersistedSession()
    }
    
    suspend fun getSavedCredentials(): SavedCredentials? {
        return authRepository.getSavedCredentials()
    }
    
    suspend fun clearSavedCredentials() {
        logger.d { "Clearing saved credentials" }
        authRepository.clearSavedCredentials()
    }
}
