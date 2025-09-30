package com.desarrollodroide.nextcloudapps.data.sync

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.entities.BoardEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus

/**
 * Implementation of MergeManager that handles merging of local and remote data with conflict resolution
 */
class DeckMergeManager : MergeManager {
    private val logger = Logger.withTag("DeckMergeManager")
    
    /**
     * Merges local boards with remote boards, preserving local changes that haven't been synced
     * Detects conflicts when both local and remote have been modified
     */
    override suspend fun mergeWithLocalChanges(
        localBoards: List<BoardEntity>,
        remoteBoards: List<BoardEntity>
    ): List<BoardEntity> {
        val localById = localBoards.associateBy { it.id }
        val remoteById = remoteBoards.associateBy { it.id }
        val merged = mutableListOf<BoardEntity>()
        
        // Process all unique IDs from both local and remote
        val allIds = (localById.keys + remoteById.keys).distinct()
        
        for (id in allIds) {
            val local = localById[id]
            val remote = remoteById[id]
            
            logger.d { "Processing board $id: local=${local?.syncStatus}, localDeletedAt=${local?.deletedAt}, remoteDeletedAt=${remote?.deletedAt}" }
            
            when {
                // Board only exists locally
                local != null && remote == null -> {
                    handleLocalOnlyBoard(local)?.let { merged.add(it) }
                }
                
                // Board only exists remotely (new from server)
                local == null && remote != null -> {
                    handleRemoteOnlyBoard(remote)?.let { merged.add(it) }
                }
                
                // Board exists in both places - CHECK FOR CONFLICTS
                local != null && remote != null -> {
                    handleBoardInBothPlaces(local, remote)?.let { merged.add(it) }
                }
            }
        }
        
        logger.d { "Merged ${merged.size} boards from ${localBoards.size} local and ${remoteBoards.size} remote" }
        return merged
    }
    
    private fun handleLocalOnlyBoard(local: BoardEntity): BoardEntity? {
        // Check if it's a local board with negative ID (created offline)
        if (local.id < 0) {
            when (local.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    logger.d { "Keeping local pending create for board ${local.id} (offline creation)" }
                    return local // Keep local creation
                }
                else -> {
                    logger.d { "Board ${local.id} has negative ID but not PENDING_CREATE, removing" }
                    return null // Don't add to merged = delete locally
                }
            }
        } else {
            when (local.syncStatus) {
                SyncStatus.PENDING_CREATE -> {
                    logger.d { "Keeping local pending create for board ${local.id}" }
                    return local // Keep local creation
                }
                SyncStatus.PENDING_DELETE -> {
                    logger.d { "Board ${local.id} marked for deletion, not adding to merged" }
                    return null // Already marked for deletion, don't re-add
                }
                SyncStatus.SYNCED, SyncStatus.PENDING_UPDATE -> {
                    // Board was deleted on server, remove locally
                    logger.d { "Board ${local.id} was deleted on server, removing locally" }
                    return null // Don't add to merged = delete locally
                }
            }
        }
    }
    
    private fun handleRemoteOnlyBoard(remote: BoardEntity): BoardEntity? {
        // Check if board is deleted on server
        if (remote.deletedAt > 0) {
            logger.d { "Board ${remote.id} is deleted on server (deletedAt=${remote.deletedAt}), not adding" }
            return null // Don't add deleted boards
        } else {
            logger.d { "New board ${remote.id} from server, adding as synced" }
            return remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }
    
    private fun handleBoardInBothPlaces(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        logger.d { "Board ${local.id} exists in both local and remote" }
        
        // Handle deletion conflicts first
        return when {
            // Both marked as deleted - server wins (use server's deletedAt)
            local.deletedAt > 0 && remote.deletedAt > 0 -> {
                logger.d { "Board ${local.id}: both deleted, removing from local" }
                null // Both deleted, remove from local
            }
            
            // Local deleted but not on server - conflict based on timestamps
            local.deletedAt > 0 && remote.deletedAt == 0 -> {
                handleLocalDeletedRemoteActive(local, remote)
            }
            
            // Server deleted but not locally - server wins unless we have pending changes
            local.deletedAt == 0 && remote.deletedAt > 0 -> {
                handleRemoteDeletedLocalActive(local, remote)
            }
            
            // Neither is deleted - normal sync logic
            else -> handleNormalSync(local, remote)
        }
    }
    
    private fun handleLocalDeletedRemoteActive(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        return if (local.syncStatus == SyncStatus.PENDING_DELETE) {
            if (remote.lastModified > local.deletedAt) {
                logger.d { "Board ${local.id}: server modified AFTER local delete, restoring board" }
                remote.copy(syncStatus = SyncStatus.SYNCED)
            } else {
                logger.d { "Board ${local.id}: local delete AFTER or SAME TIME as server modification, keeping deletion" }
                local
            }
        } else if (local.deletedAt > remote.lastModified) {
            logger.d { "Board ${local.id}: local deleted after server modified, keeping deletion" }
            local.copy(syncStatus = SyncStatus.PENDING_DELETE)
        } else {
            logger.d { "Board ${local.id}: server modified after local delete, restoring board" }
            remote.copy(syncStatus = SyncStatus.SYNCED)
        }
    }
    
    private fun handleRemoteDeletedLocalActive(local: BoardEntity, remote: BoardEntity): BoardEntity? {
        return if (local.syncStatus == SyncStatus.PENDING_UPDATE && 
                    local.lastModified > remote.deletedAt) {
            logger.d { "Board ${local.id}: local changes after server deletion, conflict!" }
            // Conflict: local has changes after server deletion
            local.copy(
                title = "${local.title} (DELETED ON SERVER)",
                syncStatus = SyncStatus.PENDING_UPDATE
            )
        } else {
            logger.d { "Board ${local.id}: deleted on server, removing locally" }
            null // Server deleted, remove locally
        }
    }
    
    private fun handleNormalSync(local: BoardEntity, remote: BoardEntity): BoardEntity {
        return when (local.syncStatus) {
            SyncStatus.PENDING_CREATE -> {
                // This shouldn't happen, but if it does, the server version wins
                logger.d { "Board ${local.id}: PENDING_CREATE but exists on server, using server version" }
                remote.copy(syncStatus = SyncStatus.SYNCED)
            }
            SyncStatus.PENDING_UPDATE -> {
                logger.d { "Board ${local.id}: has pending local changes, keeping local version to preserve user edits" }
                local
            }
            SyncStatus.PENDING_DELETE -> {
                logger.d { "Board ${local.id}: marked for deletion, keeping pending delete" }
                // User wants to delete locally, proceed with deletion
                local // Keep the pending delete status
            }
            SyncStatus.SYNCED -> {
                logger.d { "Board ${local.id}: both synced, comparing timestamps" }
                // Use server version if it's newer, otherwise keep local
                if (remote.lastModified > local.lastModified || remote.deletedAt != local.deletedAt) {
                    logger.d { "Server version newer or deletedAt changed for board ${local.id}" }
                    remote.copy(syncStatus = SyncStatus.SYNCED)
                } else {
                    logger.d { "Local version same or newer for board ${local.id}" }
                    local // Keep local (same or newer)
                }
            }
        }
    }
}
