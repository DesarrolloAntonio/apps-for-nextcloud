package com.desarrollodroide.nextcloudapps.model.cospend

import kotlin.test.Test
import kotlin.test.assertEquals

/** The cases that Cospend itself tests in `LocalProjectServiceTest`, with the same figures. */
class CospendBalancesTest {

    private val one = CospendMember(1, "member1")
    private val two = CospendMember(2, "member2")
    private val bank = CospendMember(3, "zeromember", weight = 0.0)

    private fun bill(payer: Long, amount: Double, vararg owers: Long, timestamp: Long = 1_000) =
        CospendBill(0, "p", "x", amount, payer, owers.toList(), timestamp)

    private fun assertBalances(expected: Map<Long, Double>, actual: Map<Long, Double>) {
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (id, value) -> assertEquals(value, actual.getValue(id), 0.001, "member $id") }
    }

    @Test
    fun `who pays gets back what is not for them`() {
        val balances = balancesOf(listOf(one, two), listOf(bill(1, 10.0, 1, 2), bill(2, 30.0, 1, 2)))
        assertBalances(mapOf(1L to -10.0, 2L to 10.0), balances)
    }

    @Test
    fun `without expenses everyone is at zero`() {
        assertBalances(mapOf(1L to 0.0, 2L to 0.0), balancesOf(listOf(one, two), emptyList()))
    }

    @Test
    fun `each one pays according to their weight`() {
        val couple = two.copy(weight = 2.0)
        assertBalances(mapOf(1L to 20.0, 2L to -20.0), balancesOf(listOf(one, couple), listOf(bill(1, 30.0, 1, 2))))
    }

    @Test
    fun `a weight of zero owes nothing and gets back all it paid`() {
        val balances = balancesOf(listOf(one, two, bank), listOf(bill(3, 90.0, 3, 1, 2)))
        assertBalances(mapOf(1L to -45.0, 2L to -45.0, 3L to 90.0), balances)
    }

    @Test
    fun `an expense only for weights of zero is shared equally`() {
        val gift = bill(3, 90.0, 3, 1, 2)
        assertBalances(
            mapOf(1L to -15.0, 2L to -45.0, 3L to 60.0),
            balancesOf(listOf(one, two, bank), listOf(gift, bill(1, 30.0, 3)))
        )
    }

    @Test
    fun `before 4_6 a weight of zero counted as one`() {
        assertBalances(
            mapOf(1L to -30.0, 2L to -30.0, 3L to 60.0),
            balancesOf(listOf(one, two, bank), listOf(bill(3, 90.0, 3, 1, 2)), zeroCountsAsOne = true)
        )
    }

    @Test
    fun `someone who is there twice pays twice`() {
        assertBalances(mapOf(1L to 20.0, 2L to -20.0), balancesOf(listOf(one, two), listOf(bill(1, 30.0, 1, 2, 2))))
    }

    @Test
    fun `a payer who does not exist any more does not count`() {
        assertBalances(mapOf(2L to -30.0), balancesOf(listOf(two), listOf(bill(1, 30.0, 2))))
    }

    @Test
    fun `an ower who does not exist any more leaves their part to the others`() {
        assertBalances(mapOf(1L to 0.0), balancesOf(listOf(one), listOf(bill(1, 30.0, 1, 2))))
    }

    @Test
    fun `an expense for nobody only counts for who paid it`() {
        assertBalances(mapOf(1L to 30.0), balancesOf(listOf(one), listOf(bill(1, 30.0))))
    }

    @Test
    fun `the expenses to come can be left out`() {
        val bills = listOf(bill(1, 10.0, 1, 2, timestamp = 500), bill(2, 30.0, 1, 2, timestamp = 2_000))
        assertBalances(mapOf(1L to -10.0, 2L to 10.0), balancesOf(listOf(one, two), bills))
        assertBalances(mapOf(1L to 5.0, 2L to -5.0), balancesOf(listOf(one, two), bills, until = 1_000))
        assertBalances(mapOf(1L to -10.0, 2L to 10.0), balancesOf(listOf(one, two), bills, until = 2_000))
    }

    @Test
    fun `the parts of an expense add up to it`() {
        val shares = sharesOf(10.0, listOf(1, 2, 3), mapOf(1L to 1.0, 2L to 1.0, 3L to 1.0))
        assertEquals(setOf(1L, 2L, 3L), shares.keys)
        assertEquals(10.0, shares.values.sum(), 0.000001)
        assertEquals(3.3333, shares.getValue(2), 0.001)
    }
}
