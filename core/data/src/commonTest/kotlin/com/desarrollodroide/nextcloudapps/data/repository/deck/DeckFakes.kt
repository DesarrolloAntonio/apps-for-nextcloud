package com.desarrollodroide.nextcloudapps.data.repository.deck

import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.dao.AclRuleDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AssignedUserDao
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.data.database.dao.AttachmentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BoardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CommentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.LabelDao
import com.desarrollodroide.nextcloudapps.data.database.dao.LabelOnCard
import com.desarrollodroide.nextcloudapps.data.database.dao.PendingCloneOpDao
import com.desarrollodroide.nextcloudapps.data.database.dao.StackDao
import com.desarrollodroide.nextcloudapps.data.database.entities.AclRuleEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.AttachmentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CardLabelCrossRef
import com.desarrollodroide.nextcloudapps.data.database.entities.CommentEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.LabelEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.StackEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithAcl
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import com.desarrollodroide.nextcloudapps.network.api.activity.ActivityApi
import com.desarrollodroide.nextcloudapps.network.api.deck.BoardsResponse
import com.desarrollodroide.nextcloudapps.network.api.deck.DeckApi
import com.desarrollodroide.nextcloudapps.network.api.deck.StacksResponse
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.ActivityDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.OwnerDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Deck test harness: an in-memory [DeckDatabase] for the routes that **delete** data (sweeping orphan boards,
 * cleaning up cards when syncing a stack, replacing a temporary card with the real one).
 *
 * What matters is that it **behaves like Room**:
 *
 * 1. **CASCADE.** The schema chains `board → stacks → cards → (comments, assignees, attachments, card labels)`,
 *    and also `board → labels/acl` and `label → card labels`. Independent maps would hide lost data: deleting a
 *    stack would leave its cards alive in the fake when on the phone they are gone.
 * 2. **`@Insert(REPLACE)` is DELETE + INSERT.** With foreign keys enabled —Room enables them— reinserting a row
 *    that already exists **fires the cascade** and takes its children with it. That is why `insertXIfNotExists`
 *    and the `@Upsert` exist.
 * 3. **The `observeX()` react.** Any write wakes the flows, as Room's invalidation tracker does.
 *
 * 4. **A transaction is all or nothing, and nobody gets in between** ([FakeDeckStore.transaction]).
 *
 * What it does **not** cover: SQLite types/collations, and the order of the `ORDER BY`, which is only respected where
 * the test looks at it. That needs an instrumented test.
 */
class FakeDeckStore {

    val boards = linkedMapOf<Int, BoardEntity>()
    val stacks = linkedMapOf<Int, StackEntity>()
    val cards = linkedMapOf<Int, CardEntity>()
    val labels = linkedMapOf<Int, LabelEntity>()
    val aclRules = linkedMapOf<Int, AclRuleEntity>()
    val comments = linkedMapOf<Int, CommentEntity>()
    /** By number and type, as in the real table. */
    val attachments = linkedMapOf<Pair<Int, String>, AttachmentEntity>()
    val cardLabels = mutableSetOf<CardLabelCrossRef>()
    /** By `id|cardId`, as in the real table: somebody can be twice on a card, waiting and as the server has them. */
    val assignedUsers = linkedMapOf<String, AssignedUserEntity>()
    val cloneOps = mutableListOf<PendingCloneOpEntity>()

    private val revision = MutableStateFlow(0)

    /** Wakes the `observeX()`, like Room's invalidation tracker after a write. */
    fun touch() {
        revision.value += 1
        onWrite()
    }

    /** After each write. Throwing here is what a cut does: this write is done, and the next one will not be. */
    var onWrite: () -> Unit = {}

    /**
     * Before each read or write that is not inside a transaction: pausing here lets another coroutine get in between,
     * which is what the real Room does all the time.
     */
    var onAccess: suspend () -> Unit = {}

    suspend fun access() {
        if (!isInTransaction) onAccess()
    }

    suspend fun <T> read(query: () -> T): T {
        access()
        return query()
    }

    /** How everything was when the transaction that is open began. */
    var beforeTransaction: (() -> Unit)? = null
        private set

    val isInTransaction: Boolean get() = beforeTransaction != null

    suspend fun transaction(block: suspend () -> Unit) {
        if (isInTransaction) return block()
        access()
        val undo = photo()
        beforeTransaction = undo
        try {
            block()
        } catch (e: Throwable) {
            undo()
            throw e
        } finally {
            beforeTransaction = null
        }
    }

    /** Copies the tables, and gives back how to leave them like that again. */
    fun photo(): () -> Unit {
        val maps = listOf(boards, stacks, cards, labels, aclRules, comments, attachments, assignedUsers)
        val copies = maps.map { it.toMap() }
        val labelsOfCards = cardLabels.toSet()
        val copiesOfCards = cloneOps.toList()
        return {
            maps.zip(copies).forEach { (map, copy) ->
                @Suppress("UNCHECKED_CAST")
                (map as MutableMap<Any, Any>).run { clear(); putAll(copy as Map<Any, Any>) }
            }
            cardLabels.clear(); cardLabels += labelsOfCards
            cloneOps.clear(); cloneOps += copiesOfCards
        }
    }

    val changes: Flow<Int> get() = revision

    /** A flow that re-emits the result of [query] on every write. */
    fun <T> observe(query: () -> T): Flow<T> = revision.map { query() }

    // ── Cascades (ON DELETE CASCADE of the schema) ────────────────────────────────────────────

    fun deleteBoardCascade(boardId: Int) {
        stacks.values.filter { it.boardId == boardId }.map { it.id }.forEach { deleteStackCascade(it) }
        labels.values.filter { it.boardId == boardId }.map { it.id }.forEach { deleteLabelCascade(it) }
        aclRules.values.removeAll { it.boardId == boardId }
        boards.remove(boardId)
    }

