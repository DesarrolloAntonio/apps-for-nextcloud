package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.CancellationException

/**
 * The lists and cards that the server has, for one drain or one change. Each board is asked for once, and only if it is
 * needed.
 *
 * The server does not say that a list was deleted: it accepts cards in it, and nobody sees them again.
 */
internal class DeckServerLists(
    private val deckApi: DeckApi,
    private val stackRepository: StackRepository,
    /** The boards as the drain started with them. `null` = it is not a drain: somebody is waiting for one change. */
    private val snapshot: List<Board>? = null
) {
    private val logger = Logger.withTag("DeckServerLists")
    private val boards = mutableMapOf<Int, Result<List<Stack>?>>()

    /**
     * `null` = the server answers, but not with the lists. Without an answer it fails, for all that needs them in this
     * drain: what would be uploaded next would not get there either.
     */
    private suspend fun listsOf(boardId: Int): List<Stack>? = boards.getOrPut(boardId) {
        try {
            Result.success(deckApi.getStacks(boardId = boardId, ifNoneMatch = null).stacks.map { it.toDomain() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            logger.w(e) { "The server does not give the lists of board $boardId" }
            Result.success(null)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }.getOrThrow()

    suspend fun canRead(boardId: Int): Boolean = listsOf(boardId) != null

    suspend fun cardsOf(boardId: Int): List<Card> = listsOf(boardId).orEmpty().flatMap { it.cards }

    /**
     * Somebody deleted the list.
     *
     * If the drain started without the board, it is taken as if the list were still there. If it started with the board
     * and without the list, it has to be asked, and without an answer this fails: what goes in it has to wait.
     *
     * With somebody waiting, a list that is here is taken as if it were there: asking for all the board would make
     * every change take longer. One that has been deleted here is going to be deleted there too.
     */
    suspend fun isGone(boardId: Int, stackId: Int): Boolean {
        if (snapshot == null && boardId !in boards) {
            stackRepository.getLocalStack(stackId)?.let { return it.deletedAt > 0 }
        }
        if (snapshot.orEmpty().any { board -> board.stacks.any { it.id == stackId } }) return false
        val lists = listsOf(boardId)
        if (lists == null && snapshot.orEmpty().any { it.id == boardId }) {
            throw IllegalStateException("It is not known if list $stackId is still there")
        }
        return lists?.none { it.id == stackId } ?: false
    }

    /**
     * Makes again a list that somebody deleted, only with what was written here to go in it.
     *
     * @return the id it has now.
     */
    suspend fun bringBack(boardId: Int, stackId: Int): Int {
        val deleted = stackRepository.getLocalStack(stackId) ?: return stackId
        val here = stackRepository.getLocalStackIds(boardId)
        // It may have been made already, in a drain that did not get the answer.
        val list = listsOf(boardId)?.firstOrNull { it.id !in here && it.title == deleted.title }
            ?: deckApi.createStack(boardId = boardId, title = deleted.title, order = deleted.order).toDomain()
                .also { made -> listsOf(boardId)?.let { boards[boardId] = Result.success(it + made) } }
        logger.d { "List $stackId was deleted elsewhere: made again as ${list.id}" }
        stackRepository.bringBackStack(stackId, list)
        return list.id
    }
}
