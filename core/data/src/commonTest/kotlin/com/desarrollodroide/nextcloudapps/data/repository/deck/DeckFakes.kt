package com.desarrollodroide.nextcloudapps.data.repository.deck

import com.desarrollodroide.nextcloudapps.data.database.DeckDatabase
import com.desarrollodroide.nextcloudapps.data.database.dao.AclRuleDao
import com.desarrollodroide.nextcloudapps.data.database.dao.AssignedUserDao
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.data.database.dao.AttachmentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.BoardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CardDao
import com.desarrollodroide.nextcloudapps.data.database.dao.CommentDao
import com.desarrollodroide.nextcloudapps.data.database.dao.LabelDao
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
import com.desarrollodroide.nextcloudapps.data.database.entities.relations.BoardWithStacks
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
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Harness de tests de Deck (`AND-29`).
 *
 * Las rutas que **borran** datos de Deck —barrido de tableros huérfanos, limpieza de cards al
 * sincronizar un stack, sustitución de una card temporal por la real— nunca han tenido cobertura,
 * y no por pereza: `BoardRepositoryImpl` y `StackRepositoryImpl` reciben la `DeckDatabase` entera y
 * hacía falta falsear ~90 métodos de DAO repartidos en 9 interfaces. Cada arreglo de pérdida de
 * datos se ha ido verificando a mano en el emulador. Esto es lo que faltaba para poder escribirlos.
 *
 * Lo importante no es que compile, es que **se comporte como Room**:
 *
 * 1. **CASCADE.** El esquema encadena `board → stacks → cards → (comentarios, asignados, adjuntos,
 *    etiquetas de la card)`, y también `board → labels/acl` y `label → etiquetas de la card`.
 *    Un fake con mapas independientes deja pasar exactamente los bugs que buscamos: borrar un stack
 *    y que "sobrevivan" sus cards en el fake cuando en el móvil ya no están.
 * 2. **`@Insert(REPLACE)` es DELETE + INSERT.** Con las claves ajenas activadas —Room las activa—
 *    reinsertar una fila que ya existe **dispara la cascada** y se lleva por delante a sus hijos.
 *    Es el pisotón que documenta el propio `BoardDao.insertBoard`, y por el que existen los
 *    `insertXIfNotExists` y los `@Upsert`. Aquí se reproduce tal cual.
 * 3. **Los `observeX()` reaccionan.** Cualquier escritura despierta a los flows, como hace el
 *    invalidation tracker de Room.
 *
 * Lo que **no** cubre: transacciones (no hay rollback), tipos/colaciones de SQLite, y el orden de
 * los `ORDER BY` solo se respeta donde el test lo mira. Para eso hace falta un test instrumentado.
 */
class FakeDeckStore {

    val boards = linkedMapOf<Int, BoardEntity>()
    val stacks = linkedMapOf<Int, StackEntity>()
    val cards = linkedMapOf<Int, CardEntity>()
    val labels = linkedMapOf<Int, LabelEntity>()
    val aclRules = linkedMapOf<Int, AclRuleEntity>()
    val comments = linkedMapOf<Int, CommentEntity>()
    val attachments = linkedMapOf<Int, AttachmentEntity>()
    val cardLabels = mutableSetOf<CardLabelCrossRef>()
    /** Clave compuesta `cardId|participantUid`, que es por la que preguntan los DAO. */
    val assignedUsers = linkedMapOf<String, AssignedUserEntity>()
    val cloneOps = mutableListOf<PendingCloneOpEntity>()

    private val revision = MutableStateFlow(0)

    /** Despierta a los `observeX()`, igual que el invalidation tracker de Room tras un write. */
    fun touch() {
        revision.value += 1
    }

    /** Un flow que reemite el resultado de [query] con cada escritura. */
    fun <T> observe(query: () -> T): Flow<T> = revision.map { query() }

    // ── Cascadas (ON DELETE CASCADE del esquema) ────────────────────────────────────────────────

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

    /** Ids borrados, en orden. Útil para distinguir "no lo tocó" de "lo borró y lo volvió a meter". */
    val deletedBoardIds = mutableListOf<Int>()

    private fun visible() = store.boards.values
        .filter { it.syncStatus != SyncStatus.PENDING_DELETE && it.deletedAt == 0 }
        .sortedByDescending { it.lastModified }

    private fun withAcl(board: BoardEntity) =
        BoardWithAcl(board, store.aclRules.values.filter { it.boardId == board.id })

    override fun observeBoards(): Flow<List<BoardEntity>> = store.observe { visible() }

    override fun observeBoardsWithAcl(): Flow<List<BoardWithAcl>> =
        store.observe { visible().map { withAcl(it) } }

    override suspend fun getBoardById(boardId: Int): BoardEntity? =
        store.boards[boardId]?.takeIf { it.deletedAt == 0 }

    override fun observeBoardWithAcl(boardId: Int): Flow<BoardWithAcl?> =
        store.observe { store.boards[boardId]?.takeIf { it.deletedAt == 0 }?.let { withAcl(it) } }

    override fun observeBoardWithStacks(boardId: Int): Flow<BoardWithStacks?> = store.observe {
        store.boards[boardId]?.takeIf { it.deletedAt == 0 }?.let { board ->
            BoardWithStacks(
                board = board,
                stacks = store.stacks.values.filter { it.boardId == boardId },
                labels = store.labels.values.filter { it.boardId == boardId }
            )
        }
    }