    fun deleteStackCascade(stackId: Int) {
        cards.values.filter { it.stackId == stackId }.map { it.id }.forEach { deleteCardCascade(it) }
        stacks.remove(stackId)
    }

    fun deleteCardCascade(cardId: Int) {
        comments.values.removeAll { it.cardId == cardId }
        attachments.values.removeAll { it.cardId == cardId }
        assignedUsers.values.removeAll { it.cardId == cardId }
        cardLabels.removeAll { it.cardId == cardId }
        cards.remove(cardId)
    }

    fun deleteLabelCascade(labelId: Int) {
        cardLabels.removeAll { it.labelId == labelId }
        labels.remove(labelId)
    }
}

// ── BoardDao ────────────────────────────────────────────────────────────────────────────────────

class FakeBoardDao(private val store: FakeDeckStore) : BoardDao {

    /** Deleted ids, in order. Useful to tell "it did not touch it" from "it deleted it and put it back". */
    val deletedBoardIds = mutableListOf<Int>()

    private fun visible() = store.boards.values
        .filter { it.syncStatus != SyncStatus.PENDING_DELETE && it.deletedAt == 0 }
        .sortedByDescending { it.lastModified }

    private fun withAcl(board: BoardEntity) =
        BoardWithAcl(board, store.aclRules.values.filter { it.boardId == board.id })

    override fun observeBoardsWithAcl(): Flow<List<BoardWithAcl>> =
        store.observe { visible().map { withAcl(it) } }

    override suspend fun getBoardById(boardId: Int): BoardEntity? = store.read {
        store.boards[boardId]?.takeIf { it.deletedAt == 0 }
    }

    override suspend fun insertBoardIfNotExists(board: BoardEntity): Long {
        store.access()
        if (store.boards.containsKey(board.id)) return -1
        store.boards[board.id] = board
        store.touch()
        return board.id.toLong()
    }

    /**
     * `@Insert(REPLACE)`: if the row was already there, SQLite **deletes** it before inserting the new
     * one, and with foreign keys on that drags along the board's stacks, labels and ACL. It is exactly
     * what the `@Deprecated` on `BoardDao.insertBoard` warns about.
     */
    private fun replace(board: BoardEntity) {
        if (store.boards.containsKey(board.id)) store.deleteBoardCascade(board.id)
        store.boards[board.id] = board
        store.touch()
    }

    override suspend fun updateBoard(board: BoardEntity) {
        store.access()
        // @Update is a real UPDATE: it does not touch the children.
        if (store.boards.containsKey(board.id)) {
            store.boards[board.id] = board
            store.touch()
        }
    }

    override suspend fun deleteBoardById(boardId: Int) {
        store.access()
        if (!store.boards.containsKey(boardId)) return
        deletedBoardIds.add(boardId)
        store.deleteBoardCascade(boardId)
        store.touch()
    }

    override suspend fun deleteAllBoards() {
        store.access()
        store.boards.keys.toList().forEach { deleteBoardById(it) }
    }

    override suspend fun getBoardsBySyncStatus(status: SyncStatus): List<BoardEntity> = store.read {
        store.boards.values.filter { it.syncStatus == status }
    }

    override fun observeBoardsBySyncStatus(status: SyncStatus): Flow<List<BoardEntity>> =
        store.observe { store.boards.values.filter { it.syncStatus == status } }

    override suspend fun updateSyncStatus(boardId: Int, status: SyncStatus) {
        store.access()
        store.boards[boardId]?.let { store.boards[boardId] = it.copy(syncStatus = status); store.touch() }
    }

    override suspend fun undoLocalDelete(boardId: Int) {
        store.access()
        store.boards[boardId]?.let {
            store.boards[boardId] = it.copy(syncStatus = SyncStatus.SYNCED, deletedAt = 0)
            store.touch()
        }
    }

    override suspend fun discardLocalUpdate(boardId: Int) {
        store.access()
        store.boards[boardId]?.let {
            store.boards[boardId] = it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 0)
            store.touch()
        }
    }

    override suspend fun getAllBoardsSync(): List<BoardEntity> = store.read {
        store.boards.values.sortedByDescending { it.lastModified }
    }

    private fun count(status: SyncStatus) = store.boards.values.count { it.syncStatus == status }

    override suspend fun clearBoardEtag(boardId: Int) {
        store.access()
        store.boards[boardId]?.let { store.boards[boardId] = it.copy(etag = null); store.touch() }
    }
}

// ── StackDao ────────────────────────────────────────────────────────────────────────────────────

class FakeStackDao(private val store: FakeDeckStore) : StackDao {

    val deletedStackIds = mutableListOf<Int>()

    /** Direct access, for the tests' convenience. */
    val stacks: MutableMap<Int, StackEntity> get() = store.stacks

    private fun byBoard(boardId: Int) = store.stacks.values
        .filter { it.boardId == boardId && it.deletedAt == 0 }
        .sortedBy { it.order }

    /** Another number each time: Room tells it even if the query gives the same. */
    override fun observeChanges(): Flow<Int> = store.changes

    override suspend fun getStacksByBoardId(boardId: Int): List<StackEntity> = store.read { byBoard(boardId) }

    override suspend fun getStackById(stackId: Int): StackEntity? = store.read { store.stacks[stackId] }

    override suspend fun getAllStacks(): List<StackEntity> = store.read { store.stacks.values.toList() }

    override suspend fun insertStackIfNotExists(stack: StackEntity): Long {
        store.access()
        if (store.stacks.containsKey(stack.id)) return -1
        store.stacks[stack.id] = stack
        store.touch()
        return stack.id.toLong()
    }

    override suspend fun updateStack(stack: StackEntity) {
        store.access()
        if (store.stacks.containsKey(stack.id)) {
            store.stacks[stack.id] = stack
            store.touch()
        }
    }

