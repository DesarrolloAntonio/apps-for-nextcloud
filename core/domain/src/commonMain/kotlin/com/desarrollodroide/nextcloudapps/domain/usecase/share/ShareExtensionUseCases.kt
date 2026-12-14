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

/** The account key shared by the app and the iOS extension. */
fun NextcloudAccount.shareKey(): String = "$username@${serverUrl.trimEnd('/')}"

/**
 * The destinations of the iOS share sheet, taken from the cache (offline): see
 * `ShareExtensionContract.kt`. `null` without a session; the extension then says "Open the app".
 */
class ExportShareDestinationsUseCase(
    private val authRepository: AuthRepository,
    private val observeBoards: ObserveBoardsUseCase,
    private val getNotes: GetNotesUseCase,
    private val manageFolders: ManageFoldersUseCase
) {
    suspend operator fun invoke(): ShareDestinations? {
        val account = authRepository.getCurrentSession() ?: return null

        // Only boards that can be written to: in a read-only one the server rejects
        // the card (same filter as the Android sheet).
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

    /** Own folders as a flattened tree (shared ones may not allow writing). */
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
 * Moves into Room what was saved from the iOS share extension. It goes through the same use cases
 * as the app: offline, each item stays pending in its queue and `SyncAllPendingChangesUseCase`,
 * which is launched right afterwards, uploads it.
 *
 * Returns the ids of the items that no longer have to stay in the queue: the saved ones and those
 * that can never be saved (another account, invalid data). Whatever fails for another reason stays
 * for next time.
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
                // A validation that fails today will always fail: it does not keep going around in circles.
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
        // The server text if there is a network (the cache may lack the latest from the web); if not,
        // the cached one.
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
