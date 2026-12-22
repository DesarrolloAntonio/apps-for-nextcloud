package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Collects the articles read by scrolling and commits them together after [DEBOUNCE_MS] without new ones: scrolling
 * marks one article after another, and a write for each would be excessive. Same pattern as ReadYou's DiffMapHolder.
 *
 * If the commit fails they are kept, and go with the next one.
 */
class NewsReadStateDiffHolder(
    private val applicationScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val onCommit: suspend (readIds: Set<Long>) -> Unit
) {
    private val logger = Logger.withTag("NewsReadStateDiffHolder")

    /** The articles not committed yet. */
    private val pendingIds = MutableStateFlow(emptySet<Long>())

    /**
     * The ones already committed to Room. iOS sends again the whole range it has scrolled past (0...lastReadIndex):
     * without this, the re-sent articles would be written once more, and an article marked as unread on purpose would
     * go back to read.
     */
    private val committedIds = MutableStateFlow(emptySet<Long>())

    private val changeSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val commitJob: Job = startCommitObserver()

    /** Mark articles as read. Committed after the debounce. */
    fun markAsRead(vararg itemIds: Long) {
        val new = itemIds.toSet() - committedIds.value - pendingIds.value
        if (new.isEmpty()) return
        pendingIds.update { it + new }
        changeSignal.tryEmit(Unit)
    }

    /** Forgets what is not committed yet (another account). */
    fun clearDiffs() {
        pendingIds.value = emptySet()
    }

    /**
     * Forgets what was committed, after a push or a refresh: if the user scrolls back and the articles reappear as
     * unread, they can be marked again.
     */
    fun clearCommittedTracking() {
        committedIds.value = emptySet()
    }

    @OptIn(FlowPreview::class)
    private fun startCommitObserver(): Job = applicationScope.launch(ioDispatcher) {
        changeSignal.debounce(DEBOUNCE_MS).collect { commitPending() }
    }

    /** Writes what is still waiting for the pause. */
    suspend fun commitPending() {
        val readIds = pendingIds.value
        if (readIds.isEmpty()) return
        try {
            onCommit(readIds)
            pendingIds.update { it - readIds }
            committedIds.update { it + readIds }
        } catch (e: Exception) {
            logger.e(e) { "Could not write ${readIds.size} articles as read; they go with the next commit" }
        }
    }

    fun dispose() {
        commitJob.cancel()
        applicationScope.launch(ioDispatcher) { commitPending() }
    }

    private companion object {
        const val DEBOUNCE_MS = 1000L
    }
}