    override suspend fun deleteStackById(stackId: Int) {
        store.access()
        if (!store.stacks.containsKey(stackId)) return
        deletedStackIds.add(stackId)
        store.deleteStackCascade(stackId)
        store.touch()
    }

    override suspend fun getStacksBySyncStatus(status: SyncStatus): List<StackEntity> = store.read {
        store.stacks.values.filter { it.syncStatus == status }
    }

    override fun observeStacksBySyncStatus(status: SyncStatus): Flow<List<StackEntity>> =
        store.observe { store.stacks.values.filter { it.syncStatus == status } }

    override suspend fun updateSyncStatus(stackId: Int, status: SyncStatus) {
        store.access()
        store.stacks[stackId]?.let { store.stacks[stackId] = it.copy(syncStatus = status); store.touch() }
    }

    override suspend fun undoLocalDelete(stackId: Int) {
        store.access()
        store.stacks[stackId]?.let {
            store.stacks[stackId] = it.copy(syncStatus = SyncStatus.SYNCED, deletedAt = 0)
            store.touch()
        }
    }

    override suspend fun discardLocalUpdate(stackId: Int) {
        store.access()
        store.stacks[stackId]?.let {
            store.stacks[stackId] = it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 0)
            store.touch()
        }
    }

    private fun count(boardId: Int?, status: SyncStatus) = store.stacks.values
        .count { it.syncStatus == status && (boardId == null || it.boardId == boardId) }
}

// ── CardDao ─────────────────────────────────────────────────────────────────────────────────────

class FakeCardDao(private val store: FakeDeckStore) : CardDao {

    val updatedCards = mutableListOf<CardEntity>()
    val deletedCardIds = mutableListOf<Int>()

    val cards: MutableMap<Int, CardEntity> get() = store.cards

    private fun boardOf(card: CardEntity): Int? = store.stacks[card.stackId]?.boardId

    override suspend fun getCardById(cardId: Int): CardEntity? = store.read { store.cards[cardId] }

    override suspend fun getCardsByStackId(stackId: Int): List<CardEntity> = store.read {
        store.cards.values.filter { it.stackId == stackId }
    }

    override suspend fun getVisibleCardsByStackId(
        stackId: Int,
        excludeStatus: SyncStatus
    ): List<CardEntity> = store.read {
        store.cards.values.filter { it.stackId == stackId && it.syncStatus != excludeStatus && it.deletedAt == 0 }
    }

    override suspend fun getVisibleCardsByBoardId(boardId: Int): List<CardEntity> = store.read {
        visible().filter { boardOf(it) == boardId }
            .sortedWith(compareBy({ it.order }, { it.id < 0 }, { kotlin.math.abs(it.id) }))
    }

    /**
     * `@Insert(REPLACE)`. Reinserting a card that already exists **deletes the previous one**, and the
     * cascade takes its comments, assignees, attachments and labels with it. That is why the
     * repository distinguishes between creating and updating instead of always reinserting.
     */
    override suspend fun insertCard(card: CardEntity) {
        store.access()
        if (store.cards.containsKey(card.id)) store.deleteCardCascade(card.id)
        store.cards[card.id] = card
        store.touch()
    }

    override suspend fun insertCardIfNotExists(card: CardEntity): Long {
        store.access()
        if (store.cards.containsKey(card.id)) return -1
        store.cards[card.id] = card
        store.touch()
        return card.id.toLong()
    }

    override suspend fun updateCard(card: CardEntity) {
        store.access()
        if (!store.cards.containsKey(card.id)) return
        store.cards[card.id] = card
        updatedCards.add(card)
        store.touch()
    }

    override suspend fun deleteCardById(cardId: Int) {
        store.access()
        if (!store.cards.containsKey(cardId)) return
        deletedCardIds.add(cardId)
        store.deleteCardCascade(cardId)
        store.touch()
    }

    override suspend fun getCardsBySyncStatus(status: SyncStatus): List<CardEntity> = store.read {
        store.cards.values.filter { it.syncStatus == status }
    }

    override fun observeCardsBySyncStatus(status: SyncStatus): Flow<List<CardEntity>> =
        store.observe { store.cards.values.filter { it.syncStatus == status } }

    override suspend fun getPendingCreateCardsCount(): Int = store.read { count(SyncStatus.PENDING_CREATE) }
    override suspend fun getPendingUpdateCardsCount(): Int = store.read { count(SyncStatus.PENDING_UPDATE) }
    override suspend fun getPendingDeleteCardsCount(): Int = store.read { count(SyncStatus.PENDING_DELETE) }

    private fun count(status: SyncStatus) = store.cards.values.count { it.syncStatus == status }

    /** What the user can see — without what is pending delete. */
    private fun visible() = store.cards.values
        .filter { it.syncStatus != SyncStatus.PENDING_DELETE && it.deletedAt == 0 }

    /**
     * Room only re-emits a query when a table it READS changes. The fake store re-emits on any write,
     * so a test that needs per-table invalidation puts here a flow that only changes when `cards`
     * changes.
     */
    var visibleCardsFlowOverride: Flow<List<CardEntity>>? = null

    override fun observeVisibleCards(): Flow<List<CardEntity>> =
        visibleCardsFlowOverride ?: store.observe { visible() }

    override fun observeAllCards(): Flow<List<CardEntity>> = store.observe { store.cards.values.toList() }

    override suspend fun getAllCards(): List<CardEntity> = store.read { store.cards.values.toList() }
}

// ── LabelDao ────────────────────────────────────────────────────────────────────────────────────

class FakeLabelDao(private val store: FakeDeckStore) : LabelDao {

    override suspend fun reassignBoardId(oldBoardId: Int, newBoardId: Int) {
        store.access()
        store.labels.values.filter { it.boardId == oldBoardId }
            .forEach { store.labels[it.id] = it.copy(boardId = newBoardId) }
        store.touch()
    }