    override suspend fun insertBoardIfNotExists(board: BoardEntity): Long {
        if (store.boards.containsKey(board.id)) return -1
        store.boards[board.id] = board
        store.touch()
        return board.id.toLong()
    }

    @Suppress("DEPRECATION")
    override suspend fun insertBoard(board: BoardEntity) = replace(board)

    override suspend fun insertBoards(boards: List<BoardEntity>) = boards.forEach { replace(it) }

    /**
     * `@Insert(REPLACE)`: si la fila ya estaba, SQLite la **borra** antes de insertar la nueva, y con
     * las claves ajenas activas eso arrastra stacks, etiquetas y ACL del tablero. Es justo lo que
     * avisa el `@Deprecated` de `BoardDao.insertBoard`.
     */
    private fun replace(board: BoardEntity) {
        if (store.boards.containsKey(board.id)) store.deleteBoardCascade(board.id)
        store.boards[board.id] = board
        store.touch()
    }

    override suspend fun updateBoard(board: BoardEntity) {
        // @Update es un UPDATE de verdad: no toca a los hijos.
        if (store.boards.containsKey(board.id)) {
            store.boards[board.id] = board
            store.touch()
        }
    }

    override suspend fun deleteBoard(board: BoardEntity) = deleteBoardById(board.id)

    override suspend fun deleteBoardById(boardId: Int) {
        if (!store.boards.containsKey(boardId)) return
        deletedBoardIds.add(boardId)
        store.deleteBoardCascade(boardId)
        store.touch()
    }

    override suspend fun deleteAllBoards() {
        store.boards.keys.toList().forEach { deleteBoardById(it) }
    }

    override suspend fun getBoardsBySyncStatus(status: SyncStatus): List<BoardEntity> =
        store.boards.values.filter { it.syncStatus == status }

    override fun observeBoardsBySyncStatus(status: SyncStatus): Flow<List<BoardEntity>> =
        store.observe { store.boards.values.filter { it.syncStatus == status } }

    override suspend fun updateSyncStatus(boardId: Int, status: SyncStatus) {
        store.boards[boardId]?.let { store.boards[boardId] = it.copy(syncStatus = status); store.touch() }
    }

    override suspend fun undoLocalDelete(boardId: Int) {
        store.boards[boardId]?.let {
            store.boards[boardId] = it.copy(syncStatus = SyncStatus.SYNCED, deletedAt = 0)
            store.touch()
        }
    }

    override suspend fun discardLocalUpdate(boardId: Int) {
        store.boards[boardId]?.let {
            store.boards[boardId] = it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 0)
            store.touch()
        }
    }

    override suspend fun getAllBoardsSync(): List<BoardEntity> =
        store.boards.values.sortedByDescending { it.lastModified }

    override suspend fun getPendingCreateBoardsCount(): Int = count(SyncStatus.PENDING_CREATE)
    override suspend fun getPendingUpdateBoardsCount(): Int = count(SyncStatus.PENDING_UPDATE)
    override suspend fun getPendingDeleteBoardsCount(): Int = count(SyncStatus.PENDING_DELETE)

    private fun count(status: SyncStatus) = store.boards.values.count { it.syncStatus == status }

    override suspend fun clearBoardEtag(boardId: Int) {
        store.boards[boardId]?.let { store.boards[boardId] = it.copy(etag = null); store.touch() }
    }
}

// ── StackDao ────────────────────────────────────────────────────────────────────────────────────

class FakeStackDao(private val store: FakeDeckStore) : StackDao {

    val deletedStackIds = mutableListOf<Int>()

    /** Acceso directo por comodidad de los tests, igual que antes de compartir el harness. */
    val stacks: MutableMap<Int, StackEntity> get() = store.stacks

    private fun byBoard(boardId: Int) = store.stacks.values
        .filter { it.boardId == boardId && it.deletedAt == 0 }
        .sortedBy { it.order }

    override fun observeStacksByBoardId(boardId: Int): Flow<List<StackEntity>> =
        store.observe { byBoard(boardId) }

    override suspend fun getStacksByBoardId(boardId: Int): List<StackEntity> = byBoard(boardId)

    override suspend fun getStackById(stackId: Int): StackEntity? = store.stacks[stackId]

    override suspend fun insertStackIfNotExists(stack: StackEntity): Long {
        if (store.stacks.containsKey(stack.id)) return -1
        store.stacks[stack.id] = stack
        store.touch()
        return stack.id.toLong()
    }

    override suspend fun updateStack(stack: StackEntity) {
        if (store.stacks.containsKey(stack.id)) {
            store.stacks[stack.id] = stack
            store.touch()
        }
    }

    override suspend fun deleteStack(stack: StackEntity) = deleteStackById(stack.id)

    override suspend fun deleteStacksByBoardId(boardId: Int) {
        store.stacks.values.filter { it.boardId == boardId }.map { it.id }.forEach { deleteStackById(it) }
    }

    override suspend fun deleteStackById(stackId: Int) {
        if (!store.stacks.containsKey(stackId)) return
        deletedStackIds.add(stackId)
        store.deleteStackCascade(stackId)
        store.touch()
    }

    override suspend fun getStacksBySyncStatus(status: SyncStatus): List<StackEntity> =
        store.stacks.values.filter { it.syncStatus == status }

    override fun observeStacksBySyncStatus(status: SyncStatus): Flow<List<StackEntity>> =
        store.observe { store.stacks.values.filter { it.syncStatus == status } }

