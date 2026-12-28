package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields

/** An expense with what [fields] say. */
internal fun BillRow.toBill(fields: CospendBillFields, entries: List<BillEntry> = emptyList()) = CospendBill(
    id = id,
    projectId = projectId,
    what = fields.what,
    amount = fields.amount,
    payerId = fields.payer,
    owerIds = fields.owerIds,
    timestamp = fields.timestamp,
    comment = fields.comment,
    categoryId = fields.categoryId,
    paymentModeId = fields.paymentModeId,
    isRepeated = fields.repeat != CospendBillFields.NO_REPEAT,
    isInBin = fields.deleted == 1,
    isPending = entries.isNotEmpty(),
    needsAnswer = entries.any { it.state.needsUser }
)

/** What the form of an expense has, on top of what it leaves alone. */
internal fun CospendBillFields.with(draft: CospendBillDraft): CospendBillFields = copy(
    what = draft.what,
    comment = draft.comment,
    amount = draft.amount ?: amount,
    payer = draft.payerId ?: payer,
    payedFor = CospendBillFields.payedFor(draft.owerIds),
    timestamp = draft.timestamp ?: timestamp,
    categoryId = draft.categoryId,
    paymentModeId = draft.paymentModeId
)

/** The length of a comment that the server takes. */
internal val AccountRow.maxComment: Int get() = if (isAtLeast(version, 4, 6, 0)) 10_000 else 300

internal val AccountRow.zeroCountsAsOne: Boolean get() = !isAtLeast(version, 4, 6, 0)

/** Whether a version like `4.6.1` or `5.0.0-beta.1` is this one or a later one. What cannot be read is a new one. */
internal fun isAtLeast(version: String, vararg wanted: Int): Boolean {
    val parts = version.substringBefore('-').split('.').map { it.toIntOrNull() ?: return true }
    wanted.forEachIndexed { index, number ->
        val part = parts.getOrElse(index) { 0 }
        if (part != number) return part > number
    }
    return true
}
