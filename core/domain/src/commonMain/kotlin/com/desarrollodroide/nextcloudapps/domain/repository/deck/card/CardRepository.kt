package com.desarrollodroide.nextcloudapps.domain.repository.deck.card

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.PendingCloneOp
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest

interface CardRepository {
    suspend fun getCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Card>
    
    suspend fun createCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        request: CreateCardRequest
    ): Result<Card>

    /**
     * Clone (copy) a card into a target stack via the server's native clone endpoint.
     * Preserves labels (cloned onto the target board if needed) and assigned users;
     * does not copy comments, attachments or the due date.
     */
    suspend fun cloneCard(
        account: NextcloudAccount,
        targetBoardId: Int,
        targetStackId: Int,
        cardId: Int
    ): Result<Card>

    suspend fun updateCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        request: UpdateCardRequest
    ): Result<Card>
    
    suspend fun deleteCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int
    ): Result<Unit>
    
    suspend fun reorderCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int
    ): Result<List<Card>>
    
    suspend fun assignUserToCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<AssignedUser>
    
    suspend fun unassignUserFromCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): Result<Unit>
    
    suspend fun assignLabelToCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit>
    
    suspend fun removeLabelFromCard(
        account: NextcloudAccount,
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    ): Result<Unit>
    
    // Sync-specific methods
    suspend fun hasPendingOperations(): Boolean
    suspend fun getPendingCreateCards(): List<Card>
    suspend fun getPendingUpdateCards(): List<Card>

    /**
     * Qué campos cambió el usuario mientras no había red, para esa tarjeta.
     *
     * QA17-07-01: el PUT de Deck reemplaza la tarjeta entera, así que al drenar hay que reenviar el
     * resto tal y como esté AHORA en el servidor; si no, una edición encolada pisa lo que se hubiera
     * cambiado desde otro sitio. Vacío = no se sabe (filas de una versión anterior): se sube la local.
     */
    suspend fun getPendingUpdateFields(cardId: Int): Set<String>
    suspend fun getPendingDeleteCards(): List<Card>

    // Pending count operations
    suspend fun getPendingCreateCardsCount(): Int
    suspend fun getPendingUpdateCardsCount(): Int
    suspend fun getPendingDeleteCardsCount(): Int
    
    fun observePendingCreateCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    fun observePendingUpdateCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    fun observePendingDeleteCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    
    suspend fun replacePendingCard(oldId: Int, newCard: Card)
    suspend fun markCardAsSynced(cardId: Int)
    suspend fun deletePendingCard(cardId: Int)

    // Offline copy-card-to-board (PENDING_CLONE) sync plumbing. Default no-ops keep test fakes
    // free of boilerplate; the production CardRepositoryImpl overrides all of these.
    suspend fun getPendingCloneOps(): List<PendingCloneOp> = emptyList()
    suspend fun executePendingClone(op: PendingCloneOp): Result<Card> =
        Result.failure(NotImplementedError())
    suspend fun getPendingCloneCardsCount(): Int = 0
    fun observePendingCloneCards(): kotlinx.coroutines.flow.Flow<List<Card>> =
        kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun discardPendingClone(tempCardId: Int) {}

    suspend fun getBoardIdForStack(stackId: Int): Int

    // Upcoming cards
    fun observeCardsWithDueDate(): kotlinx.coroutines.flow.Flow<List<Card>>
    suspend fun getCardsWithDueDate(): List<Card>
    fun observeAllCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    suspend fun getAllCards(): List<Card>

    /**
     * COMMON-14: como las de arriba pero **sin lo que está esperando a borrarse**.
     *
     * Para las vistas agregadas («Próximas»), donde listar una tarjeta que el usuario ya borró
     * offline es enseñarle algo que no existe. Las de arriba se quedan para el drenaje de la
     * sincronización, que sí necesita ver todas las filas (`DATA-20`).
     */
    fun observeVisibleCards(): kotlinx.coroutines.flow.Flow<List<Card>> = observeAllCards()
    suspend fun getVisibleCards(): List<Card> = getAllCards()

    // AssignedUsers sync methods
    suspend fun getPendingAssignUsers(): List<AssignedUser>
    suspend fun getPendingUnassignUsers(): List<AssignedUser>
    fun observePendingAssignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>>
    fun observePendingUnassignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>>
    suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String)
    suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String)

    // Defaults no-op por lo mismo que las del clon: los fakes no tienen que cambiar.
    /** ¿La caché ya trae a este usuario asignado desde el servidor (fila SYNCED)? */
    suspend fun isUserAssignedOnServer(cardId: Int, participantUid: String): Boolean = false

    /**
     * Tira la asignación EN COLA (PENDING_CREATE) sin tocar la fila SYNCED del mismo usuario y card.
     * [deletePendingAssignedUser] borra por card+usuario y se llevaría también la del servidor.
     */
    suspend fun discardPendingAssign(cardId: Int, participantUid: String) {}

    // Etiquetas de tarjeta en cola (QA-A13-05). Con default vacío por lo mismo que arriba: son
    // muchos fakes y ninguno tiene etiquetas en cola.
    /** Puestas sin red: el servidor todavía no las tiene. */
    suspend fun getPendingLabelAssignments(): List<PendingCardLabel> = emptyList()

    /** Quitadas sin red: el servidor todavía las tiene. */
    suspend fun getPendingLabelRemovals(): List<PendingCardLabel> = emptyList()

    fun observePendingLabelAssignments(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        kotlinx.coroutines.flow.flowOf(emptyList())

    fun observePendingLabelRemovals(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        kotlinx.coroutines.flow.flowOf(emptyList())

    /** La etiqueta ya está donde tiene que estar: la fila vuelve a SYNCED. */
    suspend fun markCardLabelAsSynced(cardId: Int, labelId: Int) {}

    /** La etiqueta ya no está: fuera la fila. */
    suspend fun deletePendingCardLabel(cardId: Int, labelId: Int) {}

    /**
     * QA17-07b-09: deja la tarjeta en cola con estos campos apuntados, para que la rama UPDATE del
     * drenaje los suba. Lo usa el CREATE para lo que el POST de Deck no sabe llevar.
     */
    suspend fun encolarCampos(cardId: Int, campos: Set<String>) {}
}
