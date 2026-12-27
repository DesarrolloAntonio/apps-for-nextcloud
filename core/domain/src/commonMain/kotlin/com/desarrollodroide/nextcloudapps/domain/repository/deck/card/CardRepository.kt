package com.desarrollodroide.nextcloudapps.domain.repository.deck.card

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.AssignedUser
import com.desarrollodroide.nextcloudapps.model.deck.PendingCardLabel
import com.desarrollodroide.nextcloudapps.model.deck.Card
import com.desarrollodroide.nextcloudapps.model.deck.CreateCardRequest
import com.desarrollodroide.nextcloudapps.model.deck.PendingCloneOp
import com.desarrollodroide.nextcloudapps.model.deck.UpdateCardRequest

interface CardRepository {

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
    suspend fun getPendingCreateCards(): List<Card>
    suspend fun getPendingUpdateCards(): List<Card>

    /**
     * Which fields the user changed while offline, for that card.
     *
     * Deck's PUT replaces the whole card, so when draining we must resend the rest as it is NOW on the server;
     * otherwise a queued edit overwrites whatever was changed from somewhere else.
     * Empty = the row does not record them: the local card is uploaded in full.
     */
    suspend fun getPendingUpdateFields(cardId: Int): Set<String>
    suspend fun getPendingDeleteCards(): List<Card>

    // Pending count operations

    fun observePendingCreateCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    fun observePendingUpdateCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    fun observePendingDeleteCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    
    /** [sent] is the card as uploaded: what has been edited since then stays queued. */
    suspend fun replacePendingCard(oldId: Int, newCard: Card, sent: Card? = null)

    /** The id the server gave to a card created offline, if it has been uploaded in this run. */
    fun uploadedCardId(tempId: Int): Int? = null

    suspend fun markCardAsSynced(cardId: Int)

    /**
     * The change of a card is on the server. [sent] is the card as it was then, [fields] what was waiting in it (empty
     * = not known, so all), and [saved] the card as the server has left it: what has been edited in between stays
     * queued.
     *
     * @param isTextMerged the description is not the one of [sent]: it went behind what the server had.
     */
    suspend fun cardUploaded(
        sent: Card,
        saved: Card,
        fields: Set<String> = emptySet(),
        isTextMerged: Boolean = false
    ) = markCardAsSynced(sent.id)

    /**
     * The card is in its place on the server. [sent] is the card as it was then, and [inItsList] all the ones of its
     * list as the server has left them.
     */
    suspend fun cardMoved(sent: Card, inItsList: List<Card>) = markCardAsSynced(sent.id)

    /**
     * What is done to a card and the queue cannot go up at once: the one that read it first would undo the other. The
     * labels and the people of the cards too, so that they go up in the order in which they were done.
     */
    suspend fun oneUploadAtATime(block: suspend () -> Unit) = block()
    suspend fun deletePendingCard(cardId: Int)

    // Offline copy-card-to-board (PENDING_CLONE) sync plumbing. Default no-ops keep test fakes
    // free of boilerplate; the production CardRepositoryImpl overrides all of these.
    suspend fun getPendingCloneOps(): List<PendingCloneOp> = emptyList()
    /** [made] is the copy, if the server has it already because its answer got lost. */
    suspend fun executePendingClone(op: PendingCloneOp, made: Card? = null): Result<Card> =
        Result.failure(NotImplementedError())

    fun observePendingCloneCards(): kotlinx.coroutines.flow.Flow<List<Card>> =
        kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun discardPendingClone(tempCardId: Int) {}

    /** The card it was a copy of does not exist any more, so it is created with what it says here. */
    suspend fun copyBecomesNewCard(tempCardId: Int) = discardPendingClone(tempCardId)

    /** For uploading: fails if the board is not on the server yet. */
    suspend fun getBoardIdForStack(stackId: Int): Int

    /** The board of a list, also one created offline. */
    suspend fun findBoardIdOfStack(stackId: Int): Int?

    // Upcoming cards

    fun observeAllCards(): kotlinx.coroutines.flow.Flow<List<Card>>
    suspend fun getAllCards(): List<Card>

    /**
     * Like the ones above but **without what is waiting to be deleted**.
     *
     * For aggregated views ("Upcoming"), where listing a card the user already deleted offline is
     * showing them something that does not exist. The ones above stay for the sync drain, which does
     * need to see all the rows.
     */
    fun observeVisibleCards(): kotlinx.coroutines.flow.Flow<List<Card>> = observeAllCards()

    // AssignedUsers sync methods
    suspend fun getPendingAssignUsers(): List<AssignedUser>
    suspend fun getPendingUnassignUsers(): List<AssignedUser>
    fun observePendingAssignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>>
    fun observePendingUnassignUsers(): kotlinx.coroutines.flow.Flow<List<AssignedUser>>
    suspend fun markAssignedUserAsSynced(cardId: Int, participantUid: String)
    suspend fun deletePendingAssignedUser(cardId: Int, participantUid: String)

    /** The server has [user] on the card. If they were taken off it meanwhile, that is what is waiting now. */
    suspend fun userAssigned(cardId: Int, user: AssignedUser) = markAssignedUserAsSynced(cardId, user.participant.uid)

    /** The server has taken them off the card. If they were put back meanwhile, that is what is waiting now. */
    suspend fun userUnassigned(cardId: Int, participantUid: String) = deletePendingAssignedUser(cardId, participantUid)

    // No-op defaults for the same reason as the clone ones: the fakes do not have to change.
    /** Does the cache already have this user assigned from the server (SYNCED row)? */
    suspend fun isUserAssignedOnServer(cardId: Int, participantUid: String): Boolean = false

    /**
     * Drops the QUEUED assignment (PENDING_CREATE) without touching the SYNCED row of the same user
     * and card. [deletePendingAssignedUser] deletes by card+user and would also take the server's one.
     */
    suspend fun discardPendingAssign(cardId: Int, participantUid: String) {}

    // Card labels in the queue. Empty default for the same reason as above: there are many fakes
    // and none of them has queued labels.
    /** Added offline: the server does not have them yet. */
    suspend fun getPendingLabelAssignments(): List<PendingCardLabel> = emptyList()

    /** Removed offline: the server still has them. */
    suspend fun getPendingLabelRemovals(): List<PendingCardLabel> = emptyList()

    fun observePendingLabelAssignments(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        kotlinx.coroutines.flow.flowOf(emptyList())

    fun observePendingLabelRemovals(): kotlinx.coroutines.flow.Flow<List<PendingCardLabel>> =
        kotlinx.coroutines.flow.flowOf(emptyList())

    /** The label is already where it should be: the row goes back to SYNCED. */
    suspend fun markCardLabelAsSynced(cardId: Int, labelId: Int) {}

    /** The label is gone: remove the row. */
    suspend fun deletePendingCardLabel(cardId: Int, labelId: Int) {}

    /** The server has put it on the card. If it was taken off meanwhile, that is what is waiting now. */
    suspend fun cardLabelPut(cardId: Int, labelId: Int) = markCardLabelAsSynced(cardId, labelId)

    /** The server has taken it off the card. If it was put back meanwhile, that is what is waiting now. */
    suspend fun cardLabelTakenOff(cardId: Int, labelId: Int) = deletePendingCardLabel(cardId, labelId)
}
