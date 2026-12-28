package com.desarrollodroide.nextcloudapps.model.cospend

import kotlinx.serialization.Serializable

/**
 * An expense: who paid it and who it was for.
 *
 * @property id the one it has on this device, which is always the same. The one of the server comes later.
 * @property owerIds who it is for. In old projects the same one can be there twice, and it counts twice.
 * @property timestamp when it was, in seconds.
 * @property isPending it has something that is not on the server yet.
 * @property needsAnswer that something cannot go up until the user says what to do with it.
 */
data class CospendBill(
    val id: Long,
    val projectId: String,
    val what: String,
    val amount: Double,
    val payerId: Long,
    val owerIds: List<Long>,
    val timestamp: Long,
    val comment: String = "",
    val categoryId: Long = CospendLabel.NONE_ID,
    val paymentModeId: Long = CospendLabel.NONE_ID,
    val isRepeated: Boolean = false,
    val isInBin: Boolean = false,
    val isPending: Boolean = false,
    val needsAnswer: Boolean = false,
)

/**
 * An expense while it is being written.
 *
 * @property id null for a new one.
 * @property timestamp null for now.
 */
@Serializable
data class CospendBillDraft(
    val id: Long? = null,
    val what: String = "",
    val amount: Double? = null,
    val payerId: Long? = null,
    val owerIds: List<Long> = emptyList(),
    val timestamp: Long? = null,
    val comment: String = "",
    val categoryId: Long = CospendLabel.NONE_ID,
    val paymentModeId: Long = CospendLabel.NONE_ID,
)

/** To change it. Nobody is there twice, not even in an old expense: the server does not take it any more. */
fun CospendBill.toDraft() = CospendBillDraft(
    id = id,
    what = what,
    amount = amount,
    payerId = payerId,
    owerIds = owerIds.distinct(),
    timestamp = timestamp,
    comment = comment,
    categoryId = categoryId,
    paymentModeId = paymentModeId,
)
