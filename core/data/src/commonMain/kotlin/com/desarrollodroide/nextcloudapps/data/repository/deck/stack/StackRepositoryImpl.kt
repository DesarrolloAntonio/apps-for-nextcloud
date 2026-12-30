package com.desarrollodroide.nextcloudapps.data.repository.deck.stack

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.data.sync.DeckListsUpload
import com.desarrollodroide.nextcloudapps.data.sync.hasSomethingToUpload
import com.desarrollodroide.nextcloudapps.data.sync.ListChange
import com.desarrollodroide.nextcloudapps.data.sync.RefusedChanges
import com.desarrollodroide.nextcloudapps.data.sync.RowChange
import com.desarrollodroide.nextcloudapps.data.sync.SignOutGuard
import com.desarrollodroide.nextcloudapps.data.sync.TempIds
import com.desarrollodroide.nextcloudapps.data.sync.UploadedIds
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldSet
import com.desarrollodroide.nextcloudapps.data.sync.pendingFieldsAfter
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.inOneTransaction
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class StackRepositoryImpl(
    private val deckApi: DeckApi,
    private val database: DeckDatabase,
    private val settings: Settings,
    private val signOutGuard: SignOutGuard,
    /** Only the tests set it: a transaction needs the connections of the real Room. */
    private val transaction: suspend (suspend () -> Unit) -> Unit = { database.inOneTransaction(it) },
    /** In seconds. */
    private val now: () -> Long = { Clock.System.now().epochSeconds }
) : StackRepository {

    private val logger = Logger.withTag("StackRepository")
    private val stackDao = database.stackDao()
    private val cardDao = database.cardDao()
    private val labelDao = database.labelDao()
    private val uploader = DeckListsUpload(deckApi, this)
    private val uploadMutex = Mutex()

    /** All or nothing, and nothing if the session is over. */
    private suspend fun inTransaction(write: suspend () -> Unit) = signOutGuard.save { transaction(write) }

    override suspend fun oneUploadAtATime(block: suspend () -> Unit) = uploadMutex.withLock { block() }

    /** The screen may still have the id that it had before going up. */
    private suspend fun stackNow(stackId: Int): Int =
        if (stackDao.getStackById(stackId) != null) stackId else UploadedIds.deck(stackId)

    private suspend fun boardNow(boardId: Int): Int =
        if (database.boardDao().getBoardById(boardId) != null) boardId else UploadedIds.deck(boardId)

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
    ): Result<List<Stack>> = signOutGuard.during {
        val id = boardNow(boardId)
        // The server does not know the board yet: all its lists are here.
        if (id < 0) suspendRunCatching { stackDao.getStacksByBoardId(id).map { it.toDomain() } } else download(id)
    }

    private suspend fun download(boardId: Int): Result<List<Stack>> {
        val failure = suspendRunCatching { downloadAndSave(boardId) }.exceptionOrNull()
        val here = suspendRunCatching { stackDao.getStacksByBoardId(boardId).map { it.toDomain() } }
        if (failure == null) return here
        logger.e(failure) { "Failed to get stacks from API, trying cache" }
        return here.fold(
            onSuccess = { stacks ->
                // The LISTS arrive with the board list (`details=true`), without cards, so having lists in Room
                // does not mean that the board has been downloaded. The cache is only valid if it has been, or
                // if it already has cards; otherwise its lists would look empty. And a board that has been
                // downloaded can have no lists: that is not something missing.
                val wasDownloaded = settings.hasKey(downloadedKey(boardId)) || hasLocalCards(boardId)
                if (wasDownloaded) Result.success(stacks)
                else Result.failure(NotPossibleException(UiMessage.BOARD_NOT_DOWNLOADED))
            },
            onFailure = { Result.failure(failure) }
        )
    }

    private suspend fun downloadAndSave(boardId: Int) {
        // Read before asking: what is created while the answer travels is not in it, and it has not been deleted.
        val known = asItIsNow(boardId)
        try {
            val response = deckApi.getStacks(boardId = boardId, ifNoneMatch = getStacksEtag(boardId))
            signOutGuard.save {
                val isAllSaved = saveStacksToDatabase(response.stacks, boardId, known)
                // After saving, never before: with the ETag stored and the write failed, the server would
                // answer 304 from then on and the board would stay stale. The same if something was left out.
                saveStacksEtag(boardId, response.etag.takeIf { isAllSaved })
            }
        } catch (e: NotModifiedException) {
            logger.d { "Stacks for board $boardId already up to date" }
        }
        signOutGuard.save { markDownloaded(boardId) }
    }

    /** With the temporary id of a board that is open while it goes up, it goes on with the real one. */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeStacks(boardId: Int): Flow<List<Stack>> =
        UploadedIds.followDeck(boardId).flatMapLatest { observeStacksOf(it) }

    private fun observeStacksOf(boardId: Int): Flow<List<Stack>> =
        stackDao.observeChanges().map { readBoard(boardId) }.distinctUntilChanged()

    /** One question for each table, however many cards there are. */
    private suspend fun readBoard(boardId: Int): List<Stack> {
        val stacks = stackDao.getStacksByBoardId(boardId)
        val cards = cardDao.getVisibleCardsByBoardId(boardId).groupBy { it.stackId }
        val labels = labelDao.getVisibleLabelsOnCards(boardId).groupBy({ it.cardId }) { it.label.toDomain() }
        val people = database.assignedUserDao().getAssignedUsersByBoardId(boardId)
            .filter { it.syncStatus != SyncStatus.PENDING_DELETE }
            .groupBy({ it.cardId }) { it.toDomain() }
        val attachments = database.attachmentDao().getAttachmentsByBoardId(boardId)
            .groupBy({ it.cardId }) { it.toDomain() }
        return stacks.map { stack ->
            stack.toDomain().copy(
                cards = cards[stack.id].orEmpty().map { card ->
                    card.toDomain().copy(
                        labels = labels[card.id], assignedUsers = people[card.id], attachments = attachments[card.id]
                    )
                }
            )
        }
    }

    override suspend fun applyLocalOrder(boardId: Int, orderedStackIds: List<Int>) = inTransaction {
        // All at once: Room notifies observers once, with the order already complete.
        val position = orderedStackIds.withIndex().associate { (index, id) -> id to index }
        stackDao.getStacksByBoardId(boardNow(boardId)).forEach { stack ->
            val place = position[stack.id] ?: return@forEach
            if (stack.order == place) return@forEach
            val moved = stack.copy(order = place).waitingFor(setOf("order"))
            stackDao.updateStack(moved)
            // Each one is uploaded afterwards on its own.
            refused.goesUnderAnother(stack.id, RowChange(stack, moved, setOf("order")))
        }
    }

    /** This row, with [fields] just changed. One that has not gone up yet is still a new one. */
    private fun StackEntity.waitingFor(fields: Set<String>): StackEntity = copy(
        pendingFields = pendingFieldsAfter(pendingFields, syncStatus, fields),
        syncStatus = if (syncStatus == SyncStatus.PENDING_CREATE) syncStatus else SyncStatus.PENDING_UPDATE,
        lastModified = now()
    )

    override suspend fun createStack(
        account: NextcloudAccount,
        boardId: Int,
        title: String,
        order: Int
    ): Result<Stack> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val stack = add(boardNow(boardId), title, order)
            try {
                // The server answers the same to a board that it does not know as to someone without permission.
                if (stack.boardId > 0) uploader.create(stack.boardId, stack.id)
            } catch (e: Exception) {
                // A 403 is NOT being offline: queued, it would stay pending forever. See `isAuthorizationFailure`.
                if (e.isAuthorizationFailure()) {
                    logger.w(e) { "The server refuses to create a list on board $boardId" }
                    forgetIfEmpty(stack.id)
                    throw e
                }
                logger.w(e) { "List ${stack.id} waits in the queue" }
            }
            stackDao.getStackById(stackNow(stack.id))?.toDomain() ?: stack
        }
    }

    private suspend fun add(boardId: Int, title: String, order: Int): Stack {
        val id = TempIds.next()
        inTransaction {
            // Behind the last one on the board: the use case sends 999 by default, so two columns created in a row
            // would tie.
            val lastOrder = stackDao.getStacksByBoardId(boardId).maxOfOrNull { it.order }
            upsertStack(
                StackEntity(
                    id = id,
                    title = title,
                    boardId = boardId,
                    lastModified = now(),
                    order = if (lastOrder != null && lastOrder >= order) lastOrder + 1 else order,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
        }
        return checkNotNull(stackDao.getStackById(id)).toDomain()
    }

    /** What has been written meanwhile to go in it is nowhere else. */
    private suspend fun forgetIfEmpty(stackId: Int) = inTransaction {
        if (cardDao.getCardsByStackId(stackId).isEmpty()) stackDao.deleteStackById(stackId)
    }

    override suspend fun updateStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: UpdateStackRequest,
        onServer: Stack?
    ): Result<Stack> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val change = save(stackNow(stackId), request)
            val stack = change.written
            try {
                // One created offline goes up with what it says by then.
                if (stack.id > 0) uploader.change(stack.boardId, stack.id, onServer, change)
            } catch (e: Exception) {
                if (e.isAuthorizationFailure()) throw e
                logger.w(e) { "The change of list ${stack.id} waits in the queue" }
            }
            stackDao.getStackById(stack.id)?.toDomain() ?: stack
        }
    }

    private suspend fun save(stackId: Int, request: UpdateStackRequest): ListChange {
        var change: ListChange? = null
        inTransaction {
            val before = stackDao.getStackById(stackId)?.takeIf { it.syncStatus != SyncStatus.PENDING_DELETE }
                ?: return@inTransaction
            val fields = buildSet {
                if (request.title != null) add("title")
                if (request.order != null) add("order")
            }
            val written = before
                .copy(title = request.title ?: before.title, order = request.order ?: before.order)
                .waitingFor(fields)
            stackDao.updateStack(written)
            change = ListChange(written.toDomain()) { undo(RowChange(before, written, fields)) }
        }
        return change ?: throw IllegalStateException("List $stackId is not here")
    }

    override suspend fun deleteStack(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int
    ): Result<Unit> = signOutGuard.during(NonCancellable) {
        suspendRunCatching {
            val before = markAsDeleted(stackNow(stackId))
            // Somebody may have moved to another list a card that was deleted in this one, so the card goes first: the
            // queue takes them in order.
            val hasDeletedCards =
                cardDao.getCardsByStackId(before.id).any { it.syncStatus == SyncStatus.PENDING_DELETE }
            try {
                if (before.id > 0 && !hasDeletedCards) uploader.delete(before.boardId, before.id)
            } catch (e: Exception) {
                if (e.isAuthorizationFailure()) {
                    logger.w(e) { "The server refuses to delete list ${before.id}" }
                    undoDeletion(before)
                    throw e
                }
                logger.w(e) { "Deleting list ${before.id} waits in the queue" }
            }
        }
    }

    /** One that the server does not have is deleted here and that is it. The list as it was is returned. */
    private suspend fun markAsDeleted(stackId: Int): StackEntity {
        var before: StackEntity? = null
        inTransaction {
            before = stackDao.getStackById(stackId)?.also {
                if (it.id < 0) stackDao.deleteStackById(it.id)
                else stackDao.updateStack(
                    it.copy(syncStatus = SyncStatus.PENDING_DELETE, deletedAt = now().toInt(), lastModified = now())
                )
            }
        }
        return before ?: throw IllegalStateException("List $stackId is not here")
    }

    /** What was changed in it may have gone up, or have been undone, while it was being deleted. */
    private suspend fun undoDeletion(before: StackEntity) = inTransaction {
        val stack = stackDao.getStackById(before.id) ?: return@inTransaction
        val isAllWaiting = before.syncStatus == SyncStatus.PENDING_UPDATE && before.pendingFields == null
        val isWaiting = isAllWaiting || stack.pendingFields.pendingFieldSet().isNotEmpty()
        stackDao.updateStack(
            stack.copy(
                syncStatus = if (isWaiting) SyncStatus.PENDING_UPDATE else SyncStatus.SYNCED,
                deletedAt = 0,
                lastModified = before.lastModified
            )
        )
    }

    /** What was of a board on the device when the server was asked: what has changed since then comes as it was. */
    internal class Before(
        val stacks: Map<Int, StackEntity>,
        val cards: Map<Int, CardEntity>,
        val labels: Map<Int, Set<CardLabelCrossRef>>,
        val people: Map<Int, Set<AssignedUserEntity>>
    ) {
        /** One that is not of this board says nothing: somebody may have moved it here. */
        fun isChanged(now: CardEntity): Boolean = cards[now.id]?.let { it != now } ?: false
    }

    internal suspend fun asItIsNow(boardId: Int): Before {
        val stacks = stackDao.getAllStacks().filter { it.boardId == boardId }
        return Before(
            stacks = stacks.associateBy { it.id },
            cards = stacks.flatMap { cardDao.getCardsByStackId(it.id) }.associateBy { it.id },
            labels = labelDao.getCardLabelCrossRefsByBoardId(boardId).groupBy { it.cardId }
                .mapValues { it.value.toSet() },
            people = database.assignedUserDao().getAssignedUsersByBoardId(boardId).groupBy { it.cardId }
                .mapValues { it.value.toSet() }
        )
    }

    private suspend fun saveStacksToDatabase(
        stacks: List<StackDTO>,
        boardId: Int,
        known: Before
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
    internal suspend fun saveStacksInTransaction(answer: List<StackDTO>, boardId: Int, known: Before): Boolean {
        var isAllSaved = true
        val now = asItIsNow(boardId)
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
            if (local != known.stacks[stackDto.id]) isAllSaved = false
            else if (local == null || local.syncStatus == SyncStatus.SYNCED) {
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
                if (!saveCardsWithRelationsInTransaction(new, boardId, known, now)) isAllSaved = false
            }
        }

        stacks.forEach { stackDto ->
            val remoteCardIds = stackDto.cards?.map { it.id }?.toSet() ?: emptySet()
            cardDao.getCardsByStackId(stackDto.id)
                .filter {
                    // Pending and local-only cards are not on the server yet, and archived ones are not
                    // returned by `/stacks`, so their absence does not mean they were deleted. Nor does the one of a
                    // card that has just been moved here.
                    it.id !in remoteCardIds && known.cards[it.id] == it &&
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

    /** @return `false` if something was left out because it has been changed here since the server was asked. */
    private suspend fun saveCardsWithRelationsInTransaction(
        cards: List<Card>,
        boardId: Int,
        known: Before,
        now: Before
    ): Boolean {
        var isAllSaved = true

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
                    if (existing != null && known.isChanged(existing)) isAllSaved = false
                    else if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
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
                if (now.labels[card.id] == known.labels[card.id] || card.id !in known.cards) saveLabels(card, boardId)
                else isAllSaved = false
                if (now.people[card.id] == known.people[card.id] || card.id !in known.cards) savePeople(card)
                else isAllSaved = false
            } catch (e: Exception) {
                logger.e(e) { "Failed to save card ${card.title}" }
            }
        }
        return isAllSaved
    }

    private suspend fun saveLabels(card: Card, boardId: Int) {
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
    }

    private suspend fun savePeople(card: Card) {
        val assignedUserDao = database.assignedUserDao()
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

    override suspend fun getServerStacks(boardId: Int): Result<List<Stack>> =
        suspendRunCatching { deckApi.getStacks(boardId, ifNoneMatch = null).stacks.map { it.toDomain() } }
            .onFailure { logger.w(it) { "Could not read the lists of board $boardId" } }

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
        // First the id: whoever has the board open looks for it as soon as the row changes.
        if (oldId < 0) UploadedIds.record(UploadedIds.DECK, oldId, newStack.id)
        replace(oldId, newStack)
    }

    private suspend fun replace(oldId: Int, newStack: Stack) {
        val local = stackDao.getStackById(oldId)
        val syncedStack = newStack.toEntity(newStack.boardId).copy(syncStatus = SyncStatus.SYNCED)

        // Same id = nothing to replace. Without the guard, the deleteStackById below would delete the
        // stack just re-pointed and take its cards with it by CASCADE.
        if (oldId == newStack.id) {
            upsertStack(syncedStack)
            return
        }

        // The new list goes FIRST: the cards cannot point to a stack that is not in the table yet.
        upsertStack(
            when {
                // It was deleted, or changed, while it was going up.
                local == null -> syncedStack.copy(syncStatus = SyncStatus.PENDING_DELETE, deletedAt = now().toInt())
                local.syncStatus == SyncStatus.PENDING_CREATE ->
                    syncedStack.with(local, fields = local.fieldsChangedSince(newStack))
                else -> syncedStack
            }
        )

        cardDao.getCardsByStackId(oldId).forEach { card ->
            // Use updateCard to preserve foreign key relations (attachments, comments)
            cardDao.updateCard(card.copy(stackId = newStack.id))
        }

        stackDao.deleteStackById(oldId)
    }

    private fun StackEntity.fieldsChangedSince(sent: Stack): Set<String> = buildSet {
        if (title != sent.title) add("title")
        if (order != sent.order) add("order")
    }

    /** This row with the [fields] that [local] still has to upload. */
    private fun StackEntity.with(local: StackEntity, fields: Set<String>): StackEntity {
        if (fields.isEmpty()) return this
        return taking(fields, from = local)
            .copy(pendingFields = fields.joinToString(","), syncStatus = SyncStatus.PENDING_UPDATE)
    }

    /** This list with some of its fields as [from] has them. */
    private fun StackEntity.taking(fields: Set<String>, from: StackEntity): StackEntity = copy(
        title = if ("title" in fields) from.title else title,
        order = if ("order" in fields) from.order else order
    )

    override suspend fun stackUploaded(sent: Stack, saved: Stack, fields: Set<String>) = inTransaction {
        // Deleted while it was going up.
        val local = stackDao.getStackById(sent.id)?.takeIf { it.syncStatus == SyncStatus.PENDING_UPDATE }
            ?: return@inTransaction
        refused.forget(sent.id)
        val unsent = if (fields.isEmpty()) emptySet() else local.pendingFields.pendingFieldSet() - fields
        val synced = saved.toEntity(local.boardId).copy(syncStatus = SyncStatus.SYNCED)
        stackDao.updateStack(synced.with(local, fields = local.fieldsChangedSince(sent) + unsent))
    }

    private val refused = RefusedChanges<StackEntity>(
        taking = { list, fields, from -> list.taking(fields, from) },
        changed = { one, other -> one.fieldsChangedSince(other.toDomain()) },
        waiting = { if (it.syncStatus == SyncStatus.SYNCED) emptySet() else it.pendingFields.pendingFieldSet() }
    )

    private suspend fun undo(change: RowChange<StackEntity>) = inTransaction {
        val now = stackDao.getStackById(change.written.id) ?: return@inTransaction
        val (list, left) = refused.undo(now.id, now, change)
        // Without a record of what is waiting, all of it is.
        val isDone = now.pendingFields != null && left.isEmpty()
        stackDao.updateStack(
            list.copy(
                pendingFields = left.joinToString(",").takeIf { left.isNotEmpty() },
                syncStatus = if (isDone && now.syncStatus == SyncStatus.PENDING_UPDATE) SyncStatus.SYNCED
                    else now.syncStatus
            )
        )
    }

    override suspend fun getLocalStack(stackId: Int): Stack? = stackDao.getStackById(stackId)?.toDomain()

    override suspend fun bringBackStack(oldId: Int, newStack: Stack) = inTransaction {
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

    override suspend fun fetchArchivedCards(boardId: Int): Result<Unit> = suspendRunCatching {
        val session = signOutGuard.begin()
        val board = boardNow(boardId)
        // The server does not know the board yet.
        if (board < 0) return@suspendRunCatching
        val known = asItIsNow(board)
        val archivedStacks = deckApi.getArchivedStacks(board)
        session.save { inTransaction { saveArchivedCards(archivedStacks, board, known) } }
        logger.d { "✅ Saved ${archivedStacks.sumOf { it.cards.size }} archived cards for board $board" }
    }.onFailure { logger.e(it) { "Failed to fetch archived cards for board $boardId" } }

    /** @param known what was on the device when the server was asked. */
    private suspend fun saveArchivedCards(stacks: List<StackDTO>, boardId: Int, known: Before) {
        val now = asItIsNow(boardId)
        stacks.forEach { stackDto ->
            // Its list should be here already.
            if (stackDao.getStackById(stackDto.id) == null) upsertStack(stackDto.toDomain().toEntity(boardId))
            saveCardsWithRelationsInTransaction(
                // One that was here when the server was asked has been deleted here since then.
                stackDto.cards.map { it.toDomain() }
                    .filterNot { it.id in known.cards && cardDao.getCardById(it.id) == null },
                boardId,
                known,
                now
            )
        }
        // The ones that are not archived there any more were deleted, or taken out of the archive: then they come with
        // the board. Not the ones archived here while the answer travelled, nor with something that can still go up.
        val archivedThere = stacks.flatMap { it.cards }.map { it.id }.toSet()
        stackDao.getStacksByBoardId(boardId).flatMap { cardDao.getCardsByStackId(it.id) }
            .filter {
                it.archived && it.syncStatus == SyncStatus.SYNCED && it.id > 0 && it.id !in archivedThere &&
                    known.cards[it.id] == it && !hasSomethingWaiting(it.id)
            }
            .forEach { card ->
                logger.d { "🗑️ Removing archived card ${card.id} - deleted on server" }
                cardDao.deleteCardById(card.id)
            }
    }

    override suspend fun hasLocalCards(boardId: Int): Boolean {
        val stacks = stackDao.getStacksByBoardId(boardNow(boardId))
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

    /** Also the ones that are waiting to be deleted: a new one with the same name is not one of them. */
    override suspend fun getLocalStackIds(boardId: Int): Set<Int> =
        stackDao.getAllStacks().filter { it.boardId == boardId }.map { it.id }.toSet()

    override suspend fun getStackIdForCard(cardId: Int): Int {
        val card = cardDao.getCardById(cardId)
            ?: throw IllegalStateException("Card $cardId not found")
        return card.stackId
    }
}
