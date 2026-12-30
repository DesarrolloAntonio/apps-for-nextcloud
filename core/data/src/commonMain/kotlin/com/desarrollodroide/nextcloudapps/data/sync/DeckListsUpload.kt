package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain

/**
 * What has just been changed in a list, with somebody waiting to know if it is saved.
 *
 * @property undo leaves the list without the change, if the server does not accept it.
 */
internal class ListChange(val written: Stack, val undo: suspend () -> Unit)

/**
 * Uploads the lists created, changed or deleted. The repository uploads with it what has just been done, one by one,
 * and the queue what was left for later: there the result is how many went up.
 *
 * Whatever fails is thrown, and the list is still waiting.
 */
internal class DeckListsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("DeckListsUpload")

    suspend fun upload(serverBoards: MutableList<Board>): Int {
        var synced = 0
        val serverLists = DeckServerLists(deckApi, stackRepository, serverBoards.toList())

        serverBoards.toList().forEachIndexed { index, board ->
            stackRepository.getPendingCreateStacks(board.id).forEach { stack ->
                try {
                    create(board.id, stack.id, there = board.stacks)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to sync stack ${stack.id}: ${e.message}", e)
                }
            }

            stackRepository.getPendingUpdateStacks(board.id).forEach { stack ->
                try {
                    val saved = if (serverLists.isGone(board.id, stack.id)) {
                        dropChange(stack.id)
                        null
                    } else {
                        change(board.id, stack.id, onServer = board.stacks.find { it.id == stack.id } ?: stack)
                    }
                    // The snapshot is saved after this, and it was read before: the old name would come back.
                    if (saved != null) serverBoards.update(index) { stacks ->
                        stacks.map { if (it.id == saved.id) it.copy(title = saved.title, order = saved.order) else it }
                    }
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to update stack ${stack.id}", e)
                }
            }

            stackRepository.getPendingDeleteStacks(board.id).forEach { stack ->
                try {
                    delete(board.id, stack.id)
                    // The snapshot is saved after this, and what goes up next looks for its list in it.
                    serverBoards.update(index) { stacks -> stacks.filter { it.id != stack.id } }
                    synced++
                } catch (e: Exception) {
                    if (e.isDeleteRefused()) {
                        logger.w(e) { "Deleting list ${stack.id} refused by the server, removing it locally" }
                        stackRepository.deletePendingStack(stack.id)
                        stackRepository.clearStacksCache(board.id)
                        synced++
                    } else {
                        logger.e("Failed to delete stack ${stack.id}", e)
                    }
                }
            }
        }

        return synced
    }

    private fun MutableList<Board>.update(index: Int, stacks: (List<Stack>) -> List<Stack>) {
        this[index] = this[index].copy(stacks = stacks(this[index].stacks))
    }

    /**
     * Creates it on the server, and gives its row the real id.
     *
     * @param there the lists of the board. If the request got there but its answer got lost, posting it again would
     *   show the list twice. Deck has no idempotency key, so the one that was made is looked for by its name.
     */
    suspend fun create(
        boardId: Int,
        stackId: Int,
        there: List<Stack> = emptyList()
    ) = stackRepository.oneUploadAtATime {
        // As it is now: it may have gone up, or have been deleted, while this one was waiting.
        val stack = stackRepository.getPendingCreateStacks(boardId).firstOrNull { it.id == stackId }
            ?: return@oneUploadAtATime
        // Only one that is NOT already a local row: otherwise two lists with the same name would be merged into one.
        val here = if (there.isEmpty()) emptySet() else stackRepository.getLocalStackIds(boardId)
        val twin = there.firstOrNull { it.id !in here && it.title == stack.title }
        if (twin != null) logger.d { "List $stackId: the server already has '${twin.title}' (${twin.id}), adopting it" }
        val made = twin ?: deckApi.createStack(boardId = boardId, title = stack.title, order = stack.order).toDomain()
        stackRepository.replacePendingStack(stack.id, made)
    }

    /**
     * The server wants the whole list: what has not been changed here goes as it has it.
     *
     * @param onServer the list as it is there, if it is known. If not, it is read.
     * @param change the one that somebody is waiting for. If the server refuses it, it is undone here before throwing
     *   it. What was left for later stays in the queue.
     * @return the list as the server has it now, or null if there was nothing to change in it.
     */
    suspend fun change(boardId: Int, stackId: Int, onServer: Stack? = null, change: ListChange? = null): Stack? {
        var saved: Stack? = null
        stackRepository.oneUploadAtATime {
            val stack = stackRepository.getPendingUpdateStacks(boardId).firstOrNull { it.id == stackId }
                ?: return@oneUploadAtATime
            val touched = stackRepository.getPendingUpdateFields(stack.id)
            var server = onServer
            try {
                if (server == null) {
                    val there = deckApi.getStacks(boardId, ifNoneMatch = null).stacks
                    server = there.find { it.id == stack.id }?.toDomain()
                        ?: return@oneUploadAtATime dropChange(stack.id)
                }
                fun <T> mineIfTouched(field: String, mine: T, theirs: T): T =
                    if (touched.isEmpty() || field in touched) mine else theirs
                val merged = stack.copy(
                    title = mineIfTouched("title", stack.title, server.title),
                    order = mineIfTouched("order", stack.order, server.order)
                )
                deckApi.updateStack(boardId = boardId, stackId = stack.id, title = merged.title, order = merged.order)
                stackRepository.stackUploaded(sent = stack, saved = merged, fields = touched)
                saved = merged
            } catch (e: HttpException) {
                if (change != null && e.isAuthorizationFailure()) {
                    logger.w(e) { "The server refuses the change of list ${stack.id}" }
                    change.undo()
                }
                throw e
            }
        }
        return saved
    }

    /**
     * Changing a list that somebody deleted would bring it back with all its cards. If something was written here to go
     * in it, the cards make it again.
     */
    private suspend fun dropChange(stackId: Int) {
        logger.d { "List $stackId was deleted elsewhere; its change is dropped" }
        stackRepository.discardPendingStackUpdate(stackId)
    }

    /** Takes it off the server, and then off the device. */
    suspend fun delete(boardId: Int, stackId: Int) = stackRepository.oneUploadAtATime {
        if (stackRepository.getPendingDeleteStacks(boardId).none { it.id == stackId }) return@oneUploadAtATime
        deckApi.deleteStack(boardId = boardId, stackId = stackId)
        stackRepository.deletePendingStack(stackId)
    }
}