    override suspend fun deleteLabelsRemovedOnServer(boardId: Int, serverIds: List<Int>) {
        store.access()
        store.labels.values
            .filter { it.boardId == boardId && it.syncStatus == SyncStatus.SYNCED && it.id !in serverIds }
            .forEach { store.deleteLabelCascade(it.id) }
        store.touch()
    }

    val insertedLabels = mutableListOf<LabelEntity>()
    val insertedCrossRefs = mutableListOf<CardLabelCrossRef>()

    /** Final state of the card→labels relations, to assert what a card **ends up** with. */
    val crossRefState: Map<Int, Set<Int>>
        get() = store.cardLabels.groupBy({ it.cardId }, { it.labelId }).mapValues { it.value.toSet() }

    override suspend fun getLabelById(labelId: Int): LabelEntity? = store.read { store.labels[labelId] }

    override suspend fun getLabelsByBoardIdSync(boardId: Int): List<LabelEntity> = store.read {
        store.labels.values.filter { it.boardId == boardId }
    }

    override suspend fun getVisibleLabelsByBoardId(boardId: Int): List<LabelEntity> = store.read {
        store.labels.values.filter { it.boardId == boardId && it.syncStatus != SyncStatus.PENDING_DELETE }
    }

    override suspend fun getPendingLabels(): List<LabelEntity> = store.read {
        store.labels.values.filter { it.isPending() }
    }

    private fun LabelEntity.isPending() = syncStatus in setOf(
        SyncStatus.PENDING_CREATE, SyncStatus.PENDING_UPDATE, SyncStatus.PENDING_DELETE
    )

    override fun observeLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<LabelEntity>> =
        store.observe { store.labels.values.filter { it.syncStatus == syncStatus } }

    override suspend fun getLabelsForCard(cardId: Int): List<LabelEntity> = store.read {
        store.cardLabels.filter { it.cardId == cardId }.mapNotNull { store.labels[it.labelId] }
    }

    // insertLabel / insertLabels are @Upsert: they update in place, they do not delete.
    override suspend fun insertLabel(label: LabelEntity) {
        store.access()
        insertedLabels.add(label)
        store.labels[label.id] = label
        store.touch()
    }

    override suspend fun insertLabelIfNotExists(label: LabelEntity) {
        store.access()
        insertedLabels.add(label)
        if (!store.labels.containsKey(label.id)) {
            store.labels[label.id] = label
            store.touch()
        }
    }

    override suspend fun insertLabels(labels: List<LabelEntity>) = labels.forEach { insertLabel(it) }

    override suspend fun updateSyncStatus(labelId: Int, syncStatus: SyncStatus) {
        store.access()
        store.labels[labelId]?.let { store.labels[labelId] = it.copy(syncStatus = syncStatus); store.touch() }
    }

    override suspend fun getAllLabels(): List<LabelEntity> = store.read { store.labels.values.toList() }

    override suspend fun deleteLabelById(labelId: Int) {
        store.access()
        store.deleteLabelCascade(labelId)
        store.touch()
    }

    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        store.access()
        val moved = store.cardLabels.filter { it.cardId == oldId }
        store.cardLabels.removeAll { it.cardId == oldId }
        moved.forEach { oldRelation ->
            store.cardLabels.removeAll { it.cardId == newId && it.labelId == oldRelation.labelId }
            store.cardLabels.add(oldRelation.copy(cardId = newId))
        }
        store.touch()
    }

    override suspend fun deleteCardLabelsByLabelId(labelId: Int) {
        store.access()
        store.cardLabels.removeAll { it.labelId == labelId }
        store.touch()
    }

    override suspend fun insertCardLabelCrossRef(crossRef: CardLabelCrossRef) {
        store.access()
        insertedCrossRefs.add(crossRef)
        // A real REPLACE: the primary key is (cardId, labelId), so inserting over an existing row REPLACES it.
        // Just adding it would leave two copies, and the old one would hide the new `syncStatus`.
        store.cardLabels.removeAll { it.cardId == crossRef.cardId && it.labelId == crossRef.labelId }
        store.cardLabels.add(crossRef)
        store.touch()
    }

    override suspend fun insertCardLabelCrossRefIfAbsent(crossRef: CardLabelCrossRef) {
        store.access()
        insertedCrossRefs.add(crossRef)
        val alreadyThere = store.cardLabels.any { it.cardId == crossRef.cardId && it.labelId == crossRef.labelId }
        if (!alreadyThere) {
            store.cardLabels.add(crossRef)
            store.touch()
        }
    }

    override suspend fun getVisibleLabelsForCard(cardId: Int): List<LabelEntity> = store.read {
        store.cardLabels
            .filter { it.cardId == cardId && it.syncStatus != SyncStatus.PENDING_DELETE }
            .mapNotNull { store.labels[it.labelId] }
    }

    override suspend fun getCardLabelCrossRefsByBoardId(boardId: Int): List<CardLabelCrossRef> = store.read {
        store.cardLabels.filter { store.stacks[store.cards[it.cardId]?.stackId]?.boardId == boardId }
    }

    override suspend fun getVisibleLabelsOnCards(boardId: Int): List<LabelOnCard> = store.read {
        store.cardLabels
            .filter { store.stacks[store.cards[it.cardId]?.stackId]?.boardId == boardId }
            .filter { it.syncStatus != SyncStatus.PENDING_DELETE }
            .mapNotNull { ref -> store.labels[ref.labelId]?.let { LabelOnCard(ref.cardId, it) } }
            .filter { it.label.syncStatus != SyncStatus.PENDING_DELETE }
            .sortedBy { it.label.id }
    }

    override suspend fun getCardLabelCrossRef(cardId: Int, labelId: Int): CardLabelCrossRef? = store.read {
        store.cardLabels.find { it.cardId == cardId && it.labelId == labelId }
    }

    override suspend fun updateCardLabelSyncStatus(cardId: Int, labelId: Int, syncStatus: SyncStatus) {
        store.access()
        val row = store.cardLabels.find { it.cardId == cardId && it.labelId == labelId } ?: return
        store.cardLabels.remove(row)
        store.cardLabels.add(row.copy(syncStatus = syncStatus))
        store.touch()
    }

    override suspend fun getCardLabelsBySyncStatus(syncStatus: SyncStatus): List<CardLabelCrossRef> = store.read {
        store.cardLabels.filter { it.syncStatus == syncStatus }
    }

    override fun observeCardLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<CardLabelCrossRef>> =
        store.observe { store.cardLabels.filter { it.syncStatus == syncStatus } }

    override suspend fun deleteSyncedCardLabelsForCard(cardId: Int, syncStatus: SyncStatus) {
        store.access()
        store.cardLabels.removeAll { it.cardId == cardId && it.syncStatus == syncStatus }
        store.touch()
    }

    override suspend fun getCardLabelCrossRefsByLabelId(labelId: Int): List<CardLabelCrossRef> = store.read {
        store.cardLabels.filter { it.labelId == labelId }
    }

    override suspend fun deleteCardLabel(cardId: Int, labelId: Int) {
        store.access()
        store.cardLabels.removeAll { it.cardId == cardId && it.labelId == labelId }
        store.touch()
    }

    override suspend fun deleteAllLabels() {
        store.access()
        store.labels.keys.toList().forEach { store.deleteLabelCascade(it) }
        store.touch()
    }
}

