package com.desarrollodroide.nextcloudapps.model.cospend

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CospendAmountsTest {

    @Test
    fun `an amount is written as it was`() {
        assertEquals("30", amountInput(30.0, '.'))
        assertEquals("118.80", amountInput(118.8, '.'))
        assertEquals("118,80", amountInput(118.8, ','))
        assertEquals("12.3456789", amountInput(12.3456789, '.'))
        assertEquals("1000000", amountInput(1_000_000.0, '.'))
        assertEquals("-5", amountInput(-5.0, '.'))
        assertEquals("-0,50", amountInput(-0.5, ','))
        assertEquals("0", amountInput(0.0, '.'))
        assertEquals("", amountInput(null, '.'))
    }

    @Test
    fun `the ones that a computer writes with an exponent are written whole`() {
        assertEquals("10000000", amountInput(1.0E7, '.'))
        assertEquals("123456789.25", amountInput(123_456_789.25, '.'))
        assertEquals("150000000000000000000000", amountInput(1.5E23, '.'))
        assertEquals("0.0001", amountInput(0.0001, '.'))
        assertEquals("-0.0000125", amountInput(-0.0000125, '.'))
    }

    @Test
    fun `a point and a comma are the same in any language`() {
        assertEquals("12.5", cleanAmountInput("12,5", '.'))
        assertEquals("12,5", cleanAmountInput("12.5", ','))
        assertEquals("12,55", cleanAmountInput("12,5,5", ','))
        assertEquals("12,5", cleanAmountInput("12,5.", ','), "a finger that slips does not make it 125")
        assertEquals("1,234", cleanAmountInput("1,234,", ','))
        assertEquals("-3", cleanAmountInput("-3-", '.'))
        assertEquals("120", cleanAmountInput("1a2 0€", '.'))
    }

    @Test
    fun `an amount that is pasted with its thousands apart is the one it was`() {
        listOf("1.234,50", "1,234.50", "1 234,50 €", "EUR 1.234,50", "1'234.50").forEach { pasted ->
            assertEquals("1234,50", cleanAmountInput(pasted, ','), pasted)
            assertEquals("1234.50", cleanAmountInput(pasted, '.'), pasted)
        }
        assertEquals("-1234567,8", cleanAmountInput("-1.234.567,8", ','))
        assertEquals("1234567", cleanAmountInput("1.234.567", ','), "a second point cannot be of the decimals")
        assertEquals("1,234", cleanAmountInput("1.234", ','), "on its own nobody knows: it is what is seen")
    }

    @Test
    fun `other digits and other separators are read too`() {
        assertEquals("12", cleanAmountInput("\u0661\u0662", '.'))
        assertEquals("12\u066B5", cleanAmountInput("\u0661\u0662\u066B\u0665", '\u066B'))
        assertEquals("1234.5", cleanAmountInput("1\u066C234\u066B5", '.'))
        assertEquals(12.5, parseAmount(amountInput(12.5, '\u066B')))
    }

    @Test
    fun `only what is before the cursor`() {
        assertEquals("64,5", cleanAmountInput("64,5.35", ',', end = 5))
        assertEquals("12", cleanAmountInput("1.234,50", ',', end = 3), "the point is not one of its decimals")
    }

    @Test
    fun `what is written becomes a number as soon as it is one`() {
        assertEquals(12.5, parseAmount("12,5"))
        assertEquals(12.0, parseAmount("12."))
        assertEquals(0.5, parseAmount(".5"))
        assertEquals(-3.0, parseAmount("-3"))
        assertNull(parseAmount(""))
        assertNull(parseAmount("-"))
        assertNull(parseAmount("."))
    }

    @Test
    fun `a crumb is not a debt`() {
        assertTrue(null.isSettled && 0.0.isSettled && 0.004.isSettled && (-0.004).isSettled)
        assertFalse(0.005.isSettled || (-3.0).isSettled)
    }
}
