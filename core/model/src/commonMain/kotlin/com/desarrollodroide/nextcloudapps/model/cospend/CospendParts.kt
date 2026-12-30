package com.desarrollodroide.nextcloudapps.model.cospend

/*
 * What an expense means in its project, the same in every place that tells it.
 */

/** How much of [amount] is for each one, as the server of this project counts it. */
fun CospendProject.sharesOf(amount: Double, owerIds: List<Long>): Map<Long, Double> =
    sharesOf(amount, owerIds, members.associate { it.id to it.weight }, zeroCountsAsOne)

fun CospendProject.sharesOf(bill: CospendBill): Map<Long, Double> = sharesOf(bill.amount, bill.owerIds)

/** Everyone pays the same: there is nothing to say about weights. */
fun CospendProject.isSharedEqually(owerIds: List<Long>): Boolean = sharesOf(1.0, owerIds).values.distinct().size <= 1

/** The part of [bill] that the user pays. Null if it is not for them, or if they are not in the project. */
fun CospendProject.myPartOf(bill: CospendBill): Double? = myMemberId?.let { sharesOf(bill)[it] }

/**
 * What [bill] leaves between the user and the others: above zero they owe it to the user, and below it is the other way
 * round. Null if the user is not in the project.
 */
fun CospendProject.myBalanceIn(bill: CospendBill): Double? {
    val me = myMemberId ?: return null
    val paid = if (bill.payerId == me) bill.amount else 0.0
    return paid - (myPartOf(bill) ?: 0.0)
}

/** Whom an expense is for, to say it in one line. */
enum class CospendWhom {
    /** A payment between two members. */
    REIMBURSEMENT,

    /** All the ones that are still in the project. */
    EVERYONE,

    SOME
}

fun CospendProject.whomOf(bill: CospendBill): CospendWhom {
    val owers = bill.owerIds.toSet()
    val active = activeMembers.map { it.id }
    return when {
        bill.categoryId == CospendLabel.REIMBURSEMENT_ID && owers.size == 1 -> CospendWhom.REIMBURSEMENT
        active.isNotEmpty() && owers.containsAll(active) -> CospendWhom.EVERYONE
        else -> CospendWhom.SOME
    }
}
