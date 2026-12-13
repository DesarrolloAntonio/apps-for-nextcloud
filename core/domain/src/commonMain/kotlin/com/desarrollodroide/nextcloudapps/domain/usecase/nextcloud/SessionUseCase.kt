package com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.data.repository.bookmarks.BookmarksRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.data.repository.news.NewsRepository
import com.desarrollodroide.nextcloudapps.data.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.data.repository.notes.NotesRepository
import com.desarrollodroide.nextcloudapps.common.utils.clearWebViewSession
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.SavedCredentials
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val networkSession: NextcloudNetworkSession? = null,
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
     * `true` cuando el servidor rechaza la sesión guardada (401 a una petición firmada con ella):
     * hay que volver a entrar. Ver [NextcloudNetworkSession.rejected] y [signInAgain].
     */
    val sessionRejected: StateFlow<Boolean> = networkSession?.rejected ?: MutableStateFlow(false)

    /**
     * Salida de una sesión rechazada (QA17-01-11): tira **sólo la sesión** y deja las bases locales.
     *
     * No es [logout]: la app-password se revocó o caducó, pero lo más normal es que el usuario vuelva
     * a entrar con la misma cuenta, y entonces sus cambios sin subir tienen que seguir ahí para
     * subirse. Room guarda los datos por `usuario@servidor`, así que otra cuenta no los ve; se
     * borran en el siguiente [logout].
     */
    suspend fun signInAgain() {
        logger.d { "Signing in again after the server rejected the session; local data kept" }
        try {
            clearWebViewCookies()
        } catch (e: Exception) {
            logger.e(e) { "signInAgain: no se pudieron limpiar las cookies del WebView; se sigue" }
        }
        authRepository.clearSession()
    }

    suspend fun getCurrentSession(): NextcloudAccount? {
        return authRepository.getCurrentSession()
    }

    suspend fun validateSession(): Boolean {
        val isValid = authRepository.validateSession()
        logger.d { "Session validation result: $isValid" }
        return isValid
    }

    /**
     * Cierra la sesión y borra del dispositivo todo rastro de la cuenta anterior.
     *
     * COMMON-7 — el ORDEN importa: las cachés se limpian ANTES de tirar la sesión. Al revés, un
     * paso de limpieza que necesite la cuenta (o que dispare una lectura) se encuentra sin sesión.
     *
     * COMMON-7 — cada paso va aislado: antes, un fallo en el primero abortaba todos los demás y
     * dejaba media cuenta anterior en el disco. Un logout tiene que ser lo más completo posible
     * aunque algo falle por el camino.
     *
     * COMMON-8 — no basta con vaciar Room: el estado de sincronización vive en Settings y
     * sobrevivía. Los ETag por tablero y el hash raíz de Bookmarks se limpian en
     * [StackRepository.clearAllStacksEtags] y en el `clearLocalCache` de Bookmarks; sin eso, tras
     * re-loguearse el servidor contestaba 304 sobre una base vacía y los tableros y bookmarks se
     * veían VACÍOS.
     *
     * PENDIENTE (no cubierto aquí): esto sigue destruyendo cambios offline pendientes sin avisar.
     * Advertir antes necesita una confirmación en la UI; queda como item aparte del backlog.
     */
    suspend fun logout() {
        logger.d { "Logging out user" }

        // Room + estado de sync, cada uno aislado.
        step("Deck database") { boardRepository.clearLocalCache() }
        step("Deck boards ETag") { boardRepository.clearBoardsCache() }
        step("Deck per-board stacks ETags") { stackRepository?.clearAllStacksEtags() }
        step("News database") { newsRepository.clearLocalCache() }
        // A22: Notes and Bookmarks caches must not survive a logout either —
        // they hold the previous account's data on the device.
        step("Notes database") { notesRepository?.clearLocalCache() }
        step("Bookmarks database + root hash") { bookmarksRepository?.clearLocalCache() }

        // COMMON-16: sin esto la cookie de sesión del WebView sobrevivía, y al volver a "Añadir
        // cuenta" la página de login salía YA autenticada como el usuario anterior.
        step("WebView cookies") { clearWebViewCookies() }

        // La sesión, la última: cualquier limpieza de arriba puede necesitarla.
        step("session") { authRepository.clearSession() }

        logger.d { "Logout finished" }
    }

    /** Ejecuta un paso del logout sin dejar que su fallo impida los siguientes. */
    private inline fun step(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            logger.e(e) { "Logout: no se pudo limpiar $what; se continúa con el resto" }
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
