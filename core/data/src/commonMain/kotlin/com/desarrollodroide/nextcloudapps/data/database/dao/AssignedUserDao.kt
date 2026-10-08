package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.desarrollodroide.nextcloudapps.data.database.entities.AssignedUserEntity
import com.desarrollodroide.nextcloudapps.model.deck.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AssignedUserDao {
    @Query("SELECT * FROM assigned_users WHERE cardId = :cardId")
    suspend fun getAssignedUsersForCard(cardId: Int): List<AssignedUserEntity>

    @Query("SELECT * FROM assigned_users WHERE cardId = :cardId")
    fun observeAssignedUsersForCard(cardId: Int): Flow<List<AssignedUserEntity>>

    @Query("SELECT * FROM assigned_users WHERE cardId = :cardId AND syncStatus != :excludeStatus")
    suspend fun getVisibleAssignedUsersForCard(
        cardId: Int,
        excludeStatus: SyncStatus = SyncStatus.PENDING_DELETE
    ): List<AssignedUserEntity>

    /** Todos los asignados visibles: lo que tiene que observar una lista de tarjetas de varios tableros. */
    @Query("SELECT * FROM assigned_users WHERE syncStatus != :excludeStatus")
    fun observeVisibleAssignedUsers(
        excludeStatus: SyncStatus = SyncStatus.PENDING_DELETE
    ): Flow<List<AssignedUserEntity>>

    @Query("SELECT * FROM assigned_users WHERE cardId = :cardId AND syncStatus != :excludeStatus")
    fun observeVisibleAssignedUsersForCard(
        cardId: Int,
        excludeStatus: SyncStatus = SyncStatus.PENDING_DELETE
    ): Flow<List<AssignedUserEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignedUser(assignedUser: AssignedUserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignedUsers(assignedUsers: List<AssignedUserEntity>)

    @Update
    suspend fun updateAssignedUser(assignedUser: AssignedUserEntity)

    @Query("UPDATE assigned_users SET syncStatus = :syncStatus WHERE cardId = :cardId AND participantUid = :participantUid")
    suspend fun updateSyncStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus)

    @Query("DELETE FROM assigned_users WHERE cardId = :cardId AND participantUid = :participantUid")
    suspend fun deleteAssignedUser(cardId: Int, participantUid: String)

    @Query("DELETE FROM assigned_users WHERE cardId = :cardId")
    suspend fun deleteAssignedUsersForCard(cardId: Int)

    /**
     * QA17-07b-09: re-apunta las asignaciones de una tarjeta creada sin red a su id real. Cuelgan
     * de `cardId` con `onDelete = CASCADE`, así que borrar la temporal al reconciliar se llevaba la
     * asignación hecha sin red. Lo mismo que `LabelDao.reassignCardId` (QA17-07-04).
     */
    @Query("UPDATE OR REPLACE assigned_users SET cardId = :newId WHERE cardId = :oldId")
    suspend fun reassignCardId(oldId: Int, newId: Int)

    @Query(
        "DELETE FROM assigned_users " +
            "WHERE cardId = :cardId AND participantUid = :participantUid AND syncStatus = :syncStatus"
    )
    suspend fun deleteAssignedUserWithStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus)

    @Query(
        "SELECT EXISTS(SELECT 1 FROM assigned_users " +
            "WHERE cardId = :cardId AND participantUid = :participantUid AND syncStatus = :syncStatus)"
    )
    suspend fun hasAssignedUserWithStatus(cardId: Int, participantUid: String, syncStatus: SyncStatus): Boolean

    @Query("DELETE FROM assigned_users WHERE cardId = :cardId AND syncStatus = :syncStatus")
    suspend fun deleteSyncedAssignedUsersForCard(cardId: Int, syncStatus: SyncStatus = SyncStatus.SYNCED)

    // Pending sync queries
    @Query("SELECT * FROM assigned_users WHERE syncStatus = :syncStatus")
    suspend fun getAssignedUsersBySyncStatus(syncStatus: SyncStatus): List<AssignedUserEntity>

    @Query("SELECT * FROM assigned_users WHERE syncStatus = :syncStatus")
    fun observeAssignedUsersBySyncStatus(syncStatus: SyncStatus): Flow<List<AssignedUserEntity>>

    @Query("SELECT * FROM assigned_users WHERE syncStatus != :syncStatus")
    suspend fun getPendingAssignedUsers(syncStatus: SyncStatus = SyncStatus.SYNCED): List<AssignedUserEntity>

    @Query("SELECT * FROM assigned_users WHERE syncStatus != :syncStatus")
    fun observePendingAssignedUsers(syncStatus: SyncStatus = SyncStatus.SYNCED): Flow<List<AssignedUserEntity>>

    @Query("SELECT * FROM assigned_users WHERE cardId = :cardId AND participantUid = :participantUid")
    suspend fun getAssignedUserByCardAndUser(cardId: Int, participantUid: String): AssignedUserEntity?

    @Query("""
        SELECT au.* FROM assigned_users au
        INNER JOIN cards c ON au.cardId = c.id
        INNER JOIN stacks s ON c.stackId = s.id
        WHERE s.boardId = :boardId
    """)
    fun observeAssignedUsersByBoardId(boardId: Int): Flow<List<AssignedUserEntity>>
}
