package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.data.sync.hasSomethingToUpload
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldSet
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldsAfter
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.User
import com.desarrollodroide.nextcloudapps.model.deck.AclRule
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.ktor.isServerRejection
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class BoardRepositoryImpl(
    private val deckApi: DeckApi,
    private val activityApi: ActivityApi,
    private val database: DeckDatabase,
    private val settings: Settings,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) },
    /** In seconds. */
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : BoardRepository {

    private val logger = Logger.withTag("BoardRepository")
    private val boardDao = database.boardDao()
    private val labelDao = database.labelDao()
    private val aclRuleDao = database.aclRuleDao()
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()

    companion object {
        private const val KEY_BOARDS_ETAG = "deck_boards_etag"
    }

    /**
     * Upsert a board without triggering CASCADE deletes.
     * Uses IGNORE + UPDATE instead of REPLACE to preserve foreign key relations
     * (stacks → cards → attachments/comments that cascade from boards).
     */
    private suspend fun upsertBoard(board: BoardEntity) {
        val insertResult = boardDao.insertBoardIfNotExists(board)
        if (insertResult == -1L) {
            // Board already exists, update it (preserves stacks/cards/attachments/comments)
            boardDao.updateBoard(board)
        }
    }

    /**
     * Upsert a stack without triggering CASCADE deletes.
     * Uses IGNORE + UPDATE instead of REPLACE to preserve foreign key relations
     * (cards, and subsequently attachments/comments that cascade from cards).
     */
    private suspend fun upsertStack(stack: StackEntity) {
        val insertResult = stackDao.insertStackIfNotExists(stack)
        if (insertResult == -1L) {
            stackDao.updateStack(stack)
        }
    }

    private fun getBoardsEtag(): String? = settings.getStringOrNull(KEY_BOARDS_ETAG)

    /** The ETag of the last download of the list, pending until that download reaches Room. */
    private var etagToSave: String? = null
    private var hasEtagToSave = false

    /**
     * What was on the device when the server was asked. Only those lists and labels can be missing from its answer
     * because they were deleted: what is created or uploaded while it travels is not in it either.
     */
    private class LocalIds(val boards: Map<Int, BoardEntity>, val stacks: Set<Int>, val labels: Set<Int>)

    private suspend fun localIds() = LocalIds(
        boards = boardDao.getAllBoardsSync().associateBy { it.id },
        stacks = stackDao.getAllStackIds().toSet(),
        labels = labelDao.getAllLabelIds().toSet()
    )

    /** Something of the answer was left out because it had been deleted here, so it has to be asked for again. */
    private var isSomethingLeftOut = false

    /** The ones of the last download of the list, until it reaches Room. */
    private var knownAtDownload: LocalIds? = null

    private fun saveBoardsEtag(etag: String?) {
        if (etag.isNullOrBlank()) {
            settings.remove(KEY_BOARDS_ETAG)
        } else {
            settings[KEY_BOARDS_ETAG] = etag
        }
    }
    
    /**
     * Saves what the server says about a board's ACL, labels and lists.
     *
     * A label or a list that is not SYNCED is left alone: it carries an offline change, and the server
     * copy would erase both the change and the mark that says it has to be uploaded.
     */
    private suspend fun saveBoardRelations(serverBoard: Board, known: LocalIds) {
        val boardId = serverBoard.id

        aclRuleDao.deleteAclRulesByBoardId(boardId)
        if (serverBoard.acl.isNotEmpty()) {
            aclRuleDao.insertAclRules(serverBoard.acl.map { it.toEntity() })
        }

        val pendingLabelIds = labelDao.getPendingLabels().map { it.id }.toSet()
        val createdMeanwhile = labelDao.getAllLabelIds() - known.labels
        labelDao.deleteLabelsRemovedOnServer(boardId, serverBoard.labels.map { it.id } + createdMeanwhile)
        labelDao.insertLabels(
            serverBoard.labels.filter { it.id !in pendingLabelIds }.map { it.toEntity(boardId) }
        )

        val serverStackIds = serverBoard.stacks.map { it.id }.toSet()
        stackDao.getStacksByBoardId(boardId)
            // Never the ones created offline: the server cannot know them yet.
            .filter {
                it.id !in serverStackIds && it.id in known.stacks &&
                    it.id >= 0 && it.syncStatus != SyncStatus.PENDING_CREATE && !cardDao.hasSomethingToUpload(it.id)
            }
            .forEach { stack ->
                logger.d { "🗑️ Deleting orphaned stack from board $boardId: ${stack.title} (id=${stack.id})" }
                stackDao.deleteStackById(stack.id)
            }
        serverBoard.stacks.forEach { stack ->
            val local = stackDao.getStackById(stack.id)
            // One that was here when the server was asked has been deleted here since then.
            val isDeletedSince = local == null && stack.id in known.stacks
            if (isDeletedSince) isSomethingLeftOut = true
            if (!isDeletedSince && (local == null || local.syncStatus == SyncStatus.SYNCED)) {
                upsertStack(stack.toEntity(boardId))
            }
        }
    }
    
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount): Result<List<Board>> {
        return try {
            knownAtDownload = localIds()
            val response = deckApi.getBoards(
                details = true,
                ifNoneMatch = getBoardsEtag()
            )
            // The ETag is NOT saved here: only once `mergeAndSaveBoards` has put this into Room.
            // Saved earlier, a sync cancelled in between (rotating the screen, leaving) would leave the new
            // ETag with the old data, and every following refresh would be a 304 over stale boards.
            etagToSave = response.etag
            hasEtagToSave = true
            val remoteBoardDomains = response.boards.map { it.toDomain() }

            Result.success(remoteBoardDomains)
        } catch (e: NotModifiedException) {
            logger.d { "Boards not modified (304), using cached data" }
            Result.failure(e)
        } catch (e: Exception) {
            logger.e("Failed to fetch boards from server", e)
            Result.failure(e)
        }
    }
    
    /**
     * Merge server boards with local data and save to database.
     * Saves boards with their ACL rules, labels, and stacks atomically.
     */
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>): Result<Unit> {
        return try {
            val remoteBoardEntities = serverBoards.map { it.toEntity() }
            isSomethingLeftOut = false
            val localBoards = boardDao.getAllBoardsSync()
            val known = knownAtDownload ?: localIds()

            val mergedBoards = mergeBoardsWithLocalChanges(localBoards, remoteBoardEntities, knownAtDownload)
            
            val mergedIds = mergedBoards.map { it.id }.toSet()
            val localIds = localBoards.map { it.id }.toSet()
            val toDelete = localIds - mergedIds
            
            logger.d { "Boards to delete: $toDelete (merged: $mergedIds, local: $localIds)" }
            
            // Never sweep a board with work that has not been uploaded.
            //
            // "It is not in the server response" does not mean "it has been deleted": one created offline has a
            // negative id and cannot appear, and one with `PENDING_UPDATE` can be missing because of a partial
            // fetch or a permission. Deleting it would take its offline stacks and cards with it by cascade.
            // Only SYNCED rows with a server id are swept; what is pending is resolved by the drain.
            // One that the server says is deleted is another thing: nothing can be uploaded to it any more.
            val deletedOnServer = serverBoards.filter { it.deletedAt > 0 }.map { it.id }.toSet()
            val localById = localBoards.associateBy { it.id }
            toDelete.forEach { boardId ->
                val local = localById[boardId]
                if (boardId < 0 ||
                    (local != null && local.syncStatus != SyncStatus.SYNCED && boardId !in deletedOnServer)
                ) {
                    logger.d { "Board $boardId is not on the server but has pending changes: NOT deleting it" }
                    return@forEach
                }
                logger.d { "Deleting board $boardId (not in server response)" }
                boardDao.deleteBoardById(boardId)
                aclRuleDao.deleteAclRulesByBoardId(boardId)
            }

            // Pre-index serverBoards for O(1) lookup instead of O(n) per iteration
            val serverBoardsById = serverBoards.associateBy { it.id }

            mergedBoards.forEach { boardEntity ->
                val serverBoard = serverBoardsById[boardEntity.id]

                // A board missing from the server snapshot says nothing about its stacks, labels or ACL.
                // Taking that as "empty" would delete them, with their cards by cascade, so the board is
                // saved and its relations are not touched.
                if (serverBoard == null) {
                    logger.d { "Board ${boardEntity.id} not in server snapshot: saving it without touching its stacks/labels/ACL" }
                    upsertBoard(boardEntity)
                    return@forEach
                }

                upsertBoard(boardEntity)
                saveBoardRelations(serverBoard, known)
            }
            
            if (hasEtagToSave) saveBoardsEtag(etagToSave.takeIf { !isSomethingLeftOut })
            etagToSave = null
            hasEtagToSave = false
            knownAtDownload = null
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e("Failed to merge and save boards", e)
            Result.failure(e)
        }
    }

    private suspend fun mergeBoardsWithLocalChanges(
        localBoards: List<BoardEntity>,
        remoteBoards: List<BoardEntity>,
        known: LocalIds?
    ): List<BoardEntity> {
        val localById = localBoards.associateBy { it.id }
        val remoteById = remoteBoards.associateBy { it.id }
        val merged = mutableListOf<BoardEntity>()

        val allIds = (localById.keys + remoteById.keys).distinct()
        for (id in allIds) {
            val local = localById[id]
            val remote = remoteById[id]

            logger.d { "Processing board $id: local=${local?.syncStatus}, localDeletedAt=${local?.deletedAt}, remoteDeletedAt=${remote?.deletedAt}" }

            when {
                local != null && remote == null -> {
                    handleLocalOnlyBoard(local)?.let { merged.add(it) }
                }
                // One that was here when the server was asked has been deleted here since then.
                local == null && remote != null && known?.boards?.containsKey(id) == true -> {
                    if (remote.deletedAt == 0) isSomethingLeftOut = true
                }
                local == null && remote != null -> {
                    handleRemoteOnlyBoard(remote)?.let { merged.add(it) }
                }
                local != null && remote != null -> {
                    handleBoardInBothPlaces(local, remote, isUntouched = local == known?.boards?.get(id))
                        ?.let { merged.add(it) }
                }
            }
        }

        logger.d { "Merged ${merged.size} boards from ${localBoards.size} local and ${remoteBoards.size} remote" }
        return merged
    }

    private fun handleLocalOnlyBoard(local: BoardEntity): BoardEntity? {
        if (local.id < 0) {
            return when (local.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    logger.d { "Keeping local pending create for board ${local.id} (offline creation)" }
                    local
                }
                else -> {
                    logger.d { "Board ${local.id} has negative ID but not PENDING_CREATE, removing" }
                    null
                }
            }
        }

        return when (local.syncStatus) {
            SyncStatus.PENDING_CREATE -> {
                logger.d { "Keeping local pending create for board ${local.id}" }
                local
            }
            SyncStatus.PENDING_DELETE -> {
                logger.d { "Board ${local.id} marked for deletion, not adding to merged" }
                null
            }
            SyncStatus.SYNCED, SyncStatus.PENDING_UPDATE, SyncStatus.PENDING_CLONE -> {
                // Grace period: Keep recently synced boards that don't appear in server response
                // This handles the Nextcloud Deck bug where cloned boards don't immediately
                // appear in the /boards list endpoint
                val currentTime = now()
                val boardAge = currentTime - local.lastModified
                val gracePeriodSeconds = 120 // 2 minutes grace period

                if (boardAge < gracePeriodSeconds) {
                    logger.d { "Board ${local.id} not in server response but within grace period (${boardAge}s < ${gracePeriodSeconds}s), keeping" }
                    local
                } else {
                    logger.d { "Board ${local.id} was deleted on server, removing locally" }
                    null
                }
            }
        }
    }

    private fun handleRemoteOnlyBoard(remote: BoardEntity): BoardEntity? {
        return if (remote.deletedAt > 0) {
            logger.d { "Board ${remote.id} is deleted on server (deletedAt=${remote.deletedAt}), not adding" }
            null
        } else {
            logger.d { "New board ${remote.id} from server, adding as synced" }
            remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }

    private fun handleBoardInBothPlaces(local: BoardEntity, remote: BoardEntity, isUntouched: Boolean): BoardEntity? {
        logger.d { "Board ${local.id} exists in both local and remote" }

        return when {
            local.deletedAt > 0 && remote.deletedAt > 0 -> {
                logger.d { "Board ${local.id}: both deleted, removing from local" }
                null
            }
            local.deletedAt > 0 && remote.deletedAt == 0 -> handleLocalDeletedRemoteActive(local, remote)
            // Also with changes made here: the server does not accept them any more.
            local.deletedAt == 0 && remote.deletedAt > 0 -> {
                logger.d { "Board ${local.id}: deleted on server, removing locally" }
                null
            }
            else -> handleNormalSync(local, remote, isUntouched)
        }
    }

    private fun handleLocalDeletedRemoteActive(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        return if (local.syncStatus == SyncStatus.PENDING_DELETE) {
            if (remote.lastModified > local.deletedAt) {
                logger.d { "Board ${local.id}: server modified AFTER local delete, restoring board" }
                remote.copy(syncStatus = SyncStatus.SYNCED)
            } else {
                logger.d { "Board ${local.id}: local delete AFTER or SAME TIME as server modification, keeping deletion" }
                local
            }
        } else if (local.deletedAt > remote.lastModified) {
            logger.d { "Board ${local.id}: local deleted after server modified, keeping deletion" }
            local.copy(syncStatus = SyncStatus.PENDING_DELETE)
        } else {
            logger.d { "Board ${local.id}: server modified after local delete, restoring board" }
            remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }

    /**
     * @param isUntouched the row is as it was when the server was asked, so its answer is newer. The dates cannot tell:
     * some are of the clock of the device.
     */
    private fun handleNormalSync(local: BoardEntity, remote: BoardEntity, isUntouched: Boolean): BoardEntity {
        return when (local.syncStatus) {
            SyncStatus.PENDING_CREATE -> {
                logger.d { "Board ${local.id}: PENDING_CREATE but exists on server, using server version" }
                remote.copy(syncStatus = SyncStatus.SYNCED)
            }
            SyncStatus.PENDING_UPDATE -> {
                logger.d { "Board ${local.id}: has pending local changes, keeping local version to preserve user edits" }
                local
            }
            SyncStatus.PENDING_DELETE -> {
                logger.d { "Board ${local.id}: marked for deletion, keeping pending delete" }
                local
            }
            SyncStatus.SYNCED, SyncStatus.PENDING_CLONE -> {
                logger.d { "Board ${local.id}: both synced, comparing timestamps" }
                if (isUntouched || remote.lastModified > local.lastModified || remote.deletedAt != local.deletedAt) {
                    logger.d { "Server version newer or deletedAt changed for board ${local.id}" }
                    remote.copy(syncStatus = SyncStatus.SYNCED)
                } else {
                    logger.d { "Local version same or newer for board ${local.id}" }
                    local
                }
            }
        }
    }
    
    override fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return boardDao.observeBoardsWithAcl()
            .map { boardsWithAcl -> boardsWithAcl.map { it.toDomain() } }
    }

    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board? {
        val board = boardDao.getBoardById(boardId) ?: return null
        val acl = aclRuleDao.getAclRulesByBoardId(boardId)
        val labels = labelDao.getVisibleLabelsByBoardId(boardId)
        return BoardWithAcl(board, acl).toDomain().copy(
            labels = labels.map { it.toDomain() }
        )
    }
    
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        return try {
            val board = deckApi.createBoard(
                title = title,
                color = color
            )
            
            val created = board.toDomain().withDate(now())
            upsertBoard(created.toEntity().copy(syncStatus = SyncStatus.SYNCED))

            Result.success(created)
        } catch (e: Exception) {
            // The server can forbid an account to create boards. That is not being offline: queued, it
            // would stay pending forever.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server refuses to create the board" }
                return Result.failure(e)
            }
            try {
                val currentTime = now()
                val localBoard = Board.createLocal(title = title, color = color).copy(
                    id = TempIds.next(),
                    lastModified = currentTime
                )

                val localBoardEntity = localBoard.toEntity().copy(
                    syncStatus = SyncStatus.PENDING_CREATE
                )

                upsertBoard(localBoardEntity)
                
                Result.success(localBoard)
            } catch (dbError: Exception) {
                Result.failure(e)
            }
        }
    }

    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int): Result<Boolean> {
        val existingBoard = boardDao.getBoardById(boardId)
        val existingEtag = existingBoard?.etag

        return try {
            val known = localIds()
            val boardDTO = deckApi.getBoard(
                boardId = boardId,
                ifNoneMatch = existingEtag
            )

            val currentTime = now()
            val board = boardDTO.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }

            if (existingBoard?.syncStatus != SyncStatus.PENDING_UPDATE &&
                existingBoard?.syncStatus != SyncStatus.PENDING_DELETE) {

                upsertBoard(board.toEntity().copy(syncStatus = SyncStatus.SYNCED))

                saveBoardRelations(board, known)
            }

            Result.success(true) // Board changed
        } catch (e: NotModifiedException) {
            logger.d { "Board $boardId already up to date (etag=$existingEtag)" }
            Result.success(false) // Board not changed (304)
        } catch (e: Exception) {
            logger.e("Failed to refresh board from server", e)
            Result.failure(e)
        }
    }

    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board> {
        return try {
            // It has no real id yet: it goes up with what it is now. Asked for it, the server would answer the same 403
            // as to someone without permission.
            if (boardId < 0) throw IllegalStateException("Board $boardId isn't on the server yet")
            // The copy of the device may be behind, and sending it would undo what has been changed on the web.
            val current = deckApi.getBoard(boardId = boardId, ifNoneMatch = null).toDomain()
            val toSend = request.over(current, waiting = boardDao.getBoardById(boardId))
            val board = deckApi.updateBoard(
                boardId = boardId,
                title = toSend.title,
                color = toSend.color,
                archived = toSend.archived
            )

            val currentTime = now()
            val fixedBoard = board.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }
            
            upsertBoard(fixedBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED))
            Result.success(fixedBoard)
        } catch (e: Exception) {
            // A 403 is NOT being offline: the server rejected it and retrying will never work, so it is not
            // queued. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server rejects the change to board $boardId" }
                return Result.failure(e)
            }
            val existingBoard = boardDao.getBoardById(boardId)
            if (existingBoard != null) {
                val currentTime = now()
                // IMPORTANT: Preserve PENDING_CREATE status if the board was created offline.
                // This ensures the board will be created on the server with the updated data
                // when sync runs, rather than being discarded as a non-existent update.
                val newSyncStatus = if (existingBoard.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }
                val updatedBoard = existingBoard.copy(
                    title = request.title ?: existingBoard.title,
                    color = request.color ?: existingBoard.color,
                    archived = request.archived ?: existingBoard.archived,
                    pendingFields = pendingFieldsAfter(
                        existingBoard.pendingFields, existingBoard.syncStatus, request.touchedFields()
                    ),
                    syncStatus = newSyncStatus,
                    lastModified = currentTime
                )
                upsertBoard(updatedBoard)
                Result.success(updatedBoard.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }

    private fun UpdateBoardRequest.touchedFields(): Set<String> = buildSet {
        if (title != null) add("title")
        if (color != null) add("color")
        if (archived != null) add("archived")
    }

    /**
     * The whole board, which is what the server wants: what is asked for, then what [waiting] has not uploaded yet, and
     * the rest as [server] has it.
     */
    private fun UpdateBoardRequest.over(server: Board, waiting: BoardEntity?): UpdateBoardRequest {
        val queued = waiting?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
        fun isQueued(field: String) = queued != null &&
            (queued.pendingFields == null || field in queued.pendingFields.pendingFieldSet())
        return UpdateBoardRequest(
            title = title ?: queued?.title?.takeIf { isQueued("title") } ?: server.title,
            color = color ?: queued?.color?.takeIf { isQueued("color") } ?: server.color,
            archived = archived ?: queued?.archived?.takeIf { isQueued("archived") } ?: server.archived
        )
    }

    override suspend fun deleteBoard(account: NextcloudAccount, boardId: Int): Result<Unit> {
        val existingBoard = boardDao.getBoardById(boardId)

        // If board was created offline (PENDING_CREATE), just delete it locally
        // No need to sync deletion to server since it never existed there
        if (existingBoard?.syncStatus == SyncStatus.PENDING_CREATE) {
            logger.d { "Board $boardId was created offline, deleting locally without server sync" }
            boardDao.deleteBoardById(boardId)
            return Result.success(Unit)
        }

        return try {
            deckApi.deleteBoard(boardId = boardId)

            boardDao.deleteBoardById(boardId)
            Result.success(Unit)
        } catch (e: Exception) {
            // Queueing a delete rejected for permissions would hide a board that is never deleted.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server rejects deleting board $boardId" }
                return Result.failure(e)
            }
            if (existingBoard != null) {
                val currentTime = now()
                val deletedBoard = existingBoard.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    deletedAt = currentTime.toInt(),
                    lastModified = currentTime
                )
                boardDao.updateBoard(deletedBoard)
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }

    override suspend fun cloneBoard(
        account: NextcloudAccount,
        boardId: Int,
        withCards: Boolean,
        withAssignments: Boolean,
        withLabels: Boolean,
        withDueDate: Boolean,
        moveCardsToLeftStack: Boolean,
        restoreArchivedCards: Boolean
    ): Result<Board> {
        return try {
            val board = deckApi.cloneBoard(
                boardId = boardId,
                withCards = withCards,
                withAssignments = withAssignments,
                withLabels = withLabels,
                withDueDate = withDueDate,
                moveCardsToLeftStack = moveCardsToLeftStack,
                restoreArchivedCards = restoreArchivedCards
            )

            // Server returns lastModified=0 for cloned boards, fix it with current time
            val currentTime = now()
            val clonedBoard = board.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }

            // Save the cloned board as SYNCED with proper timestamp
            upsertBoard(clonedBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED))

            // Invalidate ETag to force full refresh on next sync
            // Without this, the server returns 304 and the cloned board disappears
            clearBoardsCache()

            Result.success(clonedBoard)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    override suspend fun clearBoardsCache() {
        saveBoardsEtag(null)
    }
    
    override suspend fun clearLocalCache() {
        logger.d { "Clearing all local Deck database cache" }

        labelDao.deleteAllLabels()
        boardDao.deleteAllBoards()
        // Without a foreign key, it does not go with the boards: the next account would make the copies of this one.
        database.pendingCloneOpDao().deleteAll()

        logger.d { "All Deck tables cleared" }
    }

    override suspend fun hasCachedBoards(): Boolean {
        return boardDao.getAllBoardsSync().isNotEmpty()
    }

    // Sync-specific methods
    override suspend fun getPendingCreateBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getPendingUpdateBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { it.toDomain() }
    }
    
    override suspend fun getLocalBoardIds(): Set<Int> = boardDao.getAllBoardsSync().map { it.id }.toSet()

    override suspend fun getPendingUpdateFields(boardId: Int): Set<String> =
        boardDao.getBoardById(boardId)?.pendingFields.pendingFieldSet()

    override suspend fun getPendingDeleteBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }
    
    /** All or nothing: with both boards here, the temporary one would go up again as another board. */
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) = inTransaction {
        val localDate = boardDao.getBoardById(oldId)?.lastModified ?: 0
        val syncedBoard = newBoard.withDate(localDate).toEntity().copy(syncStatus = SyncStatus.SYNCED)

        // With the SAME id there is nothing to replace, and the `deleteBoardById(oldId)` below would delete
        // the board just saved, with its lists and cards by CASCADE.
        if (oldId == newBoard.id) {
            upsertBoard(syncedBoard)
            return@inTransaction
        }

        // The new board goes FIRST: the stacks cannot point to a board that is not in the table yet.
        upsertBoard(syncedBoard)

        // Update child stacks to use new board ID BEFORE deleting old board
        // to prevent CASCADE DELETE from destroying user's offline work
        stackDao.getStacksByBoardId(oldId).forEach { stack ->
            upsertStack(stack.copy(boardId = newBoard.id))
        }
        labelDao.reassignBoardId(oldId, newBoard.id)

        // Now safe to delete old board (children already point to new ID)
        boardDao.deleteBoardById(oldId)
    }
    
    /**
     * The server answers the creation of a board with `lastModified = 0`. Saved like that, the new board would
     * jump to the end of the list, which goes by date.
     */
    private fun Board.withDate(epochSeconds: Long): Board =
        if (lastModified > 0) this else copy(lastModified = epochSeconds)

    override suspend fun markBoardAsSynced(boardId: Int) {
        boardDao.updateSyncStatus(boardId, SyncStatus.SYNCED)
    }

    override suspend fun discardPendingBoardUpdate(boardId: Int) {
        boardDao.discardLocalUpdate(boardId)
        clearBoardsCache()
    }

    override suspend fun undoPendingBoardDelete(boardId: Int) {
        boardDao.undoLocalDelete(boardId)
    }
    
    override suspend fun deletePendingBoard(boardId: Int) {
        boardDao.deleteBoardById(boardId)
    }
    
    override fun observePendingCreateBoards(): Flow<List<Board>> {
        return boardDao.observeBoardsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { entities -> entities.map { it.toDomain() } }
    }
    
    override fun observePendingUpdateBoards(): Flow<List<Board>> {
        return boardDao.observeBoardsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { entities -> entities.map { it.toDomain() } }
    }
    
    override fun observePendingDeleteBoards(): Flow<List<Board>> {
        return boardDao.observeBoardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { entities -> entities.map { it.toDomain() } }
    }
    
    override suspend fun shareBoard(
        account: NextcloudAccount,
        boardId: Int,
        participant: User
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            deckApi.addAcl(
                boardId = boardId,
                type = if (participant.isGroup) AclRule.TYPE_GROUP else AclRule.TYPE_USER,
                participant = participant.username,
                permissionEdit = true,
                permissionShare = false,
                permissionManage = false
            )
        }.onSuccess {
            // Invalidate ETag so next refresh fetches fresh data
            boardDao.clearBoardEtag(boardId)
        }.onFailure { error ->
            return@withContext Result.failure(error)
        }
        Result.success(Unit)
    }

    override suspend fun removeUserFromBoard(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            deckApi.deleteAcl(
                boardId = boardId,
                aclId = aclId
            )
        }.onSuccess {
            boardDao.clearBoardEtag(boardId)
        }.onFailure { error ->
            // Do not report success when the server rejected the change —
            // propagate the failure like shareBoard does above.
            return@withContext Result.failure(error)
        }
        Result.success(Unit)
    }

    override suspend fun updateBoardPermissions(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            deckApi.updateAcl(
                boardId = boardId,
                aclId = aclId,
                permissionEdit = canEdit,
                permissionShare = canShare,
                permissionManage = canManage
            )
        }.onSuccess {
            boardDao.clearBoardEtag(boardId)
        }.onFailure { error ->
            // Propagate the failure instead of silently reporting success.
            return@withContext Result.failure(error)
        }
        Result.success(Unit)
    }
    
    override suspend fun transferBoardOwnership(
        account: NextcloudAccount,
        boardId: Int,
        newOwnerUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        // The endpoint is a web route, `PUT /boards/{id}/transferOwner`, not part of the REST API.
        //
        // Only the current owner can use it (401 for everyone else), and the server **does not check
        // that the recipient exists**: so the uid must always come from the board's ACL —which is what
        // the UI does— and never from hand-typed text.
        runCatching {
            deckApi.transferBoardOwner(boardId, newOwnerUid)
        }.onFailure { error ->
            return@withContext Result.failure(error)
        }
        // The transfer is ALREADY done on the server and cannot be undone. If the refresh afterwards
        // fails (a network cut between the two calls) what you have is a stale cache, not a failed
        // transfer: saying "it failed" would push the user to retry and the retry would get a 401,
        // because the board is no longer yours.
        runCatching { refreshBoard(account, boardId) }
        Result.success(Unit)
    }

    // Label Sync-specific methods
    override suspend fun getPendingCreateLabels(): List<Label> {
        return labelDao.getPendingLabels()
            .filter { it.syncStatus == SyncStatus.PENDING_CREATE }
            .map { it.toDomain() }
    }

    override suspend fun getPendingUpdateLabels(): List<Label> {
        return labelDao.getPendingLabels()
            .filter { it.syncStatus == SyncStatus.PENDING_UPDATE }
            .map { it.toDomain() }
    }

    override suspend fun getPendingDeleteLabels(): List<Label> {
        return labelDao.getPendingLabels()
            .filter { it.syncStatus == SyncStatus.PENDING_DELETE }
            .map { it.toDomain() }
    }

    /** All or nothing: between two of its writes, the cards are without the label. */
    override suspend fun replacePendingLabel(oldId: Int, newLabel: Label) = inTransaction {
        // First get the old label to know the boardId
        val oldLabel = labelDao.getPendingLabels().find { it.id == oldId }
        if (oldLabel != null) {
            // 1. Get existing cross-references for the old (pending) label
            val existingCrossRefs = labelDao.getCardLabelCrossRefsByLabelId(oldId)
            
            // 2. Delete the old label (Cascade will remove the cross-refs from DB)
            labelDao.deleteLabelById(oldId)
            
            // 3. Insert the new synced label. If it is already here, it stays with the cards that have it.
            labelDao.insertLabelIfNotExists(
                newLabel.toEntity(oldLabel.boardId).copy(syncStatus = SyncStatus.SYNCED)
            )
            
            // 4. Restore cross-references pointing to the NEW label ID
            existingCrossRefs.forEach { crossRef ->
                labelDao.insertCardLabelCrossRef(
                    crossRef.copy(labelId = newLabel.id)
                )
            }
        }
    }

    override suspend fun markLabelAsSynced(labelId: Int) {
        labelDao.updateSyncStatus(labelId, SyncStatus.SYNCED)
    }

    override suspend fun deletePendingLabel(labelId: Int) {
        labelDao.deleteLabelById(labelId)
    }

    override fun observePendingCreateLabels(): Flow<List<Label>> {
        return labelDao.observeLabelsBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { labels -> labels.map { it.toDomain() } }
    }

    override fun observePendingUpdateLabels(): Flow<List<Label>> {
        return labelDao.observeLabelsBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { labels -> labels.map { it.toDomain() } }
    }

    override fun observePendingDeleteLabels(): Flow<List<Label>> {
        return labelDao.observeLabelsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { labels -> labels.map { it.toDomain() } }
    }

    // Label operations
    override suspend fun createLabel(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        color: String
    ): Result<Label> = withContext(Dispatchers.IO) {
        runCatching {
            val labelDTO = deckApi.createLabel(
                boardId = boardId,
                title = title,
                color = color
            )
            val label = labelDTO.toDomain()

            // Save to local database
            labelDao.insertLabel(label.toEntity(boardId).copy(syncStatus = SyncStatus.SYNCED))

            // Invalidate board ETag to refresh on next sync
            boardDao.clearBoardEtag(boardId)

            label
        }.recoverCatching { e ->
            // The server says no, also to a name that the board already has: queued, it would be retried forever.
            if (e.isServerRejection()) throw e
            logger.w(e) { "Failed to create label online, creating offline" }
            
            // Create offline label with temporary negative ID
            val currentTime = now()
            val localLabel = Label(
                id = TempIds.next(),
                title = title,
                color = color,
                boardId = boardId,
                lastModified = currentTime
            )
            
            val localEntity = localLabel.toEntity(boardId).copy(
                syncStatus = SyncStatus.PENDING_CREATE
            )
            
            labelDao.insertLabel(localEntity)
            localLabel
        }
    }

    override suspend fun updateLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int,
        title: String,
        color: String
    ): Result<Label> = withContext(Dispatchers.IO) {
        runCatching {
            val labelDTO = deckApi.updateLabel(
                boardId = boardId,
                labelId = labelId,
                title = title,
                color = color
            )
            val label = labelDTO.toDomain()

            // Update in local database
            labelDao.insertLabel(label.toEntity(boardId).copy(syncStatus = SyncStatus.SYNCED))

            // Invalidate board ETag
            boardDao.clearBoardEtag(boardId)

            label
        }.recoverCatching { e ->
            if (e.isServerRejection()) throw e
            logger.w(e) { "Failed to update label online, updating locally" }

            val existingLabel = labelDao.getLabelsByBoardIdSync(boardId).find { it.id == labelId }
            if (existingLabel != null) {
                val currentTime = now()
                // Preserve PENDING_CREATE status if the label was created offline
                val newSyncStatus = if (existingLabel.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }
                val updatedLabel = existingLabel.copy(
                    title = title,
                    color = color,
                    lastModified = currentTime,
                    syncStatus = newSyncStatus
                )

                labelDao.insertLabel(updatedLabel)
                updatedLabel.toDomain()
            } else {
                throw e
            }
        }
    }

    override suspend fun deleteLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            deckApi.deleteLabel(
                boardId = boardId,
                labelId = labelId
            )

            // Delete from local database
            labelDao.deleteCardLabelsByLabelId(labelId)
            labelDao.deleteLabelById(labelId)

            // Invalidate board ETag to get fresh labels on next sync
            boardDao.clearBoardEtag(boardId)
        }.recoverCatching { e ->
            if (e.isAuthorizationFailure()) throw e
            logger.w(e) { "Failed to delete label online, marking for deletion locally" }
            
            val existingLabel = labelDao.getLabelsByBoardIdSync(boardId).find { it.id == labelId }
            if (existingLabel != null) {
                val currentTime = now()
                val deletedLabel = existingLabel.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    lastModified = currentTime
                )
                labelDao.insertLabel(deletedLabel)
                // Note: We don't delete from DB yet, just mark as PENDING_DELETE. 
                // The UI should filter these out.
            } else {
                throw e
            }
        }
    }

    // Activity operations
    override suspend fun getBoardActivity(boardId: Int): Result<List<Activity>> =
        withContext(Dispatchers.IO) {
            runCatching {
                logger.d { "📋 Fetching activity for board $boardId" }
                val activities = activityApi.getBoardActivity(boardId)
                logger.d { "📋 Fetched ${activities.size} activities for board $boardId" }
                activities.map { it.toDomain() }
            }
        }

    override suspend fun getCardActivity(cardId: Int): Result<List<Activity>> =
        withContext(Dispatchers.IO) {
            runCatching {
                logger.d { "📋 Fetching activity for card $cardId" }
                val activities = activityApi.getCardActivity(cardId)
                logger.d { "📋 Fetched ${activities.size} activities for card $cardId" }
                activities.map { it.toDomain() }
            }
        }
}