// ── AclRuleDao ──────────────────────────────────────────────────────────────────────────────────

class FakeAclRuleDao(private val store: FakeDeckStore) : AclRuleDao {

    override suspend fun insertAclRules(aclRules: List<AclRuleEntity>) = aclRules.forEach { store.aclRules[it.id] = it }

    override suspend fun getAclRulesByBoardId(boardId: Int): List<AclRuleEntity> = store.read {
        store.aclRules.values.filter { it.boardId == boardId }
    }

    override suspend fun deleteAclRulesByBoardId(boardId: Int) {
        store.access()
        store.aclRules.values.removeAll { it.boardId == boardId }
        store.touch()
    }
}

// ── CommentDao ──────────────────────────────────────────────────────────────────────────────────

class FakeCommentDao(private val store: FakeDeckStore) : CommentDao {

    /** `(oldId, newId)` pairs of `reassignCardId`. */
    val reassigned = mutableListOf<Pair<Int, Int>>()

    override suspend fun getVisibleCommentsByCardId(cardId: Int): List<CommentEntity> = store.read { visible(cardId) }

    private fun visible(cardId: Int) = store.comments.values
        .filter { it.cardId == cardId && it.syncStatus != SyncStatus.PENDING_DELETE }
        .sortedByDescending { it.creationDateTime }

    override suspend fun getCommentById(commentId: Int): CommentEntity? = store.read { store.comments[commentId] }

    override suspend fun getPendingComments(): List<CommentEntity> = store.read {
        store.comments.values.filter {
            it.syncStatus in setOf(SyncStatus.PENDING_CREATE, SyncStatus.PENDING_UPDATE, SyncStatus.PENDING_DELETE)
        }
    }

    override fun observeCommentsBySyncStatus(syncStatus: SyncStatus): Flow<List<CommentEntity>> =
        store.observe { store.comments.values.filter { it.syncStatus == syncStatus } }

    override suspend fun insertComment(comment: CommentEntity) {
        store.access()
        store.comments[comment.id] = comment
        store.touch()
    }

    override suspend fun insertComments(comments: List<CommentEntity>) = comments.forEach { insertComment(it) }

    override suspend fun updateSyncStatus(commentId: Int, syncStatus: SyncStatus) {
        store.access()
        store.comments[commentId]?.let {
            store.comments[commentId] = it.copy(syncStatus = syncStatus)
            store.touch()
        }
    }

    override suspend fun updateCommentMessage(commentId: Int, message: String, syncStatus: SyncStatus) {
        store.access()
        store.comments[commentId]?.let {
            store.comments[commentId] = it.copy(
                message = message,
                syncStatus = syncStatus,
                serverMessage = if (it.syncStatus == SyncStatus.SYNCED) it.message else it.serverMessage
            )
            store.touch()
        }
    }

    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        store.access()
        reassigned.add(oldId to newId)
        store.comments.values.filter { it.cardId == oldId }.forEach {
            store.comments[it.id] = it.copy(cardId = newId)
        }
        store.touch()
    }

    override suspend fun reassignReplyTo(oldId: Int, newId: Int) {
        store.access()
        store.comments.values.filter { it.replyTo == oldId }.forEach {
            store.comments[it.id] = it.copy(replyTo = newId)
        }
        store.touch()
    }

    override suspend fun deleteSyncedCommentsByCardId(cardId: Int) {
        store.access()
        store.comments.values.removeAll { it.cardId == cardId && it.syncStatus == SyncStatus.SYNCED }
        store.touch()
    }

    override suspend fun deleteCommentById(commentId: Int) {
        store.access()
        store.comments.remove(commentId)
        store.touch()
    }
}

// ── AssignedUserDao ─────────────────────────────────────────────────────────────────────────────

class FakeAssignedUserDao(private val store: FakeDeckStore) : AssignedUserDao {

    val insertedUsers = mutableListOf<AssignedUserEntity>()

