package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.map

/** Uploads the lists created, changed or deleted offline. The result is how many went up. */
internal class DeckListsUpload(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("DeckListsUpload")

    suspend fun upload(serverBoards: MutableList<Board>): Int {
        var synced = 0
        val serverLists = DeckServerLists(deckApi, stackRepository, serverBoards.toList())

        serverBoards.toList().forEachIndexed { index, board ->
            val pendingCreates = stackRepository.getPendingCreateStacks(board.id)
            if (pendingCreates.isNotEmpty()) {
                // If the POST reached the server but its response got lost, the row is still PENDING_CREATE and
                // posting it again would show the column twice. Deck has no idempotency key, so the twin is
                // looked for in the server snapshot, which already carries the stacks (`details=true`).
                val localStackIds = stackRepository.getLocalStackIds(board.id)
                val adopted = mutableSetOf<Int>()
                pendingCreates.forEach { stack ->
                    try {
                        // Only one that is NOT already a local row counts as a twin: otherwise two
                        // columns with the same name would be merged into one.
                        val twin = board.stacks.firstOrNull {
                            it.id !in localStackIds && it.id !in adopted && it.title == stack.title
                        }
                        if (twin != null) {
                            logger.d {
                                "Stack ${stack.id}: the server already has '${twin.title}' (${twin.id}), adopting it"
                            }
                            adopted.add(twin.id)
                        }
                        val created = twin ?: deckApi.createStack(
                            boardId = board.id,
                            title = stack.title,
                            order = stack.order
                        ).toDomain()
                        stackRepository.replacePendingStack(stack.id, created)
                        synced++
                    } catch (e: Exception) {
                        logger.e("Failed to sync stack ${stack.id}: ${e.message}", e)
                    }
                }
            }

            // See the boards: only what was edited here goes over what the server has.
            val uploaded = mutableMapOf<Int, Stack>()
            stackRepository.getPendingUpdateStacks(board.id).forEach { localStack ->
                try {
                    // Changing a list that somebody deleted would bring it back with all its cards. If something was
                    // written here to go in it, the cards make it again.
                    if (serverLists.isGone(board.id, localStack.id)) {
                        logger.d { "List ${localStack.id} was deleted elsewhere; its change is dropped" }
                        stackRepository.discardPendingStackUpdate(localStack.id)
                        synced++
                        return@forEach
                    }
                    val touched = stackRepository.getPendingUpdateFields(localStack.id)
                    val serverStack = board.stacks.find { it.id == localStack.id }
                    fun <T> mineIfTouched(field: String, mine: T, theirs: T?): T =
                        if (theirs == null || touched.isEmpty() || field in touched) mine else theirs
                    val merged = localStack.copy(
                        title = mineIfTouched("title", localStack.title, serverStack?.title),
                        order = mineIfTouched("order", localStack.order, serverStack?.order)
                    )
                    deckApi.updateStack(
                        boardId = board.id,
                        stackId = merged.id,
                        title = merged.title,
                        order = merged.order
                    )
                    stackRepository.replacePendingStack(localStack.id, merged)
                    uploaded[merged.id] = merged
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to update stack ${localStack.id}", e)
                }
            }
            // The snapshot is saved after this, and it was read before: the old name would come back.
            if (uploaded.isNotEmpty()) {
                serverBoards[index] = board.copy(
                    stacks = board.stacks.map { stack ->
                        uploaded[stack.id]?.let { stack.copy(title = it.title, order = it.order) } ?: stack
                    }
                )
            }

            stackRepository.getPendingDeleteStacks(board.id).forEach { stack ->
                try {
                    deckApi.deleteStack(
                        boardId = board.id,
                        stackId = stack.id
                    )
                    stackRepository.deletePendingStack(stack.id)
                    // The snapshot is saved after this, and what goes up next looks for its list in it.
                    val current = serverBoards[index]
                    serverBoards[index] = current.copy(stacks = current.stacks.filter { it.id != stack.id })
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
}
