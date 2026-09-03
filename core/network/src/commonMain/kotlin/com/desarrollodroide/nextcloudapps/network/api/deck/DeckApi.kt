package com.desarrollodroide.nextcloudapps.network.api.deck

import com.desarrollodroide.nextcloudapps.network.model.response.deck.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.StackDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.deck.AclRuleDTO

data class BoardsResponse(
    val boards: List<BoardDTO>,
    val etag: String?
)

data class StacksResponse(
    val stacks: List<StackDTO>,
    val etag: String?
)

interface DeckApi {
    /**
     * Get all boards
     * @param details Whether to include detailed board information
     * @param modifiedSince If-Modified-Since header value for conditional requests
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getBoards(
        details: Boolean = false,
        modifiedSince: String? = null,
        ifNoneMatch: String? = null
    ): BoardsResponse
    
    /**
     * Create a new board
     * @param title Board title (max 100 characters)
     * @param color Hexadecimal color without # (e.g., "FF0000")
     */
    suspend fun createBoard(
        title: String,
        color: String
    ): BoardDTO
    
    /**
     * Get board by ID
     * @param boardId The board ID
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getBoard(
        boardId: Int,
        ifNoneMatch: String? = null
    ): BoardDTO
    
    /**
     * Update board
     * @param boardId The board ID
     * @param title New title (max 100 characters)
     * @param color New hexadecimal color without #
     * @param archived Whether the board is archived
     */
    suspend fun updateBoard(
        boardId: Int,
        title: String? = null,
        color: String? = null,
        archived: Boolean? = null
    ): BoardDTO
    
    /**
     * Delete board
     * @param boardId The board ID
     */
    suspend fun deleteBoard(
        boardId: Int
    )
    
    /**
     * Restore a deleted board
     * @param boardId The board ID
     */
    suspend fun undoDeleteBoard(
        boardId: Int
    ): BoardDTO
    
    /**
     * Add ACL rule to board
     * @param boardId The board ID
     * @param type Participant type (0=User, 1=Group, 7=Circle)
     * @param participant The uid of the participant
     * @param permissionEdit Edit permission
     * @param permissionShare Share permission
     * @param permissionManage Manage permission
     */
    suspend fun addAcl(
        boardId: Int,
        type: Int,
        participant: String,
        permissionEdit: Boolean = false,
        permissionShare: Boolean = false,
        permissionManage: Boolean = false
    ): AclRuleDTO
    
    /**
     * Update ACL rule
     * @param boardId The board ID
     * @param aclId The ACL rule ID
     * @param permissionEdit Edit permission
     * @param permissionShare Share permission
     * @param permissionManage Manage permission
     */
    suspend fun updateAcl(
        boardId: Int,
        aclId: Int,
        permissionEdit: Boolean? = null,
        permissionShare: Boolean? = null,
        permissionManage: Boolean? = null
    ): AclRuleDTO
    
    /**
     * Delete ACL rule
     * @param boardId The board ID
     * @param aclId The ACL rule ID
     */
    suspend fun deleteAcl(
        boardId: Int,
        aclId: Int
    )
    
    /**
     * Get stacks for a board
     * @param boardId The board ID
     * @param modifiedSince If-Modified-Since header value
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getStacks(
        boardId: Int,
        modifiedSince: String? = null,
        ifNoneMatch: String? = null
    ): StacksResponse
    
    /**
     * Get archived stacks for a board
     * @param boardId The board ID
     */
    suspend fun getArchivedStacks(
        boardId: Int
    ): List<StackDTO>
    
    /**
     * Get single stack
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getStack(
        boardId: Int,
        stackId: Int,
        ifNoneMatch: String? = null
    ): StackDTO
    
    /**
     * Create stack
     * @param boardId The board ID
     * @param title Stack title (max 100 characters)
     * @param order Sort order
     */
    suspend fun createStack(
        boardId: Int,
        title: String,
        order: Int? = null
    ): StackDTO
    
    /**
     * Update stack
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param title New title (max 100 characters)
     * @param order New sort order
     */
    suspend fun updateStack(
        boardId: Int,
        stackId: Int,
        title: String? = null,
        order: Int? = null
    ): StackDTO
    
    /**
     * Delete stack
     * @param boardId The board ID
     * @param stackId The stack ID
     */
    suspend fun deleteStack(
        boardId: Int,
        stackId: Int
    )
    
    /**
     * Get card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        ifNoneMatch: String? = null
    ): CardDTO
    
    /**
     * Create card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param title Card title (max 255 characters)
     * @param type Card type (use "plain" for now)
     * @param description Markdown description
     * @param order Sort order
     * @param duedate Due date in ISO-8601 format
     */
    suspend fun createCard(
        boardId: Int,
        stackId: Int,
        title: String,
        type: String = "plain",
        description: String? = null,
        order: Int? = null,
        duedate: String? = null
    ): CardDTO

