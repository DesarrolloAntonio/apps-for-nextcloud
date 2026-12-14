package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.card.CardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.comment.CommentRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.sync.SyncManager
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Comment
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperation
import com.desarrollodroide.nextcloudapps.model.deck.PendingSyncOperationType
import com.desarrollodroide.nextcloudapps.model.deck.cardLabelOperationId
import com.desarrollodroide.nextcloudapps.model.deck.userAssignmentOperationId
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckCommentsApi
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class DeckSyncManager(
    private val deckApi: DeckApi,
    private val commentsApi: DeckCommentsApi,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository,
    private val cardRepository: CardRepository,
    private val commentRepository: CommentRepository
) : SyncManager {
    private val logger = Logger.withTag("DeckSyncManager")

    override suspend fun syncPendingOperations(
        account: NextcloudAccount,
        serverBoards: MutableList<Board>?
    ): Result<Int> {
        var synced = 0

        return runCatching {
            // `details = true`: the twin adoption for stacks looks at `board.stacks`, and without details
            // the server sends them empty. With `false`, "Sync All" and the background upload —which drain
            // without a snapshot— duplicated the column whose POST had already arrived (seen on the emulator).
            val currentServerBoards = serverBoards ?: deckApi.getBoards(details = true)
                .boards
                .map { it.toDomain() }
                .toMutableList()

            synced += syncPendingBoards(currentServerBoards)
            synced += syncPendingStacks(currentServerBoards)
            synced += syncPendingCards()
            synced += syncPendingClones()
            synced += syncPendingLabels()
            synced += syncPendingComments(account)
            synced += syncPendingAssignedUsers()
            synced += syncPendingCardLabels()

            synced
        }.onFailure { error ->
            logger.e("Sync failed: ${error.message}", error)
        }
    }

    private suspend fun syncPendingLabels(): Int {
        var synced = 0

        boardRepository.getPendingCreateLabels().forEach { label ->
            try {
                // Check if we can find the board ID. If the board was also created offline, 
                // it should have been synced by now (syncPendingBoards runs first) 
                // and the label should be associated with the valid board ID.
                // However, BoardRepository.createLabel takes boardId.
                // If the label is associated with a temporary board ID, and that board sync failed,
                // we might have an issue. But syncPendingBoards handles ID replacement.
                // If board sync succeeded, the local board ID is now correct (positive).
                // If board sync failed, the local board ID is still negative.
                // Server won't accept negative board ID.
                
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
                logger.e("Failed to delete label ${label.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingBoards(serverBoards: MutableList<Board>): Int {
        var synced = 0

        boardRepository.getPendingCreateBoards().forEach { board ->
            try {
                // Adopting a server board by "same title and color" is too eager.
                //
                // The idea was good —if the creation reached the server but the response was lost, on retry the
                // twin has to be adopted instead of creating a duplicate—, but title+color identifies very badly:
                // creating a second "Personal" of the same color **silently merged** it with the one that already
                // existed, and whatever the user had put in theirs stayed hanging from a board that was not theirs.
                //
                // Now it is only adopted if the local board is **empty**: with no pending stacks, there is nothing
                // to lose by pointing at another id. If the user created lists inside while offline, a new board
                // is created even if it has the same name — a duplicate can be seen and fixed; a silent merge
                // cannot be seen.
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
                    // The local edit is only discarded if there really is a conflict.
                    //
                    // Before, it was enough for the server to have a later date to **silently throw away** what the
                    // user had written offline. And the board's `lastModified` moves with any activity —someone adds
                    // a card, for example—, so a rename was lost for reasons that have nothing to do with the rename.
                    // No warning, no conflict tray: the name went back to the old one and the user did not know why.
                    //
                    // Now the fields the local edit touches are compared. If the server has them the same, there is no
                    // conflict and it is uploaded. Deck does not have the conflict resolution that Notes has; until it
                    // does, in a real clash **what the user just typed** is kept —it is the most recent and the most
                    // deliberate— and a warning is left in the log. Silently losing the user's write is worse than
                    // overwriting a remote rename, which is also visible in both places and can be redone.
                    val fieldsDiffer = serverBoard.title != localBoard.title ||
                        serverBoard.color != localBoard.color ||
                        serverBoard.archived != localBoard.archived
                    if (serverBoard.lastModified > localBoard.lastModified && !fieldsDiffer) {
                        logger.d { "Board ${localBoard.id}: the server changed, but not in what the user edited" }
                        boardRepository.replacePendingBoard(localBoard.id, serverBoard)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            serverBoards[index] = serverBoard
                        }
                        synced++
                    } else {
                        if (serverBoard.lastModified > localBoard.lastModified) {
                            logger.w {
                                "Board ${localBoard.id}: real clash with the server; the user's edit is kept. " +
                                    "A conflict tray like the one in Notes is needed."
                            }
                        }
                        logger.d { "Board ${localBoard.id}: server unchanged, pushing local changes" }
                        deckApi.updateBoard(
                            boardId = localBoard.id,
                            title = localBoard.title,
                            color = localBoard.color,
                            archived = localBoard.archived
                        )
                        boardRepository.markBoardAsSynced(localBoard.id)
                        val index = serverBoards.indexOfFirst { it.id == localBoard.id }
                        if (index >= 0) {
                            // DO NOT put `localBoard` into the server snapshot.
                            //
                            // `localBoard` comes from Room via BoardEntity.toDomain(), which returns EMPTY
                            // labels/acl/stacks (DatabaseDeckMappers.kt:53-54) because those relations live
                            // in other tables. This snapshot is later passed to mergeAndSaveBoards, which
                            // interprets "empty" as "the server no longer has them" and DELETES them: ACL and
                            // labels in saveBoardWithDetails, and the stacks —with their cards by cascade—
                            // in the orphan sweep. Result: renaming a board offline left it EMPTY on
                            // reconnect.
                            //
                            // Only the fields the local edit changed are transferred, which are exactly the
                            // ones just uploaded with updateBoard() above. The rest of the board is kept as
                            // the server describes it.
                            serverBoards[index] = serverBoard.copy(
                                title = localBoard.title,
                                color = localBoard.color,
                                archived = localBoard.archived
                            )
                        }
                        synced++
                    }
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
                // If board has negative ID, it was created offline and never synced to server
                // Just delete it locally without calling the API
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
                logger.e("Failed to delete board ${board.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingStacks(serverBoards: List<Board>): Int {
        var synced = 0

        serverBoards.forEach { board ->
            val pendingCreates = stackRepository.getPendingCreateStacks(board.id)
            if (pendingCreates.isNotEmpty()) {
                // Adopt the twin instead of creating a duplicate.
                //
                // If the POST reached the server but the response was lost —timeout, network change, app
                // killed— the row is still PENDING_CREATE and the next drain POSTs again: the column appears
                // TWICE. Deck has no idempotency key, so the only defense is to look first whether the server
                // already has an identical one. It is the same pattern Notes and Bookmarks already use.
                //
                // The server snapshot already carries the stacks (`details=true`), so there is no need to
                // ask for anything.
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

            stackRepository.getPendingUpdateStacks(board.id).forEach { localStack ->
                try {
                    deckApi.updateStack(
                        boardId = board.id,
                        stackId = localStack.id,
                        title = localStack.title,
                        order = localStack.order
                    )
                    stackRepository.markStackAsSynced(localStack.id)
                    synced++
                } catch (e: Exception) {
                    logger.e("Failed to update stack ${localStack.id}", e)
                }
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
                    logger.e("Failed to delete stack ${stack.id}", e)
                }
            }
        }

        return synced
    }

    private suspend fun syncPendingCards(): Int {
        var synced = 0

        // The one the repository is uploading right now is not ours (see InFlightCreates).
        val pendingCreateCards = cardRepository.getPendingCreateCards()
            .filterNot { InFlightCreates.isInFlight(InFlightCreates.DECK, it.id) }
        // Same as with stacks: a POST whose response was lost leaves the card PENDING_CREATE and the
        // next drain duplicates it. Here the server does have to be asked, because the board list does
        // not carry the cards — but it is only asked if something is pending, and once per board.
        val localCardIds = if (pendingCreateCards.isEmpty()) {
            emptySet()
        } else {
            cardRepository.getAllCards().map { it.id }.toSet()
        }
        val serverCardsByBoard = mutableMapOf<Int, List<Card>>()
        val adoptedCardIds = mutableSetOf<Int>()

        pendingCreateCards.forEach { card ->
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
                // done offline on the card —marking it done, archiving it, color, start date— was lost on upload
                // (measured). It stays in the row and in the queue, and the UPDATE branch below sends it in this
                // same drain.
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
                    )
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
                // The PUT replaces the whole card, so uploading the whole local row erased what had been changed
                // from the web while there was no network (measured: the title was edited offline and on drain
                // the description someone else had set was lost). The server copy is resent and only what the
                // user touched here is overwritten. Without that information —rows from an earlier version— the
                // local one is uploaded, as before.
                val touchedFields = cardRepository.getPendingUpdateFields(card.id)
                val serverCard = if (touchedFields.isEmpty()) null else runCatching {
                    deckApi.getCard(boardId, card.stackId, card.id).toDomain()
                }.getOrNull()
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
                    // Deck's PUT replaces the whole card. Without these two fields, draining an offline edit
                    // UPLOADED the card with no color and no start date, erasing them on the server for something
                    // the user had not touched. They are sent from the local row, which is the state being uploaded.
                    color = theirsOrMine("color", card.color, serverCard?.color),
                    startdate = theirsOrMine("startdate", card.startdate, serverCard?.startdate)
                )
                cardRepository.markCardAsSynced(card.id)
                synced++
            } catch (e: HttpException) {
                // ONLY a 404 deletes. Before, a 403 did too, "because the Deck API returns 403 for cards that do
                // not exist" — but a 403 is just as likely to be a loss of write permission on a shared board,
                // and then this DELETES from the phone the card with the text the user had just written, after
                // the app told them "saved".
                //
                // The CREATE branch in this same file already does it right and says so literally:
                // "Keep the card for 403 (might be temporary permission issue) so user can retry".
                // There is no reason for UPDATE to be more destructive than CREATE.
                //
                // When in doubt, keep it: a card that no longer exists on the server will be cleaned up on the
                // next refresh, while lost text does not come back.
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
            try {
                val boardId = cardRepository.getBoardIdForStack(card.stackId)
                deckApi.deleteCard(
                    boardId = boardId,
                    stackId = card.stackId,
                    cardId = card.id
                )
                cardRepository.deletePendingCard(card.id)
                synced++
            } catch (e: HttpException) {
                // 403 Forbidden or 404 Not Found means the card doesn't exist on server
                // (likely already deleted or user lost access), so we can safely delete locally
                if (e.statusCode == 403 || e.statusCode == 404) {
                    logger.d { "Card ${card.id} already deleted on server (${e.statusCode}), removing locally" }
                    cardRepository.deletePendingCard(card.id)
                    synced++
                } else {
                    logger.e("Failed to delete card ${card.id}", e)
                }
            } catch (e: Exception) {
                logger.e("Failed to delete card ${card.id}", e)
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
            cardRepository.executePendingClone(op)
                .onSuccess { synced++ }
                .onFailure { logger.e("Failed to drain pending clone ${op.tempCardId}", it) }
        }
        return synced
    }

    private suspend fun syncPendingComments(account: NextcloudAccount): Int {
        var synced = 0

        commentRepository.getPendingCreateComments().forEach { comment ->
            try {
                if (comment.objectId < 0) {
                    logger.w { "Skipping comment sync for card ${comment.objectId} (card not synced yet)" }
                    return@forEach
                }

                val createdDto = commentsApi.createComment(
                    cardId = comment.objectId,
                    message = comment.message,
                    parentId = comment.replyTo?.id
                )
                val created = createdDto.toDomain()
                commentRepository.markCommentAsSynced(comment.id, created.id, created)
                synced++
            } catch (e: Exception) {
                logger.e("Failed to sync comment ${comment.id}: ${e.message}", e)
            }
        }

        commentRepository.getPendingUpdateComments().forEach { comment ->
            try {
                if (comment.objectId < 0) return@forEach

                commentsApi.updateComment(
                    cardId = comment.objectId,
                    commentId = comment.id,
                    message = comment.message
                )
                commentRepository.deletePendingComment(comment.id)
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
                logger.e("Failed to delete comment ${comment.id}", e)
            }
        }

        return synced
    }

    private suspend fun syncPendingAssignedUsers(): Int {
        var synced = 0

        // Sync pending user assignments
        cardRepository.getPendingAssignUsers().forEach { assignedUser ->
            try {
                if (assignedUser.cardId < 0) {
                    logger.w { "Skipping assigned user sync for card ${assignedUser.cardId} (card not synced yet)" }
                    return@forEach
                }

                // The user is already assigned on the server (there is a SYNCED row for the same card and
                // user): sending it only earns a 400 "already assigned", on every Sync, forever. What was
                // wanted is already done: the queue copy is thrown away and nothing else.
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
                logger.e("Failed to sync assigned user ${assignedUser.participant.uid} for card ${assignedUser.cardId}", e)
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
                logger.e("Failed to sync unassigned user ${assignedUser.participant.uid} for card ${assignedUser.cardId}", e)
            }
        }

        return synced
    }

    /**
     * Labels added or removed offline. Same pattern as user assignments: what the server rejects is
     * not retried forever, the row is left as it was.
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

    override suspend fun getPendingSyncCount(): Int {
        val pendingBoards = boardRepository.getPendingCreateBoards().size +
                boardRepository.getPendingUpdateBoards().size +
                boardRepository.getPendingDeleteBoards().size

        val allBoards = boardRepository.getPendingCreateBoards() +
                boardRepository.getPendingUpdateBoards() +
                boardRepository.getPendingDeleteBoards()

        var pendingStacks = 0
        allBoards.forEach { board ->
            pendingStacks += stackRepository.getPendingCreateStacks(board.id).size +
                    stackRepository.getPendingUpdateStacks(board.id).size +
                    stackRepository.getPendingDeleteStacks(board.id).size
        }

        val pendingCards = cardRepository.getPendingCreateCards().size +
                cardRepository.getPendingUpdateCards().size +
                cardRepository.getPendingDeleteCards().size

        val pendingLabels = boardRepository.getPendingCreateLabels().size +
                boardRepository.getPendingUpdateLabels().size +
                boardRepository.getPendingDeleteLabels().size

        val pendingComments = commentRepository.getPendingCreateComments().size +
                commentRepository.getPendingUpdateComments().size +
                commentRepository.getPendingDeleteComments().size

        val pendingAssignedUsers = cardRepository.getPendingAssignUsers().size +
                cardRepository.getPendingUnassignUsers().size

        val pendingCardLabels = cardRepository.getPendingLabelAssignments().size +
                cardRepository.getPendingLabelRemovals().size

        val pendingClones = cardRepository.getPendingCloneCardsCount()

        return pendingBoards + pendingStacks + pendingCards + pendingLabels +
                pendingComments + pendingAssignedUsers + pendingClones + pendingCardLabels
    }

    override fun observePendingSyncCount(): Flow<Int> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards(),
            stackRepository.observeAllPendingCreateStacks(),
            stackRepository.observeAllPendingUpdateStacks(),
            stackRepository.observeAllPendingDeleteStacks(),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            boardRepository.observePendingCreateLabels(),
            boardRepository.observePendingUpdateLabels(),
            boardRepository.observePendingDeleteLabels(),
            commentRepository.observePendingCreateComments(),
            commentRepository.observePendingUpdateComments(),
            commentRepository.observePendingDeleteComments(),
            cardRepository.observePendingAssignUsers(),
            cardRepository.observePendingUnassignUsers(),
            cardRepository.observePendingCloneCards(),
            cardRepository.observePendingLabelAssignments(),
            cardRepository.observePendingLabelRemovals()
        ) { arrays: Array<*> ->
            arrays.sumOf { (it as List<*>).size }
        }
    }

    override fun observePendingSyncItems(): Flow<List<PendingSyncOperation>> {
        return combine(
            boardRepository.observePendingCreateBoards(),
            boardRepository.observePendingUpdateBoards(),
            boardRepository.observePendingDeleteBoards(),
            stackRepository.observeAllPendingCreateStacks(),
            stackRepository.observeAllPendingUpdateStacks(),
            stackRepository.observeAllPendingDeleteStacks(),
            cardRepository.observePendingCreateCards(),
            cardRepository.observePendingUpdateCards(),
            cardRepository.observePendingDeleteCards(),
            boardRepository.observePendingCreateLabels(),
            boardRepository.observePendingUpdateLabels(),
            boardRepository.observePendingDeleteLabels(),
            commentRepository.observePendingCreateComments(),
            commentRepository.observePendingUpdateComments(),
            commentRepository.observePendingDeleteComments(),
            cardRepository.observePendingAssignUsers(),
            cardRepository.observePendingUnassignUsers(),
            cardRepository.observePendingCloneCards(),
            cardRepository.observePendingLabelAssignments(),
            cardRepository.observePendingLabelRemovals()
        ) { arrays: Array<*> ->
            @Suppress("UNCHECKED_CAST")
            val createBoards = arrays[0] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val updateBoards = arrays[1] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val deleteBoards = arrays[2] as List<Board>
            @Suppress("UNCHECKED_CAST")
            val createStacks = arrays[3] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val updateStacks = arrays[4] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val deleteStacks = arrays[5] as List<Stack>
            @Suppress("UNCHECKED_CAST")
            val createCards = arrays[6] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val updateCards = arrays[7] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val deleteCards = arrays[8] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val createLabels = arrays[9] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val updateLabels = arrays[10] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val deleteLabels = arrays[11] as List<Label>
            @Suppress("UNCHECKED_CAST")
            val createComments = arrays[12] as List<Comment>
            @Suppress("UNCHECKED_CAST")
            val updateComments = arrays[13] as List<Comment>
            @Suppress("UNCHECKED_CAST")
            val deleteComments = arrays[14] as List<Comment>
            @Suppress("UNCHECKED_CAST")
            val assignUsers = arrays[15] as List<AssignedUser>
            @Suppress("UNCHECKED_CAST")
            val unassignUsers = arrays[16] as List<AssignedUser>
            @Suppress("UNCHECKED_CAST")
            val cloneCards = arrays[17] as List<Card>
            @Suppress("UNCHECKED_CAST")
            val assignLabels = arrays[18] as List<PendingCardLabel>
            @Suppress("UNCHECKED_CAST")
            val unassignLabels = arrays[19] as List<PendingCardLabel>

            buildPendingSyncOperationsList(
                createBoards, updateBoards, deleteBoards,
                createStacks, updateStacks, deleteStacks,
                createCards, updateCards, deleteCards,
                createLabels, updateLabels, deleteLabels,
                createComments, updateComments, deleteComments,
                assignUsers, unassignUsers, cloneCards,
                assignLabels, unassignLabels
            )
        }
    }

    private fun buildPendingSyncOperationsList(
        createBoards: List<Board>,
        updateBoards: List<Board>,
        deleteBoards: List<Board>,
        createStacks: List<Stack>,
        updateStacks: List<Stack>,
        deleteStacks: List<Stack>,
        createCards: List<Card>,
        updateCards: List<Card>,
        deleteCards: List<Card>,
        createLabels: List<Label>,
        updateLabels: List<Label>,
        deleteLabels: List<Label>,
        createComments: List<Comment>,
        updateComments: List<Comment>,
        deleteComments: List<Comment>,
        assignUsers: List<AssignedUser>,
        unassignUsers: List<AssignedUser>,
        cloneCards: List<Card>,
        assignLabels: List<PendingCardLabel>,
        unassignLabels: List<PendingCardLabel>
    ): List<PendingSyncOperation> {
        val operations = mutableListOf<PendingSyncOperation>()

        createBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_create_${board.id}",
                    type = PendingSyncOperationType.BOARD_CREATE,
                    title = "Create board: ${board.title}",
                    description = "Creating new board",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        updateBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_update_${board.id}",
                    type = PendingSyncOperationType.BOARD_UPDATE,
                    title = "Update board: ${board.title}",
                    description = "Saving changes to board",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        deleteBoards.forEach { board ->
            operations.add(
                PendingSyncOperation(
                    id = "board_delete_${board.id}",
                    type = PendingSyncOperationType.BOARD_DELETE,
                    title = "Delete board: ${board.title}",
                    description = "Removing board from server",
                    entityId = board.id,
                    timestamp = board.lastModified
                )
            )
        }

        createStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_create_${stack.id}",
                    type = PendingSyncOperationType.STACK_CREATE,
                    title = "Stack: ${stack.title}",
                    description = "Creating new stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        updateStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_update_${stack.id}",
                    type = PendingSyncOperationType.STACK_UPDATE,
                    title = "Stack: ${stack.title}",
                    description = "Updating stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        deleteStacks.forEach { stack ->
            operations.add(
                PendingSyncOperation(
                    id = "stack_delete_${stack.id}",
                    type = PendingSyncOperationType.STACK_DELETE,
                    title = "Stack: ${stack.title}",
                    description = "Deleting stack",
                    entityId = stack.id,
                    timestamp = stack.lastModified
                )
            )
        }

        createCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_create_${card.id}",
                    type = PendingSyncOperationType.CARD_CREATE,
                    title = "Create card: ${card.title}",
                    description = "Creating new card",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        updateCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_update_${card.id}",
                    type = PendingSyncOperationType.CARD_UPDATE,
                    title = "Update card: ${card.title}",
                    description = "Saving changes to card",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        deleteCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_delete_${card.id}",
                    type = PendingSyncOperationType.CARD_DELETE,
                    title = "Delete card: ${card.title}",
                    description = "Removing card from server",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        cloneCards.forEach { card ->
            operations.add(
                PendingSyncOperation(
                    id = "card_clone_${card.id}",
                    type = PendingSyncOperationType.CARD_CLONE,
                    title = "Copy card: ${card.title}",
                    description = "Copying card to another board",
                    entityId = card.id,
                    timestamp = card.lastModified
                )
            )
        }

        createLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_create_${label.id}",
                    type = PendingSyncOperationType.LABEL_CREATE,
                    title = "Create label: ${label.title}",
                    description = "Creating new label",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        updateLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_update_${label.id}",
                    type = PendingSyncOperationType.LABEL_UPDATE,
                    title = "Update label: ${label.title}",
                    description = "Saving changes to label",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        deleteLabels.forEach { label ->
            operations.add(
                PendingSyncOperation(
                    id = "label_delete_${label.id}",
                    type = PendingSyncOperationType.LABEL_DELETE,
                    title = "Delete label: ${label.title}",
                    description = "Removing label from server",
                    entityId = label.id,
                    timestamp = label.lastModified
                )
            )
        }

        createComments.forEach { comment ->
            operations.add(
                PendingSyncOperation(
                    id = "comment_create_${comment.id}",
                    type = PendingSyncOperationType.COMMENT_CREATE,
                    title = "Create comment",
                    description = comment.message.take(50),
                    entityId = comment.id,
                    timestamp = 0L
                )
            )
        }

        updateComments.forEach { comment ->
            operations.add(
                PendingSyncOperation(
                    id = "comment_update_${comment.id}",
                    type = PendingSyncOperationType.COMMENT_UPDATE,
                    title = "Update comment",
                    description = comment.message.take(50),
                    entityId = comment.id,
                    timestamp = 0L
                )
            )
        }

        deleteComments.forEach { comment ->
            operations.add(
                PendingSyncOperation(
                    id = "comment_delete_${comment.id}",
                    type = PendingSyncOperationType.COMMENT_DELETE,
                    title = "Delete comment",
                    description = comment.message.take(50),
                    entityId = comment.id,
                    timestamp = 0L
                )
            )
        }

        assignUsers.forEach { assignedUser ->
            operations.add(
                PendingSyncOperation(
                    id = userAssignmentOperationId(
                        PendingSyncOperationType.USER_ASSIGN, assignedUser.cardId, assignedUser.participant.uid
                    ),
                    type = PendingSyncOperationType.USER_ASSIGN,
                    title = "Assign user",
                    description = assignedUser.participant.displayname ?: assignedUser.participant.uid,
                    entityId = assignedUser.cardId,
                    timestamp = 0L
                )
            )
        }

        unassignUsers.forEach { assignedUser ->
            operations.add(
                PendingSyncOperation(
                    id = userAssignmentOperationId(
                        PendingSyncOperationType.USER_UNASSIGN, assignedUser.cardId, assignedUser.participant.uid
                    ),
                    type = PendingSyncOperationType.USER_UNASSIGN,
                    title = "Unassign user",
                    description = assignedUser.participant.displayname ?: assignedUser.participant.uid,
                    entityId = assignedUser.cardId,
                    timestamp = 0L
                )
            )
        }

        assignLabels.forEach { pendingLabel ->
            operations.add(
                PendingSyncOperation(
                    id = cardLabelOperationId(
                        PendingSyncOperationType.LABEL_ASSIGN, pendingLabel.cardId, pendingLabel.labelId
                    ),
                    type = PendingSyncOperationType.LABEL_ASSIGN,
                    title = "Add label: ${pendingLabel.labelTitle}",
                    description = pendingLabel.cardTitle,
                    entityId = pendingLabel.cardId,
                    timestamp = 0L
                )
            )
        }

        unassignLabels.forEach { pendingLabel ->
            operations.add(
                PendingSyncOperation(
                    id = cardLabelOperationId(
                        PendingSyncOperationType.LABEL_UNASSIGN, pendingLabel.cardId, pendingLabel.labelId
                    ),
                    type = PendingSyncOperationType.LABEL_UNASSIGN,
                    title = "Remove label: ${pendingLabel.labelTitle}",
                    description = pendingLabel.cardTitle,
                    entityId = pendingLabel.cardId,
                    timestamp = 0L
                )
            )
        }

        return operations.sortedByDescending { it.timestamp }
    }
}
