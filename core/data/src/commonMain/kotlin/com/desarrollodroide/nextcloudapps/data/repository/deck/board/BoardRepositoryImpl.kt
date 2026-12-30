package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.sync.BoardChange
import com.desarrollodroide.nextcloudapps.data.sync.DeckBoardsUpload
import com.desarrollodroide.nextcloudapps.data.sync.DeckLabelsUpload
import com.desarrollodroide.nextcloudapps.data.sync.RefusedChanges
import com.desarrollodroide.nextcloudapps.data.sync.RowChange
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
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
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class BoardRepositoryImpl(
    private val deckApi: DeckApi,
    private val activityApi: ActivityApi,
    private val database: DeckDatabase,
    private val settings: Settings,
    private val signOutGuard: SignOutGuard,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val transaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) },
    /** In seconds. */
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : BoardRepository {

    private val logger = Logger.withTag("BoardRepository")
    private val boardDao = database.boardDao()
    private val labelDao = database.labelDao()
    private val aclRuleDao = database.aclRuleDao()
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()
    private val uploader = DeckBoardsUpload(deckApi, this)
    private val uploadMutex = Mutex()

    /** All or nothing, and nothing if the session is over. */
    private suspend fun inTransaction(write: suspend () -> Unit) = signOutGuard.save { transaction(write) }

    override suspend fun oneUploadAtATime(block: suspend () -> Unit) = uploadMutex.withLock { block() }
    private val labelUploader = DeckLabelsUpload(deckApi, this)
    private val labelMutex = Mutex()

    override suspend fun oneLabelAtATime(block: suspend () -> Unit) = labelMutex.withLock { block() }

    /** The screen may still have the id that it had before going up. */
    private suspend fun boardNow(boardId: Int): Int =
        if (boardDao.getBoardById(boardId) != null) boardId else UploadedIds.deck(boardId)

    companion object {
        private const val KEY_BOARDS_ETAG = "deck_boards_etag"
        private val NAME_AND_COLOR = setOf("title", "color")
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
     * because they were deleted: what is created or uploaded while it travels is not in it either. And what has been
     * changed since then comes in it as it was before.
     */
    private class Before(
        val boards: Map<Int, BoardEntity>,
        val stacks: Map<Int, StackEntity>,
        val labels: Map<Int, LabelEntity>
    )

    private suspend fun asItIsNow() = Before(
        boards = boardDao.getAllBoardsSync().associateBy { it.id },
        stacks = stackDao.getAllStacks().associateBy { it.id },
        labels = labelDao.getAllLabels().associateBy { it.id }
    )

    /** Something of the answer was left out because it had been deleted here, so it has to be asked for again. */
    private var isSomethingLeftOut = false

    /** The ones of the last download of the list, until it reaches Room. */
    private var knownAtDownload: Before? = null

    /** And the session in which it was asked for. Signing out does not forget it: they may still be on their way. */
    private var downloadSession: SignOutGuard.Session? = null

    /** What was noted down of a download that has ended, or that is of nobody any more. */
    private fun forgetDownload() {
        etagToSave = null
        hasEtagToSave = false
        knownAtDownload = null
    }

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
    private suspend fun saveBoardRelations(serverBoard: Board, known: Before) {
        val boardId = serverBoard.id

        aclRuleDao.deleteAclRulesByBoardId(boardId)
        if (serverBoard.acl.isNotEmpty()) {
            aclRuleDao.insertAclRules(serverBoard.acl.map { it.toEntity() })
        }

        val labels = labelDao.getAllLabels().associateBy { it.id }
        val changedLabels = labels.values.filter { it != known.labels[it.id] }.map { it.id }
        val deletedLabels = known.labels.keys - labels.keys
        labelDao.deleteLabelsRemovedOnServer(boardId, serverBoard.labels.map { it.id } + changedLabels)
        val (left, saved) = serverBoard.labels.partition { it.id in changedLabels || it.id in deletedLabels }
        if (left.isNotEmpty()) isSomethingLeftOut = true
        labelDao.insertLabels(
            saved.filter { (labels[it.id]?.syncStatus ?: SyncStatus.SYNCED) == SyncStatus.SYNCED }
                .map { it.toEntity(boardId) }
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
        // One with the name of a list that is still waiting to be created is that list, which got there but its answer
        // did not. The queue looks for it among the ones that are not here.
        val waiting = stackDao.getStacksByBoardId(boardId)
            .filter { it.syncStatus == SyncStatus.PENDING_CREATE }.map { it.title }.toSet()
        serverBoard.stacks.forEach { stack ->
            val local = stackDao.getStackById(stack.id)
            if (local == null && stack.title in waiting) {
                isSomethingLeftOut = true
                return@forEach
            }
            // Also if it has been deleted.
            val isChangedSince = local != known.stacks[stack.id]
            if (isChangedSince) isSomethingLeftOut = true
            if (!isChangedSince && (local == null || local.syncStatus == SyncStatus.SYNCED)) {
                upsertStack(stack.toEntity(boardId))
            }
        }
    }
    
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount): Result<List<Board>> = suspendRunCatching {
        val session = signOutGuard.begin().also { downloadSession = it }
        knownAtDownload = asItIsNow()
        val response = deckApi.getBoards(details = true, ifNoneMatch = getBoardsEtag())
        session.ensureOpen()
        // The ETag is NOT saved here: only once `mergeAndSaveBoards` has put this into Room.
        // Saved earlier, a sync cancelled in between (rotating the screen, leaving) would leave the new
        // ETag with the old data, and every following refresh would be a 304 over stale boards.
        etagToSave = response.etag
        hasEtagToSave = true
        response.boards.map { it.toDomain() }
    }.onFailure {
        if (it is NotModifiedException) logger.d { "Boards not modified (304), using cached data" }
        else logger.e("Failed to fetch boards from server", it)
    }

    /**
     * Merge server boards with local data and save to database.
     * Saves boards with their ACL rules, labels, and stacks atomically.
     */
    override suspend fun mergeAndSaveBoards(serverBoards: List<Board>): Result<Unit> = suspendRunCatching {
        (downloadSession ?: signOutGuard.begin()).save {
            isSomethingLeftOut = false
            // What is written here meanwhile would be run over by what had been read before.
            inTransaction { mergeAndSave(serverBoards) }
            if (hasEtagToSave) saveBoardsEtag(etagToSave.takeIf { !isSomethingLeftOut })
            forgetDownload()
            downloadSession = null
        }
    }.onFailure { logger.e("Failed to merge and save boards", it) }

    private suspend fun mergeAndSave(serverBoards: List<Board>) {
        val remoteBoardEntities = serverBoards.map { it.toEntity() }
        val localBoards = boardDao.getAllBoardsSync()
        val known = knownAtDownload ?: asItIsNow()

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
                logger.d { "Board ${boardEntity.id} not in server snapshot: its stacks/labels/ACL are not touched" }
                upsertBoard(boardEntity)
                return@forEach
            }

            upsertBoard(boardEntity)
            saveBoardRelations(serverBoard, known)
        }
    }

    private suspend fun mergeBoardsWithLocalChanges(
        localBoards: List<BoardEntity>,
        remoteBoards: List<BoardEntity>,
        known: Before?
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
        val board = boardDao.getBoardById(boardNow(boardId)) ?: return null
        val acl = aclRuleDao.getAclRulesByBoardId(board.id)
        val labels = labelDao.getVisibleLabelsByBoardId(board.id)
        return BoardWithAcl(board, acl).toDomain().copy(
            labels = labels.map { it.toDomain() }
        )
    }
    
    override suspend fun createBoard(
        account: NextcloudAccount,
        title: String,
        color: String
    ): Result<Board> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val board = Board.createLocal(title = title, color = color).copy(id = TempIds.next(), lastModified = now())
            upsertBoard(board.toEntity().copy(syncStatus = SyncStatus.PENDING_CREATE))
            try {
                uploader.create(board.id)
            } catch (e: Exception) {
                // The server can forbid an account to create boards. That is not being offline: queued, it
                // would stay pending forever.
                if (e.isAuthorizationFailure()) {
                    logger.w(e) { "The server refuses to create the board" }
                    forgetIfEmpty(board.id)
                    throw e
                }
                logger.w(e) { "Board ${board.id} waits in the queue" }
            }
            boardDao.getBoardById(boardNow(board.id))?.toDomain() ?: board
        }
    }

    /** What has been written meanwhile to go in it is nowhere else. */
    private suspend fun forgetIfEmpty(boardId: Int) = inTransaction {
        if (stackDao.getStacksByBoardId(boardId).isEmpty()) boardDao.deleteBoardById(boardId)
    }

    override suspend fun refreshBoard(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Boolean> = signOutGuard.during {
        val id = boardNow(boardId)
        // The server does not know it yet.
        if (id < 0) return@during Result.success(false)
        val etag = boardDao.getBoardById(id)?.etag
        suspendRunCatching {
            val known = asItIsNow()
            val board = try {
                deckApi.getBoard(boardId = id, ifNoneMatch = etag).toDomain().withDate(now())
            } catch (e: NotModifiedException) {
                logger.d { "Board $id already up to date (etag=$etag)" }
                return@suspendRunCatching false
            }
            inTransaction {
                // What has been done here since the server was asked stays. So does the ETag of before: the rest of the
                // answer is stored the next time.
                if (boardDao.getBoardById(id) == known.boards[id] && known.boards[id].isUpToDate()) {
                    upsertBoard(board.toEntity().copy(syncStatus = SyncStatus.SYNCED))
                    saveBoardRelations(board, known)
                }
            }
            true
        }.onFailure { logger.e("Failed to refresh board from server", it) }
    }

    private fun BoardEntity?.isUpToDate(): Boolean =
        this == null || (syncStatus != SyncStatus.PENDING_UPDATE && syncStatus != SyncStatus.PENDING_DELETE)

    override suspend fun updateBoard(
        account: NextcloudAccount,
        boardId: Int,
        request: UpdateBoardRequest
    ): Result<Board> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val change = save(boardNow(boardId), request)
            val board = change.written
            try {
                // One that has no real id yet goes up with what it is by then.
                if (board.id > 0) uploader.change(board.id, change = change)
            } catch (e: Exception) {
                // A 403 is NOT being offline: the server rejected it and retrying will never work, so it is not
                // queued. See `isAuthorizationFailure`.
                if (e.isAuthorizationFailure()) throw e
                logger.w(e) { "The change of board ${board.id} waits in the queue" }
            }
            boardDao.getBoardById(board.id)?.toDomain() ?: board
        }
    }

    private suspend fun save(boardId: Int, request: UpdateBoardRequest): BoardChange {
        var change: BoardChange? = null
        inTransaction {
            val before = boardDao.getBoardById(boardId)?.takeIf { it.syncStatus != SyncStatus.PENDING_DELETE }
                ?: return@inTransaction
            val fields = request.touchedFields()
            // One that has not gone up yet is still a new one.
            val isNew = before.syncStatus == SyncStatus.PENDING_CREATE
            val written = before.copy(
                title = request.title ?: before.title,
                color = request.color ?: before.color,
                archived = request.archived ?: before.archived,
                pendingFields = pendingFieldsAfter(before.pendingFields, before.syncStatus, fields),
                syncStatus = if (isNew) before.syncStatus else SyncStatus.PENDING_UPDATE,
                lastModified = now()
            )
            boardDao.updateBoard(written)
            change = BoardChange(written.toDomain()) { undo(RowChange(before, written, fields)) }
        }
        return change ?: throw IllegalStateException("Board $boardId is not here")
    }

    private fun UpdateBoardRequest.touchedFields(): Set<String> = buildSet {
        if (title != null) add("title")
        if (color != null) add("color")
        if (archived != null) add("archived")
    }

    override suspend fun deleteBoard(
        account: NextcloudAccount,
        boardId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val before = markAsDeleted(boardNow(boardId))
            try {
                if (before.id > 0) uploader.delete(before.id)
            } catch (e: Exception) {
                // Queueing a delete rejected for permissions would hide a board that is never deleted.
                if (e.isAuthorizationFailure()) {
                    logger.w(e) { "The server rejects deleting board ${before.id}" }
                    undoDeletion(before)
                    throw e
                }
                logger.w(e) { "Deleting board ${before.id} waits in the queue" }
            }
        }
    }

    /** Boards that were deleted without a real id: if one is going up right now, it has to be deleted there too. */
    private val deletedOnTheWay = mutableSetOf<Int>()

    /** One that the server does not have is deleted here and that is it. The board as it was is returned. */
    private suspend fun markAsDeleted(boardId: Int): BoardEntity {
        var before: BoardEntity? = null
        inTransaction {
            before = boardDao.getBoardById(boardId)?.also {
                if (it.id < 0) {
                    deletedOnTheWay += it.id
                    boardDao.deleteBoardById(it.id)
                } else boardDao.updateBoard(
                    it.copy(syncStatus = SyncStatus.PENDING_DELETE, deletedAt = now().toInt(), lastModified = now())
                )
            }
        }
        return before ?: throw IllegalStateException("Board $boardId is not here")
    }

    /** What was changed in it may have gone up, or have been undone, while it was being deleted. */
    private suspend fun undoDeletion(before: BoardEntity) = inTransaction {
        // `getBoardById` does not give the deleted ones.
        val board = boardDao.getBoardsBySyncStatus(SyncStatus.PENDING_DELETE).find { it.id == before.id }
            ?: return@inTransaction
        val isAllWaiting = before.syncStatus == SyncStatus.PENDING_UPDATE && before.pendingFields == null
        val isWaiting = isAllWaiting || board.pendingFields.pendingFieldSet().isNotEmpty()
        boardDao.updateBoard(
            board.copy(
                syncStatus = if (isWaiting) SyncStatus.PENDING_UPDATE else SyncStatus.SYNCED,
                deletedAt = 0,
                lastModified = before.lastModified
            )
        )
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
    ): Result<Board> = suspendRunCatching {
        val session = signOutGuard.begin()
        val board = deckApi.cloneBoard(
            boardId = boardId,
            withCards = withCards,
            withAssignments = withAssignments,
            withLabels = withLabels,
            withDueDate = withDueDate,
            moveCardsToLeftStack = moveCardsToLeftStack,
            restoreArchivedCards = restoreArchivedCards
        ).toDomain().withDate(now())
        session.save { upsertBoard(board.toEntity().copy(syncStatus = SyncStatus.SYNCED)) }

        // Invalidate ETag to force full refresh on next sync
        // Without this, the server returns 304 and the cloned board disappears
        clearBoardsCache()
        board
    }

    override suspend fun clearBoardsCache() {
        saveBoardsEtag(null)
    }
    
    override suspend fun clearLocalCache() = signOutGuard.clear {
        logger.d { "Clearing all local Deck database cache" }
        UploadedIds.forget(UploadedIds.DECK)
        deletedOnTheWay.clear()
        forgetDownload()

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
        // First the id: whoever has the board open looks for it as soon as the row changes.
        if (oldId < 0) UploadedIds.record(UploadedIds.DECK, oldId, newBoard.id)
        replace(oldId, newBoard)
    }

    private suspend fun replace(oldId: Int, newBoard: Board) {
        val local = boardDao.getBoardById(oldId)
        val syncedBoard = newBoard.withDate(local?.lastModified ?: 0).toEntity().copy(syncStatus = SyncStatus.SYNCED)

        // With the SAME id there is nothing to replace, and the `deleteBoardById(oldId)` below would delete
        // the board just saved, with its lists and cards by CASCADE.
        if (oldId == newBoard.id) {
            upsertBoard(syncedBoard)
            return
        }

        if (local == null) {
            // It was deleted while it was going up. Otherwise it is that the account has left, with all that was here:
            // it would be the next one who deletes it.
            if (deletedOnTheWay.remove(oldId)) {
                upsertBoard(syncedBoard.copy(syncStatus = SyncStatus.PENDING_DELETE, deletedAt = now().toInt()))
            }
            return
        }

        // The new board goes FIRST: the stacks cannot point to a board that is not in the table yet.
        upsertBoard(syncedBoard.with(local, fields = local.fieldsChangedSince(newBoard)))

        // Update child stacks to use new board ID BEFORE deleting old board
        // to prevent CASCADE DELETE from destroying user's offline work
        stackDao.getStacksByBoardId(oldId).forEach { stack ->
            upsertStack(stack.copy(boardId = newBoard.id))
        }
        labelDao.reassignBoardId(oldId, newBoard.id)

        // Now safe to delete old board (children already point to new ID)
        boardDao.deleteBoardById(oldId)
    }

    private fun BoardEntity.fieldsChangedSince(sent: Board): Set<String> = buildSet {
        if (title != sent.title) add("title")
        if (color != sent.color) add("color")
        if (archived != sent.archived) add("archived")
    }

    /** This row with the [fields] that [local] still has to upload. */
    private fun BoardEntity.with(local: BoardEntity, fields: Set<String>): BoardEntity {
        if (fields.isEmpty()) return this
        return taking(fields, from = local)
            .copy(pendingFields = fields.joinToString(","), syncStatus = SyncStatus.PENDING_UPDATE)
    }

    /** This board with some of its fields as [from] has them. */
    private fun BoardEntity.taking(fields: Set<String>, from: BoardEntity): BoardEntity = copy(
        title = if ("title" in fields) from.title else title,
        color = if ("color" in fields) from.color else color,
        archived = if ("archived" in fields) from.archived else archived
    )

    override suspend fun boardUploaded(sent: Board, saved: Board, fields: Set<String>) = inTransaction {
        // Deleted while it was going up.
        val local = boardDao.getBoardById(sent.id)?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
            ?: return@inTransaction
        refused.forget(sent.id)
        val unsent = if (fields.isEmpty()) emptySet() else local.pendingFields.pendingFieldSet() - fields
        val synced = local.copy(
            title = saved.title, color = saved.color, archived = saved.archived,
            pendingFields = null, syncStatus = SyncStatus.SYNCED
        )
        boardDao.updateBoard(synced.with(local, fields = local.fieldsChangedSince(sent) + unsent))
    }

    private val refused = RefusedChanges<BoardEntity>(
        taking = { board, fields, from -> board.taking(fields, from) },
        changed = { one, other -> one.fieldsChangedSince(other.toDomain()) },
        waiting = { if (it.syncStatus == SyncStatus.SYNCED) emptySet() else it.pendingFields.pendingFieldSet() }
    )

    private suspend fun undo(change: RowChange<BoardEntity>) = inTransaction {
        val now = boardDao.getAllBoardsSync().find { it.id == change.written.id } ?: return@inTransaction
        val (board, left) = refused.undo(now.id, now, change)
        // Without a record of what is waiting, all of it is.
        val isDone = now.pendingFields != null && left.isEmpty()
        boardDao.updateBoard(
            board.copy(
                pendingFields = left.joinToString(",").takeIf { left.isNotEmpty() },
                syncStatus = if (isDone && now.syncStatus == SyncStatus.PENDING_UPDATE) SyncStatus.SYNCED
                    else now.syncStatus,
                lastModified = if (isDone) change.before.lastModified else now.lastModified
            )
        )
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
    ): Result<Unit> = changeSharing(boardId) {
        deckApi.addAcl(
            boardId = boardId,
            type = if (participant.isGroup) AclRule.TYPE_GROUP else AclRule.TYPE_USER,
            participant = participant.username,
            permissionEdit = true,
            permissionShare = false,
            permissionManage = false
        )
    }

    override suspend fun removeUserFromBoard(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int
    ): Result<Unit> = changeSharing(boardId) { deckApi.deleteAcl(boardId = boardId, aclId = aclId) }

    override suspend fun updateBoardPermissions(
        account: NextcloudAccount,
        boardId: Int,
        aclId: Int,
        canEdit: Boolean,
        canShare: Boolean,
        canManage: Boolean
    ): Result<Unit> = changeSharing(boardId) {
        deckApi.updateAcl(
            boardId = boardId,
            aclId = aclId,
            permissionEdit = canEdit,
            permissionShare = canShare,
            permissionManage = canManage
        )
    }

    /** Who can see a board is only changed with a connection: nothing of it waits in the queue. */
    private suspend fun changeSharing(boardId: Int, change: suspend () -> Unit): Result<Unit> = suspendRunCatching {
        change()
        // Invalidate ETag so next refresh fetches fresh data
        boardDao.clearBoardEtag(boardId)
    }

    override suspend fun transferBoardOwnership(
        account: NextcloudAccount,
        boardId: Int,
        newOwnerUid: String
    ): Result<Unit> = suspendRunCatching {
        // The endpoint is a web route, `PUT /boards/{id}/transferOwner`, not part of the REST API.
        //
        // Only the current owner can use it (401 for everyone else), and the server **does not check
        // that the recipient exists**: so the uid must always come from the board's ACL —which is what
        // the UI does— and never from hand-typed text.
        deckApi.transferBoardOwner(boardId, newOwnerUid)
        // The transfer is ALREADY done on the server and cannot be undone. If the refresh afterwards
        // fails (a network cut between the two calls) what you have is a stale cache, not a failed
        // transfer: saying "it failed" would push the user to retry and the retry would get a 401,
        // because the board is no longer yours.
        refreshBoard(account, boardId)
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
        val oldLabel = labelDao.getPendingLabels().find { it.id == oldId } ?: return@inTransaction
        val synced = newLabel.toEntity(oldLabel.boardId).copy(syncStatus = SyncStatus.SYNCED)
        if (oldId == newLabel.id) return@inTransaction labelDao.insertLabel(synced)

        // The new one goes FIRST: the cards cannot point to a label that is not in the table yet. If it is already
        // here, it stays with the cards that have it.
        labelDao.insertLabelIfNotExists(synced)
        labelDao.getCardLabelCrossRefsByLabelId(oldId).forEach { crossRef ->
            labelDao.insertCardLabelCrossRef(crossRef.copy(labelId = newLabel.id))
        }
        // Cascade will remove the ones that point to it.
        labelDao.deleteLabelById(oldId)
    }

    override suspend fun labelUploaded(sent: Label, saved: Label) {
        inTransaction {
            // First the id: whoever has the board open looks for it as soon as the row changes.
            if (sent.id < 0) UploadedIds.record(UploadedIds.DECK, sent.id, saved.id)
            refusedLabels.forget(sent.id)
            val local = labelDao.getLabelById(sent.id)
            when {
                local?.syncStatus == SyncStatus.PENDING_DELETE -> return@inTransaction
                // Deleted while it was going up.
                local == null -> if (saved.id != sent.id) {
                    labelDao.insertLabel(saved.toEntity(sent.boardId).copy(syncStatus = SyncStatus.PENDING_DELETE))
                }
                else -> {
                    replacePendingLabel(sent.id, saved)
                    // Changed while it was going up.
                    if (local.title != sent.title || local.color != sent.color) {
                        val changed = local.copy(id = saved.id, syncStatus = SyncStatus.PENDING_UPDATE)
                        labelDao.insertLabel(changed)
                    }
                }
            }
            // The ETag of the board is of before the change.
            boardDao.clearBoardEtag(sent.boardId)
        }
    }

    override suspend fun takeLabelOfServer(sent: Label, server: Label) = inTransaction {
        val now = labelDao.getLabelById(sent.id)?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
        if (now?.title == sent.title && now.color == sent.color) replacePendingLabel(sent.id, server)
    }

    /** The name and the color go up together, so they are only one thing. */
    private val refusedLabels = RefusedChanges<LabelEntity>(
        taking = { label, fields, from ->
            if (fields.isEmpty()) label else label.copy(title = from.title, color = from.color)
        },
        changed = { one, other ->
            if (one.title == other.title && one.color == other.color) emptySet() else NAME_AND_COLOR
        },
        waiting = { if (it.syncStatus == SyncStatus.PENDING_UPDATE) NAME_AND_COLOR else emptySet() }
    )

    private suspend fun undoLabel(change: RowChange<LabelEntity>) = inTransaction {
        val now = labelDao.getLabelById(change.written.id) ?: return@inTransaction
        val (label, left) = refusedLabels.undo(now.id, now, change)
        val isDone = left.isEmpty() && now.syncStatus == SyncStatus.PENDING_UPDATE
        labelDao.insertLabel(if (isDone) label.copy(syncStatus = SyncStatus.SYNCED) else label)
    }

    override suspend fun markLabelAsSynced(labelId: Int) {
        labelDao.updateSyncStatus(labelId, SyncStatus.SYNCED)
    }

    /** With its relations, which hang from it with CASCADE. */
    override suspend fun deletePendingLabel(labelId: Int) = labelDao.deleteLabelById(labelId)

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
    ): Result<Label> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val label = Label(
                id = TempIds.next(), title = title, color = color, boardId = boardNow(boardId), lastModified = now()
            )
            labelDao.insertLabel(label.toEntity(label.boardId).copy(syncStatus = SyncStatus.PENDING_CREATE))
            try {
                if (label.boardId > 0) labelUploader.create(label.id)
            } catch (e: Exception) {
                // The server says no, also to a name that the board already has: queued, it would be retried forever.
                if (e.isServerRejection()) {
                    labelDao.deleteLabelById(label.id)
                    throw e
                }
                logger.w(e) { "Label ${label.id} waits in the queue" }
            }
            labelDao.getLabelById(labelNow(label.id))?.toDomain() ?: label
        }
    }

    override suspend fun updateLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int,
        title: String,
        color: String
    ): Result<Label> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val id = labelNow(labelId)
            var change: RowChange<LabelEntity>? = null
            inTransaction {
                val before = labelDao.getLabelById(id)?.takeIf { it.syncStatus != SyncStatus.PENDING_DELETE }
                    ?: return@inTransaction
                // One that has not gone up yet is still a new one.
                val isNew = before.syncStatus == SyncStatus.PENDING_CREATE
                val written = before.copy(
                    title = title, color = color, lastModified = now(),
                    syncStatus = if (isNew) before.syncStatus else SyncStatus.PENDING_UPDATE
                )
                labelDao.insertLabel(written)
                change = RowChange(before, written, NAME_AND_COLOR)
            }
            val done = change ?: throw IllegalStateException("Label $id is not here")
            if (id > 0 && done.written.boardId > 0) {
                val refusal = labelOrLater(id) { labelUploader.change(id) { undoLabel(done) } }
                if (refusal != null) throw refusal
            }
            (labelDao.getLabelById(id) ?: done.written).toDomain()
        }
    }

    override suspend fun deleteLabel(
        account: NextcloudAccount,
        boardId: Int,
        labelId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val id = labelNow(labelId)
            var before: LabelEntity? = null
            inTransaction {
                before = labelDao.getLabelById(id)?.also {
                    // The server does not have it.
                    if (it.id < 0) labelDao.deleteLabelById(it.id)
                    else labelDao.insertLabel(it.copy(syncStatus = SyncStatus.PENDING_DELETE, lastModified = now()))
                }
            }
            val label = before ?: throw IllegalStateException("Label $id is not here")
            val refusal = if (id > 0) labelOrLater(id) { labelUploader.delete(id) } else null
            if (refusal != null) {
                // What was changed in it before is still waiting.
                labelDao.updateSyncStatus(id, label.syncStatus)
                throw refusal
            }
            boardDao.clearBoardEtag(label.boardId)
        }
    }

    /** @return why the server refuses it. Without an answer it stays in the queue. */
    private suspend fun labelOrLater(labelId: Int, upload: suspend () -> HttpException?): HttpException? = try {
        upload()
    } catch (e: Exception) {
        logger.w(e) { "Label $labelId waits in the queue" }
        null
    }

    private suspend fun labelNow(labelId: Int): Int =
        if (labelDao.getLabelById(labelId) != null) labelId else UploadedIds.deck(labelId)

    // Activity operations
    override suspend fun getBoardActivity(boardId: Int): Result<List<Activity>> =
        suspendRunCatching { activityApi.getBoardActivity(boardId).map { it.toDomain() } }

    override suspend fun getCardActivity(cardId: Int): Result<List<Activity>> {
        val card = UploadedIds.deck(cardId)
        // The server does not know it yet.
        if (card < 0) return Result.success(emptyList())
        return suspendRunCatching { activityApi.getCardActivity(card).map { it.toDomain() } }
    }
}
