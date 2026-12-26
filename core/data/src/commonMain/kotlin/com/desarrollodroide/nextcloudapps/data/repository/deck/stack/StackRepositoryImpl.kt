package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.data.sync.hasSomethingToUpload
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldSet
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldsAfter
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.ktor.isAuthorizationFailure
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.mappers.toDomain
import com.desarrollodroide.nextcloudapps.data.database.mappers.toEntity
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.Stack
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.model.deck.UpdateStackRequest
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.mapper.toDomain
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.desarrollodroide.nextcloudapps.model.NotModifiedException
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class StackRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase,
    private val settings: Settings,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) }
) : StackRepository {

    private val logger = Logger.withTag("StackRepository")
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()

    /**
     * Upsert a stack without triggering CASCADE deletes.
     * Uses IGNORE + UPDATE instead of REPLACE to preserve foreign key relations
     * (cards, and subsequently attachments/comments that cascade from cards).
     */
    private suspend fun upsertStack(stack: StackEntity) {
        val insertResult = stackDao.insertStackIfNotExists(stack)
        if (insertResult == -1L) {
            // Stack already exists, update it (preserves cards/attachments/comments)
            stackDao.updateStack(stack)
        }
    }

    override suspend fun getStacks(
        account: NextcloudAccount,
        boardId: Int
    ): Result<List<Stack>> {
        return try {
            // Read before asking: what is created while the answer travels is not in it, and it has not been deleted.
            val known = localIdsOf(boardId)
            val response = deckApi.getStacks(
                boardId = boardId,
                ifNoneMatch = getStacksEtag(boardId)
            )
            val isAllSaved = saveStacksToDatabase(response.stacks, boardId, known)
            // After saving, never before: with the ETag stored and the write failed, the server would
            // answer 304 from then on and the board would stay stale. The same if something was left out.
            saveStacksEtag(boardId, response.etag.takeIf { isAllSaved })
            markDownloaded(boardId)

            val savedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
            Result.success(savedStacks)
        } catch (e: NotModifiedException) {
            logger.d { "Stacks for board $boardId already up to date" }
            markDownloaded(boardId)
            val cachedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
            Result.success(cachedStacks)
        } catch (e: Exception) {
            logger.e(e) { "Failed to get stacks from API, trying cache" }

            try {
                val cachedStacks = stackDao.getStacksByBoardId(boardId).map { it.toDomain() }
                // The LISTS arrive with the board list (`details=true`), without cards, so having lists in Room
                // does not mean that the board has been downloaded. The cache is only valid if it has been, or
                // if it already has cards; otherwise its lists would look empty.
                val wasDownloaded = settings.hasKey(downloadedKey(boardId)) || hasLocalCards(boardId)
                if (cachedStacks.isNotEmpty() && wasDownloaded) {
                    Result.success(cachedStacks)
                } else {
                    Result.failure(NotPossibleException(UiMessage.BOARD_NOT_DOWNLOADED))
                }
            } catch (dbError: Exception) {
                logger.e(dbError) { "Failed to get stacks from cache" }
                Result.failure(e)
            }
        }
    }
    
    override fun observeStacks(boardId: Int): Flow<List<Stack>> {
        return combine(
            stackDao.observeStacksByBoardId(boardId),
            cardDao.observeCardsByBoardId(boardId),
            database.attachmentDao().observeAttachmentsByBoardId(boardId),
            labelDao.observeCardLabelCrossRefs(),
            database.assignedUserDao().observeAssignedUsersByBoardId(boardId)
        ) { stackEntities, allCards, allAttachments, _, _ ->
            logger.d { "📊 observeStacks combine triggered - ${stackEntities.size} stacks, ${allCards.size} cards, ${allAttachments.size} attachments in DB" }
            val result = stackEntities.map { stackEntity ->
                val cardEntities = cardDao.getVisibleCardsByStackId(stackEntity.id)
                val cards = cardEntities.map { cardEntity ->
                    // getVisible*: a label removed offline stays in the table so the DELETE can be
                    // sent, but it is not drawn.
                    val labels = labelDao.getVisibleLabelsForCard(cardEntity.id).map { it.toDomain() }
                    // Use getVisibleAssignedUsersForCard to exclude PENDING_DELETE users
                    val assignedUsers = database.assignedUserDao()
                        .getVisibleAssignedUsersForCard(cardEntity.id)
                        .map { it.toDomain() }
                    val attachments = database.attachmentDao()
                        .getAttachmentsForCard(cardEntity.id)
                        .map { it.toDomain() }

                    if (cardEntity.attachmentCount > 0) {
                        logger.d { "📎 Card ${cardEntity.id} (${cardEntity.title}): attachmentCount=${cardEntity.attachmentCount}, loaded=${attachments.size}" }
                    }

                    cardEntity.toDomain().copy(
                        labels = labels.takeIf { it.isNotEmpty() },
                        assignedUsers = assignedUsers.takeIf { it.isNotEmpty() },
                        attachments = attachments.takeIf { it.isNotEmpty() }
                    )
                }
                stackEntity.toDomain().copy(cards = cards)
            }
            logger.d { "📊 observeStacks returning ${result.size} stacks with total ${result.sumOf { it.cards.size }} cards" }
            result
        }
        .distinctUntilChanged()
    }

    override suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) {
        // In one transaction: Room notifies observers once, with the order already complete.
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction { applyLocalOrderInTransaction(boardId, orderedStackIds) }
        }
    }

    /** The body of [applyLocalOrder], outside the transaction so it can be tested. */
    internal suspend fun applyLocalOrderInTransaction(boardId: Int, orderedStackIds: List<Int>) {
        val position = orderedStackIds.withIndex().associate { (index, id) -> id to index }
        stackDao.getStacksByBoardId(boardId).forEach { stack ->
            val newOrder = position[stack.id] ?: return@forEach
            if (stack.order != newOrder) stackDao.updateStack(stack.copy(order = newOrder))
        }
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack> {
        return try {
            // The server does not know the board yet, and it would answer the same 403 as to someone without
            // permission.
            if (boardId < 0) throw IllegalStateException("Board $boardId isn't on the server yet")
            val stack = deckApi.createStack(
                boardId = boardId,
                title = title,
                order = order
            )
            
            val syncedEntity = stack.toDomain().toEntity(boardId).copy(
                syncStatus = SyncStatus.SYNCED
            )
            upsertStack(syncedEntity)

            Result.success(stack.toDomain())
        } catch (e: Exception) {
            // A 403 is NOT being offline: queued, it would stay pending forever. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Cannot create the column: the server rejected it (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to create stack online, creating offline" }
            try {
                val currentTime = Clock.System.now().epochSeconds
                // Behind the last one on the board: the use case sends 999 by default, so two columns created
                // offline in a row would tie. The server assigns its own order when they are uploaded.
                val lastOrder = stackDao.getStacksByBoardId(boardId).maxOfOrNull { it.order }
                val localOrder = if (lastOrder != null && lastOrder >= order) lastOrder + 1 else order
                val localStack = Stack(
                    id = TempIds.next(),
                    boardId = boardId,
                    title = title,
                    order = localOrder,
                    etag = null,
                    lastModified = currentTime,
                    deletedAt = 0,
                    cards = emptyList()
                )

                val localEntity = localStack.toEntity(boardId).copy(
                    syncStatus = SyncStatus.PENDING_CREATE
                )

                upsertStack(localEntity)
                Result.success(localStack)
            } catch (dbError: Exception) {
                logger.e(dbError) { "Failed to create stack offline" }
                Result.failure(e)
            }
        }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest,
        onServer: Stack?
    ): Result<Stack> {
        return try {
            // See `updateBoard`: the server wants the whole list, and what is not being changed goes as it has it now.
            // One created offline is not there, and waits like without a connection.
            val current = onServer ?: readServerStacks(boardId).firstOrNull { it.id == stackId }
                ?: throw IllegalStateException("List $stackId is not on the server")
            val stack = deckApi.updateStack(
                boardId = boardId,
                stackId = stackId,
                title = request.title ?: current.title,
                order = request.order ?: current.order
            )

            val syncedEntity = stack.toDomain().toEntity(boardId).copy(
                syncStatus = SyncStatus.SYNCED
            )
            upsertStack(syncedEntity)

            Result.success(stack.toDomain())
        } catch (e: Exception) {
            // A 403 is NOT being offline: queued, it would stay pending forever. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Cannot rename the column: the server rejected it (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to update stack online, updating offline" }
            val existingStack = stackDao.getStackById(stackId)
            if (existingStack != null) {
                val currentTime = Clock.System.now().epochSeconds
                // Preserve PENDING_CREATE status if the stack was created offline
                val newSyncStatus = if (existingStack.syncStatus == SyncStatus.PENDING_CREATE) {
                    SyncStatus.PENDING_CREATE
                } else {
                    SyncStatus.PENDING_UPDATE
                }
                val updatedStack = existingStack.copy(
                    title = request.title ?: existingStack.title,
                    order = request.order ?: existingStack.order,
                    pendingFields = pendingFieldsAfter(
                        existingStack.pendingFields,
                        existingStack.syncStatus,
                        fields = buildSet {
                            if (request.title != null) add("title")
                            if (request.order != null) add("order")
                        }
                    ),
                    syncStatus = newSyncStatus,
                    lastModified = currentTime
                )
                upsertStack(updatedStack)
                Result.success(updatedStack.toDomain())
            } else {
                Result.failure(e)
            }
        }
    }
    
    @OptIn(ExperimentalTime::class)
    override suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit> {
        return try {
            // Somebody may have moved to another list a card that was deleted in this one, so the card goes first.
            if (cardDao.getCardsByStackId(stackId).any { it.syncStatus == SyncStatus.PENDING_DELETE }) {
                throw IllegalStateException("List $stackId has cards that are waiting to be deleted")
            }
            deckApi.deleteStack(
                boardId = boardId,
                stackId = stackId
            )
            stackDao.deleteStackById(stackId)
            Result.success(Unit)
        } catch (e: Exception) {
            // A 403 is NOT being offline: queued, it would stay pending forever. See `isAuthorizationFailure`.
            if (e.isAuthorizationFailure()) {
                logger.w(e) { "Cannot delete the column: the server rejected it (${(e as HttpException).statusCode})" }
                return Result.failure(e)
            }
            logger.e(e) { "Failed to delete stack online, marking for deletion" }
            val existingStack = stackDao.getStackById(stackId)
            if (existingStack != null) {
                val currentTime = Clock.System.now().epochSeconds
                val deletedStack = existingStack.copy(
                    syncStatus = SyncStatus.PENDING_DELETE,
                    deletedAt = currentTime.toInt(),
                    lastModified = currentTime
                )
                upsertStack(deletedStack)
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }
    
    /** The lists and cards of a board that were on the device at a given moment. */
    internal class LocalIds(val stacks: Set<Int>, val cards: Set<Int>)

    internal suspend fun localIdsOf(boardId: Int): LocalIds {
        val stacks = stackDao.getStacksByBoardId(boardId).map { it.id }
        return LocalIds(
            stacks = stacks.toSet(),
            cards = stacks.flatMap { cardDao.getCardsByStackId(it) }.map { it.id }.toSet()
        )
    }

    private suspend fun saveStacksToDatabase(
        stacks: List<StackDTO>,
        boardId: Int,
        known: LocalIds
    ): Boolean {
        // A single transaction: it prevents multiple Flow emissions and improves performance.
        var isAllSaved = false
        inTransaction { isAllSaved = saveStacksInTransaction(stacks, boardId, known) }
        logger.d { "✅ Saved ${stacks.size} stacks with cards in single transaction" }
        return isAllSaved
    }

    /**
     * The body of [saveStacksToDatabase], outside the transaction so it can be tested:
     * `useWriterConnection` needs Room's real connection manager, which a fake database does not have.
     *
     * @param known what was on the device when the server was asked. Only that can be missing because it was deleted.
     * @return `false` if something of the answer was left out, so it has to be asked for again.
     */
    internal suspend fun saveStacksInTransaction(answer: List<StackDTO>, boardId: Int, known: LocalIds): Boolean {
        var isAllSaved = true
        // One with the name of a list that is still waiting to be created is that list, which got there but its answer
        // did not. The queue looks for it among the ones that are not here.
        val waitingLists = stackDao.getStacksByBoardId(boardId)
            .filter { it.syncStatus == SyncStatus.PENDING_CREATE }.map { it.title }.toSet()
        val stacks = answer.filterNot {
            // One that was here when the server was asked has been deleted here since then.
            stackDao.getStackById(it.id) == null && (it.id in known.stacks || it.title in waitingLists)
        }
        if (stacks.size < answer.size) isAllSaved = false
        val serverStackIds = stacks.map { it.id }.toSet()
        stackDao.getStacksByBoardId(boardId)
            // Never the ones created offline: the server cannot know them yet.
            .filter {
                it.id !in serverStackIds && it.id in known.stacks &&
                    it.id >= 0 && it.syncStatus != SyncStatus.PENDING_CREATE && !cardDao.hasSomethingToUpload(it.id)
            }
            .forEach { stack ->
                logger.d { "🗑️ Deleting orphaned stack: ${stack.title} (id=${stack.id})" }
                stackDao.deleteStackById(stack.id)
            }

        stacks.forEach { stackDto ->
            // A list renamed, moved or deleted offline keeps its local row until the queue uploads it:
            // the server copy would erase the change and the mark that says it is pending.
            val local = stackDao.getStackById(stackDto.id)
            if (local == null || local.syncStatus == SyncStatus.SYNCED) {
                upsertStack(stackDto.toDomain().toEntity(boardId))
            }
        }
        val waiting = stackDao.getStacksByBoardId(boardId).flatMap { cardDao.getCardsByStackId(it.id) }
            .filter { it.syncStatus == SyncStatus.PENDING_CREATE || it.syncStatus == SyncStatus.PENDING_CLONE }
        val cardsThere = stacks.flatMap { it.cards.orEmpty() }.associateBy { it.id }
        val sourceOf = database.pendingCloneOpDao().getAll().associate { it.tempCardId to cardsThere[it.sourceCardId] }

        // All the cards are saved before cleaning up any stack, so a card moved on the server already
        // points at its new stack. Otherwise it would look deleted in the old one, and deleting it would
        // take its comments with it by CASCADE.
        stacks.forEach { stackDto ->
            stackDto.cards?.let { cards ->
                // One that says the same as a card that is still waiting to be created is that card, which got there
                // but its answer did not. The queue looks for it among the ones that are not here.
                val new = cards.map { it.toDomain() }.filterNot { card ->
                    // A copy says what its card says there, which may not be how it is seen here.
                    fun isTheSame(title: String, text: String?) =
                        card.title == title && card.description.orEmpty() == text.orEmpty()
                    // And one that was here when the server was asked has been deleted here since then.
                    cardDao.getCardById(card.id) == null && (card.id in known.cards || waiting.any { mine ->
                        mine.stackId == card.stackId && (isTheSame(mine.title, mine.description) ||
                            sourceOf[mine.id]?.let { isTheSame(it.title, it.description) } == true)
                    })
                }
                if (new.size < cards.size) isAllSaved = false
                saveCardsWithRelationsInTransaction(new, boardId)
            }
        }

        stacks.forEach { stackDto ->
            val remoteCardIds = stackDto.cards?.map { it.id }?.toSet() ?: emptySet()
            cardDao.getCardsByStackId(stackDto.id)
                .filter {
                    // Pending and local-only cards are not on the server yet, and archived ones are not
                    // returned by `/stacks`, so their absence does not mean they were deleted.
                    it.id !in remoteCardIds && it.id in known.cards &&
                        it.syncStatus == SyncStatus.SYNCED && it.id > 0 && !it.archived && !hasSomethingWaiting(it.id)
                }
                .forEach { card ->
                    logger.d { "🗑️ Removing card ${card.id} (${card.title}) from stack ${stackDto.id} - deleted on server" }
                    cardDao.deleteCardById(card.id)
                }
        }
        return isAllSaved
    }

    /** It may have been archived and not deleted, and then what is waiting in it can still go up. */
    private suspend fun hasSomethingWaiting(cardId: Int): Boolean =
        database.commentDao().getPendingComments().any { it.cardId == cardId } ||
            listOf(SyncStatus.PENDING_CREATE, SyncStatus.PENDING_DELETE).any { status ->
                database.assignedUserDao().getAssignedUsersBySyncStatus(status).any { it.cardId == cardId } ||
                    labelDao.getCardLabelsBySyncStatus(status).any { it.cardId == cardId }
            }

    private suspend fun saveCardsWithRelationsInTransaction(cards: List<Card>, boardId: Int) {
        val assignedUserDao = database.assignedUserDao()

        cards.forEach { card ->
            try {
                // Use IGNORE + UPDATE instead of REPLACE to preserve foreign key relations
                // (attachments, comments, etc. that have CASCADE delete on CardEntity)
                val insertResult = cardDao.insertCardIfNotExists(card.toEntity())
                if (insertResult == -1L) {
                    // `Card.toEntity()` writes syncStatus = SYNCED, so overwriting a row with a pending
                    // offline edit would erase it from the screen and lose the state the sync needs to
                    // upload it. With PENDING_DELETE, the deleted card would come back.
                    val existing = cardDao.getCardById(card.id)
                    if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
                        logger.d {
                            "⏭️ Card ${card.id} has local changes (${existing.syncStatus}); " +
                                "not overwriting with the server version"
                        }
                    } else {
                        // Card already exists, update it (preserves attachments/comments)
                        cardDao.updateCard(card.toEntity())
                        // The answer only says how many attachments there are, and one replaced by another looks the
                        // same. Without the old ones, they are asked for again.
                        if (existing != null && existing.lastModified != card.lastModified) {
                            database.attachmentDao().deleteAttachmentsForCard(card.id)
                        }
                    }
                }
                // Prune the ones the server no longer has, leaving what is queued — same as the
                // assignments below.
                labelDao.deleteSyncedCardLabelsForCard(card.id)

                card.labels?.forEach { label ->
                    try {
                        // Use IGNORE to avoid CASCADE deletes when label already exists
                        labelDao.insertLabelIfNotExists(label.toEntity(boardId))
                        labelDao.insertCardLabelCrossRefIfAbsent(
                            CardLabelCrossRef(
                                cardId = card.id,
                                labelId = label.id
                            )
                        )
                    } catch (e: Exception) {
                        logger.e(e) { "❌ Failed to insert label ${label.id} (${label.title}) for card ${card.id}" }
                    }
                }

                // Prune assignments removed on the server: drop the SYNCED rows and
                // re-insert the server's current list below; PENDING_* rows survive
                // (mirrors the labels delete+reinsert above).
                assignedUserDao.deleteSyncedAssignedUsersForCard(card.id)

                card.assignedUsers?.forEach { assignedUser ->
                    try {
                        // Somebody taken off the card here is still on it there until the queue goes up.
                        val uid = assignedUser.participant.uid
                        val waiting = assignedUserDao.getAssignedUserByCardAndUser(card.id, uid)
                        if (waiting?.syncStatus != SyncStatus.PENDING_DELETE) {
                            assignedUserDao.insertAssignedUser(assignedUser.toEntity())
                        }
                    } catch (e: Exception) {
                        logger.w(e) { "Failed to insert assigned user" }
                    }
                }
            } catch (e: Exception) {
                logger.e(e) { "Failed to save card ${card.title}" }
            }
        }
    }

    private fun getStacksEtagKey(boardId: Int) = "deck_stacks_etag_$boardId"

    private fun getStacksEtag(boardId: Int): String? =
        settings.getStringOrNull(getStacksEtagKey(boardId))

    private fun saveStacksEtag(boardId: Int, etag: String?) {
        val key = getStacksEtagKey(boardId)
        if (etag.isNullOrBlank()) {
            settings.remove(key)
        } else {
            settings[key] = etag
        }
    }

    override suspend fun getPendingCreateStacks(boardId: Int): List<Stack> {
        return getPendingStacks(boardId, SyncStatus.PENDING_CREATE)
    }

    private suspend fun readServerStacks(boardId: Int): List<Stack> =
        deckApi.getStacks(boardId = boardId, ifNoneMatch = null).stacks.map { it.toDomain() }

    override suspend fun getServerStacks(boardId: Int): Result<List<Stack>> = try {
        Result.success(readServerStacks(boardId))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.w(e) { "Could not read the lists of board $boardId" }
        Result.failure(e)
    }

    override suspend fun getPendingUpdateFields(stackId: Int): Set<String> =
        stackDao.getStackById(stackId)?.pendingFields.pendingFieldSet()

    override suspend fun getPendingUpdateStacks(boardId: Int): List<Stack> {
        return getPendingStacks(boardId, SyncStatus.PENDING_UPDATE)
    }

    override suspend fun getPendingDeleteStacks(boardId: Int): List<Stack> {
        return getPendingStacks(boardId, SyncStatus.PENDING_DELETE)
    }

    override fun observePendingCreateStacks(boardId: Int): Flow<List<Stack>> {
        return observePendingStacks(boardId, SyncStatus.PENDING_CREATE)
    }

    override fun observePendingUpdateStacks(boardId: Int): Flow<List<Stack>> {
        return observePendingStacks(boardId, SyncStatus.PENDING_UPDATE)
    }

    override fun observePendingDeleteStacks(boardId: Int): Flow<List<Stack>> {
        return observePendingStacks(boardId, SyncStatus.PENDING_DELETE)
    }

    private suspend fun getPendingStacks(boardId: Int, status: SyncStatus): List<Stack> {
        return stackDao.getStacksBySyncStatus(status)
            .filter { it.boardId == boardId }
            .map { it.toDomain() }
    }

    private fun observePendingStacks(boardId: Int, status: SyncStatus): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(status)
            .map { stacks ->
                stacks.filter { it.boardId == boardId }.map { it.toDomain() }
            }
    }

    override suspend fun markStackAsSynced(stackId: Int) {
        stackDao.updateSyncStatus(stackId, SyncStatus.SYNCED)
    }

    override suspend fun discardPendingStackUpdate(stackId: Int) {
        stackDao.discardLocalUpdate(stackId)
    }

    override suspend fun undoPendingStackDelete(stackId: Int) {
        stackDao.undoLocalDelete(stackId)
    }

    /** All or nothing: with both lists here, the temporary one would go up again as another list. */
    override suspend fun replacePendingStack(oldId: Int, newStack: Stack) = inTransaction {
        val syncedStack = newStack.toEntity(newStack.boardId).copy(syncStatus = SyncStatus.SYNCED)

        // Same id = nothing to replace. Without the guard, the deleteStackById below would delete the
        // stack just re-pointed and take its cards with it by CASCADE.
        if (oldId == newStack.id) {
            upsertStack(syncedStack)
            return@inTransaction
        }

        // The new list goes FIRST: the cards cannot point to a stack that is not in the table yet.
        upsertStack(syncedStack)

        cardDao.getCardsByStackId(oldId).forEach { card ->
            // Use updateCard to preserve foreign key relations (attachments, comments)
            cardDao.updateCard(card.copy(stackId = newStack.id))
        }

        stackDao.deleteStackById(oldId)
    }

    override suspend fun getLocalStack(stackId: Int): Stack? = stackDao.getStackById(stackId)?.toDomain()

    override suspend fun bringBackStack(oldId: Int, newStack: Stack) {
        cardDao.getCardsByStackId(oldId)
            // One with something waiting may have been moved elsewhere by somebody, and it can still go up.
            .filter { it.syncStatus == SyncStatus.SYNCED && !hasSomethingWaiting(it.id) }
            .forEach { cardDao.deleteCardById(it.id) }
        replacePendingStack(oldId, newStack)
    }

    override suspend fun deletePendingStack(stackId: Int) {
        stackDao.deleteStackById(stackId)
    }

    override suspend fun clearStacksCache(boardId: Int) {
        logger.d { "🧹 Clearing stacks ETag cache for board $boardId" }
        saveStacksEtag(boardId, null)
    }

    private fun downloadedKey(boardId: Int) = "deck_stacks_loaded_$boardId"

    private fun markDownloaded(boardId: Int) {
        settings[downloadedKey(boardId)] = true
    }

    override suspend fun clearAllStacksEtags() {
        // Swept by prefix because there is one key per board and, when this is called from logout, the
        // boards table is already empty: there is nowhere left to get the ids from.
        val prefix = getStacksEtagKey(0).removeSuffix("0")
        val stale = settings.keys.filter { it.startsWith(prefix) }
        stale.forEach { settings.remove(it) }
        // Also the "downloaded" marks: they belong to the account that is leaving.
        settings.keys.filter { it.startsWith("deck_stacks_loaded_") }.forEach { settings.remove(it) }
        logger.d { "🧹 Cleared ${stale.size} per-board stacks ETag(s)" }
    }

    override suspend fun fetchArchivedCards(boardId: Int): Result<Unit> {
        return try {
            val archivedStacks = deckApi.getArchivedStacks(boardId)
            logger.d { "📦 Fetched ${archivedStacks.size} archived stacks for board $boardId" }

            // Collect all archived card IDs from server
            val remoteArchivedCardIds = archivedStacks
                .flatMap { it.cards }
                .map { it.id }
                .toSet()

            database.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    archivedStacks.forEach { stackDto ->
                        // Ensure the stack exists in DB (it should, since archived cards
                        // belong to existing stacks)
                        val stackEntity = stackDto.toDomain().toEntity(boardId)
                        val existingStack = stackDao.getStackById(stackEntity.id)
                        if (existingStack == null) {
                            upsertStack(stackEntity)
                        }

                        // Save archived cards with their relations
                        saveCardsWithRelationsInTransaction(
                            stackDto.cards.map { it.toDomain() },
                            boardId
                        )
                    }

                    // Remove archived cards that no longer exist on server
                    // (e.g., deleted via web interface)
                    val stacks = stackDao.getStacksByBoardId(boardId)
                    stacks.forEach { stack ->
                        val localCards = cardDao.getCardsByStackId(stack.id)
                        localCards.forEach { localCard ->
                            if (localCard.archived &&
                                localCard.syncStatus == SyncStatus.SYNCED &&
                                localCard.id > 0 &&
                                localCard.id !in remoteArchivedCardIds
                            ) {
                                logger.d { "🗑️ Removing archived card ${localCard.id} - deleted on server" }
                                cardDao.deleteCardById(localCard.id)
                            }
                        }
                    }
                }
            }

            val totalArchivedCards = archivedStacks.sumOf { it.cards.size }
            logger.d { "✅ Saved $totalArchivedCards archived cards for board $boardId" }
            Result.success(Unit)
        } catch (e: Exception) {
            logger.e(e) { "Failed to fetch archived cards for board $boardId" }
            Result.failure(e)
        }
    }

    override suspend fun hasLocalCards(boardId: Int): Boolean {
        val stacks = stackDao.getStacksByBoardId(boardId)
        return stacks.any { stack ->
            cardDao.getCardsByStackId(stack.id).isNotEmpty()
        }
    }

    override fun observeAllPendingCreateStacks(): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(SyncStatus.PENDING_CREATE)
            .map { stacks -> stacks.map { it.toDomain() } }
    }

    override fun observeAllPendingUpdateStacks(): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(SyncStatus.PENDING_UPDATE)
            .map { stacks -> stacks.map { it.toDomain() } }
    }

    override fun observeAllPendingDeleteStacks(): Flow<List<Stack>> {
        return stackDao.observeStacksBySyncStatus(SyncStatus.PENDING_DELETE)
            .map { stacks -> stacks.map { it.toDomain() } }
    }

    override suspend fun getLocalStackIds(boardId: Int): Set<Int> =
        stackDao.getStacksByBoardId(boardId).map { it.id }.toSet()

    override suspend fun getStackIdForCard(cardId: Int): Int {
        val card = cardDao.getCardById(cardId)
            ?: throw IllegalStateException("Card $cardId not found")
        return card.stackId
    }
}
