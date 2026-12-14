package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.common.utils.clearWebViewSession
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlinx.coroutines.flow.StateFlow

class SessionUseCase(
    private val authRepository: AuthRepository,
    private val boardRepository: BoardRepository,
    private val newsRepository: NewsRepository,
    // Nullable with defaults so test fixtures don't have to fake the whole
    // Bookmarks interface just to build this use case; production DI
    // (DomainModule) always provides both.
    private val notesRepository: NotesRepository? = null,
    private val bookmarksRepository: BookmarksRepository? = null,
    private val stackRepository: StackRepository? = null,
    // Injectable so tests can skip the platform WebView: its cleanup callback never arrives in a
    // Kotlin/Native test binary, and the logout would never finish.
    private val clearWebViewCookies: suspend () -> Unit = ::clearWebViewSession
) {
    private val logger = Logger.withTag("SessionUseCase")

    /**
     * Observable session state. ViewModels can react to login/logout
     * (e.g. to clear in-memory caches that survive across sessions because
     * the ViewModel is a singleton).
     */
    val sessionState: StateFlow<NextcloudAccount?> = authRepository.sessionState

    /**
     * `true` when the server rejects the stored session (401 to a request signed with it):
     * the user has to sign in again. See [signInAgain].
     */
    val sessionRejected: StateFlow<Boolean> = authRepository.sessionRejected

    /**
     * Exit from a rejected session: drops **only the session** and keeps the local databases.
     *
     * This is not [logout]: the app password was revoked or expired, but most likely the user will
     * sign in again with the same account, and then their changes not yet uploaded have to still be
     * there to be uploaded. Room stores the data per `user@server`, so another account does not see
     * them; they are deleted on the next [logout].
     */
    suspend fun signInAgain() {
        logger.d { "Signing in again after the server rejected the session; local data kept" }
        try {
            clearWebViewCookies()
        } catch (e: Exception) {
            logger.e(e) { "signInAgain: could not clear the WebView cookies; continuing" }
        }
        authRepository.clearSession()
    }

    suspend fun getCurrentSession(): NextcloudAccount? {
        return authRepository.getCurrentSession()
    }

    /** See [AuthRepository.currentSessionInfo]. */
    fun currentSessionInfo(): SessionInfo? = authRepository.currentSessionInfo()

    suspend fun validateSession(): Boolean {
        val isValid = authRepository.validateSession()
        logger.d { "Session validation result: $isValid" }
        return isValid
    }

    /**
     * Signs out and deletes from the device every trace of the previous account.
     *
     * The ORDER matters: the caches are cleaned BEFORE dropping the session. The other way round, a
     * cleanup step that needs the account (or that triggers a read) finds itself without a session.
     *
     * Each step is isolated: before, a failure in the first one aborted all the others and left
     * half of the previous account on disk. A logout has to be as complete as possible even if
     * something fails along the way.
     *
     * Emptying Room is not enough: the sync state lives in Settings and survived. The per-board
     * ETags and the Bookmarks root hash are cleared in [StackRepository.clearAllStacksEtags] and in
     * the Bookmarks `clearLocalCache`; without that, after logging in again the server answered 304
     * on an empty database and the boards and bookmarks looked EMPTY.
     *
     * PENDING (not covered here): this still destroys pending offline changes without warning.
     * Warning first needs a confirmation in the UI; it is left as a separate backlog item.
     */
    suspend fun logout() {
        logger.d { "Logging out user" }

        // Room + sync state, each one isolated.
        step("Deck database") { boardRepository.clearLocalCache() }
        step("Deck boards ETag") { boardRepository.clearBoardsCache() }
        step("Deck per-board stacks ETags") { stackRepository?.clearAllStacksEtags() }
        step("News database") { newsRepository.clearLocalCache() }
        // Notes and Bookmarks caches must not survive a logout either —
        // they hold the previous account's data on the device.
        step("Notes database") { notesRepository?.clearLocalCache() }
        step("Bookmarks database + root hash") { bookmarksRepository?.clearLocalCache() }

        // Without this the WebView session cookie survived, and on going back to "Add account" the
        // login page came up ALREADY authenticated as the previous user.
        step("WebView cookies") { clearWebViewCookies() }

        // The session goes last: any of the cleanups above may need it.
        step("session") { authRepository.clearSession() }

        logger.d { "Logout finished" }
    }

    /** Runs a logout step without letting its failure prevent the following ones. */
    private inline fun step(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            logger.e(e) { "Logout: could not clean $what; continuing with the rest" }
        }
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
