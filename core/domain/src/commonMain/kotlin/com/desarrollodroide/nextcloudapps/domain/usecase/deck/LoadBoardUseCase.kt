package com.desarrollodroide.nextcloudapps.domain.usecase.deck

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.repository.deck.DeckPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository

class LoadBoardUseCase(
    private val authRepository: AuthRepository,
    private val preferencesRepository: DeckPreferencesRepository,
    private val stackRepository: StackRepository
) {
    private val logger = Logger.withTag("LoadBoardUseCase")

    /**
     * Checks if there is local data available for this board.
     * For SSOT: only show loading when there's no local data at all.
     */
    suspend fun hasLocalData(boardId: Int): Boolean {
        return stackRepository.hasLocalCards(boardId)
    }

    /**
     * Loads board data, using cache when valid.
     * @param forceRefresh if true, bypasses cache and always fetches from server.
     *        Use after local mutations (create/delete stack) that need server reconciliation.
     * @return Result<Unit>
     */
    suspend operator fun invoke(boardId: Int, forceRefresh: Boolean = false): Result<Unit> {
        val account = authRepository.getCurrentSession()
            ?: return Result.failure(Exception("No active session"))

        // Mark board as offline
        preferencesRepository.addOfflineBoard(boardId)

        // ALWAYS computed (not only in the cache branch): below it decides whether a network failure
        // must be propagated or whether there is local data to keep working with.
        val hasLocalCards = stackRepository.hasLocalCards(boardId)

        // There used to be a shortcut here: if the last `syncBoards` had returned 304 and there were
        // already cards in Room, the board content was taken as good and **the stacks were not
        // requested**. The comment that justified it said "the ETag of `/boards?details=true` covers
        // what is inside the board".
        //
        // It does not, and the measurement behind that claim was incomplete. Against the server:
        //
        //   GET /boards?details=true  → the `stacks` come **without the `cards` key**.
        //   GET /boards/{id}/stacks   → the cards come **with their `labels`**.
        //
        // That is, the response the shortcut took as sufficient **contains neither a card nor a
        // label**. It does not matter that its ETag changes: nothing comes in that way. The only call
        // that brings the labels is exactly the one the shortcut skipped.
        //
        // That explains the symptom that looked like "an earlier write dropped the labels": 125 cards
        // in Room and **0 rows** in `card_label_cross_ref`. The write was fine (forcing a "Refresh
        // board" makes them appear at once); what never happened was the **read**. With the labels
        // missing from Room, on Android they were not drawn on the board cards and the "Tags" and
        // "Assigned Users" sections of the filter panel **did not even exist** (they are derived from
        // `card.labels`), while iOS did have them.
        //
        // So the shortcut is removed entirely. No heuristic is needed: `getStacks` **already** sends
        // its own `If-None-Match` and returns `NotModifiedException` if the server answers 304, so the
        // conditional request already exists and is at the right granularity. Saving that 304 cost a
        // whole feature.
        if (forceRefresh) {
            logger.d { "🔄 Force-refreshing stacks for board $boardId" }
        } else {
            logger.d { "🔄 Fetching stacks for board $boardId (the stacks ETag decides)" }
        }

        val fetch = stackRepository.getStacks(account, boardId)

        // The Result used to be discarded and this ALWAYS returned success, so opening a board
        // offline showed an empty screen without a single warning, and the ViewModel's `.onFailure`
        // was dead code.
        //
        // The nuance matters: if there are cards in Room, a network failure is NOT an error for the
        // user; it is the offline-first behaviour, and propagating it would turn a perfectly usable
        // board into an error screen. It is only propagated when there is nothing to show.
        return fetch.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { error ->
                if (hasLocalCards) {
                    logger.d { "getStacks failed for board $boardId but a local cache exists: ${error.message}" }
                    Result.success(Unit)
                } else {
                    logger.w(error) { "getStacks failed for board $boardId and there is no local cache" }
                    Result.failure(error)
                }
            }
        )
    }

    /**
     * Fetches archived cards from the server and saves them to the local database.
     * Should be called when the user enables "Show archived cards".
     */
    suspend fun fetchArchivedCards(boardId: Int): Result<Unit> {
        return stackRepository.fetchArchivedCards(boardId)
    }
}
