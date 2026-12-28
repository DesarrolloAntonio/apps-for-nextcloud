package com.desarrollodroide.nextcloudapps.data.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Who the user is on the server, and which version of Cospend it has. */
@Entity(tableName = "cospend_accounts")
data class CospendAccountEntity(
    @PrimaryKey val accountId: String,
    val userId: String,
    val version: String,
)

/**
 * A project. [info] is all of it as JSON, with its members and categories: they always come together, and nothing asks
 * for them on their own.
 */
@Entity(tableName = "cospend_projects", primaryKeys = ["accountId", "id"])
data class CospendProjectEntity(
    val accountId: String,
    val id: String,
    val info: String,
    val cursor: Long,
    val readLastChanged: Long,
    val isGone: Boolean,
    val onlyPast: Boolean,
    val corrections: String,
)

/**
 * An expense. Its [id] is the one on this device and never changes: the one of the server comes when it confirms it.
 *
 * [server] and [changed] are what it says, as JSON: the last that the server confirmed, and that with the changes of
 * the user on top.
 */
@Entity(
    tableName = "cospend_bills",
    indices = [Index("accountId", "projectId"), Index("accountId", "projectId", "serverId", unique = true)]
)
data class CospendBillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val accountId: String,
    val projectId: String,
    val serverId: Long?,
    val server: String?,
    val changed: String?,
)

/** A change of the user that the server has not confirmed. */
@Entity(tableName = "cospend_outbox", indices = [Index("accountId", "billId")])
data class CospendOutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long,
    val accountId: String,
    val projectId: String,
    val billId: Long,
    val isCreate: Boolean,
    val fields: String,
    val baseFields: String,
    val state: String,
    val reason: String?,
    val sentAt: Long,
    val sentAfter: Long,
    val failures: Int,
)
