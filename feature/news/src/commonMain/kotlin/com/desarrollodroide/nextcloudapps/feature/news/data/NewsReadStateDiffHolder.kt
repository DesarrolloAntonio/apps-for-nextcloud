package com.desarrollodroide.nextcloudapps.feature.news.data

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Which of the committed read state changes went through and which failed. */
data class CommitResult(
    val successfulReadIds: Set<Long> = emptySet(),
    val successfulUnreadIds: Set<Long> = emptySet(),
    val failedReadIds: Set<Long> = emptySet(),
    val failedUnreadIds: Set<Long> = emptySet()
)

/**
 * Collects read state changes and commits them together after [DEBOUNCE_MS] without new ones: scrolling marks one
 * article after another, and a write for each would be excessive. Same pattern as ReadYou's DiffMapHolder.
 *
 * The changes that fail are kept, reverted in the UI through `onRevertUi`, and retried with the next commit.
 */
class NewsReadStateDiffHolder(
    private val applicationScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val onCommitToApi: suspend (readIds: Set<Long>, unreadIds: Set<Long>) -> CommitResult,
    private val onRevertUi: (failedReadIds: Set<Long>, failedUnreadIds: Set<Long>) -> Unit = { _, _ -> }
) {
    private val logger = Logger.withTag("NewsReadStateDiffHolder")

    /** The changes not committed yet, by article id. */
    private val _diffMap = mutableMapOf<Long, ReadStateDiff>()
    val diffMap: Map<Long, ReadStateDiff> get() = _diffMap.toMap()

    /**
     * IDs that have already been committed to Room (PENDING_READ/PENDING_UNREAD). iOS sends again the whole range it
     * has scrolled past (0...lastReadIndex): without this, the re-sent items would be written to Room once more,
     * overwriting SYNCED back to PENDING_READ after the server push.
     */
    private val _committedReadIds = mutableSetOf<Long>()
    private val _committedUnreadIds = mutableSetOf<Long>()

    // Flow to trigger debounced commits - emits Unit whenever diffMap changes
    private val changeSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private var commitJob: Job? = null

    init {
        startCommitObserver()
    }

    /** Mark articles as read. Committed after the debounce. */
    fun markAsRead(vararg itemIds: Long) {
        var changed = false
        itemIds.forEach { id ->
            // Skip items already committed to Room — iOS may re-send them
            if (id in _committedReadIds) return@forEach

            val existing = _diffMap[id]
            if (existing == null) {
                // New diff: mark as read
                _diffMap[id] = ReadStateDiff(itemId = id, isUnread = false)
                changed = true
            } else if (existing.isUnread) {
                // Was marked unread, now read - remove diff (back to original)
                _diffMap.remove(id)
                _committedUnreadIds.remove(id)
                changed = true
            }
            // If already marked as read in diff, do nothing
        }
        logger.d { "Marked ${itemIds.size} items as read. Pending diffs: ${_diffMap.size}" }
        if (changed) {
            changeSignal.tryEmit(Unit)
        }
    }

    /** Mark articles as unread. Committed after the debounce. */
    fun markAsUnread(vararg itemIds: Long) {
        var changed = false
        itemIds.forEach { id ->
            // Skip items already committed to Room — iOS may re-send them
            if (id in _committedUnreadIds) return@forEach

            val existing = _diffMap[id]
            if (existing == null) {
                // New diff: mark as unread
                _diffMap[id] = ReadStateDiff(itemId = id, isUnread = true)
                changed = true
            } else if (!existing.isUnread) {
                // Was marked read, now unread - remove diff (back to original)
                _diffMap.remove(id)
                _committedReadIds.remove(id)
                changed = true
            }
            // If already marked as unread in diff, do nothing
        }
        logger.d { "Marked ${itemIds.size} items as unread. Pending diffs: ${_diffMap.size}" }
        if (changed) {
            changeSignal.tryEmit(Unit)
        }
    }

    /**
     * Clear all pending diffs (e.g., after successful full sync).
     */
    fun clearDiffs() {
        _diffMap.clear()
        logger.d { "Cleared all pending diffs" }
    }

    /**
     * Clear the committed-ID tracking sets.
     * Call after a successful push to the server so that if the user scrolls back
     * and items reappear, they can be marked again in future sessions.
     * Also call on refresh/feed change to reset tracking.
     */
    fun clearCommittedTracking() {
        _committedReadIds.clear()
        _committedUnreadIds.clear()
        logger.d { "Cleared committed tracking sets" }
    }

    /**
     * Force immediate commit (e.g., on app background or ViewModel clear).
     */
    fun forceCommit() {
        applicationScope.launch(ioDispatcher) {
            commitPending()
        }
    }

    // ==================== Private Implementation ====================

    @OptIn(FlowPreview::class)
    private fun startCommitObserver() {
        commitJob = applicationScope.launch(ioDispatcher) {
            changeSignal
                .debounce(DEBOUNCE_MS)
                .collect {
                    if (_diffMap.isNotEmpty()) {
                        commitPending()
                    }
                }
        }
    }

    /** Writes what is still waiting for the pause. */
    suspend fun commitPending() {
        val snapshot = _diffMap.toMap()
        if (snapshot.isEmpty()) return

        logger.d { "Committing ${snapshot.size} pending changes to API" }

        // Separate into read and unread sets
        val readIds = snapshot.filter { !it.value.isUnread }.keys
        val unreadIds = snapshot.filter { it.value.isUnread }.keys

        try {
            val result = onCommitToApi(readIds, unreadIds)

            // Clear only successful diffs and track them as committed
            result.successfulReadIds.forEach {
                _diffMap.remove(it)
                _committedReadIds.add(it)
            }
            result.successfulUnreadIds.forEach {
                _diffMap.remove(it)
                _committedUnreadIds.add(it)
            }

            logger.d {
                "Commit result - Success: ${result.successfulReadIds.size + result.successfulUnreadIds.size}, " +
                "Failed: ${result.failedReadIds.size + result.failedUnreadIds.size}"
            }

            // Revert UI for failed items
            if (result.failedReadIds.isNotEmpty() || result.failedUnreadIds.isNotEmpty()) {
                onRevertUi(result.failedReadIds, result.failedUnreadIds)
                logger.w { "Reverted UI for ${result.failedReadIds.size + result.failedUnreadIds.size} failed items" }
            }
        } catch (e: Exception) {
            // Keep all diffs on complete failure - will retry on next debounce
            logger.e(e) { "Failed to commit changes to API. Will retry on next debounce." }
            // Revert all UI changes
            onRevertUi(readIds, unreadIds)
        }
    }

    fun dispose() {
        commitJob?.cancel()
        // Force commit any remaining changes
        if (_diffMap.isNotEmpty()) {
            forceCommit()
        }
    }

    companion object {
        /** Debounce time in milliseconds for batching scroll-mark-as-read changes */
        private const val DEBOUNCE_MS = 1000L
    }
}

/**
 * Represents a pending read state change for an article.
 */
data class ReadStateDiff(
    val itemId: Long,
    val isUnread: Boolean
)
