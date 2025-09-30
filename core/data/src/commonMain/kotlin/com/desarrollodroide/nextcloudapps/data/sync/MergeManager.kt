package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity

/**
 * Interface for managing merge operations between local and remote data
 */
interface MergeManager {
    /**
     * Merges local boards with remote boards, handling conflicts and preserving local changes
     * @param localBoards List of boards from local database
     * @param remoteBoards List of boards from remote server
     * @return Merged list of boards to be saved to database
     */
    suspend fun mergeWithLocalChanges(
        localBoards: List<BoardEntity>,
        remoteBoards: List<BoardEntity>
    ): List<BoardEntity>
}
