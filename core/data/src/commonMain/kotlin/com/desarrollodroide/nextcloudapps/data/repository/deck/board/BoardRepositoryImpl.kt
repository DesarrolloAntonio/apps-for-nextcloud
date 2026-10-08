package com.desarrollodroide.nextcloudapps.data.repository.deck.board

import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Activity
import com.desarrollodroide.nextcloudapps.model.deck.Board
import com.desarrollodroide.nextcloudapps.model.deck.Label
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateBoardRequest
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.ktor.NotModifiedException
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

    /** El ETag de la última descarga de la lista, pendiente de que esa descarga llegue a Room. */
    private var etagPorGuardar: String? = null
    private var hayEtagPorGuardar = false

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
    
    // TODO: IMPLEMENT FULL SYNC OF RELATED ENTITIES
    //
    // ✅ Already implemented with details=true:
    //    - Boards (main structure)
    //    - Labels (each board's labels)
    //    - ACL (permission rules)
    //    - Stacks (columns/lists) ← CONFIRMED in source code and real response
    //    - Users (users with access)
    //    - Settings (notification settings)
    //    - ActiveSessions (active sessions)
    //
    // ❌ Pending implementation:
    //    1. Cards (cards inside stacks)
    //       - Endpoint: GET /boards/{boardId}/stacks/{stackId}/cards
    //       - Needs: CardDao, CardEntity, Card model, mappers
    //
    //    2. Assignments (user assignments to cards)
    //       - Already included in Card if we use details on cards
    //       - Needs: AssignmentDao, AssignmentEntity, Assignment model
    //
    //    3. Comments (comments on cards)
    //       - Endpoint: GET /boards/{boardId}/stacks/{stackId}/cards/{cardId}/comments
    //       - Needs: CommentDao, CommentEntity, Comment model
    //
    //    4. Attachments (files attached to cards)
    //       - Endpoint: GET /boards/{boardId}/stacks/{stackId}/cards/{cardId}/attachments
    //       - Needs: AttachmentDao, AttachmentEntity, Attachment model
    //
    // 📋 Next steps:
    //    1. Create database entities (CardEntity, AssignmentEntity, etc.)
    //    2. Create DAOs with CRUD operations
    //    3. Implement bidirectional mappers (Entity ↔ Domain)
    //    4. Add merge logic with conflict resolution
    //    5. Implement cascade delete (board → stacks → cards → comments/attachments)
    //    6. Add appropriate indexes and foreign keys
    //
    // 🔍 Note on Stacks:
    //    - Stacks ALREADY come in the GET /boards?details=true response
    //    - Each board includes a "stacks" array with all its columns
    //    - Only StackEntity, StackDao, and processing the array in mergeAndSaveBoards() remain
    
    override suspend fun fetchBoardsFromServer(account: NextcloudAccount): Result<List<Board>> {
        return try {
            val response = deckApi.getBoards(
                details = true,
                ifNoneMatch = getBoardsEtag()
            )
            // El ETag NO se guarda aquí: sólo cuando `mergeAndSaveBoards` ha metido esto en Room.
            // Guardado antes, un sync cancelado entre medias (girar la pantalla, salir) dejaba el
            // ETag nuevo con los datos viejos, y cada refresco siguiente daba 304 «using cached
            // data» para siempre (autopass 2026-10-07, medido con un tablero renombrado en la web).
            etagPorGuardar = response.etag
            hayEtagPorGuardar = true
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
            
            // DATA-28: no barrer nunca un tablero que aún tiene trabajo del usuario sin subir.
            //
            // «No está en la respuesta del servidor» no significa «lo han borrado» cuando el
            // tablero todavía no ha llegado allí: uno creado sin cobertura tiene id negativo y
            // obviamente no aparece, y uno con `PENDING_UPDATE` puede faltar por un fetch parcial o
            // un permiso. Borrarlo se llevaba por cascade sus stacks y sus cards offline — el
            // trabajo de una sesión entera sin red. El barrido solo debe tocar filas SYNCED con id
            // del servidor; lo pendiente ya lo resuelve el drenaje.
            val localById = localBoards.associateBy { it.id }
            toDelete.forEach { boardId ->
                val local = localById[boardId]
                if (boardId < 0 || (local != null && local.syncStatus != SyncStatus.SYNCED)) {
                    logger.d { "Board $boardId no está en el servidor pero tiene cambios pendientes: NO se borra" }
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

                // O5-P0-2, defensa en profundidad: AUSENCIA DE DATOS ≠ DATOS VACÍOS.
                //
                // Si este tablero no viene en el snapshot del servidor, no sabemos nada de sus
                // stacks, labels ni ACL — y antes eso se traducía en `emptyList()`, que aguas abajo
                // significa "el servidor los ha borrado": saveBoardWithDetails borra ACL y labels
                // incondicionalmente (:89, :95) y el barrido de huérfanos se llevaba todos los
                // stacks, con sus cards por cascade. Un tablero que simplemente no venía en la
                // respuesta quedaba vaciado.
                //
                // Sin información del servidor, lo único correcto es guardar el tablero y NO tocar
                // sus relaciones.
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
            
            if (hayEtagPorGuardar) saveBoardsEtag(etagPorGuardar)
            etagPorGuardar = null
            hayEtagPorGuardar = false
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
            // QA-A5-07: un 403/401 NO es estar sin red — el servidor lo ha rechazado y reintentarlo
            // no va a funcionar nunca. Encolarlo dejaba el tablero «Pending» para siempre, con su
            // insignia y su reintento en cada sync. Es el mismo arreglo que ya tenían las columnas
            // (ver `isAuthorizationFailure`), que nunca se aplicó a tableros ni a etiquetas.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "El servidor rechaza el cambio en el tablero $boardId" }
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
            // QA-A5-07: igual que arriba. Un borrado rechazado por permisos encolado es un
            // tablero que desaparece de la pantalla y nunca se borra en el servidor.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "El servidor rechaza borrar el tablero $boardId" }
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

        // DATA-10: si el servidor devuelve el MISMO id, no hay nada que reemplazar. Sin este
        // guard se seguía adelante y el `deleteBoardById(oldId)` de abajo borraba el tablero
        // recién re-apuntado, llevándose por CASCADE todas sus listas y tarjetas.
        if (oldId == newBoard.id) {
            upsertBoard(syncedBoard)
            return
        }

        // DATA-11: el tablero nuevo va PRIMERO. Antes se re-apuntaban los stacks a un boardId que
        // todavía no existía en la tabla de boards: violación de FK, y con ella el riesgo de que
        // el re-apuntado no llegue a aplicarse y los stacks se queden colgando del board viejo,
        // que es justo el que se borra a continuación.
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
            // A2: don't report success when the server rejected the change —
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
            // A2: propagate failure instead of silently reporting success.
            return@withContext Result.failure(error)
        }
        Result.success(Unit)
    }
    
    override suspend fun transferBoardOwnership(
        account: NextcloudAccount,
        boardId: Int,
        newOwnerUid: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        // A1 (resuelto 2026-09-03): esto hacía un `updateBoard` con el título y el color que YA
        // tenía, ignoraba `newOwnerUid` y devolvía `success` — la UI decía que había ido bien y no
        // cambiaba nada. El endpoint de verdad es una ruta web, `PUT /boards/{id}/transferOwner`.
        //
        // Sólo lo acepta el propietario actual (401 para el resto), y el servidor **no comprueba
        // que el destinatario exista**: por eso el uid tiene que salir siempre del ACL del tablero
        // —que es lo que hace la UI— y nunca de texto escrito a mano.
        runCatching {
            deckApi.transferBoardOwner(boardId, newOwnerUid)
        }.onFailure { error ->
            return@withContext Result.failure(error)
        }
        // El traspaso YA está hecho en el servidor y no se puede deshacer. Si el refresco de después
        // falla (un corte de red entre las dos llamadas) lo que hay es una caché vieja, no un
        // traspaso fallido: decir «ha fallado» empujaría a reintentarlo y el reintento se llevaría
        // un 401, porque el tablero ya no es tuyo.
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
            // QA-A5-07: 403/401 = el servidor dice que no. Encolarlo deja una etiqueta pendiente
            // para siempre, reintentándose en cada sync contra un servidor que nunca va a aceptarla.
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
