package com.desarrollodroide.nextcloudapps.model.cospend

/**
 * How much of an expense is for each one, following the sums of the server so that both always say the same.
 *
 * A weight of zero pays nothing, unless nobody has any other: then they all pay the same. Before Cospend 4.6 it counted
 * as one, which is what [zeroCountsAsOne] is for. Who is not in [weights] any more is not in the expense either.
 */
fun sharesOf(
    amount: Double,
    owerIds: List<Long>,
    weights: Map<Long, Double>,
    zeroCountsAsOne: Boolean = false,
): Map<Long, Double> {
    val parts = owerIds.mapNotNull { id ->
        weights[id]?.let { weight -> id to if (weight == 0.0 && zeroCountsAsOne) 1.0 else weight }
    }
    val total = parts.sumOf { it.second }
    val shares = mutableMapOf<Long, Double>()
    parts.forEach { (id, weight) ->
        val share = if (total == 0.0) amount / parts.size else amount / total * weight
        shares[id] = (shares[id] ?: 0.0) + share
    }
    return shares
}

/**
 * What each member gets back (above zero) or owes (below zero).
 *
 * @param until the expenses after this moment, in seconds, do not count.
 */
fun balancesOf(
    members: List<CospendMember>,
    bills: List<CospendBill>,
    until: Long? = null,
    zeroCountsAsOne: Boolean = false,
): Map<Long, Double> {
    val weights = members.associate { it.id to it.weight }
    val balances = members.associateTo(mutableMapOf()) { it.id to 0.0 }
    bills.forEach { bill ->
        if (until != null && bill.timestamp > until) return@forEach
        balances[bill.payerId]?.let { balances[bill.payerId] = it + bill.amount }
        sharesOf(bill.amount, bill.owerIds, weights, zeroCountsAsOne).forEach { (id, share) ->
            balances[id] = balances.getValue(id) - share
        }
    }
    return balances
}
