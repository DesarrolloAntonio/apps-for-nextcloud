package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CommentDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DeckSyncManager(
    private val deckApi: DeckApi,
    private val commentsApi: DeckCommentsApi,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository,
    private val commentRepository: CommentRepository
) : SyncManager {
    private val logger = Logger.withTag("DeckSyncManager")
    private val pendingOperations =
        DeckPendingOperations(boardRepository, stackRepository, cardRepository, commentRepository)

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
        var synced = 0

        return runCatching {
            // `details = true`: the twin adoption for stacks looks at `board.stacks`, and without details
            // the server sends them empty.
            val currentServerBoards = serverBoards ?: deckApi.getBoards(details = true)
                .boards
                .map { it.toDomain() }
                .toMutableList()

            synced += syncPendingBoards(currentServerBoards)
            synced += syncPendingStacks(currentServerBoards)
            synced += syncPendingCards()
            synced += syncPendingClones()
            synced += syncPendingLabels()
            synced += syncPendingComments()
            synced += syncPendingAssignedUsers()
            synced += syncPendingCardLabels()

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
    }

    /**
     * The server will never accept this **delete**.
     *
     * Deck answers the same 403 to what no longer exists and to what this account cannot delete, and trying again
     * changes neither. So it leaves the queue, it is removed here and the server is asked again without its ETag: if
     * it still exists, it comes back.
     */
    private fun Throwable.isDeleteRefused(): Boolean =
        this is HttpException && (statusCode == 403 || statusCode == 404)

    private suspend fun syncPendingLabels(): Int {
        var synced = 0

        boardRepository.getPendingCreateLabels().forEach { label ->
            try {
                // A negative id here means that the board could not be uploaded either.
                if (label.boardId < 0) {
                     logger.w { "Skipping label sync for board ${label.boardId} (board not synced yet)" }
                     return@forEach
                }

                val createdDTO = deckApi.createLabel(
                    boardId = label.boardId,
                    title = label.title,
                    color = label.color
                )
                val created = createdDTO.toDomain()
                boardRepository.replacePendingLabel(label.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync label ${label.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateLabels().forEach { label ->
            try {
                if (label.boardId < 0) return@forEach
                
                deckApi.updateLabel(
                    boardId = label.boardId,
                    labelId = label.id,
                    title = label.title,
                    color = label.color
                )
                boardRepository.markLabelAsSynced(label.id)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update label ${label.id}", e)
            }
        }

        boardRepository.getPendingDeleteLabels().forEach { label ->
            try {
                if (label.boardId < 0) {
                    // If board is local-only and deleted, we just delete the label locally
                    boardRepository.deletePendingLabel(label.id)
                    synced++
                    return@forEach
                }

                deckApi.deleteLabel(
                    boardId = label.boardId,
                    labelId = label.id
                )
                boardRepository.deletePendingLabel(label.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting label ${label.id} refused by the server, removing it locally" }
                    boardRepository.deletePendingLabel(label.id)
                    boardRepository.clearBoardsCache()
                    synced++
                } else {
                    logger.e("Failed to delete label ${label.id}", e)
                }
            }
        }

        return synced
    }

    private suspend fun syncPendingBoards(serverBoards: MutableList<Board>): Int {
        var synced = 0

        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                // If the creation reached the server but its response got lost, on retry the twin has to be
                // adopted instead of creating a duplicate. But title and color identify a board very badly, so
                // it is only adopted if the local one is **empty**: with lists inside, merging it with someone
                // else's "Personal" could not be undone, while a duplicate can be seen and fixed.
                val localHasContent = stackRepository.getPendingCreateStacks(board.id).isNotEmpty()
                val existingServerBoard = if (localHasContent) {
                    null
                } else {
                    serverBoards.firstOrNull {
                        it.title == board.title && it.color == board.color
                    }
                }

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
                    synced++
                }
            } catch (e: Exception) {
                logger.e("Failed to sync board ${board.id}: ${e.message}", e)
            }
        }

        boardRepository.getPendingUpdateBoards().forEach { localBoard ->
            try {
                val serverBoard = serverBoards.find { it.id == localBoard.id }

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

    private suspend fun syncPendingStacks(serverBoards: MutableList<Board>): Int {
        var synced = 0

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

    private suspend fun syncPendingCards(): Int {
        var synced = 0

        // The one the repository is uploading right now is not ours (see InFlightUploads).
        val pendingCreateCards = cardRepository.getPendingCreateCards()
            .filterNot { InFlightUploads.isInFlight(InFlightUploads.DECK, it.id) }
        // Same as with stacks: a POST whose response got lost has a twin on the server. Here the server does
        // have to be asked, because the board list does not carry the cards — but only if something is pending,
        // and once per board.
        val localCardIds = if (pendingCreateCards.isEmpty()) {
            emptySet()
        } else {
            cardRepository.getAllCards().map { it.id }.toSet()
        }
        val serverCardsByBoard = mutableMapOf<Int, List<Card>>()
        val adoptedCardIds = mutableSetOf<Int>()

        pendingCreateCards.forEach { card ->
            if (card.stackId < 0) {
                logger.w { "Skipping card ${card.id}: its list has not been uploaded yet" }
                return@forEach
            }
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                val serverCards = serverCardsByBoard.getOrPut(boardId) {
                    try {
                        deckApi.getStacks(boardId = boardId, ifNoneMatch = null)
                            .stacks.flatMap { it.toDomain().cards }
                    } catch (e: Exception) {
                        logger.w(e) { "Could not read board $boardId to deduplicate; creating without adoption" }
                        emptyList()
                    }
                }
                val twin = serverCards.firstOrNull {
                    it.id !in localCardIds && it.id !in adoptedCardIds &&
                        it.stackId == card.stackId &&
                        it.title == card.title &&
                        it.description == card.description
                }
                if (twin != null) {
                    logger.d { "Card ${card.id}: the server already has '${twin.title}' (${twin.id}), adopting it" }
                    adoptedCardIds.add(twin.id)
                }
                val created = twin ?: deckApi.createCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    title = card.title,
                    type = card.type,
                    description = card.description,
                    order = card.order,
                    duedate = card.duedate
                ).toDomain()
                // The Deck POST only carries title, type, description, order and due date. The rest of what was
                // done offline on the card (marking it done, archiving it, color, start date) stays in the row
                // and in the queue, and the UPDATE branch below sends it in this same drain.
                val pendingFieldSet = buildSet {
                    if (card.done != null && card.done != created.done) add("done")
                    if (card.archived && !created.archived) add("archived")
                    if (card.color != null && card.color != created.color) add("color")
                    if (card.startdate != null && card.startdate != created.startdate) add("startdate")
                }
                cardRepository.replacePendingCard(
                    card.id,
                    if (pendingFieldSet.isEmpty()) created else created.copy(
                        done = card.done ?: created.done,
                        archived = card.archived || created.archived,
                        color = card.color ?: created.color,
                        startdate = card.startdate ?: created.startdate
                    ),
                    sent = card
                )
                if (pendingFieldSet.isNotEmpty()) cardRepository.enqueueFields(created.id, pendingFieldSet)
                synced++
            } catch (e: HttpException) {
                // For CREATE operations, only delete if 404 (stack definitely doesn't exist)
                // Keep the card for 403 (might be temporary permission issue) so user can retry
                if (e.statusCode == 404) {
                    logger.d { "Cannot create card ${card.id} - stack doesn't exist (404), removing pending card" }
                    cardRepository.deletePendingCard(card.id)
                } else {
                    logger.e("Failed to sync card ${card.id} (${e.statusCode})", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to sync card ${card.id}", e)
            }
        }

        cardRepository.getPendingUpdateCards().forEach { card ->
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                // The PUT replaces the whole card, so the server copy is resent and only what the user touched
                // here is overwritten: uploading the whole local row would erase what had been changed from the
                // web. Without a record of what was touched, the local one is uploaded. If the server copy cannot be
                // read, the card waits for the next drain.
                val touchedFields = cardRepository.getPendingUpdateFields(card.id)
                val serverCard = if (touchedFields.isEmpty()) null else {
                    deckApi.getCard(boardId, card.stackId, card.id).toDomain()
                }
                fun <T> theirsOrMine(fieldName: String, mine: T, theirs: T): T =
                    if (serverCard == null || fieldName in touchedFields) mine else theirs
                deckApi.updateCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id,
                    title = theirsOrMine("title", card.title, serverCard?.title ?: card.title),
                    description = theirsOrMine(
                        "description", card.description, serverCard?.description ?: card.description
                    ),
                    type = card.type,
                    owner = card.owner,
                    order = theirsOrMine("order", card.order, serverCard?.order ?: card.order),
                    duedate = theirsOrMine("duedate", card.duedate, serverCard?.duedate),
                    archived = theirsOrMine("archived", card.archived, serverCard?.archived ?: card.archived),
                    done = theirsOrMine("done", card.done, serverCard?.done),
                    color = theirsOrMine("color", card.color, serverCard?.color),
                    startdate = theirsOrMine("startdate", card.startdate, serverCard?.startdate)
                )
                cardRepository.markCardAsSynced(card.id)
                synced++
            } catch (e: HttpException) {
                // ONLY a 404 deletes. A 403 can be a loss of write permission on a shared board, and the row
                // carries text the user has just written. If the card really is gone, the next refresh will
                // remove it; lost text does not come back.
                if (e.statusCode == 404) {
                    logger.d { "Card ${card.id} no longer exists on server (404), removing locally" }
                    cardRepository.deletePendingCard(card.id)
                } else {
                    logger.e("Failed to update card ${card.id} (${e.statusCode}); keeping it pending", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to update card ${card.id}", e)
            }
        }

        cardRepository.getPendingDeleteCards().forEach { card ->
            val boardId = cardRepository.getBoardIdForStack(card.stackId)
            try {
                deckApi.deleteCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id
                )
                cardRepository.deletePendingCard(card.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting card ${card.id} refused by the server, removing it locally" }
                    cardRepository.deletePendingCard(card.id)
                    stackRepository.clearStacksCache(boardId)
                    synced++
                } else {
                    logger.e("Failed to delete card ${card.id}", e)
                }
            }
        }

        return synced
    }

    /**
     * Drain queued offline copy-card-to-board operations. Each bridge row is replayed against the
     * server (clone + due-date restore + assignee persist) by the repository, which reconciles the
     * optimistic placeholder with the real cloned card. Runs after [syncPendingCards] so a source
     * card created offline in the same pass already has its real server id.
     */
    private suspend fun syncPendingClones(): Int {
        var synced = 0
        cardRepository.getPendingCloneOps().forEach { op ->
            // Defer until the source card and target stack exist on the server: a card or stack
            // created offline still carries a negative temporary id (replacePendingCard repoints
            // the bridge row's sourceCardId once the source create is reconciled).
            if (op.sourceCardId < 0 || op.targetStackId < 0) {
                logger.d { "Deferring clone temp ${op.tempCardId}: source/target not yet synced" }
                return@forEach
            }
            // The one the repository is copying right now is not ours (see InFlightUploads).
            if (InFlightUploads.isInFlight(InFlightUploads.DECK, op.tempCardId)) return@forEach
            cardRepository.executePendingClone(op)
                .onSuccess { synced++ }
                .onFailure { logger.e("Failed to drain pending clone ${op.tempCardId}", it) }
        }
        return synced
    }

    private suspend fun syncPendingComments(): Int {
        var synced = 0

        // The real ids of the comments uploaded in this pass: an answer read before them still has the temporary one.
        val uploadedIds = mutableMapOf<Int, Int>()
        // The oldest first, so a comment goes up before its answers.
        commentRepository.getPendingCreateComments().sortedBy { it.creationDateTime }.forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    logger.w { "Skipping comment sync for card ${comment.objectId} (card not synced yet)" }
                    return@forEach
                }
                val parentId = comment.replyTo?.id?.let { uploadedIds[it] ?: it }
                if (parentId != null && parentId < 0) {
                    logger.w { "Skipping comment ${comment.id}: the one it answers has not been uploaded yet" }
                    return@forEach
                }

                val created = createComment(comment, parentId).toDomain()
                commentRepository.markCommentAsSynced(comment.id, created.id, created)
                uploadedIds[comment.id] = created.id
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync comment ${comment.id}: ${e.message}", e)
            }
        }

        commentRepository.getPendingUpdateComments().forEach { comment ->
            try {
                if (comment.objectId < 0) return@forEach

                val updated = commentsApi.updateComment(
                    cardId = comment.objectId,
                    commentId = comment.id,
                    message = comment.message
                ).toDomain()
                commentRepository.markCommentAsSynced(comment.id, updated.id, updated)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to update comment ${comment.id}", e)
            }
        }

        commentRepository.getPendingDeleteComments().forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    commentRepository.deletePendingComment(comment.id)
                    synced++
                    return@forEach
                }

                commentsApi.deleteComment(
                    cardId = comment.objectId,
                    commentId = comment.id
                )
                commentRepository.deletePendingComment(comment.id)
                synced++
            } catch (e: Exception) {
                if (e.isDeleteRefused()) {
                    logger.w(e) { "Deleting comment ${comment.id} refused by the server, removing it locally" }
                    commentRepository.deletePendingComment(comment.id)
                    synced++
                } else {
                    logger.e("Failed to delete comment ${comment.id}", e)
                }
            }
        }

        return synced
    }

    /** If the comment it answers has been deleted, the server refuses the answer: it goes up as one more comment. */
    private suspend fun createComment(comment: Comment, parentId: Int?): CommentDTO =
        try {
            commentsApi.createComment(cardId = comment.objectId, message = comment.message, parentId = parentId)
        } catch (e: HttpException) {
            if (parentId == null || e.statusCode != 400) throw e
            logger.w(e) { "Comment $parentId is gone; uploading its answer on its own" }
            commentsApi.createComment(cardId = comment.objectId, message = comment.message, parentId = null)
        }

    /** 400 = that person is not in the board any more; 404 = they were not assigned; 403 = no permission. */
    private fun Throwable.isAssignmentRefused(): Boolean =
        this is HttpException && statusCode in setOf(400, 403, 404)

    private suspend fun syncPendingAssignedUsers(): Int {
        var synced = 0

        // Sync pending user assignments
        cardRepository.getPendingAssignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    logger.w { "Skipping assigned user sync for card ${assignedUser.cardId} (card not synced yet)" }
                    return@forEach
                }

                // Already assigned on the server (there is a SYNCED row for the same card and user): sending it
                // would only earn a 400, so the queue copy is thrown away and nothing else.
                if (cardRepository.isUserAssignedOnServer(assignedUser.cardId, assignedUser.participant.uid)) {
                    cardRepository.discardPendingAssign(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                    return@forEach
                }

                val boardId = cardRepository.getBoardIdForStack(
                    stackRepository.getStackIdForCard(assignedUser.cardId)
                )
                val stackId = stackRepository.getStackIdForCard(assignedUser.cardId)

                deckApi.assignUser(
                    boardId = boardId,
                    stackId = stackId,
                    cardId = assignedUser.cardId,
                    userId = assignedUser.participant.uid
                )
                cardRepository.markAssignedUserAsSynced(assignedUser.cardId, assignedUser.participant.uid)
                synced++
            } catch (e: Exception) {
                if (e.isAssignmentRefused()) {
                    logger.w(e) { "The server refuses to assign someone to card ${assignedUser.cardId}; dropping it" }
                    cardRepository.discardPendingAssign(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                } else {
                    logger.e("Failed to assign someone to card ${assignedUser.cardId}", e)
                }
            }
        }

        // Sync pending user unassignments
        cardRepository.getPendingUnassignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    // If card is local-only, just delete locally
                    cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                    synced++
                    return@forEach
                }

                val boardId = cardRepository.getBoardIdForStack(
                    stackRepository.getStackIdForCard(assignedUser.cardId)
                )
                val stackId = stackRepository.getStackIdForCard(assignedUser.cardId)

                deckApi.unassignUser(
                    boardId = boardId,
                    stackId = stackId,
                    cardId = assignedUser.cardId,
                    userId = assignedUser.participant.uid
                )
                cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                synced++
            } catch (e: Exception) {
                when {
                    !e.isAssignmentRefused() ->
                        logger.e("Failed to unassign someone from card ${assignedUser.cardId}", e)
                    // Without permission that person is still assigned on the server, so they are shown again.
                    e.isAuthorizationFailure() -> {
                        logger.w(e) { "The server refuses to unassign someone from card ${assignedUser.cardId}" }
                        cardRepository.markAssignedUserAsSynced(assignedUser.cardId, assignedUser.participant.uid)
                        synced++
                    }
                    // They were not assigned any more: it is done.
                    else -> {
                        cardRepository.deletePendingAssignedUser(assignedUser.cardId, assignedUser.participant.uid)
                        synced++
                    }
                }
            }
        }

        return synced
    }

    /**
     * Labels added or removed offline. Same as user assignments: what the server rejects leaves the queue
     * instead of being retried forever.
     */
    private suspend fun syncPendingCardLabels(): Int {
        var synced = 0

        cardRepository.getPendingLabelAssignments().forEach { pendingLabel ->
            try {
                if (pendingLabel.cardId < 0) {
                    // The card does not exist on the server yet: it has to upload first.
                    logger.w { "Skipping label sync for card ${pendingLabel.cardId} (card not synced yet)" }
                    return@forEach
                }
                val stackId = stackRepository.getStackIdForCard(pendingLabel.cardId)
                deckApi.assignLabel(
                    boardId = cardRepository.getBoardIdForStack(stackId),
                    stackId = stackId,
                    cardId = pendingLabel.cardId,
                    labelId = pendingLabel.labelId
                )
                cardRepository.markCardLabelAsSynced(pendingLabel.cardId, pendingLabel.labelId)
                synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure()) {
                    // Shared board without permission: the label will never go in. It is removed from the queue and
                    // from the card, instead of retrying it on every sync.
                    logger.w(e) { "Server rejected label ${pendingLabel.labelId}; dropping it" }
                    cardRepository.deletePendingCardLabel(pendingLabel.cardId, pendingLabel.labelId)
                } else {
                    logger.e("Failed to sync label ${pendingLabel.labelId} for card ${pendingLabel.cardId}", e)
                }
            }
        }

        cardRepository.getPendingLabelRemovals().forEach { pendingLabel ->
            try {
                if (pendingLabel.cardId < 0) {
                    cardRepository.deletePendingCardLabel(pendingLabel.cardId, pendingLabel.labelId)
                    synced++
                    return@forEach
                }
                val stackId = stackRepository.getStackIdForCard(pendingLabel.cardId)
                deckApi.removeLabel(
                    boardId = cardRepository.getBoardIdForStack(stackId),
                    stackId = stackId,
                    cardId = pendingLabel.cardId,
                    labelId = pendingLabel.labelId
                )
                cardRepository.deletePendingCardLabel(pendingLabel.cardId, pendingLabel.labelId)
                synced++
            } catch (e: Exception) {
                if (e.isAuthorizationFailure()) {
                    // It cannot be removed: the label is still on the server, so the row goes back to SYNCED and
                    // the card shows it again, which is the truth.
                    logger.w(e) { "Server rejected removing label ${pendingLabel.labelId}; keeping it" }
                    cardRepository.markCardLabelAsSynced(pendingLabel.cardId, pendingLabel.labelId)
                } else {
                    logger.e("Failed to sync label removal ${pendingLabel.labelId} for card ${pendingLabel.cardId}", e)
                }
            }
        }

        return synced
    }

    override suspend fun getPendingSyncCount(): Int = observePendingSyncCount().first()

    override fun observePendingSyncCount(): Flow<Int> = observePendingSyncItems().map { it.size }

    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> = pendingOperations.observe()
}
