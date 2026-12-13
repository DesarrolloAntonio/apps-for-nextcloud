package com.desarrollodroide.nextcloudapps.domain.usecase.share

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ManageCardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.deck.ObserveBoardsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.deck.Patch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** La clave de cuenta que comparten la app y la extensión de iOS. */
fun NextcloudAccount.shareKey(): String = "$username@${serverUrl.trimEnd('/')}"

/**
 * Los destinos de la hoja de compartir de iOS, sacados de la caché (sin red): ver
 * `ShareExtensionContract.kt`. `null` sin sesión — la extensión dice entonces «Open the app».
 */
class ExportShareDestinationsUseCase(
    private val authRepository: AuthRepository,
    private val observeBoards: ObserveBoardsUseCase,
    private val getNotes: GetNotesUseCase,
    private val manageFolders: ManageFoldersUseCase
) {
    suspend operator fun invoke(): ShareDestinations? {
        val account = authRepository.getCurrentSession() ?: return null

        // Sólo los tableros donde se puede escribir: en uno de sólo lectura el servidor rechaza
        // la tarjeta (mismo filtro que la hoja de Android).
        val boards = observeBoards.observeAvailableBoards().first()
            .filter { it.deletedAt == 0 && (it.permissions.edit || it.owner.uid == account.username) }
            .map { board ->
                val stacks = observeBoards.observeStacks(board.id).first()
                    .filter { it.deletedAt == 0 }
                    .sortedBy { it.order }
                    .map { stack ->
                        ShareStack(
                            id = stack.id,
                            title = stack.title,
                            cards = stack.cards.filter { !it.archived && it.deletedAt == 0 }
                                .sortedBy { it.order }
                                .map { ShareRef(it.id, it.title) }
                        )
                    }
                ShareBoard(board.id, board.title, board.color.takeIf { it.isNotBlank() }, stacks)
            }

        val notes = getNotes.observeNotes(account).first()
        val categories = notes.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

        val folders = flattenOwnFolders(manageFolders.observeFolders(account).first(), account.username)

        return ShareDestinations(
            account = account.shareKey(),
            boards = boards,
            categories = categories,
            notes = notes.filter { !it.readonly }
                .sortedByDescending { it.modified }
                .map { ShareNoteRef(it.id, it.title, it.category) },
            folders = folders
        )
    }

    /** Las carpetas propias en árbol aplanado (las compartidas pueden no dejar escribir). */
    private fun flattenOwnFolders(folders: List<Folder>, username: String, depth: Int = 0): List<ShareFolder> =
        folders.flatMap { folder ->
            if (folder.userId != null && folder.userId != username) {
                emptyList()
            } else {
                listOf(ShareFolder(folder.id, folder.title, depth)) +
                    flattenOwnFolders(folder.children.orEmpty(), username, depth + 1)
            }
        }
}

/**
 * Pasa a Room lo que se guardó desde la extensión de compartir de iOS. Va por los mismos casos de
 * uso que la app: sin red, cada cosa queda pendiente en su cola y la sube
 * `SyncAllPendingChangesUseCase`, que se lanza justo después.
 *
 * Devuelve los ids de los elementos que ya no tienen que seguir en la cola: los guardados y los que
 * no se pueden guardar nunca (otra cuenta, datos que no valen). Lo que falla por otra cosa se queda
 * para la próxima vez.
 */
class ImportSharedItemsUseCase(
    private val authRepository: AuthRepository,
    private val observeBoards: ObserveBoardsUseCase,
    private val manageCards: ManageCardsUseCase,
    private val getNotes: GetNotesUseCase,
    private val manageNotes: ManageNotesUseCase,
    private val manageBookmarks: ManageBookmarksUseCase
) {
    private val logger = Logger.withTag("ImportSharedItems")

    suspend operator fun invoke(queueJson: String): List<String> {
        val account = authRepository.getCurrentSession() ?: return emptyList()
        val items = parseShareQueue(queueJson)
        val done = mutableListOf<String>()
        for (item in items) {
            if (item.account != account.shareKey()) {
                logger.w { "Shared item ${item.id} is for another account: dropped" }
                done += item.id
                continue
            }
            val result = try {
                import(account, item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            result.onSuccess { done += item.id }.onFailure { e ->
                // Una validación que falla hoy fallará siempre: no se queda dando vueltas.
                if (e is IllegalArgumentException || e is NoSuchElementException) {
                    logger.w(e) { "Shared item ${item.id} can't be saved: dropped" }
                    done += item.id
                } else {
                    logger.w(e) { "Shared item ${item.id} failed, kept for next time" }
                }
            }
        }
        return done
    }

    private suspend fun import(account: NextcloudAccount, item: ShareQueueItem): Result<Unit> = when (item.target) {
        ShareQueueTarget.DECK -> importCard(account, item)
        ShareQueueTarget.NOTES -> importNote(account, item)
        ShareQueueTarget.BOOKMARKS -> {
            val url = item.url ?: return Result.failure(IllegalArgumentException("No URL"))
            manageBookmarks.createBookmark(
                account = account,
                url = url,
                title = item.title.trim().ifEmpty { null },
                folders = listOf(item.folderId ?: -1)
            ).map { }
        }
    }

    private suspend fun importCard(account: NextcloudAccount, item: ShareQueueItem): Result<Unit> {
        val boardId = item.boardId ?: return Result.failure(IllegalArgumentException("No board"))
        val stackId = item.stackId ?: return Result.failure(IllegalArgumentException("No list"))
        if (!item.append) {
            return manageCards.createCard(
                account = account,
                boardId = boardId,
                stackId = stackId,
                title = item.title.trim().take(255),
                description = item.text.trim().ifEmpty { null }
            ).map { }
        }
        val cardId = item.cardId ?: return Result.failure(IllegalArgumentException("No card"))
        val card = observeBoards.observeStacks(boardId).first()
            .flatMap { it.cards }
            .firstOrNull { it.id == cardId }
            ?: return Result.failure(NoSuchElementException("Card $cardId is gone"))
        return manageCards.updateCard(
            account = account,
            boardId = boardId,
            stackId = card.stackId,
            cardId = cardId,
            description = Patch.Set(appendShared(card.description, item.text))
        ).map { }
    }

    private suspend fun importNote(account: NextcloudAccount, item: ShareQueueItem): Result<Unit> {
        if (!item.append) {
            return manageNotes.createNote(
                account = account,
                title = item.title.trim(),
                content = item.text,
                category = item.category
            ).map { }
        }
        val noteId = item.noteId ?: return Result.failure(IllegalArgumentException("No note"))
        // El texto del servidor si hay red (en la caché puede faltar lo último de la web); si no,
        // el de la caché.
        val note = (if (noteId > 0) getNotes.getNote(account, noteId).getOrNull() else null)
            ?: getNotes.observeNotes(account).first().firstOrNull { it.id == noteId }
            ?: return Result.failure(NoSuchElementException("Note $noteId is gone"))
        return manageNotes.updateNote(
            account = account,
            noteId = noteId,
            content = appendShared(note.content, item.text)
        ).map { }
    }
}