    /**
     * Clone (copy) a card into a target stack via the OCS API (POST /cards/{cardId}/clone).
     * The server copies title/type/order/owner/description, the labels (cloning them onto the
     * target board if missing) and the assigned users. It does NOT copy comments, attachments
     * or the due date.
     * @return the newly created card
     */
    suspend fun cloneCard(cardId: Int, targetStackId: Int): CardDTO

    /**
     * Update card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param title New title (max 255 characters)
     * @param description New markdown description
     * @param type Card type (use "plain")
     * @param owner Card owner
     * @param order Sort order
     * @param duedate Due date in ISO-8601 format
     * @param archived Whether the card is archived
     * @param done Done status (ISO-8601 timestamp when marked as done, null for not done)
     * @param color Card color (hex without '#'), server 1.18.0+. Always pass the card's current
     *              color on non-color edits — the server wipes it when this is omitted/null.
     * @param startdate Start date in ISO-8601, server 1.18.0+. Same wipe-on-omit rule as `color`.
     *
     * NOTE: this PUT is a FULL REPLACE (CARD-PUT-001). `CardRepositoryImpl.updateCard` is the only
     * caller and always sends the cached card's complete state. Do not call it with partial data.
     */
    suspend fun updateCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        title: String? = null,
        description: String? = null,
        type: String? = null,
        owner: String? = null,
        order: Int? = null,
        duedate: String? = null,
        archived: Boolean? = null,
        done: String? = null,
        color: String? = null,
        startdate: String? = null
    ): CardDTO
    
    /**
     * Delete card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     */
    suspend fun deleteCard(
        boardId: Int,
        stackId: Int,
        cardId: Int
    )
    
    /**
     * Reorder card or move to another stack
     * @param boardId The board ID
     * @param stackId The current stack ID
     * @param cardId The card ID
     * @param order New position in the stack
     * @param newStackId Target stack ID (if moving to another stack)
     */
    suspend fun reorderCard(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        order: Int,
        newStackId: Int? = null
    ): List<CardDTO>
    
    /**
     * Assign user to card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param userId The user ID to assign
     */
    suspend fun assignUser(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    ): AssignedUserDTO
    
    /**
     * Unassign user from card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param userId The user ID to unassign
     */
    suspend fun unassignUser(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        userId: String
    )
    
    /**
     * Assign label to card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param labelId The label ID to assign
     */
    suspend fun assignLabel(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    )
    
    /**
     * Remove label from card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param labelId The label ID to remove
     */
    suspend fun removeLabel(
        boardId: Int,
        stackId: Int,
        cardId: Int,
        labelId: Int
    )
    
    /**
     * Get label details
     * @param boardId The board ID
     * @param labelId The label ID
     */
    suspend fun getLabel(
        boardId: Int,
        labelId: Int
    ): LabelDTO
    
    /**
     * Create label
     * @param boardId The board ID
     * @param title Label title
     * @param color Hexadecimal color (e.g., "31CC7C")
     */
    suspend fun createLabel(
        boardId: Int,
        title: String,
        color: String
    ): LabelDTO
    
    /**
     * Update label
     * @param boardId The board ID
     * @param labelId The label ID
     * @param title New title
     * @param color New hexadecimal color
     */
    suspend fun updateLabel(
        boardId: Int,
        labelId: Int,
        title: String? = null,
        color: String? = null
    ): LabelDTO
    
    /**
     * Delete label
     * @param boardId The board ID
     * @param labelId The label ID
     */
    suspend fun deleteLabel(
        boardId: Int,
        labelId: Int
    )
    
    /**
     * Clone a board with optional parameters
     * @param boardId The board ID to clone
     * @param withCards Clone cards from the original board
     * @param withAssignments Clone user assignments
     * @param withLabels Clone labels
     * @param withDueDate Clone due dates on cards
     * @param moveCardsToLeftStack Move all cloned cards to the leftmost stack
     * @param restoreArchivedCards Unarchive archived cards when cloning
     */
    suspend fun cloneBoard(
        boardId: Int,
        withCards: Boolean = false,
        withAssignments: Boolean = false,
        withLabels: Boolean = false,
        withDueDate: Boolean = false,
        moveCardsToLeftStack: Boolean = false,
        restoreArchivedCards: Boolean = false
    ): BoardDTO

    /**
     * Traspasa la propiedad del tablero a otro usuario.
     *
     * Ruta **web** (`/index.php/apps/deck/...`), no OCS, como el clonado. Sólo la acepta el
     * propietario actual: cualquier otro se lleva un **401**.
     *
     * ⚠️ El servidor **no comprueba que el usuario destino exista** y la operación es de ida sin
     * vuelta: si le pasas un uid inventado, el tablero se queda con un propietario que no existe y
     * ya no lo puede traspasar nadie (medido contra Deck 1.18.3 el 2026-09-03). Pasa siempre un uid
     * sacado del ACL del tablero.
     *
     * No devuelve nada a propósito: el cuerpo de la respuesta **no es un [BoardDTO]** —trae `owner`
     * como cadena suelta y `permissions` como lista vacía—, así que intentar deserializarlo revienta.
     * Quien llame vuelve a leer el tablero.
     */
    suspend fun transferBoardOwner(boardId: Int, newOwner: String)

}