    private fun rowsOf(cardId: Int, uid: String) =
        store.assignedUsers.filterValues { it.cardId == cardId && it.participantUid == uid }

    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        store.access()
        store.assignedUsers.filterValues { it.cardId == oldId }.forEach { (key, row) ->
            store.assignedUsers.remove(key)
            store.assignedUsers["${row.id}|$newId"] = row.copy(cardId = newId)
        }
    }

    override suspend fun getVisibleAssignedUsersForCard(
        cardId: Int,
        excludeStatus: SyncStatus
    ): List<AssignedUserEntity> = store.read {
        store.assignedUsers.values.filter { it.cardId == cardId && it.syncStatus != excludeStatus }
    }

    override fun observeVisibleAssignedUsers(excludeStatus: SyncStatus): Flow<List<AssignedUserEntity>> =
        store.observe { store.assignedUsers.values.filter { it.syncStatus != excludeStatus } }

    override suspend fun insertAssignedUser(assignedUser: AssignedUserEntity) {
        store.access()
        insertedUsers.add(assignedUser)
        store.assignedUsers["${assignedUser.id}|${assignedUser.cardId}"] = assignedUser
        store.touch()
    }

    override suspend fun updateSyncStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus) {
        store.access()
        rowsOf(cardId, participantUid).forEach { (key, row) ->
            store.assignedUsers[key] = row.copy(syncStatus = syncStatus)
        }
        store.touch()
    }

    override suspend fun deleteAssignedUser(cardId: Int, participantUid: String) {
        store.access()
        rowsOf(cardId, participantUid).keys.forEach { store.assignedUsers.remove(it) }
        store.touch()
    }

    override suspend fun deleteSyncedAssignedUsersForCard(cardId: Int, syncStatus: SyncStatus) {
        store.access()
        store.assignedUsers.values.removeAll { it.cardId == cardId && it.syncStatus == syncStatus }
        store.touch()
    }

    override suspend fun deleteAssignedUserWithStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus) {
        store.access()
        store.assignedUsers.values.removeAll {
            it.cardId == cardId && it.participantUid == participantUid && it.syncStatus == syncStatus
        }
        store.touch()
    }

    override suspend fun hasAssignedUserWithStatus(
        cardId: Int,
        participantUid: String,
        syncStatus: SyncStatus
    ): Boolean = store.read {
        store.assignedUsers.values.any {
            it.cardId == cardId && it.participantUid == participantUid && it.syncStatus == syncStatus
        }
    }

    override suspend fun getAssignedUsersBySyncStatus(syncStatus: SyncStatus): List<AssignedUserEntity> = store.read {
        store.assignedUsers.values.filter { it.syncStatus == syncStatus }
    }

    override fun observeAssignedUsersBySyncStatus(syncStatus: SyncStatus): Flow<List<AssignedUserEntity>> =
        store.observe { store.assignedUsers.values.filter { it.syncStatus == syncStatus } }

    override suspend fun getAssignedUserByCardAndUser(
        cardId: Int,
        participantUid: String
    ): AssignedUserEntity? = store.read {
        rowsOf(cardId, participantUid).values.firstOrNull()
    }

    override suspend fun getAssignedUsersByBoardId(boardId: Int): List<AssignedUserEntity> = store.read {
        store.assignedUsers.values.filter { au ->
            store.cards[au.cardId]?.let { store.stacks[it.stackId]?.boardId } == boardId
        }
    }
}

// ── AttachmentDao ───────────────────────────────────────────────────────────────────────────────

class FakeAttachmentDao(private val store: FakeDeckStore) : AttachmentDao {

    override suspend fun insertAttachments(attachments: List<AttachmentEntity>) {
        store.access()
        attachments.forEach { store.attachments[it.id to it.type] = it }
        store.touch()
    }

    override suspend fun deleteAttachmentsForCard(cardId: Int) {
        store.access()
        store.attachments.values.removeAll { it.cardId == cardId }
        store.touch()
    }

    override suspend fun getAttachmentsForCard(cardId: Int): List<AttachmentEntity> = store.read {
        store.attachments.values.filter { it.cardId == cardId }
    }

    override suspend fun getAttachmentsByBoardId(boardId: Int): List<AttachmentEntity> = store.read {
        store.attachments.values.filter { att ->
            store.cards[att.cardId]?.let { store.stacks[it.stackId]?.boardId } == boardId
        }
    }

    override suspend fun deleteAttachment(attachmentId: Int, type: String) {
        store.access()
        store.attachments.remove(attachmentId to type)
        store.touch()
    }
}

// ── PendingCloneOpDao ───────────────────────────────────────────────────────────────────────────

class FakePendingCloneOpDao(private val store: FakeDeckStore) : PendingCloneOpDao {

    val ops: MutableList<PendingCloneOpEntity> get() = store.cloneOps

    override suspend fun insert(op: PendingCloneOpEntity) {
        store.access()
        store.cloneOps.removeAll { it.tempCardId == op.tempCardId }
        store.cloneOps.add(op)
        store.touch()
    }

    override suspend fun getAll(): List<PendingCloneOpEntity> = store.read { store.cloneOps.toList() }

    override suspend fun deleteByTempCardId(tempCardId: Int) {
        store.access()
        store.cloneOps.removeAll { it.tempCardId == tempCardId }
        store.touch()
    }

    override suspend fun reassignSourceId(oldId: Int, newId: Int) {
        store.access()
        for (i in store.cloneOps.indices) {
            if (store.cloneOps[i].sourceCardId == oldId) {
                store.cloneOps[i] = store.cloneOps[i].copy(sourceCardId = newId)
            }
        }
        store.touch()
    }

    override suspend fun deleteAll() {
        store.access()
        store.cloneOps.clear()
        store.touch()
    }

    override suspend fun count(): Int = store.read { store.cloneOps.size }
}

// ── DeckDatabase ────────────────────────────────────────────────────────────────────────────────

/**
 * The complete fake database: the 9 DAOs over one [FakeDeckStore], so cascades cross from one
 * table to another just as on the phone. The Deck repositories receive the whole database, so
 * `Repo(api, FakeDeckDatabase(), settings)` is enough.
 */
@Suppress("NOTHING_TO_OVERRIDE")
class FakeDeckDatabase(val store: FakeDeckStore = FakeDeckStore()) : DeckDatabase() {

