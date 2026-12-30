package com.desarrollodroide.nextcloudapps.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendAccountEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendBillEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendOutboxEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.CospendProjectEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CospendDao {

    @Query("SELECT * FROM cospend_accounts WHERE accountId = :accountId")
    fun observeAccount(accountId: String): Flow<CospendAccountEntity?>

    @Query("SELECT * FROM cospend_accounts WHERE accountId = :accountId")
    suspend fun account(accountId: String): CospendAccountEntity?

    @Upsert
    suspend fun putAccount(account: CospendAccountEntity)

    @Query("SELECT * FROM cospend_projects WHERE accountId = :accountId")
    fun observeProjects(accountId: String): Flow<List<CospendProjectEntity>>

    @Query("SELECT * FROM cospend_projects WHERE accountId = :accountId")
    suspend fun projects(accountId: String): List<CospendProjectEntity>

    @Query("SELECT * FROM cospend_projects WHERE accountId = :accountId AND id = :id")
    suspend fun project(accountId: String, id: String): CospendProjectEntity?

    @Upsert
    suspend fun putProject(project: CospendProjectEntity)

    @Query("DELETE FROM cospend_projects WHERE accountId = :accountId AND id = :id")
    suspend fun removeProject(accountId: String, id: String)

    @Query("DELETE FROM cospend_bills WHERE accountId = :accountId AND projectId = :projectId")
    suspend fun removeBillsOf(accountId: String, projectId: String)

    @Query("DELETE FROM cospend_outbox WHERE accountId = :accountId AND projectId = :projectId")
    suspend fun removeEntriesOfProject(accountId: String, projectId: String)

    @Query("SELECT * FROM cospend_bills WHERE accountId = :accountId")
    fun observeBills(accountId: String): Flow<List<CospendBillEntity>>

    @Query("SELECT * FROM cospend_bills WHERE accountId = :accountId AND projectId = :projectId")
    suspend fun bills(accountId: String, projectId: String): List<CospendBillEntity>

    @Query("SELECT * FROM cospend_bills WHERE accountId = :accountId AND id = :id")
    suspend fun bill(accountId: String, id: Long): CospendBillEntity?

    /** Returns its id. */
    @Insert
    suspend fun addBill(bill: CospendBillEntity): Long

    @Update
    suspend fun changeBill(bill: CospendBillEntity)

    @Query("DELETE FROM cospend_bills WHERE id = :id")
    suspend fun removeBill(id: Long)

    @Query("SELECT * FROM cospend_outbox WHERE accountId = :accountId ORDER BY seq")
    fun observeOutbox(accountId: String): Flow<List<CospendOutboxEntity>>

    @Query("SELECT * FROM cospend_outbox WHERE accountId = :accountId ORDER BY seq")
    suspend fun outbox(accountId: String): List<CospendOutboxEntity>

    @Query("SELECT * FROM cospend_outbox WHERE accountId = :accountId AND billId = :billId ORDER BY seq")
    suspend fun outboxOf(accountId: String, billId: Long): List<CospendOutboxEntity>

    @Upsert
    suspend fun putEntry(entry: CospendOutboxEntity)

    @Query("DELETE FROM cospend_outbox WHERE seq = :seq")
    suspend fun removeEntry(seq: Long)

    @Query("DELETE FROM cospend_outbox WHERE billId = :billId")
    suspend fun removeEntriesOfBill(billId: Long)

    @Query("DELETE FROM cospend_accounts")
    suspend fun deleteAccounts()

    @Query("DELETE FROM cospend_projects")
    suspend fun deleteProjects()

    @Query("DELETE FROM cospend_bills")
    suspend fun deleteBills()

    @Query("DELETE FROM cospend_outbox")
    suspend fun deleteOutbox()
}
