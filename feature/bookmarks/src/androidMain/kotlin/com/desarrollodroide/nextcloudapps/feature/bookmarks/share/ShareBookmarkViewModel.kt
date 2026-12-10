package com.desarrollodroide.nextcloudapps.feature.bookmarks.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.aplanarCarpetas
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Carpeta raíz de Bookmarks: «sin carpeta». */
const val ROOT_FOLDER_ID = -1

/** Una carpeta de la lista, sangrada por su profundidad en el árbol. */
data class ShareFolderOption(val id: Int, val title: String, val depth: Int)

/** Estado de la hoja «Save to Bookmarks». */
sealed interface ShareBookmarkState {
    data object Loading : ShareBookmarkState

    /** No hay sesión: no se puede guardar nada hasta entrar en la app. */
    data object NotSignedIn : ShareBookmarkState

    /** Lo compartido no trae ninguna URL. */
    data object NoLink : ShareBookmarkState

    data class Ready(
        val url: String,
        val title: String,
        val folders: List<ShareFolderOption>,
        val selectedFolderId: Int,
        /**
         * Si el enlace ya está guardado: las carpetas donde está («No folder» para la raíz). `null`
         * si no lo está. Guardar sigue permitido —p. ej. para meterlo también en otra carpeta—, pero
         * avisado, porque sin red la deduplicación del sync puede fallar y duplicarlo.
         */
        val alreadySavedIn: List<String>? = null,
        val isSaving: Boolean = false,
        val error: String? = null
    ) : ShareBookmarkState

    /** Guardado. `pending` = sin red: se subirá cuando la app vuelva a sincronizar. */
    data class Saved(val folderId: Int, val folderTitle: String?, val pending: Boolean) : ShareBookmarkState
}

/**
 * Guarda un enlace compartido desde otra app (Chrome, por ejemplo) como marcador, eligiendo antes
 * la carpeta — como Telegram deja elegir el chat. Sólo Android: iOS lo hará con su propia
 * extensión de compartir, así que esto no va a commonMain (ver «Dónde va cada clase»).
 *
 * Reutiliza el mismo camino que la app: el marcador se crea en local al momento y, sin red, queda
 * pendiente y se sube en la siguiente sincronización.
 *
 * @param lastFolderId carpeta elegida la última vez (o la del atajo de Direct Share), para dejarla
 *   marcada.
 * @param rememberFolder guarda la carpeta elegida para la próxima.
 */
class ShareBookmarkViewModel(
    private val sharedLink: SharedLink?,
    private val sessionUseCase: SessionUseCase,
    private val manageBookmarks: ManageBookmarksUseCase,
    private val manageFolders: ManageFoldersUseCase,
    private val getBookmarks: GetBookmarksUseCase,
    private val lastFolderId: Int?,
    private val rememberFolder: (Int) -> Unit
) : ViewModel() {

    private val _state = MutableStateFlow<ShareBookmarkState>(ShareBookmarkState.Loading)
    val state: StateFlow<ShareBookmarkState> = _state.asStateFlow()

    private var account: NextcloudAccount? = null

    /** Si el usuario ya ha elegido carpeta: desde ese momento la de la última vez no la pisa. */
    private var folderPicked = false

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        val link = sharedLink ?: run {
            _state.value = ShareBookmarkState.NoLink
            return
        }
        val session = sessionUseCase.getCurrentSession() ?: run {
            _state.value = ShareBookmarkState.NotSignedIn
            return
        }
        account = session

        // Las carpetas de la caché se enseñan al momento y el servidor las refresca detrás: la hoja
        // tiene que salir ya, no cuando conteste la red.
        viewModelScope.launch { manageFolders.getFolderHierarchy(session) }
        val existing = getBookmarks.observeBookmarks(session).firstOrNull()
            ?.firstOrNull { sameUrl(it.url, link.url) }

        manageFolders.observeFolders(session).collect { tree ->
            // Sólo las carpetas propias: en las compartidas conmigo el servidor puede no dejar
            // escribir, y saber cuáles sí exige preguntarle carpeta a carpeta.
            val folders = aplanarCarpetas(tree, session.username, writableSharedFolders = emptySet())
                .map { ShareFolderOption(it.carpeta.id, it.carpeta.title, it.profundidad) }
            _state.update { current ->
                when (current) {
                    // Guardado: no volver a Ready con la emisión que provoca el propio marcador
                    // (ver ShareNoteViewModel).
                    is ShareBookmarkState.Saved -> current
                    is ShareBookmarkState.Ready -> current.copy(
                        folders = folders,
                        // Hasta que el usuario elige se vuelve a intentar la de la última vez: con la
                        // caché vacía al abrir, esa carpeta no llega hasta que contesta el servidor y
                        // antes se quedaba la raíz (2026-12-09).
                        selectedFolderId = (
                            if (folderPicked) current.selectedFolderId
                            else lastFolderId ?: current.selectedFolderId
                        )
                            .takeIf { id -> id == ROOT_FOLDER_ID || folders.any { it.id == id } }
                            ?: ROOT_FOLDER_ID
                    )
                    else -> ShareBookmarkState.Ready(
                        alreadySavedIn = existing?.folders?.map { id ->
                            if (id == ROOT_FOLDER_ID) "No folder" else folders.firstOrNull { it.id == id }?.title ?: "a folder"
                        }?.distinct()?.ifEmpty { listOf("No folder") },
                        url = link.url,
                        title = link.title.orEmpty(),
                        folders = folders,
                        selectedFolderId = lastFolderId
                            ?.takeIf { id -> folders.any { it.id == id } }
                            ?: ROOT_FOLDER_ID
                    )
                }
            }
        }
    }

    fun onTitleChange(title: String) = updateReady { it.copy(title = title, error = null) }

    fun onFolderSelected(folderId: Int) {
        folderPicked = true
        updateReady { it.copy(selectedFolderId = folderId, error = null) }
    }

    fun save() {
        val ready = _state.value as? ShareBookmarkState.Ready ?: return
        val session = account ?: return
        if (ready.isSaving) return
        updateReady { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            manageBookmarks.createBookmark(
                account = session,
                url = ready.url,
                title = ready.title.trim().ifEmpty { null },
                folders = listOf(ready.selectedFolderId)
            ).onSuccess { bookmark ->
                rememberFolder(ready.selectedFolderId)
                _state.value = ShareBookmarkState.Saved(
                    folderId = ready.selectedFolderId,
                    folderTitle = ready.folders
                        .firstOrNull { it.id == ready.selectedFolderId }?.title,
                    // El repositorio crea el marcador con un id temporal negativo y lo cambia por
                    // el del servidor al subirlo; si sigue negativo, se ha quedado en la cola.
                    pending = bookmark.id < 0
                )
            }.onFailure { e ->
                updateReady { it.copy(isSaving = false, error = e.message ?: "Couldn't save the bookmark") }
            }
        }
    }

    /** La misma dirección salvo la barra final. */
    private fun sameUrl(a: String, b: String): Boolean =
        a.trim().trimEnd('/') == b.trim().trimEnd('/')

    private fun updateReady(block: (ShareBookmarkState.Ready) -> ShareBookmarkState.Ready) {
        _state.update { current -> if (current is ShareBookmarkState.Ready) block(current) else current }
    }
}