    val boards = FakeBoardDao(store)
    val stacksDao = FakeStackDao(store)
    val cardsDao = FakeCardDao(store)
    val labelsDao = FakeLabelDao(store)
    val acl = FakeAclRuleDao(store)
    val assignees = FakeAssignedUserDao(store)
    val attachmentsDao = FakeAttachmentDao(store)
    val commentsDao = FakeCommentDao(store)
    val cloneOps = FakePendingCloneOpDao(store)

    override fun boardDao(): BoardDao = boards
    override fun stackDao(): StackDao = stacksDao
    override fun cardDao(): CardDao = cardsDao
    override fun labelDao(): LabelDao = labelsDao
    override fun aclRuleDao(): AclRuleDao = acl
    override fun assignedUserDao(): AssignedUserDao = assignees
    override fun attachmentDao(): AttachmentDao = attachmentsDao
    override fun commentDao(): CommentDao = commentsDao
    override fun pendingCloneOpDao(): PendingCloneOpDao = cloneOps

    override fun createInvalidationTracker(): androidx.room.InvalidationTracker = throw NotImplementedError()
    override fun clearAllTables() {}
}

/** The last thing sent in a card PUT, to check the `Patch<T>` merge. */
data class UpdateCardArgs(
    val title: String?,
    val description: String?,
    val order: Int?,
    val duedate: String?,
    val done: String?,
    val color: String?,
    val startdate: String?,
    val archived: Boolean?
)

// ── DeckApi ─────────────────────────────────────────────────────────────────────────────────────

/** Fake Deck API: everything throws by default; each test fills in only what its route calls. */
class FakeDeckApi : DeckApi {
    var getCardResult: CardDTO? = null
    var createCardResult: CardDTO? = null
    var updateCardResult: CardDTO? = null
    var lastUpdateCardArgs: UpdateCardArgs? = null
    var deleteCardSuccess: Boolean = false
    var reorderCardResult: List<CardDTO>? = null
    var assignUserResult: AssignedUserDTO? = null
    var assignLabelSuccess: Boolean = false
    var removeLabelSuccess: Boolean = false
    /** If set, card label calls throw this. */
    var assignLabelError: Throwable? = null
    var removeLabelError: Throwable? = null
    /** If set, those calls throw this. For the 403 tests. */
    var createCardError: Throwable? = null

    /**
     * Like the real server: a call with the temporary id of a card that has not uploaded yet returns
     * 403.
     */
    var rejectsTemporaryIds = false

    private fun rejectIfTemporary(cardId: Int) {
        if (rejectsTemporaryIds && cardId < 0) throw HttpException(403, "Forbidden")
    }

    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO {
        rejectIfTemporary(cardId)
        return getCardResult ?: throw RuntimeException("API error: getCard")
    }

    override suspend fun createCard(
        boardId: Int,
        stackId: Int,
        title: String,
        type: String,
        description: String?,
        order: Int?,
        duedate: String?
    ): CardDTO {
        createCardError?.let { throw it }
        return createCardResult ?: throw RuntimeException("API error: createCard")
    }

    var cloneCardError: Throwable? = null
    var cloneCardCalls = 0

    /** Runs while the server is making the copy. */
    var whileCloning: suspend () -> Unit = {}

    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO {
        cloneCardCalls++
        cloneCardError?.let { throw it }
        whileCloning()
        return createCardResult ?: throw RuntimeException("API error: cloneCard")
    }

    override suspend fun updateCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        title: String?,
        description: String?,
        type: String?,
        owner: String?,
        order: Int?,
        duedate: String?,
        archived: Boolean?,
        done: String?,
        color: String?,
        startdate: String?
    ): CardDTO {
        rejectIfTemporary(cardId)
        lastUpdateCardArgs = UpdateCardArgs(title, description, order, duedate, done, color, startdate, archived)
        return updateCardResult ?: throw RuntimeException("API error: updateCard")
    }

    var deleteCardError: Throwable? = null
    var reorderCardError: Throwable? = null

    override suspend fun deleteCard(boardId: Int, stackId: Int, cardId: Int) {
        deleteCardError?.let { throw it }
        if (!deleteCardSuccess) throw RuntimeException("API error: deleteCard")
    }

    override suspend fun reorderCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int?
    ): List<CardDTO> {
        reorderCardError?.let { throw it }
        return reorderCardResult ?: throw RuntimeException("API error: reorderCard")
    }

    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO {
        rejectIfTemporary(cardId)
        return assignUserResult ?: throw RuntimeException("API error: assignUser")
    }

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        rejectIfTemporary(cardId)
        assignLabelError?.let { throw it }
        if (!assignLabelSuccess) throw RuntimeException("API error: assignLabel")
    }

    /** What happens on the device while the server prepares the answer of `getBoards`. */
    var whileDownloading: () -> Unit = {}

    // Unused methods
    var boardsResponse: BoardsResponse? = null
    val boardsIfNoneMatch = mutableListOf<String?>()
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): BoardsResponse {
        boardsIfNoneMatch += ifNoneMatch
        whileDownloading()
        return boardsResponse ?: throw NotImplementedError()
    }
    var createBoardError: Throwable? = null
    override suspend fun createBoard(title: String, color: String): BoardDTO =
        throw (createBoardError ?: NotImplementedError())
    /** What the server answers when asked for a board; `null` = it cannot be reached. */
    var getBoardResult: BoardDTO? = null
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO =
        getBoardResult ?: throw RuntimeException("no network")
    /** If set, those calls throw this. For the 403 tests. */
    var updateBoardError: Throwable? = null
    var deleteBoardError: Throwable? = null

    /** Title, color and archived of each `updateBoard`. The board stays like that, as on the server. */
    val updatedBoards = mutableListOf<Triple<String?, String?, Boolean?>>()
    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO {
        updateBoardError?.let { throw it }
        updatedBoards += Triple(title, color, archived)
        return getBoardResult!!.copy(title = title!!, color = color!!, archived = archived!!)
    }
    var lastAcl: Pair<Int, String>? = null
    override suspend fun deleteBoard(boardId: Int) {
        throw (deleteBoardError ?: NotImplementedError())
    }

    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO {
        lastAcl = type to participant
        return AclRuleDTO(id = 1, participant = OwnerDTO(primaryKey = participant, uid = participant), type = type, boardId = boardId)
    }
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    /** Response of `GET /boards/{id}/stacks`: used by the `StackRepositoryImpl` tests. */
    var getStacksResult: StacksResponse? = null

    /** If set, `getStacks` throws this (e.g. no network). */
    var getStacksError: Throwable? = null
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse {
        getStacksError?.let { throw it }
        return getStacksResult ?: throw NotImplementedError()
    }
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()

    /** If set, `createStack` throws this instead of answering. For the 403 tests. */
    var createStackError: Throwable? = null

    var createStackResult: StackDTO? = null

    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO =
        createStackResult ?: throw (createStackError ?: NotImplementedError())
    /** List, title and order of each `updateStack`. */
    val updatedStacks = mutableListOf<Triple<Int, String?, Int?>>()
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO {
        updatedStacks += Triple(stackId, title, order)
        return StackDTO(id = stackId, title = title!!, boardId = boardId, lastModified = 1, order = order!!)
    }
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        removeLabelError?.let { throw it }
        if (!removeLabelSuccess) throw RuntimeException("API error: removeLabel")
    }

    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()

    /** The last transfer requested, to check that the right uid arrives. */
    var lastTransferOwner: Pair<Int, String>? = null
    var transferOwnerError: Throwable? = null

    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) {
        lastTransferOwner = boardId to newOwner
        transferOwnerError?.let { throw it }
    }
}