    override suspend fun updateSyncStatus(stackId: Int, status: SyncStatus) {
        store.stacks[stackId]?.let { store.stacks[stackId] = it.copy(syncStatus = status); store.touch() }
    }

    override suspend fun undoLocalDelete(stackId: Int) {
        store.stacks[stackId]?.let {
            store.stacks[stackId] = it.copy(syncStatus = SyncStatus.SYNCED, deletedAt = 0)
            store.touch()
        }
    }

    override suspend fun discardLocalUpdate(stackId: Int) {
        store.stacks[stackId]?.let {
            store.stacks[stackId] = it.copy(syncStatus = SyncStatus.SYNCED, lastModified = 0)
            store.touch()
        }
    }

    override suspend fun getPendingCreateStacksCount(boardId: Int) = count(boardId, SyncStatus.PENDING_CREATE)
    override suspend fun getPendingUpdateStacksCount(boardId: Int) = count(boardId, SyncStatus.PENDING_UPDATE)
    override suspend fun getPendingDeleteStacksCount(boardId: Int) = count(boardId, SyncStatus.PENDING_DELETE)

    override suspend fun getTotalPendingCreateStacksCount() = count(null, SyncStatus.PENDING_CREATE)
    override suspend fun getTotalPendingUpdateStacksCount() = count(null, SyncStatus.PENDING_UPDATE)
    override suspend fun getTotalPendingDeleteStacksCount() = count(null, SyncStatus.PENDING_DELETE)

    private fun count(boardId: Int?, status: SyncStatus) = store.stacks.values
        .count { it.syncStatus == status && (boardId == null || it.boardId == boardId) }
}

// ── CardDao ─────────────────────────────────────────────────────────────────────────────────────

class FakeCardDao(private val store: FakeDeckStore) : CardDao {

    val updatedCards = mutableListOf<CardEntity>()
    val deletedCardIds = mutableListOf<Int>()

    val cards: MutableMap<Int, CardEntity> get() = store.cards

    private fun boardOf(card: CardEntity): Int? = store.stacks[card.stackId]?.boardId

    override suspend fun getCardById(cardId: Int): CardEntity? = store.cards[cardId]

    override suspend fun getCardsByStackId(stackId: Int): List<CardEntity> =
        store.cards.values.filter { it.stackId == stackId }

    override suspend fun getVisibleCardsByStackId(stackId: Int, excludeStatus: SyncStatus): List<CardEntity> =
        store.cards.values.filter { it.stackId == stackId && it.syncStatus != excludeStatus && it.deletedAt == 0 }

    override fun observeCardsByBoardId(boardId: Int): Flow<List<CardEntity>> =
        store.observe { store.cards.values.filter { boardOf(it) == boardId } }

    /**
     * `@Insert(REPLACE)`. Reinsertar una card que ya existe **borra la anterior**, y la cascada se
     * lleva sus comentarios, asignados, adjuntos y etiquetas. Por eso el repositorio distingue entre
     * crear y actualizar en vez de reinsertar siempre.
     */
    override suspend fun insertCard(card: CardEntity) {
        if (store.cards.containsKey(card.id)) store.deleteCardCascade(card.id)
        store.cards[card.id] = card
        store.touch()
    }

    override suspend fun insertCardIfNotExists(card: CardEntity): Long {
        if (store.cards.containsKey(card.id)) return -1
        store.cards[card.id] = card
        store.touch()
        return card.id.toLong()
    }

    override suspend fun updateCard(card: CardEntity) {
        if (!store.cards.containsKey(card.id)) return
        store.cards[card.id] = card
        updatedCards.add(card)
        store.touch()
    }

    override suspend fun deleteCard(card: CardEntity) = deleteCardById(card.id)

    override suspend fun deleteCardById(cardId: Int) {
        if (!store.cards.containsKey(cardId)) return
        deletedCardIds.add(cardId)
        store.deleteCardCascade(cardId)
        store.touch()
    }

    override suspend fun getCardsBySyncStatus(status: SyncStatus): List<CardEntity> =
        store.cards.values.filter { it.syncStatus == status }

    override fun observeCardsBySyncStatus(status: SyncStatus): Flow<List<CardEntity>> =
        store.observe { store.cards.values.filter { it.syncStatus == status } }

    override suspend fun getPendingCreateCardsCount(): Int = count(SyncStatus.PENDING_CREATE)
    override suspend fun getPendingUpdateCardsCount(): Int = count(SyncStatus.PENDING_UPDATE)
    override suspend fun getPendingDeleteCardsCount(): Int = count(SyncStatus.PENDING_DELETE)

    private fun count(status: SyncStatus) = store.cards.values.count { it.syncStatus == status }

    /** COMMON-14: lo que el usuario puede ver — sin lo que está pendiente de borrarse. */
    private fun visible() = store.cards.values
        .filter { it.syncStatus != SyncStatus.PENDING_DELETE && it.deletedAt == 0 }

    /**
     * Room sólo reemite una consulta cuando cambia una tabla que LEE. El store falso reemite con
     * cualquier escritura, así que un test que necesite la invalidación por tabla pone aquí un flujo
     * que sólo cambia cuando cambia `cards`.
     */
    var visibleCardsFlowOverride: Flow<List<CardEntity>>? = null

    override fun observeVisibleCards(): Flow<List<CardEntity>> =
        visibleCardsFlowOverride ?: store.observe { visible() }

    override suspend fun getVisibleCards(): List<CardEntity> = visible()

