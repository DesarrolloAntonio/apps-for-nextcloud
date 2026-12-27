package com.desarrollodroide.nextcloudapps.domain.sync

import com.desarrollodroide.nextcloudapps.domain.repository.deck.board.BoardRepository
import com.desarrollodroide.nextcloudapps.domain.repository.deck.stack.StackRepository
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.flow.Flow

class DeckOfflineModule(
    private val syncManager: SyncManager,
    private val boardRepository: BoardRepository,
    private val stackRepository: StackRepository
) : OfflineModule {
    override val name = "deck"

    override suspend fun pushPending(account: NextcloudAccount): Result<Int> = syncManager.syncPendingOperations(account)

    /** Its queue has no account: there is only one on the device. */
    override fun observePendingCount(account: NextcloudAccount): Flow<Int> = syncManager.observePendingSyncCount()

    override suspend fun clearLocalData() = everyStep(
        { boardRepository.clearLocalCache() },
        { boardRepository.clearBoardsCache() },
        { stackRepository.clearAllStacksEtags() }
    )
}

/** All of them, also after one fails: what could not be deleted is no reason to leave the rest on the device. */
private suspend fun everyStep(vararg steps: suspend () -> Unit) {
    val failures = steps.mapNotNull { step ->
        try {
            step()
            null
        } catch (e: Exception) {
            e
        }
    }
    val first = failures.firstOrNull() ?: return
    failures.drop(1).forEach(first::addSuppressed)
    throw first
}