// ── ActivityApi ─────────────────────────────────────────────────────────────────────────────────

/** `BoardRepositoryImpl` asks for it in its constructor but does not use it in the sync routes. */
class StubActivityApi : ActivityApi {
    /** The cards whose activity has been asked for. */
    val cards = mutableListOf<Int>()

    override suspend fun getBoardActivity(boardId: Int): List<ActivityDTO> = emptyList()
    override suspend fun getCardActivity(cardId: Int): List<ActivityDTO> {
        cards += cardId
        return emptyList()
    }
}

// ── Builders ────────────────────────────────────────────────────────────────────────────────────
// Entities with reasonable default values: the test only names what matters to it.

fun deckBoard(
    id: Int,
    title: String = "Board $id",
    ownerUid: String = "testuser",
    lastModified: Long = 1_000L,
    etag: String? = "etag-$id",
    deletedAt: Int = 0,
    archived: Boolean = false,
    syncStatus: SyncStatus = SyncStatus.SYNCED
) = BoardEntity(
    id = id,
    title = title,
    color = "0082c9",
    archived = archived,
    ownerUid = ownerUid,
    ownerDisplayName = ownerUid,
    lastModified = lastModified,
    etag = etag,
    shared = 0,
    deletedAt = deletedAt,
    permissionRead = true,
    permissionEdit = true,
    permissionManage = true,
    permissionShare = true,
    settingsNotifyDue = "assigned",
    settingsCalendar = true,
    cachedAt = 0L,
    syncStatus = syncStatus
)

fun deckStack(
    id: Int,
    boardId: Int,
    title: String = "Stack $id",
    order: Int = 0,
    lastModified: Long = 1_000L,
    deletedAt: Int = 0,
    syncStatus: SyncStatus = SyncStatus.SYNCED
) = StackEntity(
    id = id,
    title = title,
    boardId = boardId,
    deletedAt = deletedAt,
    lastModified = lastModified,
    order = order,
    etag = null,
    syncStatus = syncStatus,
    cachedAt = 0L
)

fun deckCard(
    id: Int,
    stackId: Int,
    title: String = "Card $id",
    description: String? = null,
    order: Int = 0,
    owner: String = "testuser",
    lastModified: Long = 1_000L,
    deletedAt: Int = 0,
    archived: Boolean = false,
    syncStatus: SyncStatus = SyncStatus.SYNCED
) = CardEntity(
    id = id,
    stackId = stackId,
    title = title,
    description = description,
    type = "plain",
    order = order,
    archived = archived,
    done = null,
    duedate = null,
    owner = owner,
    lastModified = lastModified,
    createdAt = 0L,
    deletedAt = deletedAt,
    commentsUnread = 0,
    commentsCount = 0,
    attachmentCount = 0,
    overdue = 0,
    etag = null,
    cachedAt = 0L,
    syncStatus = syncStatus
)

fun deckLabel(
    id: Int,
    boardId: Int,
    title: String = "Label $id",
    syncStatus: SyncStatus = SyncStatus.SYNCED
) = LabelEntity(
    id = id,
    boardId = boardId,
    title = title,
    color = "31CC7C",
    etag = null,
    lastModified = 1_000L,
    cachedAt = 0L,
    syncStatus = syncStatus
)

fun deckAclRule(
    id: Int,
    boardId: Int,
    participantUid: String = "otheruser",
    owner: Boolean = false
) = AclRuleEntity(
    id = id,
    boardId = boardId,
    participantPrimaryKey = participantUid,
    participantUid = participantUid,
    participantDisplayname = participantUid,
    participantType = 0,
    type = 0,
    permissionEdit = true,
    permissionShare = false,
    permissionManage = false,
    owner = owner
)

fun deckComment(
    id: Int,
    cardId: Int,
    message: String = "Comment $id",
    syncStatus: SyncStatus = SyncStatus.SYNCED
) = CommentEntity(
    id = id,
    cardId = cardId,
    message = message,
    actorId = "testuser",
    actorType = "users",
    actorDisplayName = "Test User",
    creationDateTime = "2026-07-29T10:00:00+00:00",
    replyTo = null,
    cachedAt = 0L,
    syncStatus = syncStatus
)
