package com.desarrollodroide.nextcloudapps.network.api

import com.desarrollodroide.nextcloudapps.network.model.response.BoardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.StackDTO
import com.desarrollodroide.nextcloudapps.network.model.response.CardDTO
import com.desarrollodroide.nextcloudapps.network.model.response.LabelDTO
import com.desarrollodroide.nextcloudapps.network.model.response.AssignedUserDTO
import com.desarrollodroide.nextcloudapps.network.model.response.AclRuleDTO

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
    ): List<BoardDTO>
    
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
        boardId: Long,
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
        boardId: Long,
        title: String? = null,
        color: String? = null,
        archived: Boolean? = null
    ): BoardDTO
    
    /**
     * Delete board
     * @param boardId The board ID
     */
    suspend fun deleteBoard(
        boardId: Long
    )
    
    /**
     * Restore a deleted board
     * @param boardId The board ID
     */
    suspend fun undoDeleteBoard(
        boardId: Long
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
        boardId: Long,
        type: Int,
        participant: String,
        permissionEdit: Boolean = false,
        permissionShare: Boolean = false,
        permissionManage: Boolean = false
    ): List<AclRuleDTO>
    
    /**
     * Update ACL rule
     * @param boardId The board ID
     * @param aclId The ACL rule ID
     * @param permissionEdit Edit permission
     * @param permissionShare Share permission
     * @param permissionManage Manage permission
     */
    suspend fun updateAcl(
        boardId: Long,
        aclId: Long,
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
        boardId: Long,
        aclId: Long
    )
    
    /**
     * Get stacks for a board
     * @param boardId The board ID
     * @param modifiedSince If-Modified-Since header value
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getStacks(
        boardId: Long,
        modifiedSince: String? = null,
        ifNoneMatch: String? = null
    ): List<StackDTO>
    
    /**
     * Get archived stacks for a board
     * @param boardId The board ID
     */
    suspend fun getArchivedStacks(
        boardId: Long
    ): List<StackDTO>
    
    /**
     * Get single stack
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getStack(
        boardId: Long,
        stackId: Long,
        ifNoneMatch: String? = null
    ): StackDTO
    
    /**
     * Create stack
     * @param boardId The board ID
     * @param title Stack title (max 100 characters)
     * @param order Sort order
     */
    suspend fun createStack(
        boardId: Long,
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
        boardId: Long,
        stackId: Long,
        title: String? = null,
        order: Int? = null
    ): StackDTO
    
    /**
     * Delete stack
     * @param boardId The board ID
     * @param stackId The stack ID
     */
    suspend fun deleteStack(
        boardId: Long,
        stackId: Long
    )
    
    /**
     * Get card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param ifNoneMatch ETag header value for conditional requests
     */
    suspend fun getCard(
        boardId: Long,
        stackId: Long,
        cardId: Long,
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
        boardId: Long,
        stackId: Long,
        title: String,
        type: String = "plain",
        description: String? = null,
        order: Int? = null,
        duedate: String? = null
    ): CardDTO
    
    /**
     * Update card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param title New title (max 255 characters)
     * @param description New markdown description
     * @param type Card type (use "plain")
     * @param order Sort order
     * @param duedate Due date in ISO-8601 format
     * @param archived Whether the card is archived
     */
    suspend fun updateCard(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        title: String? = null,
        description: String? = null,
        type: String? = null,
        order: Int? = null,
        duedate: String? = null,
        archived: Boolean? = null
    ): CardDTO
    
    /**
     * Delete card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     */
    suspend fun deleteCard(
        boardId: Long,
        stackId: Long,
        cardId: Long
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
        order: Int,
        newStackId: Long? = null
    ): CardDTO
    
    /**
     * Assign user to card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param userId The user ID to assign
     */
    suspend fun assignUser(
        boardId: Long,
        stackId: Long,
        cardId: Long,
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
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
        boardId: Long,
        stackId: Long,
        cardId: Long,
        labelId: Long
    )
    
    /**
     * Remove label from card
     * @param boardId The board ID
     * @param stackId The stack ID
     * @param cardId The card ID
     * @param labelId The label ID to remove
     */
    suspend fun removeLabel(
        boardId: Long,
        stackId: Long,
        cardId: Long,
        labelId: Long
    )
    
    /**
     * Get label details
     * @param boardId The board ID
     * @param labelId The label ID
     */
    suspend fun getLabel(
        boardId: Long,
        labelId: Long
    ): LabelDTO
    
    /**
     * Create label
     * @param boardId The board ID
     * @param title Label title
     * @param color Hexadecimal color (e.g., "31CC7C")
     */
    suspend fun createLabel(
        boardId: Long,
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
        boardId: Long,
        labelId: Long,
        title: String? = null,
        color: String? = null
    ): LabelDTO
    
    /**
     * Delete label
     * @param boardId The board ID
     * @param labelId The label ID
     */
    suspend fun deleteLabel(
        boardId: Long,
        labelId: Long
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
        boardId: Long,
        withCards: Boolean = false,
        withAssignments: Boolean = false,
        withLabels: Boolean = false,
        withDueDate: Boolean = false,
        moveCardsToLeftStack: Boolean = false,
        restoreArchivedCards: Boolean = false
    ): BoardDTO
    
    /**
     * Clear the cache for boards to force a fresh request
     */
    fun clearBoardsCache()
}
