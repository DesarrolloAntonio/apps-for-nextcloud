package com.desarrollodroide.nextcloudapps.model.cospend

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CospendPartsTest {

    private val project = CospendProject(
        "p", "Trip", myMemberId = 1,
        members = listOf(
            CospendMember(1, "Ana"), CospendMember(2, "Beto", weight = 2.0), CospendMember(3, "Bank", weight = 0.0),
            CospendMember(4, "Carla", isActive = false)
        )
    )

    private fun bill(payer: Long, amount: Double, vararg owers: Long, categoryId: Long = 0) =
        CospendBill(0, "p", "x", amount, payer, owers.toList(), 1_000, categoryId = categoryId)

    @Test
    fun `who weighs nothing pays or not as the server counts it`() {
        val dinner = bill(2, 30.0, 1, 3)
        assertEquals(mapOf(1L to 30.0, 3L to 0.0), project.sharesOf(dinner))
        val old = project.copy(zeroCountsAsOne = true)
        assertEquals(mapOf(1L to 15.0, 3L to 15.0), old.sharesOf(dinner))
        assertEquals(15.0 to -15.0, old.myPartOf(dinner) to old.myBalanceIn(dinner))
        assertFalse(project.isSharedEqually(dinner.owerIds))
        assertTrue(old.isSharedEqually(dinner.owerIds))
    }

    @Test
    fun `the parts say the same as the balances`() {
        val bills = listOf(bill(1, 30.0, 1, 2, 3), bill(3, 12.0, 1, 2, 2), bill(2, 9.0, 3), bill(1, -5.0, 1, 3))
        listOf(project, project.copy(zeroCountsAsOne = true)).forEach { project ->
            val balances = balancesOf(project.members, bills, zeroCountsAsOne = project.zeroCountsAsOne)
            assertEquals(balances.getValue(1), bills.sumOf { project.myBalanceIn(it)!! }, 0.0001)
        }
    }

    @Test
    fun `the user has a part only of what is for them`() {
        assertEquals(10.0, project.myPartOf(bill(2, 30.0, 1, 2)))
        assertNull(project.myPartOf(bill(1, 30.0, 2)))
        assertEquals(30.0, project.myBalanceIn(bill(1, 30.0, 2)), "all of it comes back")
        assertEquals(0.0, project.myBalanceIn(bill(2, 30.0, 2)))
        assertNull(project.copy(myMemberId = null).myBalanceIn(bill(1, 30.0, 2)))
    }

    @Test
    fun `someone who is there twice does not pay like the others`() {
        val equals = project.copy(members = listOf(CospendMember(1, "Ana"), CospendMember(2, "Beto")))
        assertTrue(equals.isSharedEqually(listOf(1, 2)))
        assertFalse(equals.isSharedEqually(listOf(1, 2, 2)))
        assertTrue(equals.isSharedEqually(emptyList()))
    }

    @Test
    fun `whom it is for is said in one line`() {
        assertEquals(CospendWhom.EVERYONE, project.whomOf(bill(1, 9.0, 3, 2, 1)), "who left does not count")
        assertEquals(CospendWhom.SOME, project.whomOf(bill(1, 9.0, 1, 2)))
        val payment = CospendLabel.REIMBURSEMENT_ID
        assertEquals(CospendWhom.REIMBURSEMENT, project.whomOf(bill(1, 9.0, 2, categoryId = payment)))
        assertEquals(CospendWhom.SOME, project.whomOf(bill(1, 9.0, 1, 2, categoryId = payment)))
        assertEquals(CospendWhom.SOME, CospendProject("p", "Empty").whomOf(bill(1, 9.0)))
    }

    @Test
    fun `who left settled is not told in the balances`() {
        val settled = project.copy(myMemberId = 2, balances = mapOf(4L to 0.001))
        assertEquals(listOf(2L, 1L, 3L), settled.membersWithBalance.map { it.id }, "the user first")
        assertEquals(listOf(2L, 1L, 3L, 4L), settled.copy(balances = mapOf(4L to -3.0)).membersWithBalance.map { it.id })
    }

    @Test
    fun `nobody is twice in the form of an old expense`() {
        assertEquals(listOf(1L, 2L), bill(1, 9.0, 1, 2, 2).toDraft().owerIds)
    }
}
