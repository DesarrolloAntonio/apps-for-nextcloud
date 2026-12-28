package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.OfflineModule
import com.desarrollodroide.nextcloudapps.common.utils.clearWebViewSession
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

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
    /** All of them: the data of one that is missing here would stay on the device after signing out. */
    private val offlineModules: List<OfflineModule>,
    private val platformData: PlatformAccountData? = null,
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
        val count = ObservePendingOfflineChangesUseCase(offlineModules).onlyHere(owner).first()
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
     * The ORDER matters: the session goes FIRST. While it is open anybody can start a download, and one that starts
     * after its table has been emptied would leave this account there: the server takes seconds to delete the password.
     * If the app dies halfway, whose the data is has not been forgotten: see [startSession].
     *
     * Each step is isolated, so that one failure does not leave the rest of the account on disk. And once it has begun it
     * goes on to the end, also if whoever asked for it is gone.
     *
     * It also deletes the changes that have not been uploaded: the UI warns first with
     * [ObservePendingOfflineChangesUseCase].
     */
    suspend fun logout() = withContext(NonCancellable) {
        logger.d { "Logging out user" }

        var account: NextcloudAccount? = null
        step("account") { account = authRepository.getCurrentSession() }
        step("session") { authRepository.clearSession() }

        clearLocalData()
        step("owner of the data") { authRepository.setLocalDataOwner(null) }

        // With the WebView session cookie still there, "Add account" would open the login page already
        // authenticated as the previous user.
        step("WebView cookies") { clearWebViewCookies() }

        // Otherwise it would go on opening the account, and one more would be left on the server for each sign-in.
        step("app password") { account?.let { authRepository.revokeAppPassword(it) } }

        logger.d { "Logout finished" }
    }

    /** What the modules and the platform keep, each one isolated. */
    private suspend fun clearLocalData() {
        for (module in offlineModules) step(module.name) { module.clearLocalData() }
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
