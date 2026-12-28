package com.desarrollodroide.nextcloudapps.model.cospend

import kotlinx.serialization.Serializable

/**
 * A group that shares expenses, with everything that has been done on this device.
 *
 * @property currency what goes with the amounts, as it is written in the project: a symbol, a code or nothing.
 * @property balances what each member gets back (above zero) or owes (below zero), by member id.
 * @property myMemberId the member that is the signed-in user, if there is one.
 * @property isRead its expenses have been downloaded at least once: until then, no expenses does not mean that it is
 * empty.
 * @property isGone the server does not show it any more. It is only kept for the changes that did not go up.
 * @property maxComment how long a comment can be in the version of Cospend that the server has.
 * @property zeroCountsAsOne in that version who weighs nothing pays like the others. See [sharesOf].
 */
data class CospendProject(
    val id: String,
    val name: String,
    val currency: String = "",
    val members: List<CospendMember> = emptyList(),
    val categories: List<CospendLabel> = emptyList(),
    val paymentModes: List<CospendLabel> = emptyList(),
    val access: CospendAccess = CospendAccess.VIEWER,
    val isArchived: Boolean = false,
    val isDeletionDisabled: Boolean = false,
    val balances: Map<Long, Double> = emptyMap(),
    val totalSpent: Double = 0.0,
    val billCount: Int = 0,
    val binCount: Int = 0,
    val myMemberId: Long? = null,
    val isRead: Boolean = false,
    val isGone: Boolean = false,
    val maxComment: Int = 300,
    val zeroCountsAsOne: Boolean = false,
) {
    val activeMembers: List<CospendMember> get() = members.filter { it.isActive }

    /** The ones to tell about in the balances, the user first. Who left with everything settled is not one of them. */
    val membersWithBalance: List<CospendMember>
        get() = members.filter { it.isActive || !balances[it.id].isSettled }.sortedByDescending { it.id == myMemberId }

    /** What the user gets back or owes; null if they are not a member. */
    val myBalance: Double? get() = myMemberId?.let { balances[it] }

    val canEditBills: Boolean get() = !isGone && access >= CospendAccess.PARTICIPANT
    /** An expense needs someone who paid it. */
    val canAddBills: Boolean get() = canEditBills && activeMembers.isNotEmpty()
    val canDeleteBills: Boolean get() = canEditBills && !isDeletionDisabled

    fun member(id: Long): CospendMember? = members.firstOrNull { it.id == id }

    /** Null for none, and for one that has been deleted: the server does not tell about its expenses. */
    fun category(id: Long): CospendLabel? =
        categories.firstOrNull { it.id == id } ?: CospendLabel.reimbursement.takeIf { it.id == id }

    fun paymentMode(id: Long): CospendLabel? = paymentModes.firstOrNull { it.id == id }
}

/** What the user can do in a project. In this order each one can do what the ones before it can. */
enum class CospendAccess(val level: Int) {
    NONE(0),
    VIEWER(1),

    /** Expenses. */
    PARTICIPANT(2),

    /** Also members, categories, payment modes and currencies. */
    MAINTAINER(3),

    /** Also the project. */
    ADMIN(4);

    companion object {
        fun of(level: Int): CospendAccess = entries.lastOrNull { it.level <= level } ?: NONE
    }
}

/**
 * Someone in a project, with an account in the server or without it.
 *
 * @property weight how many parts they pay of what is shared: a couple that counts as two people has 2.
 * @property isActive false for who left: they stay in the old expenses, and are not offered in the new ones.
 * @property color as `0xRRGGBB`.
 */
@Serializable
data class CospendMember(
    val id: Long,
    val name: String,
    val userId: String? = null,
    val weight: Double = 1.0,
    val isActive: Boolean = true,
    val color: Int = 0,
)

/**
 * A category or a payment mode of a project.
 *
 * @property icon an emoji.
 * @property color as `0xRRGGBB`.
 */
@Serializable
data class CospendLabel(
    val id: Long,
    val name: String = "",
    val icon: String = "",
    val color: Int = 0,
) {
    val isReimbursement: Boolean get() = id == REIMBURSEMENT_ID

    companion object {
        /** None, both in the categories and in the payment modes. */
        const val NONE_ID = 0L

        /** The category of the payments between members. It exists in every project and the server does not list it. */
        const val REIMBURSEMENT_ID = -11L

        /** Its name is the only one that is not in the project: whoever draws it puts it. */
        val reimbursement = CospendLabel(REIMBURSEMENT_ID, icon = "💰", color = 0xE1D85A)
    }
}