    override fun observeCardsWithDueDate(): Flow<List<CardEntity>> =
        store.observe { store.cards.values.filter { it.duedate != null && it.deletedAt == 0 } }

    override suspend fun getCardsWithDueDate(): List<CardEntity> =
        store.cards.values.filter { it.duedate != null && it.deletedAt == 0 }

    override fun observeAllCards(): Flow<List<CardEntity>> = store.observe { store.cards.values.toList() }

    override suspend fun getAllCards(): List<CardEntity> = store.cards.values.toList()
}

// ── LabelDao ────────────────────────────────────────────────────────────────────────────────────

class FakeLabelDao(private val store: FakeDeckStore) : LabelDao {

    val insertedLabels = mutableListOf<LabelEntity>()
    val insertedCrossRefs = mutableListOf<CardLabelCrossRef>()
    val deletedCardLabelCardIds = mutableListOf<Int>()

    /** Estado final de las relaciones card→etiquetas, para afirmar con qué **acaba** una card. */
    val crossRefState: Map<Int, Set<Int>>
        get() = store.cardLabels.groupBy({ it.cardId }, { it.labelId }).mapValues { it.value.toSet() }

    override fun getLabelsByBoardId(boardId: Int): Flow<List<LabelEntity>> =
        store.observe { store.labels.values.filter { it.boardId == boardId } }

    override suspend fun getLabelsByBoardIdSync(boardId: Int): List<LabelEntity> =
        store.labels.values.filter { it.boardId == boardId }

    override suspend fun getVisibleLabelsByBoardId(boardId: Int): List<LabelEntity> =
        store.labels.values.filter { it.boardId == boardId && it.syncStatus != SyncStatus.PENDING_DELETE }

    override suspend fun getPendingLabels(): List<LabelEntity> = store.labels.values.filter { it.isPending() }

    override suspend fun getPendingLabelsByBoardId(boardId: Int): List<LabelEntity> =
        store.labels.values.filter { it.boardId == boardId && it.isPending() }

    private fun LabelEntity.isPending() = syncStatus in setOf(
        SyncStatus.PENDING_CREATE, SyncStatus.PENDING_UPDATE, SyncStatus.PENDING_DELETE
    )

    override fun observeLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<LabelEntity>> =
        store.observe { store.labels.values.filter { it.syncStatus == syncStatus } }

    override suspend fun getLabelsForCard(cardId: Int): List<LabelEntity> =
        store.cardLabels.filter { it.cardId == cardId }.mapNotNull { store.labels[it.labelId] }

    // insertLabel / insertLabels son @Upsert (arreglo C4): actualizan en su sitio, no borran.
    override suspend fun insertLabel(label: LabelEntity) {
        insertedLabels.add(label)
        store.labels[label.id] = label
        store.touch()
    }

    override suspend fun insertLabelIfNotExists(label: LabelEntity) {
        insertedLabels.add(label)
        if (!store.labels.containsKey(label.id)) {
            store.labels[label.id] = label
            store.touch()
        }
    }

    override suspend fun insertLabels(labels: List<LabelEntity>) = labels.forEach { insertLabel(it) }

    override suspend fun updateSyncStatus(labelId: Int, syncStatus: SyncStatus) {
        store.labels[labelId]?.let { store.labels[labelId] = it.copy(syncStatus = syncStatus); store.touch() }
    }

    override suspend fun deleteLabelsByBoardId(boardId: Int) {
        store.labels.values.filter { it.boardId == boardId }.map { it.id }.forEach { store.deleteLabelCascade(it) }
        store.touch()
    }

    override suspend fun deleteSyncedLabelsByBoardId(boardId: Int) {
        store.labels.values
            .filter { it.boardId == boardId && it.syncStatus == SyncStatus.SYNCED }
            .map { it.id }
            .forEach { store.deleteLabelCascade(it) }
        store.touch()
    }

