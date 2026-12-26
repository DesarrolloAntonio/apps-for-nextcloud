package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

/** Uploads the boards created, changed or deleted offline. The result is how many went up. */
internal class DeckBoardsUpload(
    private val deckApi: DeckApi,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("DeckBoardsUpload")

    suspend fun upload(serverBoards: MutableList<Board>): Int {
        var synced = 0
        // The ones that are not a twin of anything: they were here, or they have been given to another one.
        val taken = boardRepository.getLocalBoardIds().toMutableSet()

        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                // If the creation reached the server but its response got lost, on retry the twin has to be
                // adopted instead of creating a duplicate. But title and color identify a board very badly, so
                // it is only adopted if one of the two is **empty**: with lists in both, merging it with someone
                // else's "Personal" could not be undone, while a duplicate can be seen and fixed.
                val localHasContent = stackRepository.getPendingCreateStacks(board.id).isNotEmpty()
                val existingServerBoard = serverBoards.firstOrNull {
                    // The server also gives the ones that are in its trash.
                    it.title == board.title && it.color == board.color && it.deletedAt == 0 && it.id !in taken &&
                        (!localHasContent || (it.stacks.isEmpty() && it.lastModified >= board.lastModified - CLOCKS_APART))
                }?.also { taken += it.id }

                if (existingServerBoard != null) {
                    // Board already exists on server with same title/color
                    // If local board was archived, we need to update the server board too
                    var finalServerBoard = existingServerBoard
                    if (board.archived && !existingServerBoard.archived) {
                        logger.d { "Board ${board.id}: exists on server, but local was archived - archiving server copy" }
                        val updatedDTO = deckApi.updateBoard(
                            boardId = existingServerBoard.id,
                            title = existingServerBoard.title,
                            color = existingServerBoard.color,
                            archived = true
                        )
                        finalServerBoard = updatedDTO.toDomain()
                    }
                    boardRepository.replacePendingBoard(board.id, finalServerBoard)
                    synced++
                } else {
                    val createdDTO = deckApi.createBoard(
                        title = board.title,
                        color = board.color
                    )
                    var created = createdDTO.toDomain()

                    // If the board was archived offline before sync, we need to archive it on server too
                    // The createBoard API doesn't support archived parameter, so we need a follow-up update
                    if (board.archived) {
                        logger.d { "Board ${board.id} was archived offline, updating server to archive it" }
                        val updatedDTO = deckApi.updateBoard(
                            boardId = created.id,
                            title = created.title,
                            color = created.color,
                            archived = true
                        )
                        created = updatedDTO.toDomain()
                    }

                    boardRepository.replacePendingBoard(board.id, created)
                    serverBoards.add(created)
                    taken += created.id
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateBoards().forEach { localBoard ->
            try {
                val serverBoard = serverBoards.find { it.id == localBoard.id && it.deletedAt == 0 }

                if (serverBoard != null) {
                    // The PUT replaces the whole board: only what was edited here goes over what the server has by now.
                    // In a clash over the same field, what the user typed is kept.
                    val touched = boardRepository.getPendingUpdateFields(localBoard.id)
                    fun <T> mineIfTouched(field: String, mine: T, theirs: T): T =
                        if (touched.isEmpty() || field in touched) mine else theirs
                    // Over the snapshot, because `localBoard` comes without labels, ACL or stacks, which live in other
                    // tables, and `mergeAndSaveBoards` would take that as "the server deleted them".
                    val merged = serverBoard.copy(
                        title = mineIfTouched("title", localBoard.title, serverBoard.title),
                        color = mineIfTouched("color", localBoard.color, serverBoard.color),
                        archived = mineIfTouched("archived", localBoard.archived, serverBoard.archived)
                    )
                    if (merged != serverBoard) {
                        deckApi.updateBoard(
                            boardId = merged.id,
                            title = merged.title,
                            color = merged.color,
                            archived = merged.archived
                        )
                    }
                    boardRepository.replacePendingBoard(localBoard.id, merged)
                    serverBoards[serverBoards.indexOf(serverBoard)] = merged
                    synced++
                } else {
                    logger.d { "Board ${localBoard.id}: doesn't exist on server, discarding" }
                    boardRepository.deletePendingBoard(localBoard.id)
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${localBoard.id}", e)
            }
        }

        boardRepository.getPendingDeleteBoards().forEach { board ->
            try {
                // A negative id means the server does not have it: it is only deleted locally.
                if (board.id < 0) {
                    logger.d { "Board ${board.id} has negative ID (offline-created), deleting locally only" }
                    boardRepository.deletePendingBoard(board.id)
                    synced++
                } else {
                    deckApi.deleteBoard(boardId = board.id)
                    boardRepository.deletePendingBoard(board.id)
                    serverBoards.removeAll { it.id == board.id }
                    synced++
                }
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

    private companion object {
        /** In seconds. The clock of the device may not be on time. */
        const val CLOCKS_APART = 600
    }
}
