package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.desarrollodroide.nextcloudapps.data.database.entities.PendingCloneOpEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingCloneOpDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(op: PendingCloneOpEntity)

    @Query("SELECT * FROM pending_clone_ops")
    suspend fun getAll(): List<PendingCloneOpEntity>

    @Query("DELETE FROM pending_clone_ops WHERE tempCardId = :tempCardId")
    suspend fun deleteByTempCardId(tempCardId: Int)

    /**
     * When a source card that was created offline (negative id) is reconciled, its id changes;
     * repoint any queued clone that referenced the old temporary id.
     */
    @Query("UPDATE pending_clone_ops SET sourceCardId = :newId WHERE sourceCardId = :oldId")
    suspend fun reassignSourceId(oldId: Int, newId: Int)

    @Query("SELECT COUNT(*) FROM pending_clone_ops")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM pending_clone_ops")
    fun observeCount(): Flow<Int>
}