    override suspend fun deleteLabelById(labelId: Int) {
        store.deleteLabelCascade(labelId)
        store.touch()
    }

    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        val movidas = store.cardLabels.filter { it.cardId == oldId }
        store.cardLabels.removeAll { it.cardId == oldId }
        movidas.forEach { vieja ->
            store.cardLabels.removeAll { it.cardId == newId && it.labelId == vieja.labelId }
            store.cardLabels.add(vieja.copy(cardId = newId))
        }
        store.touch()
    }

    override suspend fun deleteCardLabelsByLabelId(labelId: Int) {
        store.cardLabels.removeAll { it.labelId == labelId }
        store.touch()
    }

    override suspend fun insertCardLabelCrossRef(crossRef: CardLabelCrossRef) {
        insertedCrossRefs.add(crossRef)
        // REPLACE de verdad: la clave primaria es (cardId, labelId), así que insertar sobre una
        // fila existente la SUSTITUYE. Añadirla sin más duplicaba, y con `syncStatus` encima la
        // copia vieja tapaba a la nueva.
        store.cardLabels.removeAll { it.cardId == crossRef.cardId && it.labelId == crossRef.labelId }
        store.cardLabels.add(crossRef)
        store.touch()
    }

    override suspend fun insertCardLabelCrossRefIfAbsent(crossRef: CardLabelCrossRef) {
        insertedCrossRefs.add(crossRef)
        val yaEsta = store.cardLabels.any { it.cardId == crossRef.cardId && it.labelId == crossRef.labelId }
        if (!yaEsta) {
            store.cardLabels.add(crossRef)
            store.touch()
        }
    }

    override suspend fun getVisibleLabelsForCard(cardId: Int): List<LabelEntity> =
        store.cardLabels
            .filter { it.cardId == cardId && it.syncStatus != SyncStatus.PENDING_DELETE }
            .mapNotNull { store.labels[it.labelId] }

    override suspend fun getCardLabelCrossRef(cardId: Int, labelId: Int): CardLabelCrossRef? =
        store.cardLabels.find { it.cardId == cardId && it.labelId == labelId }

    override suspend fun updateCardLabelSyncStatus(cardId: Int, labelId: Int, syncStatus: SyncStatus) {
        val fila = store.cardLabels.find { it.cardId == cardId && it.labelId == labelId } ?: return
        store.cardLabels.remove(fila)
        store.cardLabels.add(fila.copy(syncStatus = syncStatus))
        store.touch()
    }

    override suspend fun getCardLabelsBySyncStatus(syncStatus: SyncStatus): List<CardLabelCrossRef> =
        store.cardLabels.filter { it.syncStatus == syncStatus }

    override fun observeCardLabelsBySyncStatus(syncStatus: SyncStatus): Flow<List<CardLabelCrossRef>> =
        store.observe { store.cardLabels.filter { it.syncStatus == syncStatus } }

    override suspend fun deleteSyncedCardLabelsForCard(cardId: Int, syncStatus: SyncStatus) {
        store.cardLabels.removeAll { it.cardId == cardId && it.syncStatus == syncStatus }
        store.touch()
    }

    override suspend fun deleteCardLabelsByCardId(cardId: Int) {
        deletedCardLabelCardIds.add(cardId)
        store.cardLabels.removeAll { it.cardId == cardId }
        store.touch()
    }

    override suspend fun getCardLabelCrossRefsByLabelId(labelId: Int): List<CardLabelCrossRef> =
        store.cardLabels.filter { it.labelId == labelId }

    override suspend fun deleteCardLabel(cardId: Int, labelId: Int) {
        store.cardLabels.removeAll { it.cardId == cardId && it.labelId == labelId }
        store.touch()
    }

    override fun observeCardLabelCrossRefs(): Flow<List<CardLabelCrossRef>> =
        store.observe { store.cardLabels.toList() }

    override suspend fun deleteAllLabels() {
        store.labels.keys.toList().forEach { store.deleteLabelCascade(it) }
        store.touch()
    }
}

// ── AclRuleDao ──────────────────────────────────────────────────────────────────────────────────

class FakeAclRuleDao(private val store: FakeDeckStore) : AclRuleDao {

    override suspend fun insertAclRules(aclRules: List<AclRuleEntity>) = aclRules.forEach { insertAclRule(it) }

    override suspend fun insertAclRule(aclRule: AclRuleEntity) {
        store.aclRules[aclRule.id] = aclRule
        store.touch()
    }

    override suspend fun updateAclRule(aclRule: AclRuleEntity) {
        if (store.aclRules.containsKey(aclRule.id)) {
            store.aclRules[aclRule.id] = aclRule
            store.touch()
        }
    }

    override suspend fun getAclRulesByBoardId(boardId: Int): List<AclRuleEntity> =
        store.aclRules.values.filter { it.boardId == boardId }

    override suspend fun getAclRuleById(aclId: Int): AclRuleEntity? = store.aclRules[aclId]

    override suspend fun deleteAclRulesByBoardId(boardId: Int) {
        store.aclRules.values.removeAll { it.boardId == boardId }
        store.touch()
    }

    override suspend fun deleteAclRuleById(aclId: Int) {
        store.aclRules.remove(aclId)
        store.touch()
    }

    override suspend fun getBoardWithAcl(boardId: Int): BoardWithAcl? =
        store.boards[boardId]?.let { BoardWithAcl(it, store.aclRules.values.filter { a -> a.boardId == boardId }) }

    override suspend fun deleteAllAclRules() {
        store.aclRules.clear()
        store.touch()
    }
}

// ── CommentDao ──────────────────────────────────────────────────────────────────────────────────

class FakeCommentDao(private val store: FakeDeckStore) : CommentDao {

    /** Pares `(idViejo, idNuevo)` de `reassignCardId`, para el caso DATA-19. */
    val reassigned = mutableListOf<Pair<Int, Int>>()

    override fun observeCommentsByCardId(cardId: Int): Flow<List<CommentEntity>> =
        store.observe { visible(cardId) }

    override suspend fun getCommentsByCardId(cardId: Int): List<CommentEntity> =
        store.comments.values.filter { it.cardId == cardId }.sortedByDescending { it.creationDateTime }

    override suspend fun getVisibleCommentsByCardId(cardId: Int): List<CommentEntity> = visible(cardId)

    private fun visible(cardId: Int) = store.comments.values
        .filter { it.cardId == cardId && it.syncStatus != SyncStatus.PENDING_DELETE }
        .sortedByDescending { it.creationDateTime }

    override suspend fun getCommentById(commentId: Int): CommentEntity? = store.comments[commentId]

    override suspend fun getPendingComments(): List<CommentEntity> = store.comments.values.filter {
        it.syncStatus in setOf(SyncStatus.PENDING_CREATE, SyncStatus.PENDING_UPDATE, SyncStatus.PENDING_DELETE)
    }

    override fun observeCommentsBySyncStatus(syncStatus: SyncStatus): Flow<List<CommentEntity>> =
        store.observe { store.comments.values.filter { it.syncStatus == syncStatus } }

