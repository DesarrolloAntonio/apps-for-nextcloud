package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

/**
 * What has just been changed in a board, with somebody waiting to know if it is saved.
 *
 * @property undo leaves the board without the change, if the server does not accept it.
 */
internal class BoardChange(val written: Board, val undo: suspend () -> Unit)

/**
 * Uploads the boards created, changed or deleted. The repository uploads with it what has just been done, one by one,
 * and the queue what was left for later: there the result is how many went up.
 *
 * Whatever fails is thrown, and the board is still waiting.
 */
internal class DeckBoardsUpload(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository,
    /** Only the queue needs it, to look for the ones that got there without an answer. */
    private val stackRepository: StackRepository? = null
) {
    private val logger = Logger.withTag("DeckBoardsUpload")

    suspend fun upload(serverBoards: MutableList<Board>): Int {
        var synced = 0
        // The ones that are not a twin of anything: they were here, or they have been given to another one.
        val taken = boardRepository.getLocalBoardIds().toMutableSet()

        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                val twin = twinOf(board, serverBoards, taken)?.also { taken += it.id }
                val created = create(board.id, twin)
                if (created != null && twin == null) {
                    serverBoards.add(created)
                    taken += created.id
                }
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateBoards().forEach { board ->
            try {
                val serverBoard = serverBoards.find { it.id == board.id && it.deletedAt == 0 }
                if (serverBoard != null) {
                    val saved = change(board.id, onServer = serverBoard)
                    if (saved != null) serverBoards[serverBoards.indexOf(serverBoard)] = saved
                } else {
                    logger.d { "Board ${board.id}: doesn't exist on server, discarding" }
                    boardRepository.deletePendingBoard(board.id)
                }
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}", e)
            }
        }

        boardRepository.getPendingDeleteBoards().forEach { board ->
            try {
                delete(board.id)
                serverBoards.removeAll { it.id == board.id }
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting board ${board.id} refused by the server, removing it locally" }
                    boardRepository.deletePendingBoard(board.id)
                    boardRepository.clearBoardsCache()
                    synced++
                } else {
                    logger.e("Failed to delete board ${board.id}", e)
                }
            }
        }

        return synced
    }

    /**
     * If the creation reached the server but its response got lost, on retry the twin has to be adopted instead of
     * creating a duplicate. But title and color identify a board very badly, so it is only adopted if one of the two is
     * **empty**: with lists in both, merging it with someone else's "Personal" could not be undone, while a duplicate
     * can be seen and fixed.
     */
    private suspend fun twinOf(board: Board, serverBoards: List<Board>, taken: Set<Int>): Board? {
        val localHasContent = stackRepository?.getPendingCreateStacks(board.id).orEmpty().isNotEmpty()
        return serverBoards.firstOrNull {
            // The server also gives the ones that are in its trash.
            it.title == board.title && it.color == board.color && it.deletedAt == 0 && it.id !in taken &&
                (!localHasContent || (it.stacks.isEmpty() && it.lastModified >= board.lastModified - CLOCKS_APART))
        }
    }

    /**
     * Creates it on the server, or gives its place to [twin], the one that a request without an answer made. The row
     * gets its real id.
     *
     * The POST does not carry whether it is archived, which needs a change behind it.
     *
     * @return the board as the server has it now, or null if there was nothing to create.
     */
    suspend fun create(boardId: Int, twin: Board? = null): Board? {
        var created: Board? = null
        boardRepository.oneUploadAtATime {
            // As it is now: it may have gone up, or have been deleted, while this one was waiting.
            val board = boardRepository.getPendingCreateBoards().firstOrNull { it.id == boardId }
                ?: return@oneUploadAtATime
            // It may have been given to another one meanwhile.
            val made = twin?.takeIf { it.id !in boardRepository.getLocalBoardIds() }
                ?: deckApi.createBoard(title = board.title, color = board.color).toDomain()
            created = if (!board.archived || made.archived) made
                else deckApi.updateBoard(made.id, title = made.title, color = made.color, archived = true).toDomain()
            boardRepository.replacePendingBoard(board.id, checkNotNull(created))
        }
        return created
    }

    /**
     * The PUT replaces the whole board: only what was edited here goes over what the server has by now. In a clash over
     * the same field, what the user typed is kept.
     *
     * @param onServer the board as it is there, if it is known. If not, it is read.
     * @param change the one that somebody is waiting for. If the server refuses it, it is undone here before throwing
     *   it. What was left for later stays in the queue.
     * @return the board as the server has it now, or null if there was nothing to change in it.
     */
    suspend fun change(boardId: Int, onServer: Board? = null, change: BoardChange? = null): Board? {
        var saved: Board? = null
        boardRepository.oneUploadAtATime {
            val board = boardRepository.getPendingUpdateBoards().firstOrNull { it.id == boardId }
                ?: return@oneUploadAtATime
            val touched = boardRepository.getPendingUpdateFields(board.id)
            var server = onServer
            try {
                server = server ?: deckApi.getBoard(boardId = board.id, ifNoneMatch = null).toDomain()
                fun <T> mineIfTouched(field: String, mine: T, theirs: T): T =
                    if (touched.isEmpty() || field in touched) mine else theirs
                // Over the one of the server, because `board` comes without labels, ACL or stacks, which live in other
                // tables, and `mergeAndSaveBoards` would take that as "the server deleted them".
                val merged = server.copy(
                    title = mineIfTouched("title", board.title, server.title),
                    color = mineIfTouched("color", board.color, server.color),
                    archived = mineIfTouched("archived", board.archived, server.archived)
                )
                if (merged != server) deckApi.updateBoard(merged.id, merged.title, merged.color, merged.archived)
                boardRepository.boardUploaded(sent = board, saved = merged, fields = touched)
                saved = merged
            } catch (e: HttpException) {
                if (change != null && e.isAuthorizationFailure()) {
                    logger.w(e) { "The server refuses the change of board ${board.id}" }
                    change.undo()
                }
                throw e
            }
        }
        return saved
    }

    /** Takes it off the server, and then off the device. */
    suspend fun delete(boardId: Int) = boardRepository.oneUploadAtATime {
        if (boardRepository.getPendingDeleteBoards().none { it.id == boardId }) return@oneUploadAtATime
        // A negative id means the server does not have it: it is only deleted locally.
        if (boardId > 0) deckApi.deleteBoard(boardId = boardId)
        boardRepository.deletePendingBoard(boardId)
    }

    private companion object {
        /** In seconds. The clock of the device may not be on time. */
        const val CLOCKS_APART = 600
    }
}
