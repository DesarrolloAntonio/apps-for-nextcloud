package com.desarrollodroide.nextcloudapps.model.cospend

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CospendProjectTest {

    @Test
    fun `an access level this version does not know is the highest one it does`() {
        assertEquals(CospendAccess.ADMIN, CospendAccess.of(7))
        assertEquals(CospendAccess.PARTICIPANT, CospendAccess.of(2))
        assertEquals(CospendAccess.NONE, CospendAccess.of(-1))
    }

    @Test
    fun `who only looks cannot write`() {
        val project = CospendProject("p", "Trip", access = CospendAccess.VIEWER)
        assertFalse(project.canEditBills)
        assertFalse(project.canDeleteBills)
        assertTrue(project.copy(access = CospendAccess.PARTICIPANT).canDeleteBills)
    }

    @Test
    fun `a project can forbid deleting and still take expenses`() {
        val project = CospendProject("p", "Trip", access = CospendAccess.ADMIN, isDeletionDisabled = true)
        assertTrue(project.canEditBills)
        assertFalse(project.canDeleteBills)
    }

    @Test
    fun `without anyone in the project there is nobody to add an expense for`() {
        val project = CospendProject("p", "Trip", access = CospendAccess.ADMIN)
        assertFalse(project.canAddBills)
        assertFalse(project.copy(members = listOf(CospendMember(1, "Ana", isActive = false))).canAddBills)
        assertTrue(project.copy(members = listOf(CospendMember(1, "Ana"))).canAddBills)
        assertFalse(
            project.copy(members = listOf(CospendMember(1, "Ana")), access = CospendAccess.VIEWER).canAddBills
        )
    }

    @Test
    fun `nothing is written in a project that is gone`() {
        assertFalse(CospendProject("p", "Trip", access = CospendAccess.ADMIN, isGone = true).canEditBills)
    }

    @Test
    fun `a payment between members has its category in every project`() {
        val project = CospendProject("p", "Trip", categories = listOf(CospendLabel(4, "Food")))
        assertEquals("Food", project.category(4)?.name)
        assertTrue(project.category(-11)!!.isReimbursement)
        assertNull(project.category(0))
        assertNull(project.category(99), "a deleted category")
    }

    @Test
    fun `the balance of the user is only there if they are a member`() {
        val project = CospendProject("p", "Trip", balances = mapOf(1L to 12.5))
        assertNull(project.myBalance)
        assertEquals(12.5, project.copy(myMemberId = 1).myBalance)
    }
}