    override suspend fun insertComment(comment: CommentEntity) {
        store.comments[comment.id] = comment
        store.touch()
    }

    override suspend fun insertComments(comments: List<CommentEntity>) = comments.forEach { insertComment(it) }

    override suspend fun updateSyncStatus(commentId: Int, syncStatus: SyncStatus) {
        store.comments[commentId]?.let {
            store.comments[commentId] = it.copy(syncStatus = syncStatus)
            store.touch()
        }
    }

    override suspend fun updateCommentMessage(commentId: Int, message: String, syncStatus: SyncStatus) {
        store.comments[commentId]?.let {
            store.comments[commentId] = it.copy(message = message, syncStatus = syncStatus)
            store.touch()
        }
    }

    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        reassigned.add(oldId to newId)
        store.comments.values.filter { it.cardId == oldId }.forEach {
            store.comments[it.id] = it.copy(cardId = newId)
        }
        store.touch()
    }

    override suspend fun deleteCommentsByCardId(cardId: Int) {
        store.comments.values.removeAll { it.cardId == cardId }
        store.touch()
    }

    override suspend fun deleteSyncedCommentsByCardId(cardId: Int) {
        store.comments.values.removeAll { it.cardId == cardId && it.syncStatus == SyncStatus.SYNCED }
        store.touch()
    }

    override suspend fun deleteCommentById(commentId: Int) {
        store.comments.remove(commentId)
        store.touch()
    }

    override suspend fun deleteAllComments() {
        store.comments.clear()
        store.touch()
    }
}

// ── AssignedUserDao ─────────────────────────────────────────────────────────────────────────────

class FakeAssignedUserDao(private val store: FakeDeckStore) : AssignedUserDao {

    val insertedUsers = mutableListOf<AssignedUserEntity>()

    override suspend fun reassignCardId(oldId: Int, newId: Int) {
        store.assignedUsers.values.filter { it.cardId == oldId }.forEach { fila ->
            store.assignedUsers.remove(key(fila.cardId, fila.participantUid))
            store.assignedUsers[key(newId, fila.participantUid)] = fila.copy(cardId = newId)
        }
    }

    private fun key(cardId: Int, uid: String) = "$cardId|$uid"

    override suspend fun getAssignedUsersForCard(cardId: Int): List<AssignedUserEntity> =
        store.assignedUsers.values.filter { it.cardId == cardId }

    override fun observeAssignedUsersForCard(cardId: Int): Flow<List<AssignedUserEntity>> =
        store.observe { store.assignedUsers.values.filter { it.cardId == cardId } }

    override suspend fun getVisibleAssignedUsersForCard(
        cardId: Int,
        excludeStatus: SyncStatus
    ): List<AssignedUserEntity> =
        store.assignedUsers.values.filter { it.cardId == cardId && it.syncStatus != excludeStatus }

    override fun observeVisibleAssignedUsersForCard(
        cardId: Int,
        excludeStatus: SyncStatus
    ): Flow<List<AssignedUserEntity>> = store.observe {
        store.assignedUsers.values.filter { it.cardId == cardId && it.syncStatus != excludeStatus }
    }

    override fun observeVisibleAssignedUsers(excludeStatus: SyncStatus): Flow<List<AssignedUserEntity>> =
        store.observe { store.assignedUsers.values.filter { it.syncStatus != excludeStatus } }

    override suspend fun insertAssignedUser(assignedUser: AssignedUserEntity) {
        insertedUsers.add(assignedUser)
        store.assignedUsers[key(assignedUser.cardId, assignedUser.participantUid)] = assignedUser
        store.touch()
    }

    override suspend fun insertAssignedUsers(assignedUsers: List<AssignedUserEntity>) =
        assignedUsers.forEach { insertAssignedUser(it) }

    override suspend fun updateAssignedUser(assignedUser: AssignedUserEntity) {
        store.assignedUsers[key(assignedUser.cardId, assignedUser.participantUid)] = assignedUser
        store.touch()
    }

    override suspend fun updateSyncStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus) {
        val k = key(cardId, participantUid)
        store.assignedUsers[k]?.let { store.assignedUsers[k] = it.copy(syncStatus = syncStatus); store.touch() }
    }

    override suspend fun deleteAssignedUser(cardId: Int, participantUid: String) {
        store.assignedUsers.remove(key(cardId, participantUid))
        store.touch()
    }

    override suspend fun deleteAssignedUsersForCard(cardId: Int) {
        store.assignedUsers.values.removeAll { it.cardId == cardId }
        store.touch()
    }

    override suspend fun deleteSyncedAssignedUsersForCard(cardId: Int, syncStatus: SyncStatus) {
        store.assignedUsers.values.removeAll { it.cardId == cardId && it.syncStatus == syncStatus }
        store.touch()
    }

    override suspend fun deleteAssignedUserWithStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus) {
        store.assignedUsers.values.removeAll {
            it.cardId == cardId && it.participantUid == participantUid && it.syncStatus == syncStatus
        }
        store.touch()
    }

    override suspend fun hasAssignedUserWithStatus(
        cardId: Int,
        participantUid: String,
        syncStatus: SyncStatus
    ): Boolean = store.assignedUsers.values.any {
        it.cardId == cardId && it.participantUid == participantUid && it.syncStatus == syncStatus
    }

    override suspend fun getAssignedUsersBySyncStatus(syncStatus: SyncStatus): List<AssignedUserEntity> =
        store.assignedUsers.values.filter { it.syncStatus == syncStatus }

    override fun observeAssignedUsersBySyncStatus(syncStatus: SyncStatus): Flow<List<AssignedUserEntity>> =
        store.observe { store.assignedUsers.values.filter { it.syncStatus == syncStatus } }

    // Ojo: "pending" aquí es «distinto de SYNCED», que es como está escrita la consulta real.
    override suspend fun getPendingAssignedUsers(syncStatus: SyncStatus): List<AssignedUserEntity> =
        store.assignedUsers.values.filter { it.syncStatus != syncStatus }

    override fun observePendingAssignedUsers(syncStatus: SyncStatus): Flow<List<AssignedUserEntity>> =
        store.observe { store.assignedUsers.values.filter { it.syncStatus != syncStatus } }

    override suspend fun getAssignedUserByCardAndUser(cardId: Int, participantUid: String): AssignedUserEntity? =
        store.assignedUsers[key(cardId, participantUid)]

    override fun observeAssignedUsersByBoardId(boardId: Int): Flow<List<AssignedUserEntity>> = store.observe {
        store.assignedUsers.values.filter { au ->
            store.cards[au.cardId]?.let { store.stacks[it.stackId]?.boardId } == boardId
        }
    }
}

