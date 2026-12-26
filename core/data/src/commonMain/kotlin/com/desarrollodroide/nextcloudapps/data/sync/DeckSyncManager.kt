package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DeckSyncManager(
    private val deckApi: DeckApi,
    commentsApi: DeckCommentsApi,
    boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    cardRepository: CardRepository,
    commentRepository: CommentRepository
) : SyncManager {
    private val logger = Logger.withTag("DeckSyncManager")

    private val pendingOperations =
        DeckPendingOperations(boardRepository, stackRepository, cardRepository, commentRepository)

    // One per kind of thing. The order in which they run is the one of [drain].
    private val boards = DeckBoardsUpload(deckApi, boardRepository, stackRepository)
    private val lists = DeckListsUpload(deckApi, stackRepository)
    private val cards = DeckCardsUpload(deckApi, stackRepository, cardRepository)
    private val labels = DeckLabelsUpload(deckApi, boardRepository, stackRepository, cardRepository)
    private val comments = DeckCommentsUpload(commentsApi, commentRepository)
    private val assignments = DeckAssignmentsUpload(deckApi, stackRepository, cardRepository)

    /**
     * One drain at a time. Coming back to the foreground, the background worker and loading the boards all start one,
     * and two of them reading the same queue would send every row twice.
     *
     * The second one waits instead of giving up: whoever asks for it wants the queue empty when it returns.
     */
    private val drainMutex = Mutex()

    override suspend fun syncPendingOperations(
        account: NextcloudAccount,
        serverBoards: MutableList<Board>?
    ): Result<Int> = drainMutex.withLock { drain(serverBoards) }

    private suspend fun drain(serverBoards: MutableList<Board>?): Result<Int> {
        // All the boards with their lists are a long answer to ask for when nothing goes up.
        if (serverBoards == null && getPendingSyncCount() == 0) return Result.success(0)
        var synced = 0

        return runCatching {
            // `details = true`: the twin adoption for stacks looks at `board.stacks`, and without details
            // the server sends them empty.
            val currentServerBoards = serverBoards ?: deckApi.getBoards(details = true)
                .boards
                .map { it.toDomain() }
                .toMutableList()

            synced += boards.upload(currentServerBoards)
            synced += cards.uploadDeleted()
            synced += lists.upload(currentServerBoards)
            val serverLists = DeckServerLists(deckApi, stackRepository, currentServerBoards)
            synced += cards.upload(serverLists)
            synced += cards.uploadCopies(serverLists)
            synced += labels.upload()
            synced += comments.upload()
            synced += assignments.upload()
            synced += labels.uploadOnCards()

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
    }

    override suspend fun getPendingSyncCount(): Int = observePendingSyncCount().first()

    override fun observePendingSyncCount(): Flow<Int> = observePendingSyncItems().map { it.size }

    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> = pendingOperations.observe()
}
