package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class BoardRepositoryImpl(
    private val deckApi: DeckApi,
    private val activityApi: ActivityApi,
    private val database: DeckDatabase,
    private val settings: Settings
) : BoardRepository {

    private val logger = Logger.withTag("BoardRepository")
    private val boardDao = database.boardDao()
    private val labelDao = database.labelDao()
    private val aclRuleDao = database.aclRuleDao()
    private val stackDao = database.stackDao()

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
    private suspend fun upsertStack(stack: com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity) {
        val insertResult = stackDao.insertStackIfNotExists(stack)
        if (insertResult == -1L) {
            stackDao.updateStack(stack)
        }
    }

    private fun getBoardsEtag(): String? = settings.getStringOrNull(KEY_BOARDS_ETAG)

    /** The ETag of the last download of the list, pending until that download reaches Room. */
    private var etagToSave: String? = null
    private var hasEtagToSave = false

    private fun saveBoardsEtag(etag: String?) {
        if (etag.isNullOrBlank()) {
            settings.remove(KEY_BOARDS_ETAG)
        } else {
            settings[KEY_BOARDS_ETAG] = etag
        }
    }
    
    private suspend fun saveBoardWithDetails(
        board: BoardEntity,
        acl: List<com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity>,
        labels: List<com.desarrollodroide.nextcloudapps.model.deck.Label>
    ) {
        upsertBoard(board)
        
        aclRuleDao.deleteAclRulesByBoardId(board.id)
        if (acl.isNotEmpty()) {
            aclRuleDao.insertAclRules(acl)
        }

        // Delete only SYNCED labels (preserve pending offline changes)
        labelDao.deleteSyncedLabelsByBoardId(board.id)
        if (labels.isNotEmpty()) {
            labelDao.insertLabels(labels.map { it.toEntity(board.id) })
        }
    }
    
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount): Result<List<Board>> {
        return try {
            val response = deckApi.getBoards(
                details = true,
                ifNoneMatch = getBoardsEtag()
            )
            // The ETag is NOT saved here: only once `mergeAndSaveBoards` has put this into Room.
            // Saved earlier, a sync cancelled in between (rotating the screen, leaving) left the new ETag
            // with the old data, and every following refresh gave a 304 "using cached data" forever
            // (seen with a board renamed on the web).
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
            val localBoards = boardDao.getAllBoardsSync()
            
            val mergedBoards = mergeBoardsWithLocalChanges(localBoards, remoteBoardEntities)
            
            val mergedIds = mergedBoards.map { it.id }.toSet()
            val localIds = localBoards.map { it.id }.toSet()
            val toDelete = localIds - mergedIds
            
            logger.d { "Boards to delete: $toDelete (merged: $mergedIds, local: $localIds)" }
            
            // Never sweep a board that still has user work not uploaded.
            //
            // "It is not in the server response" does not mean "it was deleted" when the board has not
            // reached there yet: one created offline has a negative id and obviously does not appear, and
            // one with `PENDING_UPDATE` can be missing because of a partial fetch or a permission. Deleting
            // it took its offline stacks and cards with it by cascade — the work of a whole session without
            // network. The sweep must only touch SYNCED rows with a server id; what is pending is resolved
            // by the drain.
            val localById = localBoards.associateBy { it.id }
            toDelete.forEach { boardId ->
                val local = localById[boardId]
                if (boardId < 0 || (local != null && local.syncStatus != SyncStatus.SYNCED)) {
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

                // Defense in depth: ABSENCE OF DATA ≠ EMPTY DATA.
                //
                // If this board is not in the server snapshot, we know nothing about its stacks, labels or
                // ACL — and that used to become `emptyList()`, which downstream means "the server deleted
                // them": saveBoardWithDetails deletes ACL and labels unconditionally and the orphan sweep took
                // all the stacks, with their cards by cascade. A board that simply was not in the response
                // ended up emptied.
                //
                // With no information from the server, the only correct thing is to save the board and NOT touch
                // its relations.
                if (serverBoard == null) {
                    logger.d { "Board ${boardEntity.id} not in server snapshot: saving it without touching its stacks/labels/ACL" }
                    upsertBoard(boardEntity)
                    return@forEach
                }

                val aclToSave = serverBoard.acl.map { it.toEntity() }
                val labelsToSave = serverBoard.labels

                saveBoardWithDetails(boardEntity, aclToSave, labelsToSave)

                // Sync stacks for this board: upsert from server + delete orphans
                val serverStacks = serverBoard.stacks
                val localStacks = stackDao.getStacksByBoardId(boardEntity.id)

                // Delete local stacks not present in server response (excluding pending creates)
                val serverStackIds = serverStacks.map { it.id }.toSet()
                val localStacksToDelete = localStacks.filter { localStack ->
                    localStack.id !in serverStackIds &&
                    localStack.syncStatus != SyncStatus.PENDING_CREATE &&
                    localStack.id >= 0 // Don't delete offline-created stacks (negative IDs)
                }

                if (localStacksToDelete.isNotEmpty()) {
                    logger.d { "🗑️ Deleting ${localStacksToDelete.size} orphaned stacks for board ${boardEntity.id}" }
                    localStacksToDelete.forEach { stack ->
                        logger.d { "  🗑️ Deleting orphaned stack: ${stack.title} (id=${stack.id})" }
                        stackDao.deleteStackById(stack.id)
                    }
                }

                // Upsert stacks from server
                if (serverStacks.isNotEmpty()) {
                    logger.d { "💾 Saving ${serverStacks.size} stacks for board ${boardEntity.id}" }
                    serverStacks.forEach { stack ->
                        try {
                            upsertStack(stack.toEntity(boardEntity.id))
                            logger.d { "  ✅ Saved stack: ${stack.title} (id=${stack.id})" }
                        } catch (e: Exception) {
                            logger.e(e) { "  ❌ Failed to save stack ${stack.title}" }
                        }
                    }
                }
            }
            
            if (hasEtagToSave) saveBoardsEtag(etagToSave)
            etagToSave = null
            hasEtagToSave = false
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e("Failed to merge and save boards", e)
            Result.failure(e)
        }
    }

    private suspend fun mergeBoardsWithLocalChanges(
        localBoards: List<BoardEntity>,
        remoteBoards: List<BoardEntity>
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
                local == null && remote != null -> {
                    handleRemoteOnlyBoard(remote)?.let { merged.add(it) }
                }
                local != null && remote != null -> {
                    handleBoardInBothPlaces(local, remote)?.let { merged.add(it) }
                }
            }
        }

        logger.d { "Merged ${merged.size} boards from ${localBoards.size} local and ${remoteBoards.size} remote" }
        return merged
    }

    @OptIn(ExperimentalTime::class)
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
                val currentTime = Clock.System.now().epochSeconds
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

    private fun handleBoardInBothPlaces(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        logger.d { "Board ${local.id} exists in both local and remote" }

        return when {
            local.deletedAt > 0 && remote.deletedAt > 0 -> {
                logger.d { "Board ${local.id}: both deleted, removing from local" }
                null
            }
            local.deletedAt > 0 && remote.deletedAt == 0 -> handleLocalDeletedRemoteActive(local, remote)
            local.deletedAt == 0 && remote.deletedAt > 0 -> handleRemoteDeletedLocalActive(local, remote)
            else -> handleNormalSync(local, remote)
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

    private fun handleRemoteDeletedLocalActive(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        return if (local.syncStatus == SyncStatus.PENDING_UPDATE && local.lastModified > remote.deletedAt) {
            logger.d { "Board ${local.id}: local changes after server deletion, conflict!" }
            local.copy(
                title = "${local.title} (DELETED ON SERVER)",
                syncStatus = SyncStatus.PENDING_UPDATE
            )
        } else {
            logger.d { "Board ${local.id}: deleted on server, removing locally" }
            null
        }
    }

    private fun handleNormalSync(local: BoardEntity, remote: BoardEntity): BoardEntity {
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
                if (remote.lastModified > local.lastModified || remote.deletedAt != local.deletedAt) {
                    logger.d { "Server version newer or deletedAt changed for board ${local.id}" }
                    remote.copy(syncStatus = SyncStatus.SYNCED)
                } else {
                    logger.d { "Local version same or newer for board ${local.id}" }
                    local
                }
            }
        }
    }
    
    override suspend fun hasPendingOperations(): Boolean {
        val pendingBoardCreate = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_CREATE).isNotEmpty()
        val pendingBoardUpdate = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_UPDATE).isNotEmpty()
        val pendingBoardDelete = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_DELETE).isNotEmpty()

        val pendingLabels = labelDao.getPendingLabels().isNotEmpty()

        val hasPending = pendingBoardCreate || pendingBoardUpdate || pendingBoardDelete || pendingLabels

        if (hasPending) {
            logger.d { "⚠️ Found pending operations (boardCreate=$pendingBoardCreate, boardUpdate=$pendingBoardUpdate, boardDelete=$pendingBoardDelete, labels=$pendingLabels)" }
        }

        return hasPending
    }
    
    override fun observeBoards(account: NextcloudAccount): Flow<List<Board>> {
        return boardDao.observeBoardsWithAcl()
            .map { boardsWithAcl -> boardsWithAcl.map { it.toDomain() } }
    }
    
    override fun observeBoard(account: NextcloudAccount, boardId: Int): Flow<Board?> {
        return boardDao.observeBoardWithAcl(boardId)
            .map { it?.toDomain() }
    }
    
    override suspend fun getBoard(account: NextcloudAccount, boardId: Int): Board? {
        val board = boardDao.getBoardById(boardId) ?: return null
        val acl = aclRuleDao.getAclRulesByBoardId(boardId)
        val labels = labelDao.getVisibleLabelsByBoardId(boardId)
        return BoardWithAcl(board, acl).toDomain().copy(
            labels = labels.map { it.toDomain() }
        )
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun createBoard(account: NextcloudAccount, title: String, color: String): Result<Board> {
        return try {
            val board = deckApi.createBoard(
                title = title,
                color = color
            )
            
            val currentTime = Clock.System.now().epochSeconds
            val fixedBoard = board.toDomain().let { domainBoard ->
                if (domainBoard.lastModified <= 0) {
                    domainBoard.copy(lastModified = currentTime)
                } else {
                    domainBoard
                }
            }
            
            val pendingBoards = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_CREATE)
            pendingBoards.filter { 
                it.title == title && it.color == color 
            }.forEach { pendingBoard ->
                boardDao.deleteBoardById(pendingBoard.id)
            }
            
            val syncedEntity = fixedBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED)
            upsertBoard(syncedEntity)

            Result.success(fixedBoard)
        } catch (e: Exception) {
            try {
                val currentTime = Clock.System.now().epochSeconds
                val localBoard = Board.createLocal(title = title, color = color).copy(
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

    @OptIn(ExperimentalTime::class)
    override suspend fun refreshBoard(account: NextcloudAccount, boardId: Int): Result<Boolean> {
        val existingBoard = boardDao.getBoardById(boardId)
        val existingEtag = existingBoard?.etag

        return try {
            val boardDTO = deckApi.getBoard(
                boardId = boardId,
                ifNoneMatch = existingEtag
            )

            val currentTime = Clock.System.now().epochSeconds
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

                aclRuleDao.deleteAclRulesByBoardId(boardId)
                if (board.acl.isNotEmpty()) {
                    aclRuleDao.insertAclRules(board.acl.map { it.toEntity() })
                }

                // Save labels from response (preserve pending offline changes)
                labelDao.deleteSyncedLabelsByBoardId(boardId)
                if (board.labels.isNotEmpty()) {
                    labelDao.insertLabels(board.labels.map { it.toEntity(boardId) })
                }

                // Sync stacks: upsert from server + delete orphans
                val serverStacks = board.stacks
                val localStacks = stackDao.getStacksByBoardId(boardId)

                // Delete local stacks not present in server response (excluding pending creates)
                val serverStackIds = serverStacks.map { it.id }.toSet()
                val localStacksToDelete = localStacks.filter { localStack ->
                    localStack.id !in serverStackIds &&
                    localStack.syncStatus != SyncStatus.PENDING_CREATE &&
                    localStack.id >= 0 // Don't delete offline-created stacks (negative IDs)
                }

                localStacksToDelete.forEach { stack ->
                    logger.d { "🗑️ Deleting orphaned stack from board $boardId: ${stack.title} (id=${stack.id})" }
                    stackDao.deleteStackById(stack.id)
                }

                // Upsert stacks from server
                serverStacks.forEach { stack ->
                    upsertStack(stack.toEntity(boardId))
                }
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

    @OptIn(ExperimentalTime::class)
    override suspend fun updateBoard(account: NextcloudAccount, boardId: Int, request: UpdateBoardRequest): Result<Board> {
        return try {
            val board = deckApi.updateBoard(
                boardId = boardId,
                title = request.title,
                color = request.color,
                archived = request.archived
            )
            
            val currentTime = Clock.System.now().epochSeconds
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
            // A 403/401 is NOT being offline — the server rejected it and retrying will never work.
            // Queueing it left the board "Pending" forever, with its badge and a retry on every sync. Same
            // fix the columns already had (see `isAuthorizationFailure`), which was never applied to boards
            // or labels.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server rejects the change to board $boardId" }
                return Result.failure(e)
            }
            val existingBoard = boardDao.getBoardById(boardId)
            if (existingBoard != null) {
                val currentTime = Clock.System.now().epochSeconds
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

    @OptIn(ExperimentalTime::class)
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
            // Same as above. A delete rejected for permissions and queued is a board that disappears
            // from the screen and is never deleted on the server.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "The server rejects deleting board $boardId" }
                return Result.failure(e)
            }
            if (existingBoard != null) {
                val currentTime = Clock.System.now().epochSeconds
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

    @OptIn(ExperimentalTime::class)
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
            val currentTime = Clock.System.now().epochSeconds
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

        logger.d { "All Deck tables cleared successfully (cascade delete handled foreign keys)" }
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
    
    override suspend fun getPendingDeleteBoards(): List<Board> {
        return boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { it.toDomain() }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun replacePendingBoard(oldId: Int, newBoard: Board) {
        val syncedBoard = newBoard.toEntity().copy(syncStatus = SyncStatus.SYNCED)

        // If the server returns the SAME id, there is nothing to replace. Without this guard it went on
        // and the `deleteBoardById(oldId)` below deleted the board just re-pointed, taking all its
        // lists and cards with it by CASCADE.
        if (oldId == newBoard.id) {
            upsertBoard(syncedBoard)
            return
        }

        // The new board goes FIRST. Before, the stacks were re-pointed to a boardId that did not yet
        // exist in the boards table: an FK violation, and with it the risk that the re-pointing is not
        // applied and the stacks stay hanging from the old board, which is exactly the one deleted next.
        upsertBoard(syncedBoard)

        // Update child stacks to use new board ID BEFORE deleting old board
        // to prevent CASCADE DELETE from destroying user's offline work
        stackDao.getStacksByBoardId(oldId).forEach { stack ->
            upsertStack(stack.copy(boardId = newBoard.id))
        }

        // Now safe to delete old board (children already point to new ID)
        boardDao.deleteBoardById(oldId)
    }
    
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
        userName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            deckApi.addAcl(
                boardId = boardId,
                type = 0,
                participant = userName,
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
        // This used to call `updateBoard` with the title and color it ALREADY had, ignored
        // `newOwnerUid` and returned `success` — the UI said it went fine and nothing changed. The real
        // endpoint is a web route, `PUT /boards/{id}/transferOwner`.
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

    override suspend fun getPendingCreateBoardsCount(): Int = boardDao.getPendingCreateBoardsCount()
    override suspend fun getPendingUpdateBoardsCount(): Int = boardDao.getPendingUpdateBoardsCount()
    override suspend fun getPendingDeleteBoardsCount(): Int = boardDao.getPendingDeleteBoardsCount()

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

    override suspend fun replacePendingLabel(oldId: Int, newLabel: Label) {
        // Atomic transaction: delete old + insert new
        // First get the old label to know the boardId
        val oldLabel = labelDao.getPendingLabels().find { it.id == oldId }
        if (oldLabel != null) {
            // 1. Get existing cross-references for the old (pending) label
            val existingCrossRefs = labelDao.getCardLabelCrossRefsByLabelId(oldId)
            
            // 2. Delete the old label (Cascade will remove the cross-refs from DB)
            labelDao.deleteLabelById(oldId)
            
            // 3. Insert the new synced label
            labelDao.insertLabel(newLabel.toEntity(oldLabel.boardId).copy(syncStatus = SyncStatus.SYNCED))
            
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
    @OptIn(ExperimentalTime::class)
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
            // A 403/401 = the server says no. Queueing it leaves a label pending forever, retried on every
            // sync against a server that will never accept it.
            if (e.isAuthorizationFailure()) throw e
            logger.w(e) { "Failed to create label online, creating offline" }
            
            // Create offline label with temporary negative ID
            val currentTime = Clock.System.now().epochSeconds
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

    @OptIn(ExperimentalTime::class)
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
            if (e.isAuthorizationFailure()) throw e
            logger.w(e) { "Failed to update label online, updating locally" }

            val existingLabel = labelDao.getLabelsByBoardIdSync(boardId).find { it.id == labelId }
            if (existingLabel != null) {
                val currentTime = Clock.System.now().epochSeconds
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

    @OptIn(ExperimentalTime::class)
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
                val currentTime = Clock.System.now().epochSeconds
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