// ── AttachmentDao ───────────────────────────────────────────────────────────────────────────────

class FakeAttachmentDao(private val store: FakeDeckStore) : AttachmentDao {

    override suspend fun insertAttachment(attachment: AttachmentEntity) {
        store.attachments[attachment.id] = attachment
        store.touch()
    }

    override suspend fun insertAttachments(attachments: List<AttachmentEntity>) =
        attachments.forEach { insertAttachment(it) }

    override suspend fun getAttachmentsForCard(cardId: Int): List<AttachmentEntity> =
        store.attachments.values.filter { it.cardId == cardId }

    override fun observeAttachmentsByBoardId(boardId: Int): Flow<List<AttachmentEntity>> = store.observe {
        store.attachments.values.filter { att ->
            store.cards[att.cardId]?.let { store.stacks[it.stackId]?.boardId } == boardId
        }
    }

    override suspend fun deleteAttachmentsForCard(cardId: Int) {
        store.attachments.values.removeAll { it.cardId == cardId }
        store.touch()
    }

    override suspend fun deleteAttachmentById(attachmentId: Int) {
        store.attachments.remove(attachmentId)
        store.touch()
    }
}

// ── PendingCloneOpDao ───────────────────────────────────────────────────────────────────────────

class FakePendingCloneOpDao(private val store: FakeDeckStore) : PendingCloneOpDao {

    val ops: MutableList<PendingCloneOpEntity> get() = store.cloneOps

    override suspend fun insert(op: PendingCloneOpEntity) {
        store.cloneOps.removeAll { it.tempCardId == op.tempCardId }
        store.cloneOps.add(op)
        store.touch()
    }

    override suspend fun getAll(): List<PendingCloneOpEntity> = store.cloneOps.toList()

    override suspend fun deleteByTempCardId(tempCardId: Int) {
        store.cloneOps.removeAll { it.tempCardId == tempCardId }
        store.touch()
    }

    override suspend fun reassignSourceId(oldId: Int, newId: Int) {
        for (i in store.cloneOps.indices) {
            if (store.cloneOps[i].sourceCardId == oldId) {
                store.cloneOps[i] = store.cloneOps[i].copy(sourceCardId = newId)
            }
        }
        store.touch()
    }

    override suspend fun count(): Int = store.cloneOps.size

    override fun observeCount(): Flow<Int> = store.observe { store.cloneOps.size }
}

// ── DeckDatabase ────────────────────────────────────────────────────────────────────────────────

/**
 * Base de datos falsa completa: los 9 DAO sobre un mismo [FakeDeckStore], así que las cascadas
 * cruzan de una tabla a otra igual que en el móvil. Los repositorios de Deck reciben la base entera,
 * de modo que basta con `Repo(api, FakeDeckDatabase(), settings)`.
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

/** Lo último que se envió en un PUT de card, para comprobar el merge de `Patch<T>`. */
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

