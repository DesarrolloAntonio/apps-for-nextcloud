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

/**
 * What each platform keeps of an account by its own means: the images that have been seen, and the last board, category
 * and folder something was shared to. Their ids are of its server: in another one they are somebody else's board.
 */
fun interface PlatformAccountData {
    suspend fun clear()
}

/** Signing in would delete [count] changes that [owner] made on this device and that have not been uploaded. */
class UnsentChangesException(val count: Int, val owner: NextcloudAccount) :
    IllegalStateException("$count changes of another account have not been uploaded")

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
    private val platformData: PlatformAccountData? = null,
    /** How many changes of an account are waiting on this device. See [ObservePendingOfflineChangesUseCase]. */
    private val pendingChangesOf: suspend (NextcloudAccount) -> Int = { 0 },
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
     * there to be uploaded. If it is another account that signs in, [startSession] deletes them.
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

    /**
     * Signs [account] in. If what is on the device is somebody else's, it is deleted first: this account would see it,
     * and what had not been uploaded would go up to its server.
     *
     * It goes before saving the session because that is what starts the uploads.
     *
     * If something of it has not been uploaded, nothing is done and it fails with [UnsentChangesException]: it can be the
     * same person, who has written the name in another way. With [discardUnsentChanges] it is deleted too.
     */
    suspend fun startSession(account: NextcloudAccount, discardUnsentChanges: Boolean = false): Result<Unit> {
        if (authRepository.isLocalDataFromAnotherAccount(account)) {
            if (!discardUnsentChanges) unsentChanges()?.let { return Result.failure(it) }
            logger.w { "The data on the device belongs to another account; deleting it" }
            clearLocalData()
        }
        return authRepository.saveSession(account)
            .onSuccess { authRepository.setLocalDataOwner(account) }
            // Nobody will use the password that has just been created.
            .onFailure { authRepository.revokeAppPassword(account) }
    }

    private suspend fun unsentChanges(): UnsentChangesException? {
        val owner = authRepository.localDataOwner() ?: return null
        val count = pendingChangesOf(owner)
        return if (count > 0) UnsentChangesException(count, owner) else null
    }

    /** The user does not go on with the [account] that was going to sign in: its new password is of no use. */
    suspend fun giveUpSession(account: NextcloudAccount) = authRepository.revokeAppPassword(account)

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
     * Signs out and deletes from the device every trace of the previous account, and its app password from the server.
     *
     * The ORDER matters: the caches are cleaned BEFORE dropping the session. The other way round, a cleanup
     * step that needs the account (or that triggers a read) finds itself without a session.
     *
     * Each step is isolated, so that one failure does not leave the rest of the account on disk.
     *
     * Emptying Room is not enough: the sync state lives in Settings. If the per-board ETags or the Bookmarks
     * root hash survived, after logging in again the server would answer 304 on an empty database, and the
     * boards and bookmarks would look empty.
     *
     * It also deletes the changes that have not been uploaded: the UI warns first with
     * [ObservePendingOfflineChangesUseCase].
     */
    suspend fun logout() {
        logger.d { "Logging out user" }

        clearLocalData()

        // With the WebView session cookie still there, "Add account" would open the login page already
        // authenticated as the previous user.
        step("WebView cookies") { clearWebViewCookies() }

        // Otherwise it would go on opening the account, and one more would be left on the server for each sign-in.
        step("app password") { authRepository.getCurrentSession()?.let { authRepository.revokeAppPassword(it) } }

        // The session goes last: any of the cleanups above may need it.
        step("session") {
            authRepository.clearSession()
            authRepository.setLocalDataOwner(null)
        }

        logger.d { "Logout finished" }
    }

    /** Room, sync state and what the platform keeps, each one isolated. */
    private suspend fun clearLocalData() {
        step("Deck database") { boardRepository.clearLocalCache() }
        step("Deck boards ETag") { boardRepository.clearBoardsCache() }
        step("Deck per-board stacks ETags") { stackRepository?.clearAllStacksEtags() }
        step("News database") { newsRepository.clearLocalCache() }
        // Notes and Bookmarks caches must not survive a logout either —
        // they hold the previous account's data on the device.
        step("Notes database") { notesRepository?.clearLocalCache() }
        step("Bookmarks database + root hash") { bookmarksRepository?.clearLocalCache() }
        step("images and share destinations") { platformData?.clear() }
    }

    /** Runs a logout step without letting its failure prevent the following ones. */
    private inline fun step(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            logger.e(e) { "Logout: could not clean $what; continuing with the rest" }
        }
    }
    
    suspend fun getSavedCredentials(): SavedCredentials? {
        return authRepository.getSavedCredentials()
    }
}