/** API falsa de Deck: por defecto todo lanza; cada test rellena solo lo que su ruta llama. */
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
    /** Si están puestos, las etiquetas de tarjeta lanzan esto (QA-A13-05). */
    var assignLabelError: Throwable? = null
    var removeLabelError: Throwable? = null
    /** Si están puestos, esas llamadas lanzan esto. Para los tests de 403 (QA-A5-09). */
    var createCardError: Throwable? = null
    var reorderCardError: Throwable? = null

    /**
     * QA17-07b-08: como el servidor de verdad, una llamada con el id temporal de una tarjeta que aún
     * no ha subido vuelve con 403.
     */
    var rechazaIdsTemporales = false

    private fun siEsTemporal403(cardId: Int) {
        if (rechazaIdsTemporales && cardId < 0) throw HttpException(403, "Forbidden")
    }

    override suspend fun getCard(boardId: Int, stackId: Int, cardId: Int, ifNoneMatch: String?): CardDTO {
        siEsTemporal403(cardId)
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

    override suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO {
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
        siEsTemporal403(cardId)
        lastUpdateCardArgs = UpdateCardArgs(title, description, order, duedate, done, color, startdate, archived)
        return updateCardResult ?: throw RuntimeException("API error: updateCard")
    }

    var deleteCardError: Throwable? = null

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
        return reorderCardResult ?: throw RuntimeException("API error: reorderCard")
    }

    override suspend fun assignUser(boardId: Int, stackId: Int, cardId: Int, userId: String): AssignedUserDTO {
        siEsTemporal403(cardId)
        return assignUserResult ?: throw RuntimeException("API error: assignUser")
    }

    override suspend fun assignLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        siEsTemporal403(cardId)
        assignLabelError?.let { throw it }
        if (!assignLabelSuccess) throw RuntimeException("API error: assignLabel")
    }

    // Unused methods
    var boardsResponse: BoardsResponse? = null
    val boardsIfNoneMatch = mutableListOf<String?>()
    override suspend fun getBoards(details: Boolean, modifiedSince: String?, ifNoneMatch: String?): BoardsResponse {
        boardsIfNoneMatch += ifNoneMatch
        return boardsResponse ?: throw NotImplementedError()
    }
    override suspend fun createBoard(title: String, color: String): BoardDTO = throw NotImplementedError()
    override suspend fun getBoard(boardId: Int, ifNoneMatch: String?): BoardDTO = throw NotImplementedError()
    /** Si están puestos, esas llamadas lanzan esto. Para los tests de 403 (QA-A5-07). */
    var updateBoardError: Throwable? = null
    var deleteBoardError: Throwable? = null

    override suspend fun updateBoard(boardId: Int, title: String?, color: String?, archived: Boolean?): BoardDTO =
        throw (updateBoardError ?: NotImplementedError())
    override suspend fun deleteBoard(boardId: Int) {
        throw (deleteBoardError ?: NotImplementedError())
    }
    override suspend fun undoDeleteBoard(boardId: Int): BoardDTO = throw NotImplementedError()
    override suspend fun addAcl(boardId: Int, type: Int, participant: String, permissionEdit: Boolean, permissionShare: Boolean, permissionManage: Boolean): AclRuleDTO = throw NotImplementedError()
    override suspend fun updateAcl(boardId: Int, aclId: Int, permissionEdit: Boolean?, permissionShare: Boolean?, permissionManage: Boolean?): AclRuleDTO = throw NotImplementedError()
    override suspend fun deleteAcl(boardId: Int, aclId: Int) = throw NotImplementedError()
    /** Respuesta de `GET /boards/{id}/stacks`: la usan los tests de `StackRepositoryImpl`. */
    var getStacksResult: StacksResponse? = null

    /** Si está puesto, `getStacks` lanza esto (p. ej. sin red). */
    var getStacksError: Throwable? = null
    override suspend fun getStacks(boardId: Int, modifiedSince: String?, ifNoneMatch: String?): StacksResponse {
        getStacksError?.let { throw it }
        return getStacksResult ?: throw NotImplementedError()
    }
    override suspend fun getArchivedStacks(boardId: Int): List<StackDTO> = throw NotImplementedError()
    override suspend fun getStack(boardId: Int, stackId: Int, ifNoneMatch: String?): StackDTO = throw NotImplementedError()
    /** Si está puesto, `createStack` lanza esto en vez de responder. Para los tests de 403. */
    var createStackError: Throwable? = null

    override suspend fun createStack(boardId: Int, title: String, order: Int?): StackDTO =
        throw (createStackError ?: NotImplementedError())
    override suspend fun updateStack(boardId: Int, stackId: Int, title: String?, order: Int?): StackDTO = throw NotImplementedError()
    override suspend fun deleteStack(boardId: Int, stackId: Int) = throw NotImplementedError()
    override suspend fun unassignUser(boardId: Int, stackId: Int, cardId: Int, userId: String) = throw NotImplementedError()
    override suspend fun removeLabel(boardId: Int, stackId: Int, cardId: Int, labelId: Int) {
        removeLabelError?.let { throw it }
        if (!removeLabelSuccess) throw RuntimeException("API error: removeLabel")
    }
    override suspend fun getLabel(boardId: Int, labelId: Int): LabelDTO = throw NotImplementedError()
    override suspend fun createLabel(boardId: Int, title: String, color: String): LabelDTO = throw NotImplementedError()
    override suspend fun updateLabel(boardId: Int, labelId: Int, title: String?, color: String?): LabelDTO = throw NotImplementedError()
    override suspend fun deleteLabel(boardId: Int, labelId: Int) = throw NotImplementedError()
    override suspend fun cloneBoard(boardId: Int, withCards: Boolean, withAssignments: Boolean, withLabels: Boolean, withDueDate: Boolean, moveCardsToLeftStack: Boolean, restoreArchivedCards: Boolean): BoardDTO = throw NotImplementedError()

    /** Lo último que se pidió traspasar, para poder comprobar que llega el uid bueno. */
    var lastTransferOwner: Pair<Int, String>? = null
    var transferOwnerError: Throwable? = null

    override suspend fun transferBoardOwner(boardId: Int, newOwner: String) {
        lastTransferOwner = boardId to newOwner
        transferOwnerError?.let { throw it }
    }
}

// ── ActivityApi ─────────────────────────────────────────────────────────────────────────────────

/** `BoardRepositoryImpl` lo pide por constructor pero no lo usa en las rutas de sincronización. */
class StubActivityApi : ActivityApi {
    override suspend fun getBoardActivity(boardId: Int): List<ActivityDTO> = emptyList()
    override suspend fun getCardActivity(cardId: Int): List<ActivityDTO> = emptyList()
}

// ── Constructoras ───────────────────────────────────────────────────────────────────────────────
// Entidades con valores por defecto razonables: el test solo nombra lo que le importa.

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
